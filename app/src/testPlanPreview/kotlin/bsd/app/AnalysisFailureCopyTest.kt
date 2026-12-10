package bsd.app

import bsd.app.ui.Copy
import bsd.core.*
import org.junit.Assert.*
import org.junit.Test

class AnalysisFailureCopyTest {
    private val job = AnalysisJob("job", "account", ProductInput(InputKind.NAME, "Sample"),
        "fixture", "en", 1, stage=JobStage.FAILED)
    @Test fun noProductHasAnActionableExplanationNotAnErrorOrRetry() {
        val stopped=job.copy(stage=JobStage.NO_PRODUCT)
        assertEquals("No product identified",Copy(false).jobStatus(stopped))
        assertTrue(Copy(false).problem(stopped).orEmpty().contains("Start a new analysis"))
        assertFalse(stopped.canRetry)
        assertTrue(stopped.terminal)
    }
    @Test fun failureReportsStageAndRecognizedReason() {
        assertEquals("Product identification: The model did not perform the required web search.",
            Copy(false).problem(job.copy(message="missing_web_search")))
    }
    @Test fun neverShowsArbitraryProviderTextOrDiagnosticsForSuccessfulJobs() {
        assertNull(Copy(false).problem(job.copy(message="unrecognized remote failure body")))
        val completedCopy=Copy(false).problem(job.copy(stage=JobStage.COMPLETE,message="missing_web_search"))
        assertFalse(completedCopy.orEmpty().contains("missing_web_search"))
    }
}
