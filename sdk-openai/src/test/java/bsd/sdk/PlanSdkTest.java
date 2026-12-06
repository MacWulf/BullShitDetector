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
        var result=reply(null,WEB);
        assertTrue(result.usedWeb);
        assertEquals(0,result.completedSearchEvents);
        assertEquals(1,result.completedFinalSearches);
        assertTrue(result.citations.isEmpty());
    }

    @Test public void neitherStartedSearchNorCitationsAloneProveCompletedSearch() throws Exception {
        assertFalse(reply("in_progress",MESSAGE).usedWeb);
        assertFalse(reply(null,MESSAGE).usedWeb);
        assertFalse(reply(null,"").usedWeb);
    }

    @Test public void completedToolWithoutTerminalResponseIsNotAccepted() {
        var error=assertThrows(PlanSdk.Failed.class, () -> PlanSdk.readResult(List.<ResponseStreamEvent>of().iterator()));
        assertEquals("stream_not_completed",error.code);
    }
}
