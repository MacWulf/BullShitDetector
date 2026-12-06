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

    // Same typed stream reader used by production and sanitized fixture tests.
    static Result readResult(Iterator<ResponseStreamEvent> events) {
        Response finalResponse=null;
        int streamSearches=0;
        long count=0;
        while(events.hasNext()) {
            if(Thread.currentThread().isInterrupted()) throw new Failed("cancelled");
            if(++count>250000) throw new Failed("stream_limit");
            var event=events.next();
            if (event.webSearchCallCompleted().isPresent()) streamSearches++;
            if(event.failed().isPresent()) {
                var error=event.failed().get().response().error();
                throw new Failed(error.map(e->e.code().toString()).orElse("response_failed"));
            }
            if(event.incomplete().isPresent() || event.error().isPresent()) throw new Failed("incomplete_response");
            if(event.completed().isPresent()) finalResponse=event.completed().get().response();
        }
        if(finalResponse==null) throw new Failed("stream_not_completed");
        StringBuilder output=new StringBuilder(); Map<String,String> citations=new LinkedHashMap<>();
        int finalSearches=0;
        for(var item:finalResponse.output()) {
            if(item.webSearchCall().filter(call ->
                ResponseFunctionWebSearch.Status.COMPLETED.equals(call.status())).isPresent()) finalSearches++;
            item.message().ifPresent(message->message.content().forEach(part->part.outputText().ifPresent(t->{
                output.append(t.text());
                for(var annotation:t.annotations()) annotation.urlCitation().ifPresent(c->citations.put(c.url(),c.title()));
            })));
            if(output.length()>500_000) throw new Failed("output_limit");
        }
        return new Result(output.toString(),citations,streamSearches,finalSearches);
    }
}
