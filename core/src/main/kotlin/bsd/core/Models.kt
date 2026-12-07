package bsd.core

import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

@Serializable enum class InputKind { NAME, LINK, PHOTO }
@Serializable data class ProductInput(val kind: InputKind, val value: String)
@Serializable data class Product(val brand: String, val name: String, val variant: String,
    val gtin: String? = null, val provenance: List<String> = emptyList()) {
    val id: String get() = stableId(brand, name, variant)
    fun valid() = name.isNotBlank() && brand.isNotBlank() && variant.isNotBlank() && provenance.isNotEmpty() &&
        (gtin == null || gtin.matches(Regex("[0-9]{8}|[0-9]{12}|[0-9]{13}|[0-9]{14}")))
}
internal fun stableId(vararg values: String): String {
    val canonical = values.map { Normalizer.normalize(it, Normalizer.Form.NFKC).trim()
        .replace(Regex("\\s+"), " ").lowercase(Locale.ROOT) }
        .joinToString("") { "${it.length}:$it" }
    return MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it.toInt() and 255) }
}
@Serializable enum class Pillar { MISLEADING_TRUTH, PSEUDOSCIENCE, UNSUPPORTED_CLAIM }
@Serializable data class Claim(val productId: String, val original: String, val interpretation: String?,
    val implicit: Boolean, val pillar: Pillar, val source: String, val capturedAt: Long,
    val conditions: String, val canonical: String, val synonyms: List<String> = emptyList()) {
    val id: String get() = stableId(productId, canonical, implicit.toString(), conditions)
    fun valid() = productId.isNotBlank() && original.isNotBlank() && canonical.isNotBlank() &&
        source.isNotBlank() && capturedAt > 0 && conditions.isNotBlank() &&
        (!implicit || !interpretation.isNullOrBlank())
}
@Serializable enum class SourceKind { MANUFACTURER, RETAILER, REGULATOR, STANDARD, INDEPENDENT_STUDY, INDEPENDENT_TEST, OTHER }
@Serializable enum class EvidenceKind { PRINCIPLE, SCIENCE, PRODUCT_SPEC, PRICE }
@Serializable enum class Direction { SUPPORT, REFUTE, MISLEAD, NEUTRAL }
@Serializable data class Source(val url: String, val title: String, val retrievedAt: Long, val kind: SourceKind,
    val excerpt: String, val citationId: String)
@Serializable data class Evidence(val claimId: String, val productId: String, val source: Source,
    val direction: Direction, val kind: EvidenceKind, val independent: Boolean,
    val relevant: Boolean, val applicable: Boolean, val qualityAdequate: Boolean,
    val conditions: String, val uncertainty: String, val reviewBy: Long? = null,
    val version: Int = 1, val revoked: Boolean = false, val metric: String? = null, val comparison: ComparisonFacts? = null) {
    val id: String get() = stableId(claimId, productId, source.url, source.excerpt, direction.name, version.toString())
}
@Serializable enum class Closure { OPEN, SUFFICIENT, DOCUMENTED_ABSENCE, INACCESSIBLE, CONFLICT, LIMIT }
@Serializable data class Research(val evidence: List<Evidence>, val examined: List<Source>,
    val closure: Closure, val rationale: String, val uncertainty: String)
@Serializable enum class Verdict { SUBSTANTIATED, MISLEADING, UNSUBSTANTIATED, CONTRADICTED, UNVERIFIABLE }
@Serializable data class Finding(val claim: Claim, val verdict: Verdict?, val research: Research,
    val ruleVersion: String, val evaluatedAt: Long, val conflict: Boolean = false,
    val decisionReason: String) {
    val flagged: Boolean get() = verdict != null && verdict != Verdict.SUBSTANTIATED
}
@Serializable enum class JobStage { QUEUED, IDENTIFYING, CLARIFICATION, RESEARCHING, COMPLETE, PAUSED_AUTH,
    PAUSED_QUOTA, PAUSED_NETWORK, FAILED, CANCELLED;

    val runsWorker: Boolean get() = this == QUEUED || this == IDENTIFYING || this == RESEARCHING
    val occupiesAnalysisSlot: Boolean get() = runsWorker || this == CLARIFICATION
    val canRetry: Boolean get() = this == PAUSED_AUTH || this == PAUSED_QUOTA || this == PAUSED_NETWORK || this == FAILED

    companion object {
        val occupyingNames: List<String> = entries.filter { it.occupiesAnalysisSlot }.map { it.name }
    }
}
@Serializable data class AnalysisJob(val id: String, val accountId: String, val input: ProductInput,
    val model: String, val reportLanguage: String, val createdAt: Long,
    val stage: JobStage = JobStage.QUEUED, val product: Product? = null,
    val claims: List<Claim> = emptyList(), val findings: List<Finding> = emptyList(),
    val candidates: List<Product> = emptyList(), val message: String? = null, val schemaVersion: Int = 1,
    val simulated: Boolean = false) {
    val flagged: Boolean get() = findings.any { it.flagged }
    val terminal: Boolean get() = stage in setOf(JobStage.COMPLETE, JobStage.CANCELLED)
}

@Serializable data class ComparisonFacts(val productAmount: String,val productBasis: String,val referenceAmount: String,
    val referenceBasis: String,val amountUnit: String,val basisUnit: String,val claimedGreaterConcentration: Boolean)
