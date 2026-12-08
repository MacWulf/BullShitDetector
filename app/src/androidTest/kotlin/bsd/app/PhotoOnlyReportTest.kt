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

class PhotoOnlyReportTest {
    @get:Rule val compose=createEmptyComposeRule()

    @Test fun limitedPhotoScopeAppearsOnScanAndInHistory() {
        assumeTrue(BuildConfig.DEMO)
        val graph=(InstrumentationRegistry.getInstrumentation().targetContext
            .applicationContext as BsdApplication).graph
        val account=runBlocking { requireNotNull(graph.sessions.current()).accountId }
        val product=Product("Photo","Unidentified product","photo scope",provenance=listOf(PHOTO_VISIBLE_SOURCE))
        val now=System.currentTimeMillis()
        val claim=Claim(product.id,"10 g/100 ml protein",null,false,Pillar.UNSUPPORTED_CLAIM,
            PHOTO_VISIBLE_SOURCE,now,"per 100 ml","protein",photoDeclaredData=true)
        val source=Source(PHOTO_VISIBLE_SOURCE,"Product photo",now,SourceKind.OTHER,claim.original,PHOTO_VISIBLE_SOURCE)
        val research=Research(emptyList(),listOf(source),Closure.SUFFICIENT,"","")
        val finding=Finding(claim,Verdict.SUBSTANTIATED,research,"bsd-photo-only-1",now,decisionReason="photo_declared_data")
        val job=AnalysisJob(UUID.randomUUID().toString(),account,ProductInput(InputKind.PHOTO,"fixture.jpg"),
            "fixture-v1","en",now,JobStage.COMPLETE,product,listOf(claim),listOf(finding),simulated=true,photoOnly=true)
        val previous=graph.settings.getString("ui_language",null)
        try {
            check(graph.settings.edit().putString("ui_language","en").commit())
            check(runBlocking { graph.store.createIfIdle(job) })
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithText("Photo only").fetchSemanticsNodes().size==1
                }
                compose.onNodeWithText("Unidentified product photo").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("No matching product was verified online. Only legible text from the photo was checked.")
                    .performScrollTo().assertIsDisplayed()
                compose.onNodeWithTag("claim_"+claim.id).performScrollTo().performClick()
                compose.onNode(hasText("This exact information appears on the photographed label. It was not independently verified.") and hasAnyAncestor(isDialog())).assertExists()
                compose.onNodeWithText("Product photo").performScrollTo().performClick()
                compose.onNodeWithText(PHOTO_VISIBLE_SOURCE).assertDoesNotExist()
                compose.onNode(hasText("Back") and hasAnyAncestor(isDialog())).performClick()
                compose.onNode(hasText("Back") and hasAnyAncestor(isDialog())).performClick()
                compose.onNodeWithTag("tab-1").performClick()
                compose.onNodeWithTag("job_"+job.id).performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("Photo only").assertExists()
            }
        } finally {
            runBlocking { graph.store.get(account,job.id)?.let { graph.delete(it) } }
            check(graph.settings.edit().putString("ui_language",previous).commit())
        }
    }

    @Test fun photoCandidateSelectionResumesOnScanForTheChosenVariant() {
        assumeTrue(BuildConfig.DEMO)
        val g=(InstrumentationRegistry.getInstrumentation().targetContext
            .applicationContext as BsdApplication).graph
        val account=runBlocking { requireNotNull(g.sessions.current()).accountId }
        val a=Product("Photo fixture","Product","500 ml",provenance=listOf("https://example.org/500"))
        val b=a.copy(variant="750 ml",provenance=listOf("https://example.org/750"))
        val job=AnalysisJob(UUID.randomUUID().toString(),account,ProductInput(InputKind.PHOTO,"fixture.jpg"),
            "fixture-v1","en",System.currentTimeMillis(),JobStage.CLARIFICATION,
            candidates=listOf(a,b),simulated=true)
        val previous=g.settings.getString("ui_language",null)
        try {
            check(g.settings.edit().putString("ui_language","en").commit())
            check(runBlocking { g.store.createIfIdle(job) })
            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithText("Photo fixture Product 750 ml").fetchSemanticsNodes().size==1
                }
                check(runBlocking { g.store.get(account,job.id)?.findings?.isEmpty() }==true)
                compose.onNodeWithText("Photo fixture Product 500 ml").assertExists()
                compose.onNodeWithText("Photo fixture Product 750 ml").performScrollTo().performClick()
                compose.waitUntil(20_000) {
                    compose.onAllNodesWithText("3 of 3 claims reviewed").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithTag("tab-0").assertIsSelected()
                compose.onNodeWithText("Photo only").assertDoesNotExist()
                val saved=runBlocking { requireNotNull(g.store.get(account,job.id)) }
                check(saved.product==b && !saved.photoOnly && saved.findings.size==3)
            }
        } finally {
            runBlocking { g.store.get(account,job.id)?.let { g.delete(it) } }
            check(g.settings.edit().putString("ui_language",previous).commit())
        }
    }
}
