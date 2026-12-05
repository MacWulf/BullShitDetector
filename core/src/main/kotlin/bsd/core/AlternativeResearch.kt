package bsd.core

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The semantic discovery adapter cannot declare its own candidate BSD-complete. */
data class DiscoveredAlternative(val product:Product,val safetyConfirmed:Boolean,val compatibilityConfirmed:Boolean,
    val purposeConfirmed:Boolean,val evidenceConfirmed:Boolean,val equivalent:Boolean,
    val verifiedValueRank:Int?,val differences:String,val sources:Set<String>)
interface CandidateResearchPort {
    suspend fun discover(product:Product,purpose:String,market:PurchaseMarket,model:String,context:ResearchContext):List<DiscoveredAlternative>
}
class CheckedAlternativeResearch(private val candidates:CandidateResearchPort,private val research:ResearchPort,
    private val engine:DecisionEngine,private val clock:()->Long,private val model:String,private val context:ResearchContext):AlternativePort {
    override suspend fun discover(product:Product,assumedPurpose:String,market:PurchaseMarket):List<Candidate> {
        require(assumedPurpose.isNotBlank())
        val result=mutableListOf<Candidate>()
        for(c in candidates.discover(product,assumedPurpose,market,model,context).distinctBy{it.product.id}.take(10)) {
            currentCoroutineContext().ensureActive()
            if(!c.product.valid() || c.product.id==product.id || !c.safetyConfirmed || !c.compatibilityConfirmed ||
                !c.purposeConfirmed || !c.evidenceConfirmed || c.sources.isEmpty() || c.sources.any{!InputPolicy.publicHttps(it)}) continue
            val input=ProductInput(InputKind.NAME,listOf(c.product.brand,c.product.name,c.product.variant).joinToString(" "))
            val claims=research.claims(c.product,input,model,context)
            if(claims.isEmpty() || claims.any{!it.valid() || it.productId!=c.product.id})continue
            val findings=claims.distinctBy{it.id}.map{claim->
                val evidence=research.research(claim,model,context)
                engine.evaluate(claim,evidence.research,clock(),evidence.verifiedCitationIds)
            }
            // Conservative draft: unresolved or flagged claims exclude recommendation.
            if(findings.any{it.verdict!=Verdict.SUBSTANTIATED})continue
            result+=Candidate(c.product.id,true,true,true,true,true,c.equivalent,c.verifiedValueRank,c.differences)
        }
        return result
    }
}
