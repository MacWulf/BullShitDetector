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
        assertNull(DecisionEngine().evaluate(c,result(e(Direction.REFUTE)),2,emptySet()).verdict)
        val expired=e(Direction.REFUTE).copy(kind=EvidenceKind.SCIENCE,reviewBy=1)
        assertNull(DecisionEngine().evaluate(c,result(expired),2,setOf("s1")).verdict)
    }
    @Test fun conflictIsNotRefutation() {
        val f=DecisionEngine().evaluate(c,result(e(Direction.SUPPORT),e(Direction.REFUTE)),2,setOf("s1"))
        assertTrue(f.conflict);assertEquals(Verdict.UNVERIFIABLE,f.verdict)
    }
    @Test fun closureRequiresEvidenceAndDocumentedSearch() {
        val engine=DecisionEngine()
        assertNull(engine.evaluate(c,result(closure=Closure.LIMIT),2,setOf("s1")).verdict)
        assertEquals(Verdict.UNSUBSTANTIATED,engine.evaluate(c,result(closure=Closure.DOCUMENTED_ABSENCE),2,setOf("s1")).verdict)
        assertNull(engine.evaluate(c,result(closure=Closure.DOCUMENTED_ABSENCE),2,emptySet()).verdict)
    }
    @Test fun unsafeUrls() {
        listOf("http://example.org","https://127.0.0.1","https://a.local","https://example.org@bad.org","https://[::1]").forEach {
            assertFalse(InputPolicy.publicHttps(it))
        }
        assertTrue(InputPolicy.publicHttps("https://example.org/product"))
    }
}
