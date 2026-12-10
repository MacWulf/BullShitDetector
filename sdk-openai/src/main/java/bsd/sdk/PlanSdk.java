package bsd.sdk;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.http.StreamResponse;
import com.openai.models.responses.*;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Iterator;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Official SDK binding. Accepts only a token supplied by the registered OAuth credential layer. */
public final class PlanSdk {
    private static final String BASE = "https://api.openai.com/v1";
    /** Numeric metadata only. Never publish SDK payloads, identifiers, text, or URLs. */
    public static final class Trace {
        public int events, doneMessages, finalMessages, searchEvents, finalSearches;
        public int streamAnnotations, streamUrls, finalAnnotations, doneAnnotations;
        public int streamMatched, rejectedSpan, rejectedUrl, malformed, accepted, capped;
        public int answerKind, terminal, finishedPartAnnotations; // answer: 0 none, 1 unspecified, 2 explicit final; terminal: 0 missing, 1 complete, 2 failed, 3 incomplete
    }
    public static final class Result {
        public final String text;
        public final Map<String,String> citations;
        public final boolean usedWeb;
        public final int completedSearchEvents;
        public final int completedFinalSearches;
        public final Map<String,String> evidenceLabels;
        public Result(String text, Map<String,String> citations, int completedSearchEvents, int completedFinalSearches) {
            this(text,citations,completedSearchEvents,completedFinalSearches,Map.of());
        }
        Result(String text, Map<String,String> citations, int completedSearchEvents, int completedFinalSearches,
               Map<String,String> evidenceLabels) {
            this.text=text; this.citations=citations;
            this.completedSearchEvents=completedSearchEvents;
            this.completedFinalSearches=completedFinalSearches;
            this.usedWeb=completedSearchEvents>0 || completedFinalSearches>0;
            this.evidenceLabels=Map.copyOf(evidenceLabels);
        }
    }
    public static final class Failed extends RuntimeException {
        public final String code;
        public Failed(String code) { super("provider_failed"); this.code=code; }
    }
    private static OpenAIClient client(String oauthToken) {
        if(oauthToken==null || oauthToken.trim().isEmpty()) throw new Failed("auth_required");
        // The SDK builder calls this bearer field apiKey; its value is the OAuth access token,
        // never a user API key. Endpoint and no-retry behavior follow official SIWC documentation.
        return OpenAIOkHttpClient.builder().apiKey(oauthToken).baseUrl(BASE)
            .maxRetries(0).timeout(Duration.ofMinutes(2)).build();
    }
    public String models(String oauthToken) throws IOException {
        OpenAIClient client=client(oauthToken);
        // Official plan catalog uses a models array rather than the standard API data array.
        // Reuse the official SDK raw response instead of a separate HTTP client.
        try (var response=client.models().withRawResponse().list(); InputStream in=response.body()) {
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            byte[] buf=new byte[8192]; int n;
            while((n=in.read(buf))!=-1) {
                if(out.size()+n>1_000_000) throw new Failed("catalog_too_large");
                out.write(buf,0,n);
            }
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        } finally { client.close(); }
    }
    // The product pipeline only requests web search for steps that require external evidence.
    static ResponseCreateParams.Builder setWebSearch(ResponseCreateParams.Builder builder, boolean required) {
        if (required) builder.addTool(WebSearchTool.builder().type(WebSearchTool.Type.WEB_SEARCH).build())
            .toolChoice(ToolChoiceOptions.REQUIRED);
        return builder;
    }

    public Result complete(String oauthToken,String model,String instructions,String text,String imageDataUrl,boolean web) {
        return complete(oauthToken,model,instructions,text,imageDataUrl,web, trace -> {});
    }
    public Result complete(String oauthToken,String model,String instructions,String text,String imageDataUrl,boolean web, Consumer<Trace> observer) {
        OpenAIClient client=client(oauthToken);
        try {
            var content=new ArrayList<ResponseInputContent>();
            content.add(ResponseInputContent.ofInputText(ResponseInputText.builder().text(text).build()));
            if(imageDataUrl!=null) {
                if(!imageDataUrl.startsWith("data:image/jpeg;base64,") || imageDataUrl.length()>22_000_000)
                    throw new Failed("invalid_photo");
                content.add(ResponseInputContent.ofInputImage(ResponseInputImage.builder()
                    .imageUrl(imageDataUrl).detail(ResponseInputImage.Detail.HIGH).build()));
            }
            var user=EasyInputMessage.builder().role(EasyInputMessage.Role.USER)
                .content(EasyInputMessage.Content.ofResponseInputMessageContentList(content)).build();
            // ChatGPT plan usage preview rejects max_output_tokens and max_tool_calls.
            // Keep the stream/event and response-size guards below; do not send those fields.
            var builder=ResponseCreateParams.builder().model(model).instructions(instructions)
                .inputOfResponse(java.util.Collections.singletonList(ResponseInputItem.ofEasyInputMessage(user)))
                .store(false);
            setWebSearch(builder, web);
            try(StreamResponse<ResponseStreamEvent> stream=client.responses().createStreaming(builder.build())) {
                var trace=new Trace();
                try { return readResult(stream.stream().iterator(),trace); }
                finally { try { observer.accept(trace); } catch(RuntimeException ignored) { /* Observability cannot change the result. */ } }
            }
        } finally { client.close(); }
    }

