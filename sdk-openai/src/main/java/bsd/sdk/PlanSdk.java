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

/** Official SDK binding. Accepts only a token supplied by the registered OAuth credential layer. */
public final class PlanSdk {
    private static final String BASE = "https://api.openai.com/v1";
    public static final class Result {
        public final String text;
        public final Map<String,String> citations;
        public final boolean usedWeb;
        public final int completedSearchEvents;
        public final int completedFinalSearches;
        public Result(String text, Map<String,String> citations, int completedSearchEvents, int completedFinalSearches) {
            this.text=text; this.citations=citations;
            this.completedSearchEvents=completedSearchEvents;
            this.completedFinalSearches=completedFinalSearches;
            this.usedWeb=completedSearchEvents>0 || completedFinalSearches>0;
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
                return readResult(stream.stream().iterator());
            }
        } finally { client.close(); }
    }

    private record ContentKey(String id, long index) {}
    private record Citation(String url, String title, long start, long end) {}
    // Only completed output in this attempt can supply text or trusted provenance.
    static Result readResult(Iterator<ResponseStreamEvent> events) {
        Response finalResponse=null;
        int streamSearches=0;
        var doneMessages=new TreeMap<Long,ResponseOutputMessage>();
        var annotations=new LinkedHashMap<ContentKey,List<Citation>>();
        long count=0;
        int totalAnnotations=0;
        while(events.hasNext()) {
            if(Thread.currentThread().isInterrupted()) throw new Failed("cancelled");
            if(++count>250000) throw new Failed("stream_limit");
            var event=events.next();
            if(event.failed().isPresent()) {
                var error=event.failed().get().response().error();
                throw new Failed(error.map(e->e.code().toString()).orElse("response_failed"));
            }
            if(event.incomplete().isPresent() || event.error().isPresent()) throw new Failed("incomplete_response");
            if(event.completed().isPresent()) { finalResponse=event.completed().get().response(); break; }
            if (event.webSearchCallCompleted().isPresent()) streamSearches++;
            var item=event.outputItemDone().orElse(null);
            if(item!=null) item.item().message().ifPresent(message->{
                if(doneMessages.size()<256) doneMessages.put(item.outputIndex(),message);
            });
            var added=event.outputTextAnnotationAdded().orElse(null);
            if(added!=null && totalAnnotations<4096) {
                try {
                    var url=added.annotation().flatMap(a->a.urlCitation()).orElse(null);
                    if (url!=null && url.url().length()<=2048 && url.title().length()<=2048) {
                        var key=new ContentKey(added.itemId(),added.contentIndex());
                        annotations.computeIfAbsent(key,k->new ArrayList<>())
                            .add(new Citation(url.url(),url.title(),url.startIndex(),url.endIndex()));
                        totalAnnotations++;
                    }
                } catch (RuntimeException ignored) { /* Unusable metadata is never evidence. */ }
            }
        }
        if(finalResponse==null) throw new Failed("stream_not_completed");
        if(finalResponse.status().filter(status->!ResponseStatus.COMPLETED.equals(status)).isPresent())
            throw new Failed("incomplete_response");
        var messages=new LinkedHashMap<String,ResponseOutputMessage>();
        for(var message:doneMessages.values()) messages.put(message.id(),message);
        int finalSearches=0;
        for(var item:finalResponse.output()) {
            if(item.webSearchCall().filter(call ->
                ResponseFunctionWebSearch.Status.COMPLETED.equals(call.status())).isPresent()) finalSearches++;
            item.message().ifPresent(message->{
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
        StringBuilder output=new StringBuilder(); Map<String,String> citations=new LinkedHashMap<>();
        long contentIndex=0;
        for(var part:chosen.content()) {
            if(part.refusal().isPresent()) throw new Failed("model_refusal");
            var t=part.outputText().orElse(null);
            if(t!=null) {
                output.append(t.text());
                if(output.length()>500_000) throw new Failed("output_limit");
                for(var annotation:t.annotations()) annotation.urlCitation().ifPresent(c->putCitation(citations,c.url(),c.title(),c.startIndex(),c.endIndex(),t.text().length()));
                for(var c:annotations.getOrDefault(new ContentKey(chosen.id(),contentIndex),List.of()))
                    putCitation(citations,c.url(),c.title(),c.start(),c.end(),t.text().length());
            }
            contentIndex++;
        }
        if(output.toString().isBlank()) throw new Failed("empty_structured_output");
        return new Result(output.toString(),citations,streamSearches,finalSearches);
    }

    private static void putCitation(Map<String,String> cites,String url,String title,long start,long end,int size) {
        if(start<0 || end<=start || end>size || url.length()>2048 || title.length()>2048 || cites.size()>=4096) return;
        try {
            var uri=java.net.URI.create(url);
            if("https".equals(uri.getScheme()) && uri.getHost()!=null && uri.getUserInfo()==null) cites.putIfAbsent(url,title);
        } catch(IllegalArgumentException ignored) { /* Invalid metadata is not evidence. */ }
    }
}
