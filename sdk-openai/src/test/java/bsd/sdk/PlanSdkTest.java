package bsd.sdk;

import com.openai.core.ObjectMappers;
import com.openai.models.responses.ResponseCreateParams;
import com.openai.models.responses.ResponseStreamEvent;
import java.util.ArrayList;
import java.util.List;
import com.openai.models.responses.ToolChoiceOptions;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlanSdkTest {
    private static ResponseCreateParams.Builder request() {
        return ResponseCreateParams.builder().model("test-model").input("Test fixture").store(false);
    }
    @Test public void evidenceRequestsRequireTheOnlyToolWebSearch() {
        var request = PlanSdk.setWebSearch(request(), true).build();
        var tools = request.tools().orElseThrow();
        assertEquals(1, tools.size());
        assertTrue(tools.get(0).webSearch().isPresent());
        assertEquals(ToolChoiceOptions.REQUIRED, request.toolChoice().orElseThrow().options().orElseThrow());
    }
    @Test public void nonResearchRequestsDoNotAddToolsOrForceToolUse() {
        var request = PlanSdk.setWebSearch(request(), false).build();
        assertTrue(request.tools().isEmpty());
        assertTrue(request.toolChoice().isEmpty());
    }

    private static final String WEB = "{\"type\":\"web_search_call\",\"id\":\"ws_fixture\",\"status\":\"completed\",\"action\":{\"type\":\"search\",\"query\":\"example fixture\"}}";
    private static final String MESSAGE = "{\"type\":\"message\",\"id\":\"msg_fixture\",\"role\":\"assistant\",\"status\":\"completed\",\"content\":[{\"type\":\"output_text\",\"text\":\"fixture\",\"annotations\":[{\"type\":\"url_citation\",\"start_index\":0,\"end_index\":7,\"url\":\"https://example.com/\",\"title\":\"Example\"}]}]}";

    private static PlanSdk.Result reply(String searchStatus, String output) throws Exception {
        var mapper = ObjectMappers.jsonMapper();
        var events = new ArrayList<ResponseStreamEvent>();
        if (searchStatus!=null) events.add(mapper.readValue(
            "{\"type\":\"response.web_search_call."+searchStatus+"\",\"sequence_number\":1,\"output_index\":0,\"item_id\":\"ws_fixture\"}", ResponseStreamEvent.class));
        events.add(mapper.readValue(
            "{\"type\":\"response.completed\",\"sequence_number\":2,\"response\":{\"id\":\"resp_fixture\",\"object\":\"response\",\"status\":\"completed\",\"output\":["+output+"]}}", ResponseStreamEvent.class));
        return PlanSdk.readResult(events.iterator());
    }

    @Test public void recognizesCompletedStreamSearchWithoutFinalSearchItem() throws Exception {
        var result=reply("completed",MESSAGE);
        assertTrue(result.usedWeb);
        assertEquals(1,result.completedSearchEvents);
        assertEquals(0,result.completedFinalSearches);
        assertEquals(1,result.citations.size());
    }

    @Test public void finalSearchAndMissingCitationsAreSeparate() throws Exception {
        var result=reply(null,WEB+","+NO_SOURCE);
        assertTrue(result.usedWeb);
        assertEquals(0,result.completedSearchEvents);
        assertEquals(1,result.completedFinalSearches);
        assertTrue(result.citations.isEmpty());
    }

    @Test public void neitherStartedSearchNorCitationsAloneProveCompletedSearch() throws Exception {
        assertFalse(reply("in_progress",MESSAGE).usedWeb);
        assertFalse(reply(null,MESSAGE).usedWeb);
        assertEquals("empty_structured_output",assertThrows(PlanSdk.Failed.class,()->reply(null,"")).code);
    }

    @Test public void completedToolWithoutTerminalResponseIsNotAccepted() {
        var error=assertThrows(PlanSdk.Failed.class, () -> PlanSdk.readResult(List.<ResponseStreamEvent>of().iterator()));
        assertEquals("stream_not_completed",error.code);
    }

    private static final String NO_SOURCE = MESSAGE.substring(0,MESSAGE.indexOf("\"annotations\":"))+"\"annotations\":[]}]}";
    private static ResponseStreamEvent read(String value) throws Exception {
        return ObjectMappers.jsonMapper().readValue(value, ResponseStreamEvent.class);
    }
    private static ResponseStreamEvent terminal(String output) throws Exception {
        return read("{\"type\":\"response.completed\",\"sequence_number\":4,\"response\":{\"id\":\"resp_fixture\",\"object\":\"response\",\"status\":\"completed\",\"output\":["+output+"]}}");
    }
    private static ResponseStreamEvent citation(String message,long content,long end) throws Exception {
        return read("{\"type\":\"response.output_text.annotation.added\",\"sequence_number\":1,\"annotation_index\":0,\"output_index\":0,\"content_index\":"+content+",\"item_id\":\""+message+"\",\"annotation\":{\"type\":\"url_citation\",\"start_index\":0,\"end_index\":"+end+",\"url\":\"https://example.com/\",\"title\":\"Example\"}}");
    }
    @Test public void typedStreamCitationMustBelongToCompletedMessagePartAndValidSpan() throws Exception {
        var complete=terminal(NO_SOURCE);
        assertEquals(1,PlanSdk.readResult(List.of(citation("msg_fixture",0,6),complete).iterator()).citations.size());
        for(var bad:List.of(citation("unrelated",0,6),citation("msg_fixture",1,6),citation("msg_fixture",0,100))) {
            assertTrue(PlanSdk.readResult(List.of(bad,complete).iterator()).citations.isEmpty());
        }
    }
    @Test public void traceDistinguishesProviderOmissionWrongPartAndRejectedMetadata() throws Exception {
        var complete=terminal(NO_SOURCE);
        var missing=new PlanSdk.Trace();
        assertTrue(PlanSdk.readResult(List.of(complete).iterator(),missing).citations.isEmpty());
        assertEquals(1,missing.terminal);
        assertEquals(0,missing.streamUrls+missing.doneAnnotations+missing.finalAnnotations);
        var mismatched=new PlanSdk.Trace();
        assertTrue(PlanSdk.readResult(List.of(citation("msg_fixture",1,6),complete).iterator(),mismatched).citations.isEmpty());
        assertEquals(1,mismatched.streamUrls);
        assertEquals(0,mismatched.streamMatched);
        var rejected=new PlanSdk.Trace();
        var badUrl=terminal(MESSAGE.replace("https://example.com/","http://example.com/"));
        assertTrue(PlanSdk.readResult(List.of(citation("msg_fixture",0,99),badUrl).iterator(),rejected).citations.isEmpty());
        assertEquals(1,rejected.streamMatched);
        assertEquals(1,rejected.rejectedSpan);
        assertEquals(1,rejected.rejectedUrl);
    }
    @Test public void summaryWithoutAnnotationsRetainsExactCompletedPartOnly() throws Exception {
        var done=read("{\"type\":\"response.output_item.done\",\"sequence_number\":2,\"output_index\":0,\"item\":"+MESSAGE+"}");
        var seen=new PlanSdk.Trace();
        assertEquals(1,PlanSdk.readResult(List.of(done,terminal(NO_SOURCE)).iterator(),seen).citations.size());
        assertEquals(1,seen.doneAnnotations);
        assertEquals(0,seen.finalAnnotations);
        assertEquals(1,seen.accepted);
        for(var changed:List.of(NO_SOURCE.replace("msg_fixture","msg_other"),NO_SOURCE.replace("\"fixture\"","\"changed\""))) {
            assertTrue(PlanSdk.readResult(List.of(done,terminal(changed)).iterator()).citations.isEmpty());
        }
    }
    @Test public void finishedPartMustMatchFinalItemIndexAndText() throws Exception {
        String annotated=MESSAGE.substring(MESSAGE.indexOf("[{\"type\":\"output_text\"")+1,MESSAGE.lastIndexOf(']'));
        String prefix="{\"type\":\"response.content_part.done\",\"sequence_number\":2,\"output_index\":0,\"content_index\":0,\"item_id\":\"msg_fixture\",\"part\":";
        var done=read(prefix+annotated+"}");
        var trace=new PlanSdk.Trace();
        assertEquals(1,PlanSdk.readResult(List.of(done,terminal(NO_SOURCE)).iterator(),trace).citations.size());
        assertEquals(1,trace.finishedPartAnnotations);
        assertTrue(PlanSdk.readResult(List.of(done,terminal(NO_SOURCE.replace("msg_fixture","msg_other"))).iterator()).citations.isEmpty());
        assertTrue(PlanSdk.readResult(List.of(done,terminal(NO_SOURCE.replace("\"fixture\"","\"different\""))).iterator()).citations.isEmpty());
        assertTrue(PlanSdk.readResult(List.of(read(prefix.replace("\"content_index\":0","\"content_index\":1")+annotated+"}"),terminal(NO_SOURCE)).iterator()).citations.isEmpty());
    }
    @Test public void labelIsOnlyBoundByAValidatedInlineCitationOnTheSameEvidenceLine() throws Exception {
        String text="E1: verified\nE2: unverified\n```json\n{}\n```";
        String answer=NO_SOURCE.replace("\"fixture\"",ObjectMappers.jsonMapper().writeValueAsString(text));
        String shape="{\"type\":\"response.output_text.annotation.added\",\"sequence_number\":1,\"annotation_index\":0,\"output_index\":0,\"content_index\":0,\"item_id\":\"msg_fixture\",\"annotation\":{\"type\":\"url_citation\",\"start_index\":4,\"end_index\":12,\"url\":\"https://example.com/\",\"title\":\"Example\"}}";
        var valid=PlanSdk.readResult(List.of(read(shape),terminal(answer)).iterator());
        assertEquals(java.util.Map.of("E1","https://example.com/"),valid.evidenceLabels);
        var ambiguous=PlanSdk.readResult(List.of(read(shape),read(shape.replace("example.com","example.org")),terminal(answer)).iterator());
        assertTrue(ambiguous.evidenceLabels.isEmpty());
        assertEquals(2,ambiguous.citations.size());
        assertTrue(PlanSdk.readResult(List.of(terminal(answer)).iterator()).evidenceLabels.isEmpty());
    }
    @Test public void interruptedStreamStillReportsWhatWasRead() throws Exception {
        var t=new PlanSdk.Trace();
        assertEquals("stream_not_completed",assertThrows(PlanSdk.Failed.class,
            () -> PlanSdk.readResult(List.of(citation("msg_fixture",0,6)).iterator(),t)).code);
        assertEquals(1,t.events);
        assertEquals(1,t.streamUrls);
        assertEquals(0,t.terminal);
        assertEquals(0,t.accepted);
    }
    @Test public void completedItemCanSupplyFinalTextButCommentaryCannotPolluteIt() throws Exception {
        String commentary=NO_SOURCE.replace("\"role\":\"assistant\"","\"role\":\"assistant\",\"phase\":\"commentary\"")
            .replace("msg_fixture","msg_commentary").replace("\"fixture\"","\"Progress\"");
        String answer=NO_SOURCE.replace("\"role\":\"assistant\"","\"role\":\"assistant\",\"phase\":\"final_answer\"");
        var done=read("{\"type\":\"response.output_item.done\",\"sequence_number\":2,\"output_index\":1,\"item\":"+answer+"}");
        var result=PlanSdk.readResult(List.of(citation("msg_fixture",0,6),done,terminal(commentary)).iterator());
        assertEquals("fixture",result.text);
        assertEquals(1,result.citations.size());
    }
    @Test public void refusalIsNotParsedAsJsonAndDoesNotProduceAReport() throws Exception {
        String msg="{\"type\":\"message\",\"id\":\"msg_fixture\",\"role\":\"assistant\",\"status\":\"completed\",\"content\":[{\"type\":\"refusal\",\"refusal\":\"Fixture refusal\"}]}";
        var error=assertThrows(PlanSdk.Failed.class, () -> PlanSdk.readResult(List.of(terminal(msg)).iterator()));
        assertEquals("model_refusal",error.code);
    }
}
