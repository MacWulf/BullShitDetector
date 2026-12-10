package bsd.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import bsd.core.*
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class InlineScanSettingsTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun cancelRestoresOriginalInputsAndRetainsLastRunInline() {
        assumeTrue(BuildConfig.DEMO)
        val g = graph()
        val account = runBlocking { requireNotNull(g.sessions.current()).accountId }
        val job = AnalysisJob("bsd72-" + UUID.randomUUID(), account,
            ProductInput(InputKind.NAME, "BSD72 literal fixture"), "fixture-v1", "en",
            System.currentTimeMillis(), JobStage.QUEUED, simulated = true)
        check(runBlocking { g.store.createIfIdle(job) })
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                val cancel = compose.onNodeWithTag("cancel_scan")
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("cancel_scan").fetchSemanticsNodes().size == 1 }
                compose.onNodeWithTag("tab-0").assertIsSelected()
                compose.onNodeWithTag("scan_checks").assertExists()
                for (tag in listOf("camera", "manual_input", "gallery")) compose.onNodeWithTag(tag).assertDoesNotExist()
                cancel.performScrollTo().performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithTag("manual_input").fetchSemanticsNodes().size == 1 }
                cancel.assertDoesNotExist()
                compose.onNodeWithTag("tab-0").assertIsSelected()
                for (tag in listOf("camera", "manual_input", "gallery")) compose.onNodeWithTag(tag).assertIsEnabled()
                compose.onNodeWithText("Cancelled").assertExists()
                check(runBlocking { g.store.get(account, job.id)?.stage } == JobStage.CANCELLED)
                compose.onNodeWithTag("manual_input").performScrollTo().performClick()
                compose.onNodeWithTag("product_input").assertIsDisplayed()
            }
        } finally {
            runBlocking { g.store.get(account, job.id)?.let { g.delete(it) } }
        }
    }

    @Test fun interfaceStartsInEnglishAndPersistsSeparatelyFromReportLanguage() {
        val prefs = graph().settings
        val oldUi = prefs.getString("ui_language", null)
        val oldReport = prefs.getString("language", null)
        fun select(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()
        try {
            check(prefs.edit().remove("ui_language").putString("language","en").commit())
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.onNodeWithText("Settings").assertExists()
                compose.onNodeWithTag("tab-2").performClick()
                compose.onNodeWithTag("ui_language_en").assertIsSelected()
                select("ui_language_hu")
                compose.onNodeWithText("Felület nyelve").assertExists()
                compose.onNodeWithTag("report_language_en").assertIsSelected()
                select("report_language_hu")
                select("ui_language_en")
                compose.onNodeWithText("Interface language").assertExists()
                compose.onNodeWithTag("report_language_hu").assertIsSelected()
                select("ui_language_hu")
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.onNodeWithText("Előzmények").assertExists()
                compose.onNodeWithTag("tab-2").performClick()
                compose.onNodeWithTag("ui_language_hu").assertIsSelected()
                compose.onNodeWithTag("report_language_hu").assertIsSelected()
            }
        } finally {
            check(prefs.edit().putString("ui_language", oldUi).putString("language", oldReport).commit())
        }
    }

    private fun graph() = (InstrumentationRegistry.getInstrumentation().targetContext
        .applicationContext as BsdApplication).graph
}
