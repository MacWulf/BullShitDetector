package bsd.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import bsd.app.ui.Copy
import bsd.core.*
import org.junit.Rule
import org.junit.Test

class ClaimProgressCardsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun claimsAreVisibleBeforeResultsAndUpdateInPlaceThenStop() {
        val product = Product("Fixture", "Cereal", "300 g")
        fun claim(text: String) = Claim(product.id,text,null,false,Pillar.UNSUPPORTED_CLAIM,
            "fixture://label",1,"per serving",text)
        val claims = listOf(claim("First claim"),claim("Second claim")).sortedBy { it.id }
        val (first,last) = claims
        val findings = Research(emptyList(),emptyList(),Closure.OPEN,"","")
        val verified = Finding(last,Verdict.SUBSTANTIATED,findings,"1",1,decisionReason="validated_support")
        val unverified = Finding(first,null,findings,"1",1,decisionReason="research_response_inconclusive")
        val active = AnalysisJob("fixture","account",ProductInput(InputKind.NAME,"Fixture Cereal"),"test","en",1,
            JobStage.RESEARCHING,product,claims.reversed())
        val state = mutableStateOf(active)
        var opened: Finding? = null
        compose.setContent {
            MaterialTheme { Column { ClaimCards(state.value,Copy(false)) { opened=it } } }
        }
        fun card(claim: Claim) = compose.onNodeWithTag("claim_"+claim.id)
        fun gear(claim: Claim) = compose.onNodeWithTag("claim_gear_"+claim.id,useUnmergedTree=true)
        fun top(claim: Claim) = card(claim).fetchSemanticsNode().boundsInRoot.top

        card(first).assertIsDisplayed()
        card(last).assertIsDisplayed()
        gear(first).assertIsDisplayed()
        gear(last).assertIsDisplayed()
        compose.onAllNodesWithText("Verification in progress",useUnmergedTree=true).assertCountEquals(2)
        check(top(first)<top(last))

        compose.runOnIdle { state.value=active.copy(findings=listOf(verified)) }
        card(last).assertHasClickAction().performClick()
        compose.runOnIdle { check(opened==verified) }
        gear(first).assertIsDisplayed()
        gear(last).assertDoesNotExist()
        compose.onNodeWithText("\u2705 Substantiated",useUnmergedTree=true).assertExists()
        check(top(first)<top(last))

        compose.runOnIdle { state.value=active.copy(stage=JobStage.PAUSED_NETWORK,findings=listOf(verified)) }
        card(first).assertIsDisplayed().assertHasNoClickAction()
        gear(first).assertDoesNotExist()
        compose.onNodeWithText("Not checked",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithText("\uD83D\uDCA9",substring=true,useUnmergedTree=true).assertDoesNotExist()

        compose.runOnIdle { state.value=active.copy(stage=JobStage.COMPLETE,findings=listOf(verified,unverified)) }
        gear(first).assertDoesNotExist()
        compose.onNodeWithText("Check not completed",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithText("💩",substring=true,useUnmergedTree=true).assertDoesNotExist()
        val resolved = DecisionEngine().evaluate(first,
            Research(emptyList(),emptyList(),Closure.SUFFICIENT,"Search completed","No applicable sources"),
            2,emptySet())
        compose.runOnIdle { state.value=active.copy(stage=JobStage.COMPLETE,findings=listOf(verified,resolved)) }
        compose.onNodeWithText("💩 No adequate evidence",useUnmergedTree=true).assertIsDisplayed()
        check(top(first)<top(last))
    }

    @Test fun productCardShowsCountsEvenWhenReportIsPartial() {
        val product = Product("Fixture","Verdict summary","300 g")
        val claims = (1..7).map { Claim(product.id,"Claim $it",null,false,Pillar.UNSUPPORTED_CLAIM,
            "fixture://label",1,"per serving","claim-$it") }
        val research = Research(emptyList(),emptyList(),Closure.OPEN,"","")
        val verdicts = listOf(Verdict.MISLEADING,Verdict.CONTRADICTED,Verdict.UNVERIFIABLE,null,
            Verdict.SUBSTANTIATED,Verdict.SUBSTANTIATED)
        val results = claims.zip(verdicts).map { (claim,v) -> Finding(claim,v,research,"1",1,decisionReason="") }
        val job = AnalysisJob("summary","account",ProductInput(InputKind.NAME,"Fixture"),"test","en",1,
            JobStage.COMPLETE,product,claims,results)
        val state = mutableStateOf(job.copy(stage=JobStage.RESEARCHING,findings=emptyList()))
        compose.setContent { MaterialTheme { JobCard(state.value,Copy(false)) {} } }
        compose.onNodeWithText("3x💩 2x✅",useUnmergedTree=true).assertDoesNotExist()
        compose.runOnIdle { state.value=job }
        compose.onNodeWithText("Partial report",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithText("3x💩 2x✅",useUnmergedTree=true).assertIsDisplayed()
        compose.onNodeWithText("5 of 7 claims reviewed",useUnmergedTree=true).assertIsDisplayed()
        compose.runOnIdle { state.value=job.copy(findings=listOf(results[2],results[4])) }
        compose.onNodeWithText("💩 ✅",useUnmergedTree=true).assertIsDisplayed()
    }
}
