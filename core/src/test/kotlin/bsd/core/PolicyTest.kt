package bsd.core
import org.junit.Test
import kotlin.test.*
import java.math.BigDecimal

class PolicyTest {
    private val p=Product("Brand","Test","150g",provenance=listOf("https://example.org/p"))
    private val c=Claim(p.id,"more","greater concentration",true,Pillar.MISLEADING_TRUTH,"photo:visible",1,"per 100g","density")
    private val s=Source("https://example.org/e","Fixture",1,SourceKind.INDEPENDENT_TEST,"synthetic","s1")
    private val facts=ComparisonFacts("15","150","10","100","g","g",true)
    private fun e(direction:Direction)=Evidence(c.id,p.id,s,direction,EvidenceKind.PRODUCT_SPEC,true,true,true,true,c.conditions,"fixture",comparison=facts)
    private fun result(vararg e:Evidence,closure:Closure=Closure.SUFFICIENT)=Research(e.toList(),listOf(s),closure,"fixture search","fixture uncertainty")
    @Test fun historicalScopedReportsRemainReadableAfterRemovingTheGate() {
        val old=e(Direction.SUPPORT).copy(source=s.copy(kind=SourceKind.CERTIFIER),kind=EvidenceKind.CERTIFICATION)
        val oldFinding=Finding(c,Verdict.SUBSTANTIATED,result(old).copy(subject=ClaimSubject.VERIFIED_ATTRIBUTE),
            "bsd-universal-draft-7",2,decisionReason="validated_support")
        val json=kotlinx.serialization.json.Json
        val saved=json.encodeToString(Finding.serializer(),oldFinding)
        assertEquals(oldFinding,json.decodeFromString(Finding.serializer(),saved))
        assertEquals(Verdict.SUBSTANTIATED,DecisionEngine().evaluate(c,result(e(Direction.SUPPORT)
            .copy(source=s.copy(kind=SourceKind.MANUFACTURER),independent=false)).copy(subject=ClaimSubject.EFFECT),
            2,setOf("s1")).verdict)
        assertNotEquals(oldFinding.ruleVersion,DecisionEngine().ruleVersion)
    }
    @Test fun canonicalIdentityIgnoresOptionalBarcodeAndLanguage() {
        assertEquals(p.id,p.copy(brand=" BRAND ",gtin="1234567890123").id)
        assertNotEquals(p.id,p.copy(variant="100g").id)
    }
    @Test fun relativeAndAbsoluteComparison() {
        assertTrue(Quantities.misleadingConcentration(facts))
        assertEquals(0,Quantities.relativeChange(BigDecimal("15"),BigDecimal("10"))!!.compareTo(BigDecimal("50")))
        assertFalse(Quantities.misleadingConcentration(facts.copy(productAmount="20")))
    }
    @Test fun validatedMisleadingAndFlag() {
        val f=DecisionEngine().evaluate(c,result(e(Direction.MISLEAD)),2,setOf("s1"))
        assertEquals(Verdict.MISLEADING,f.verdict);assertTrue(f.flagged)
    }
    @Test fun hallucinatedOrExpiredSourceCannotRefute() {
        assertEquals(Verdict.UNSUBSTANTIATED,DecisionEngine().evaluate(c,result(e(Direction.REFUTE)),2,emptySet()).verdict)
        val expired=e(Direction.REFUTE).copy(kind=EvidenceKind.SCIENCE,reviewBy=1)
        assertEquals(Verdict.UNSUBSTANTIATED,DecisionEngine().evaluate(c,result(expired),2,setOf("s1")).verdict)
    }
    @Test fun conflictIsNotRefutation() {
        val f=DecisionEngine().evaluate(c,result(e(Direction.SUPPORT),e(Direction.REFUTE)),2,setOf("s1"))
        assertTrue(f.conflict);assertEquals(Verdict.UNVERIFIABLE,f.verdict)
    }
    @Test fun completedChecksAlwaysResolveEvenWhenEvidenceIsRejected() {
        val engine=DecisionEngine()
        for (closure in listOf(Closure.SUFFICIENT, Closure.DOCUMENTED_ABSENCE, Closure.CONFLICT)) {
            val unsupported=engine.evaluate(c,result(e(Direction.SUPPORT),closure=closure),2,emptySet())
            assertEquals(Verdict.UNSUBSTANTIATED,unsupported.verdict)
            assertEquals("completed_search_insufficient_support",unsupported.decisionReason)
            assertEquals(ClaimIssue.NO_EVIDENCE,unsupported.primaryIssue)
            assertTrue(unsupported.resolved)
        }
        val absence=engine.evaluate(c,result(closure=Closure.DOCUMENTED_ABSENCE),2,setOf("s1"))
        assertEquals("documented_search_no_support",absence.decisionReason)
        assertEquals(Verdict.SUBSTANTIATED,engine.evaluate(c,result(e(Direction.SUPPORT)),2,setOf("s1")).verdict)
        val manufacturer=e(Direction.SUPPORT).copy(source=s.copy(kind=SourceKind.MANUFACTURER),independent=false)
        val label=engine.evaluate(c,result(manufacturer),2,setOf("s1"))
        assertEquals(Verdict.SUBSTANTIATED,label.verdict)
        assertEquals(listOf(manufacturer),label.research.evidence)
    }

