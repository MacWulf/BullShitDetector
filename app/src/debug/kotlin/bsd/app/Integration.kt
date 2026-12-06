package bsd.app

import bsd.core.*
import kotlinx.coroutines.delay

// Debug-only fixtures never use OpenAI, internet, or real product data.
class DemoSession : SessionPort {
    private var signedIn=true
    override suspend fun current() = if(signedIn) Session("synthetic-demo",true,setOf("fixture-v1")) else null
    override suspend fun signOut() { signedIn=false }
    fun signIn() { signedIn=true }
}
class DemoResearch : ResearchPort {
    override suspend fun identify(input: ProductInput,model:String,context:ResearchContext): Identification {
        delay(300)
        val p=Product("SYNTHETIC","Fixture product","150 g",provenance=listOf("fixture://bsd-demo-v1"))
        return Identification(listOf(p),true)
    }
    override suspend fun claims(product: Product,input: ProductInput,model:String,context:ResearchContext): List<Claim> {
        delay(300)
        return listOf(
            Claim(product.id,"50% more protein","Higher protein concentration",true,Pillar.MISLEADING_TRUTH,
                "fixture://package",1,"per 100 g","protein-density"),
            Claim(product.id,"Quantum repair technology","Measurable repair effect",true,Pillar.PSEUDOSCIENCE,
                "fixture://package",1,"ordinary use","repair-effect"),
            Claim(product.id,"Contains 15 g protein",null,false,Pillar.UNSUPPORTED_CLAIM,
                "fixture://package",1,"per package","protein-mass"))
    }
    override suspend fun research(claim: Claim,model:String,context:ResearchContext): ResearchResult {
        delay(500)
        val citation="fixture-"+claim.canonical
        // Reserved example.org URLs. These are deliberately synthetic, never verified online.
        val source=Source("https://example.org/"+claim.canonical,"Synthetic independent fixture",1,
            SourceKind.INDEPENDENT_TEST,"Synthetic test observation, not real evidence.",citation)
        val d=when(claim.pillar) {
            Pillar.MISLEADING_TRUTH -> Direction.MISLEAD
            Pillar.PSEUDOSCIENCE -> Direction.NEUTRAL
            Pillar.UNSUPPORTED_CLAIM -> Direction.SUPPORT
        }
        val e=Evidence(claim.id,claim.productId,source,d,EvidenceKind.PRODUCT_SPEC,true,true,true,true,
            claim.conditions,"Simulated only",metric=if(d==Direction.MISLEAD) "15g/150g = 10g/100g" else null, comparison=if(d==Direction.MISLEAD) ComparisonFacts("15","150","10","100","g","g",true) else null)
        val absence=d==Direction.NEUTRAL
        return ResearchResult(Research(if(absence) emptyList() else listOf(e),listOf(source),
            if(absence) Closure.DOCUMENTED_ABSENCE else Closure.SUFFICIENT,
            "Fixture research, not a live result","No real world validity"),setOf(citation))
    }
}

internal class BuildProviders(context:android.content.Context,photos:bsd.app.data.PhotoStore) {
    private val demo=DemoSession()
    val sessions: SessionPort=demo
    val research: ResearchPort=DemoResearch()
    val canSignIn=true
    suspend fun beginSignIn(@Suppress("UNUSED_PARAMETER") awaitUi: suspend () -> Unit):android.content.Intent? {demo.signIn();return null}
    suspend fun completeSignIn(intent:android.content.Intent?) {}
}