    private record ContentKey(String id, long index) {}
    private record Citation(String url, String title, long start, long end) {}
    // Only completed output in this attempt can supply text or trusted provenance.
    static Result readResult(Iterator<ResponseStreamEvent> events) {
        return readResult(events,new Trace());
    }
    static Result readResult(Iterator<ResponseStreamEvent> events, Trace trace) {
        Response finalResponse=null;
        int streamSearches=0;
        var doneMessages=new TreeMap<Long,ResponseOutputMessage>();
        var annotations=new LinkedHashMap<ContentKey,List<Citation>>();
        var finishedParts=new LinkedHashMap<ContentKey,ResponseOutputText>();
        long count=0;
        int totalAnnotations=0;
        while(events.hasNext()) {
            if(Thread.currentThread().isInterrupted()) throw new Failed("cancelled");
            if(++count>250000) throw new Failed("stream_limit");
            var event=events.next();
            trace.events++;
            if(event.failed().isPresent()) {
                trace.terminal=2;
                var error=event.failed().get().response().error();
                throw new Failed(error.map(e->e.code().toString()).orElse("response_failed"));
            }
            if(event.incomplete().isPresent() || event.error().isPresent()) { trace.terminal=3; throw new Failed("incomplete_response"); }
            if(event.completed().isPresent()) { trace.terminal=1; finalResponse=event.completed().get().response(); break; }
            if (event.webSearchCallCompleted().isPresent()) { streamSearches++; trace.searchEvents++; }
            var item=event.outputItemDone().orElse(null);
            if(item!=null) item.item().message().ifPresent(message->{
                trace.doneMessages++;
                if(doneMessages.size()<256) doneMessages.put(item.outputIndex(),message); else trace.capped++;
            });
            var partDone=event.contentPartDone().orElse(null);
            if(partDone!=null && finishedParts.size()<128) try {
                var part=partDone.part().outputText().orElse(null);
                if(part!=null && part.text().length()<=500_000 && part.annotations().size()<=4096) {
                    for(var a:part.annotations()) if(a.urlCitation().isPresent()) trace.finishedPartAnnotations++;
                    if(!part.annotations().isEmpty()) finishedParts.put(new ContentKey(partDone.itemId(),partDone.contentIndex()),part);
                }
            } catch(RuntimeException ignored) { trace.malformed++; }
            var added=event.outputTextAnnotationAdded().orElse(null);
            if(added!=null) {
                trace.streamAnnotations++;
                if(totalAnnotations>=4096) { trace.capped++; continue; }
                try {
                    var url=added.annotation().flatMap(a->a.urlCitation()).orElse(null);
                    if (url!=null) {
                        trace.streamUrls++;
                        if(url.url().length()>2048 || url.title().length()>2048) { trace.rejectedUrl++; continue; }
                        var key=new ContentKey(added.itemId(),added.contentIndex());
                        annotations.computeIfAbsent(key,k->new ArrayList<>())
                            .add(new Citation(url.url(),url.title(),url.startIndex(),url.endIndex()));
                        totalAnnotations++;
                    }
                } catch (RuntimeException ignored) { trace.malformed++; }
            }
        }
        if(finalResponse==null) throw new Failed("stream_not_completed");
        if(finalResponse.status().filter(status->!ResponseStatus.COMPLETED.equals(status)).isPresent()) {
            trace.terminal=3; throw new Failed("incomplete_response");
        }
        var messages=new LinkedHashMap<String,ResponseOutputMessage>();
        for(var message:doneMessages.values()) {
            trace.doneAnnotations+=urlAnnotations(message);
            messages.put(message.id(),message);
        }
        var completedItems=new LinkedHashMap<>(messages);
        int finalSearches=0;
        for(var item:finalResponse.output()) {
            if(item.webSearchCall().filter(call ->
                ResponseFunctionWebSearch.Status.COMPLETED.equals(call.status())).isPresent()) { finalSearches++; trace.finalSearches++; }
            item.message().ifPresent(message->{
                trace.finalMessages++;
                trace.finalAnnotations+=urlAnnotations(message);
                // An explicitly incomplete terminal item cannot attest completed output.
                if (!ResponseOutputMessage.Status.COMPLETED.equals(message.status()) ||
                    !message.content().isEmpty() || !messages.containsKey(message.id()))
                    messages.put(message.id(),message);
            });
        }
        ResponseOutputMessage chosen=null;
        boolean finalPhase=false;
        for(var message:messages.values()) {
            if(!ResponseOutputMessage.Status.COMPLETED.equals(message.status())) continue;
            var phase=message.phase().orElse(null);
            boolean explicitFinal=ResponseOutputMessage.Phase.FINAL_ANSWER.equals(phase);
            if (phase!=null && !explicitFinal) continue; // Ignore progress commentary, not JSON.
            if (explicitFinal || !finalPhase) {chosen=message; finalPhase=explicitFinal;}
        }
        if(chosen==null) throw new Failed("empty_structured_output");
        trace.answerKind=finalPhase?2:1;
        var earlier=completedItems.get(chosen.id());
        StringBuilder output=new StringBuilder(); Map<String,String> citations=new LinkedHashMap<>();
        Map<String,String> labels=new LinkedHashMap<>();
        long contentIndex=0;
        for(var part:chosen.content()) {
            if(part.refusal().isPresent()) throw new Failed("model_refusal");
            var t=part.outputText().orElse(null);
            if(t!=null) {
                output.append(t.text());
                if(output.length()>500_000) throw new Failed("output_limit");
                boolean afterJson=output.substring(0,output.length()-t.text().length()).contains("```");
                addAnnotations(citations,labels,t,afterJson,trace);
                var finished=finishedParts.get(new ContentKey(chosen.id(),contentIndex));
                if(finished!=null && finished.text().equals(t.text())) addAnnotations(citations,labels,finished,afterJson,trace);
                // A completion summary can omit annotations. Reuse earlier typed metadata only
                // for the same completed message, part and exact text, never on a changed answer.
                if(earlier!=null && earlier!=chosen && ResponseOutputMessage.Status.COMPLETED.equals(earlier.status())
                    && earlier.phase().map(ResponseOutputMessage.Phase.FINAL_ANSWER::equals).orElse(true)
                    && contentIndex < earlier.content().size()) {
                    try {
                        var same=earlier.content().get((int)contentIndex).outputText().orElse(null);
                        if(same!=null && same.text().equals(t.text())) addAnnotations(citations,labels,same,afterJson,trace);
                    } catch(RuntimeException ignored) { trace.malformed++; }
                }
                for(var c:annotations.getOrDefault(new ContentKey(chosen.id(),contentIndex),List.of())) {
                    trace.streamMatched++;
                    putCitation(citations,labels,c.url(),c.title(),c.start(),c.end(),t.text(),afterJson,trace);
                }
            }
            contentIndex++;
        }
        if(output.toString().isBlank()) throw new Failed("empty_structured_output");
        trace.accepted=citations.size();
        labels.values().removeIf(String::isEmpty);
        return new Result(output.toString(),citations,streamSearches,finalSearches,labels);
    }

