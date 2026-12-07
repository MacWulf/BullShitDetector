package bsd.app

import bsd.app.ui.Copy
import bsd.app.ui.ReportCompletion
import bsd.core.*
import org.junit.Assert.*
import org.junit.Test

class ReportPresentationTest {
    private val en=Copy(false)
    private val hu=Copy(true)
    private val claim=Claim("product", "Sample claim", null, false, Pillar.UNSUPPORTED_CLAIM,
        "package", 1, "same variant", "sample claim")
    private val finding=Finding(claim, null, Research(emptyList(),emptyList(),Closure.OPEN,
        "Research rationale","Uncertain"), "test-rule", 2, decisionReason="research_not_closed")
    private val job=AnalysisJob("job","account",ProductInput(InputKind.NAME,"Sample"),
        "fixture","en",1,stage=JobStage.COMPLETE,claims=listOf(claim),findings=listOf(finding))

    @Test fun unresolvedAndLegacyReportsAreNotLabeledReady() {
        assertEquals(ReportCompletion.PARTIAL,en.reportCompletion(job))
        assertEquals("Partial report",en.jobStatus(job))
        assertEquals("Részleges jelentés",hu.jobStatus(job.copy(message="partial")))
        assertTrue(en.problem(job)!!.contains("Some checks did not finish"))
        assertEquals(ReportCompletion.PARTIAL,en.reportCompletion(job.copy(findings=emptyList())))
        assertEquals("0 of 1 claims reviewed",en.progress(job))
    }

    @Test fun noClaimsIsNotACompletedVerificationOrProgressCount() {
        val noClaims=job.copy(claims=emptyList(),findings=emptyList(),message="no_checkable_claims")
        assertEquals("No checkable claims",en.jobStatus(noClaims))
        assertEquals("Nincs ellenőrizhető állítás",hu.jobStatus(noClaims))
        assertNull(en.progress(noClaims))
    }

    @Test fun resolvedReportKeepsReadyButPausedAndCancelledDoNot() {
        val finished=job.copy(findings=listOf(finding.copy(verdict=Verdict.UNVERIFIABLE)))
        assertEquals("Report ready",en.jobStatus(finished))
        assertNull(en.problem(finished))
        assertEquals("Network interrupted",en.jobStatus(finished.copy(stage=JobStage.PAUSED_NETWORK,message="partial")))
        assertEquals("Cancelled",en.jobStatus(finished.copy(stage=JobStage.CANCELLED)))
    }

    @Test fun decisionTextIsLocalizedAndWhitelisted() {
        assertEquals("Not enough verified evidence for a verdict.",en.decision("insufficient_validated_evidence"))
        assertEquals("A kutatás nem jutott következtetésre.",hu.decision("research_not_closed"))
        assertNull(en.decision("arbitrary_provider_response"))
    }

    @Test fun onlySubstantiatedGetsTheGreenCheckInEitherLanguage() {
        for (copy in listOf(en, hu)) for (verdict in Verdict.entries + listOf(null)) {
            val badge = copy.claimBadge(finding.copy(verdict=verdict))
            if(verdict==null) assertEquals(copy.checkIncomplete(),badge)
            else assertTrue(badge.startsWith(if(verdict == Verdict.SUBSTANTIATED) "✅" else "💩"))
            assertTrue(copy.claimExplanation(verdict,"legacy_unknown_code").isNotBlank())
        }
    }

    @Test fun evidenceGapIsNotDisplayedAsRefutation() {
        assertEquals("Not enough verified evidence for a verdict.",
            en.claimExplanation(null,"insufficient_validated_evidence"))
        assertEquals("Verified evidence contradicts the claim.",
            en.claimExplanation(Verdict.CONTRADICTED,"validated_refutation"))
        assertEquals("Az állítást nem sikerült igazolni.",hu.claimExplanation(null,"legacy_unknown_code"))
        assertTrue(job.findings.none { it.flagged }) // Claim badge does not change overall report flag.
    }

    @Test fun closedEvidenceGapGetsBadgeAndStopsBeingRetryable() {
        val complete = finding.copy(verdict=Verdict.UNSUBSTANTIATED,
            decisionReason="completed_search_insufficient_support")
        val closed = job.copy(findings=listOf(complete))
        assertEquals("💩 No adequate evidence",en.claimBadge(complete))
        assertEquals("The completed check found no adequate verified support for this claim.",
            en.primaryExplanation(complete))
        assertEquals("💩",en.verdictSummary(closed.findings))
        assertEquals(ReportCompletion.READY,en.reportCompletion(closed))
        assertFalse(closed.canRetry)
        assertTrue(job.canRetry)
        val conflict = complete.copy(verdict=Verdict.UNVERIFIABLE,conflict=true,decisionReason="conflicting_evidence")
        assertEquals("💩 Conflicting evidence",en.claimBadge(conflict))
    }

    @Test fun verdictSummaryCountsExactlyTheVisibleVerdictIcons() {
        val verdicts = listOf(Verdict.MISLEADING,Verdict.CONTRADICTED,Verdict.UNVERIFIABLE,null,
            Verdict.SUBSTANTIATED,Verdict.SUBSTANTIATED)
        val results = verdicts.mapIndexed { i,v -> finding.copy(claim=claim.copy(canonical="claim$i"),verdict=v) }
        assertEquals("3x💩 2x✅",en.verdictSummary(results))
        assertEquals("💩 ✅",hu.verdictSummary(listOf(results[2],results[5])))
        assertNull(en.verdictSummary(listOf(results[3])))
        assertEquals("✅",en.verdictSummary(listOf(results[5])))
        assertNull(en.verdictSummary(emptyList()))
        assertEquals("✅",en.verdictSummary(listOf(results[3],results[3].copy(verdict=Verdict.SUBSTANTIATED))))
    }

    @Test fun categoriesAreLocalizedAndDocumentedAbsenceIsResolved() {
        assertEquals(9,ClaimIssue.entries.map(hu::issueLabel).toSet().size)
        assertEquals("Egyéb",hu.issueLabel(ClaimIssue.entries.last()))
        val noSupport = finding.copy(verdict=Verdict.UNSUBSTANTIATED,decisionReason="documented_search_no_support")
        val closed = job.copy(findings=listOf(noSupport),message="partial")
        assertFalse(closed.canRetry)
        assertEquals(ReportCompletion.READY,en.reportCompletion(closed))
        assertEquals("💩 Nincs megfelelő bizonyíték",hu.claimBadge(noSupport))
        val inaccessible = finding.copy(verdict=Verdict.UNVERIFIABLE,decisionReason="source_inaccessible")
        assertEquals(ReportCompletion.PARTIAL,en.reportCompletion(job.copy(findings=listOf(inaccessible))))
        assertNull(en.verdictSummary(listOf(inaccessible)))
    }
}
