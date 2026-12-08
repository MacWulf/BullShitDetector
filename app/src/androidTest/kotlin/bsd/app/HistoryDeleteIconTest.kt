package bsd.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import bsd.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class HistoryDeleteIconTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun iconOpensConfirmationAndOnlyConfirmedReportIsDeleted() {
        assumeTrue(BuildConfig.DEMO)
        val g = (InstrumentationRegistry.getInstrumentation().targetContext
            .applicationContext as BsdApplication).graph
        val account = runBlocking { requireNotNull(g.sessions.current()).accountId }
        fun fixture(name: String, createdAt: Long) = AnalysisJob("bsd73-" + UUID.randomUUID(), account,
            ProductInput(InputKind.NAME, name), "fixture-v1", "en", createdAt, JobStage.COMPLETE,
            simulated = true)
        val now = System.currentTimeMillis()
        val target = fixture("BSD73 report to remove", now)
        val other = fixture("BSD73 report to keep", now-1)
        val prevUi = g.settings.getString("ui_language",null)
        try {
            check(g.settings.edit().putString("ui_language", "en").commit())
            runBlocking {
                check(g.store.createIfIdle(target))
                check(g.store.createIfIdle(other))
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.onNodeWithTag("tab-1").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("delete_job_"+target.id).fetchSemanticsNodes().size==1
                }
                compose.onNodeWithText("Delete report").assertDoesNotExist()
                val icon = compose.onNodeWithTag("delete_job_"+target.id)
                icon.performScrollTo().assertHasClickAction().assertWidthIsAtLeast(48.dp)
                    .assertHeightIsAtLeast(48.dp)
                compose.onAllNodesWithContentDescription("Delete report").fetchSemanticsNodes()
                    .also { check(it.size>=2) }
                icon.performClick()
                compose.onNodeWithText("Delete permanently?").assertIsDisplayed()
                compose.onNodeWithText("Cancel").performClick()
                compose.onNodeWithTag("job_"+target.id).assertExists()
                compose.onNodeWithTag("job_"+other.id).assertExists()
                compose.onNodeWithTag("job_"+target.id).performScrollTo().performClick()
                compose.onNodeWithText("Saved report · not a fresh check").assertExists()
                compose.onNodeWithText("Back").performClick()
                icon.performScrollTo().performClick()
                compose.onNodeWithText("Delete").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithTag("job_"+target.id).fetchSemanticsNodes().isEmpty()
                }
                compose.onNodeWithTag("job_"+other.id).assertExists()
                compose.onNodeWithText("Delete all").assertExists()
                check(runBlocking { g.store.get(account,target.id) } == null)
                check(runBlocking { g.store.get(account,other.id) } != null)
            }
        } finally {
            runBlocking { listOf(target,other).forEach { j -> g.store.get(account,j.id)?.let { g.delete(it) } } }
            check(g.settings.edit().putString("ui_language",prevUi).commit())
        }
    }
}