    private static int urlAnnotations(ResponseOutputMessage message) {
        int urls=0;
        for(var part:message.content()) {
            var value=part.outputText().orElse(null);
            if(value!=null) try {
                for(var annotation:value.annotations()) if(annotation.urlCitation().isPresent()) urls++;
            } catch(RuntimeException ignored) { /* Observability must not affect message selection. */ }
        }
        return urls;
    }
    private static void addAnnotations(Map<String,String> citations, Map<String,String> labels,
                                       ResponseOutputText t, boolean afterJson, Trace trace) {
        for(var annotation:t.annotations()) try {
            annotation.urlCitation().ifPresent(c->putCitation(citations,labels,c.url(),c.title(),c.startIndex(),c.endIndex(),t.text(),afterJson,trace));
        } catch(RuntimeException ignored) { trace.malformed++; }
    }
    private static final java.util.regex.Pattern LABEL=java.util.regex.Pattern.compile("^\\s*(E[1-9][0-9]?):\\s+");
    private static void putCitation(Map<String,String> cites,Map<String,String> labels,String url,String title,
                                    long start,long end,String text,boolean afterJson,Trace trace) {
        if(start<0 || end<=start || end>text.length()) { trace.rejectedSpan++; return; }
        if(url.length()>2048 || title.length()>2048) { trace.rejectedUrl++; return; }
        if(cites.size()>=4096) { trace.capped++; return; }
        try {
            var uri=java.net.URI.create(url);
            if("https".equals(uri.getScheme()) && uri.getHost()!=null && uri.getUserInfo()==null) {
                cites.putIfAbsent(url,title);
                if(!afterJson) {
                    int fence=text.indexOf("```");
                    if(fence>=0 && end>fence) return;
                    int lineStart=text.lastIndexOf('\n',(int)start-1)+1;
                    int lineEnd=text.indexOf('\n',(int)start);
                    if(lineEnd<0) lineEnd=text.length();
                    if(end>lineEnd) return;
                    var matcher=LABEL.matcher(text.substring(lineStart,lineEnd));
                    if(matcher.find() && start>=lineStart+matcher.end())
                        labels.merge(matcher.group(1),url,(a,b)->a.equals(b)?a:"");
                }
            }
            else trace.rejectedUrl++;
        } catch(IllegalArgumentException ignored) { trace.rejectedUrl++; }
    }
}
