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
    val conditions: String, val canonical: String, val synonyms: List<String> = emptyList(), val photoDeclaredData: Boolean = false) {
    val id: String get() = stableId(productId, canonical, implicit.toString(), conditions)
    fun valid() = productId.isNotBlank() && original.isNotBlank() && canonical.isNotBlank() &&
        source.isNotBlank() && capturedAt > 0 &&
        (!implicit || !interpretation.isNullOrBlank())
}
@Serializable enum class SourceKind { MANUFACTURER, RETAILER, REGULATOR, STANDARD, INDEPENDENT_STUDY, INDEPENDENT_TEST, OTHER, CERTIFIER }
@Serializable enum class EvidenceKind { PRINCIPLE, SCIENCE, PRODUCT_SPEC, PRICE, CERTIFICATION }
@Serializable enum class ClaimSubject { DECLARED_DATA, VERIFIED_ATTRIBUTE, EFFECT, OTHER }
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
@Serializable enum class ClaimIssue {
    NO_EVIDENCE, EVIDENCE_MISMATCH, OVERSTATED, MISLEADING_IMPLICATION, MATERIAL_OMISSION,
    MISLEADING_COMPARISON, MISLEADING_CREDENTIAL, REFUTED, OTHER
}
/** One proposal for a completed live check. Technical states are not model choices. */
@Serializable enum class ClaimAssessment(val issue: ClaimIssue?) {
    TRUE(null),
    NO_EVIDENCE(ClaimIssue.NO_EVIDENCE), EVIDENCE_MISMATCH(ClaimIssue.EVIDENCE_MISMATCH),
    OVERSTATED(ClaimIssue.OVERSTATED), MISLEADING_IMPLICATION(ClaimIssue.MISLEADING_IMPLICATION),
    MATERIAL_OMISSION(ClaimIssue.MATERIAL_OMISSION), MISLEADING_COMPARISON(ClaimIssue.MISLEADING_COMPARISON),
    MISLEADING_CREDENTIAL(ClaimIssue.MISLEADING_CREDENTIAL), REFUTED(ClaimIssue.REFUTED), OTHER(ClaimIssue.OTHER)
}
@Serializable data class ClaimObservation(val issue: ClaimIssue, val sourceRefs: List<String>, val explanation: String)
@Serializable data class Research(val evidence: List<Evidence>, val examined: List<Source>,
    val closure: Closure, val rationale: String, val uncertainty: String,
    val observations: List<ClaimObservation> = emptyList(), val assessment: ClaimAssessment? = null,
    val subject: ClaimSubject? = null)
@Serializable enum class Verdict { SUBSTANTIATED, MISLEADING, UNSUBSTANTIATED, CONTRADICTED, UNVERIFIABLE }
@Serializable data class Finding(val claim: Claim, val verdict: Verdict?, val research: Research,
    val ruleVersion: String, val evaluatedAt: Long, val conflict: Boolean = false,
    val decisionReason: String) {
    // Older reports could treat inaccessible sources as a verdict. They are retryable, not negative evidence.
    val resolved: Boolean get() = verdict != null && decisionReason != "source_inaccessible"
    val flagged: Boolean get() = resolved && verdict != Verdict.SUBSTANTIATED
    val primaryIssue: ClaimIssue? get() {
        if (!flagged) return null
        if (verdict == Verdict.CONTRADICTED) return ClaimIssue.REFUTED
        if (decisionReason == "validated_misleading_comparison") return ClaimIssue.MISLEADING_COMPARISON
        val order = listOf(ClaimIssue.MISLEADING_CREDENTIAL, ClaimIssue.MATERIAL_OMISSION,
            ClaimIssue.MISLEADING_IMPLICATION, ClaimIssue.OVERSTATED, ClaimIssue.EVIDENCE_MISMATCH, ClaimIssue.OTHER)
        return order.firstOrNull { issue -> research.observations.any { it.issue == issue } }
            ?: if(verdict == Verdict.MISLEADING) ClaimIssue.MISLEADING_COMPARISON else ClaimIssue.NO_EVIDENCE
    }
}
@Serializable enum class JobStage { QUEUED, IDENTIFYING, CLARIFICATION, RESEARCHING, COMPLETE, PAUSED_AUTH,
    PAUSED_QUOTA, PAUSED_NETWORK, FAILED, CANCELLED, NO_PRODUCT;

    val runsWorker: Boolean get() = this == QUEUED || this == IDENTIFYING || this == RESEARCHING
    val occupiesAnalysisSlot: Boolean get() = runsWorker || this == CLARIFICATION
    val canRetry: Boolean get() = this == PAUSED_AUTH || this == PAUSED_QUOTA || this == PAUSED_NETWORK || this == FAILED

    companion object {
        val workerNames: List<String> = entries.filter { it.runsWorker }.map { it.name }
    }
}
@Serializable data class AnalysisJob(val id: String, val accountId: String, val input: ProductInput,
    val model: String, val reportLanguage: String, val createdAt: Long,
    val stage: JobStage = JobStage.QUEUED, val product: Product? = null,
    val claims: List<Claim> = emptyList(), val findings: List<Finding> = emptyList(),
    val candidates: List<Product> = emptyList(), val message: String? = null, val schemaVersion: Int = 1,
    val simulated: Boolean = false, val photoOnly: Boolean = false) {
    val flagged: Boolean get() = findings.any { it.flagged }
    val isUnreadableReport: Boolean get() = stage == JobStage.FAILED && message == UNREADABLE_REPORT
    val terminal: Boolean get() = isUnreadableReport || stage in setOf(JobStage.COMPLETE, JobStage.CANCELLED, JobStage.NO_PRODUCT)
    // Versions before BSD-55 could stop at confirmation without presenting any candidate.
    fun normalizeStoppedIdentification(): AnalysisJob =
        if (stage == JobStage.CLARIFICATION && candidates.isEmpty())
            copy(stage=JobStage.NO_PRODUCT, message=null)
        else this
    val resolvedFindings: Map<String, Finding> get() = findings.associateBy { it.claim.id }.filterValues { it.resolved }
    val hasUnfinishedClaims: Boolean get() {
        val completed = resolvedFindings.keys
        return claims.any { it.id !in completed }
    }
    val canRetry: Boolean get() = !isUnreadableReport && (stage.canRetry || (stage == JobStage.COMPLETE && hasUnfinishedClaims))
    fun retryRequest(): AnalysisJob? = takeIf { canRetry }?.copy(stage=JobStage.QUEUED,message=null)
    companion object { const val UNREADABLE_REPORT = "stored_report_unreadable" }
}

@Serializable data class ComparisonFacts(val productAmount: String,val productBasis: String,val referenceAmount: String,
    val referenceBasis: String,val amountUnit: String,val basisUnit: String,val claimedGreaterConcentration: Boolean)
