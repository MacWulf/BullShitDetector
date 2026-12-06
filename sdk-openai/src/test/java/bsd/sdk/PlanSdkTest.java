package bsd.sdk;

import com.openai.models.responses.ResponseCreateParams;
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
}