    @Test fun genuinelyIncompleteChecksRemainUnresolvedEvenWithConflictingEvidence() {
        val engine=DecisionEngine()
        for (closure in listOf(Closure.OPEN,Closure.LIMIT,Closure.INACCESSIBLE)) {
            val f=engine.evaluate(c,result(e(Direction.SUPPORT),e(Direction.REFUTE),closure=closure),2,setOf("s1"))
            assertNull(f.verdict)
            assertFalse(f.resolved)
        }
        val invalid=result(e(Direction.SUPPORT)).copy(rationale="")
        assertNull(engine.evaluate(c,invalid,2,setOf("s1")).verdict)
    }
    @Test fun unsafeUrls() {
        listOf("http://example.org","https://127.0.0.1","https://a.local","https://example.org@bad.org","https://[::1]").forEach {
            assertFalse(InputPolicy.publicHttps(it))
        }
        assertTrue(InputPolicy.publicHttps("https://example.org/product"))
    }

    @Test fun contextualReasonsRequireBoundEvidenceAndAnExplanation() {
        val engine=DecisionEngine()
        val neutral=e(Direction.NEUTRAL)
        for (issue in listOf(ClaimIssue.OVERSTATED,ClaimIssue.MISLEADING_IMPLICATION,
            ClaimIssue.MATERIAL_OMISSION,ClaimIssue.MISLEADING_CREDENTIAL,ClaimIssue.OTHER)) {
            val note=ClaimObservation(issue,listOf("s1"),"Specific checked issue")
            val input=result(neutral).copy(observations=listOf(note))
            val evaluated=engine.evaluate(c,input,2,setOf("s1"))
            assertEquals(issue,evaluated.primaryIssue)
            assertEquals(Verdict.MISLEADING,evaluated.verdict)
            assertEquals(ClaimIssue.NO_EVIDENCE,engine.evaluate(c,input,2,emptySet()).primaryIssue)
            assertEquals(ClaimIssue.NO_EVIDENCE,engine.evaluate(c,input.copy(observations=listOf(note.copy(explanation=""))),2,setOf("s1")).primaryIssue)
            assertEquals(ClaimIssue.NO_EVIDENCE,engine.evaluate(c,input.copy(observations=listOf(note.copy(sourceRefs=listOf("fake")))),2,setOf("s1")).primaryIssue)
            assertNull(engine.evaluate(c,input.copy(closure=Closure.LIMIT),2,setOf("s1")).verdict)
        }
        val mismatch=e(Direction.NEUTRAL).copy(applicable=false)
        val note=ClaimObservation(ClaimIssue.EVIDENCE_MISMATCH,listOf("s1"),"The test used a different dose.")
        val input=result(mismatch).copy(observations=listOf(note))
        assertEquals(ClaimIssue.EVIDENCE_MISMATCH,engine.evaluate(c,input,2,setOf("s1")).primaryIssue)
        assertEquals(ClaimIssue.NO_EVIDENCE,engine.evaluate(c,input.copy(evidence=listOf(neutral)),2,setOf("s1")).primaryIssue)
        assertEquals(ClaimIssue.REFUTED,engine.evaluate(c,result(e(Direction.REFUTE)),2,setOf("s1")).primaryIssue)
        assertEquals(ClaimIssue.MISLEADING_COMPARISON,engine.evaluate(c,result(e(Direction.MISLEAD)),2,setOf("s1")).primaryIssue)
    }
}
