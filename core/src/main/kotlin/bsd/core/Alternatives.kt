package bsd.core

import java.math.BigDecimal
import java.math.MathContext

data class PurchaseMarket(val country: String, val currency: String)
data class Quote(val productId: String, val url: String, val currency: String, val country: String,
    val amount: BigDecimal, val shipping: BigDecimal, val tax: BigDecimal, val useCount: BigDecimal,
    val deliveryVerified: Boolean, val available: Boolean, val checkedInRun: String,
    val observedAt: Long, val verified: Boolean)
data class Candidate(val productId: String, val safetyConfirmed: Boolean, val compatibilityConfirmed: Boolean,
    val purposeConfirmed: Boolean, val evidenceConfirmed: Boolean, val bsdComplete: Boolean,
    val equivalent: Boolean, val verifiedValueRank: Int?, val differences: String)
data class Saving(val candidate: Candidate, val quote: Quote, val originalUnitCost: BigDecimal,
    val alternativeUnitCost: BigDecimal, val savings: BigDecimal, val percent: BigDecimal)
interface PricePort { suspend fun refresh(productId: String, market: PurchaseMarket, runId: String): Quote? }
interface AlternativePort { suspend fun discover(product: Product, assumedPurpose: String, market: PurchaseMarket): List<Candidate> }
class AlternativeFinder(private val prices: PricePort, private val discovery: AlternativePort) {
    suspend fun find(original: Product, assumedPurpose: String, market: PurchaseMarket, runId: String): List<Saving> {
        val base = prices.refresh(original.id, market, runId) ?: return emptyList()
        val originalCost = unitCost(base, original.id, market, runId) ?: return emptyList()
        val candidates = discovery.discover(original, assumedPurpose, market).filter {
            it.productId != original.id && it.safetyConfirmed && it.compatibilityConfirmed &&
                it.purposeConfirmed && it.evidenceConfirmed && it.bsdComplete
        }.distinctBy { it.productId }
        return candidates.mapNotNull { c ->
            val quote = prices.refresh(c.productId, market, runId) ?: return@mapNotNull null
            val cost = unitCost(quote, c.productId, market, runId) ?: return@mapNotNull null
            if (cost >= originalCost) return@mapNotNull null
            val saving = originalCost.subtract(cost)
            Saving(c, quote, originalCost, cost, saving, saving.divide(originalCost, MathContext.DECIMAL128)
                .multiply(BigDecimal("100")))
        }.sortedWith(compareBy<Saving> { it.alternativeUnitCost }.thenByDescending { it.candidate.verifiedValueRank ?: Int.MIN_VALUE }
            .thenBy { it.candidate.productId })
    }
    private fun unitCost(q: Quote, productId: String, market: PurchaseMarket, runId: String): BigDecimal? {
        if (!q.verified || !q.available || !q.deliveryVerified || q.productId != productId ||
            q.country != market.country || q.currency != market.currency || q.checkedInRun != runId || q.observedAt <= 0 ||
            !InputPolicy.publicHttps(q.url) || q.amount.signum() < 0 || q.shipping.signum() < 0 ||
            q.tax.signum() < 0 || q.useCount.signum() <= 0) return null
        return q.amount.add(q.shipping).add(q.tax).divide(q.useCount, MathContext.DECIMAL128)
    }
}
