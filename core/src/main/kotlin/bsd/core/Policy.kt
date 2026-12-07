package bsd.core

import java.net.URI
import java.math.BigDecimal
import java.math.MathContext

object InputPolicy {
    // Syntax only: never a network fetch authorization. A live adapter must enforce DNS/redirect policy.
    fun publicHttps(raw: String): Boolean = runCatching {
        val u = URI(raw)
        val h = u.host?.lowercase() ?: return false
        u.scheme == "https" && u.userInfo == null && (u.port == -1 || u.port == 443) &&
            h.contains('.') && !h.endsWith(".local") && !h.endsWith(".localhost") &&
            !h.endsWith(".internal") && !h.matches(Regex("[0-9.]+")) &&
            !h.contains(':') && raw.length <= 2048
    }.getOrDefault(false)
    fun valid(input: ProductInput) = when(input.kind) {
        InputKind.NAME -> input.value.isNotBlank() && input.value.length <= 500
        InputKind.LINK -> publicHttps(input.value)
        InputKind.PHOTO -> input.value.isNotBlank() && input.value.length <= 512
    }
}
object EvidencePolicy {
    fun sourceValid(s: Source) = InputPolicy.publicHttps(s.url) && s.title.isNotBlank() &&
        s.excerpt.isNotBlank() && s.citationId.isNotBlank() && s.retrievedAt > 0
    fun applicable(e: Evidence, c: Claim, now: Long, citations: Set<String>,
                   subject: ClaimSubject? = null): Boolean {
        if (e.direction == Direction.MISLEAD && (e.comparison?.let(Quantities::misleadingConcentration) != true)) return false
        if (e.revoked || e.version <= 0 || e.claimId != c.id || e.productId != c.productId ||
            e.conditions != c.conditions || !e.relevant || !e.applicable || !e.qualityAdequate ||
            !sourceValid(e.source) || e.source.retrievedAt > now ||
            e.source.citationId !in citations || !sourceFits(e,subject)) return false
        return when(e.kind) {
            EvidenceKind.PRINCIPLE -> true
            EvidenceKind.SCIENCE -> e.reviewBy != null && e.reviewBy >= now
            EvidenceKind.PRODUCT_SPEC -> e.reviewBy == null || e.reviewBy >= now
            EvidenceKind.CERTIFICATION -> e.reviewBy == null || e.reviewBy >= now
            EvidenceKind.PRICE -> false
        }
    }
    private val independentSources = setOf(SourceKind.REGULATOR, SourceKind.STANDARD,
        SourceKind.INDEPENDENT_STUDY, SourceKind.INDEPENDENT_TEST)
    private fun sourceFits(e: Evidence, subject: ClaimSubject?): Boolean {
        val independent = e.independent && e.source.kind in independentSources
        val certificate = e.independent && e.source.kind in setOf(SourceKind.CERTIFIER, SourceKind.REGULATOR) &&
            e.kind == EvidenceKind.CERTIFICATION
        // Neutral, relevant observations can explain a negative rationale but cannot create a green verdict.
        if (e.direction == Direction.NEUTRAL) return true
        // A declared data point can refute a claim (e.g. the listed active ingredient is absent);
        // it cannot substantiate a promised outcome.
        if (e.direction == Direction.REFUTE && e.kind == EvidenceKind.PRODUCT_SPEC &&
            e.source.kind == SourceKind.MANUFACTURER) return true
        return when(subject) {
            ClaimSubject.DECLARED_DATA -> e.kind == EvidenceKind.PRODUCT_SPEC &&
                (independent || e.source.kind == SourceKind.MANUFACTURER)
            ClaimSubject.VERIFIED_ATTRIBUTE -> certificate ||
                (e.independent && e.source.kind == SourceKind.INDEPENDENT_TEST && e.kind == EvidenceKind.PRODUCT_SPEC)
            ClaimSubject.EFFECT -> independent && e.kind == EvidenceKind.SCIENCE
            // Legacy/mock reports may omit this field. Do not silently treat an unknown
            // claim as a manufacturer-only fact or accept an unscoped certificate.
            ClaimSubject.OTHER, null -> independent && e.kind != EvidenceKind.CERTIFICATION
        }
    }
}
class DecisionEngine(val ruleVersion: String = "bsd-universal-draft-7") {
    // Research semantics provided by authorized adapter, not raw model JSON. Draft policy, no release approval.
    fun evaluate(claim: Claim, research: Research, now: Long, verifiedCitationIds: Set<String>): Finding {
        require(claim.valid())
        val examined = research.examined.filter { EvidencePolicy.sourceValid(it) &&
            it.citationId in verifiedCitationIds && it.retrievedAt <= now }.distinctBy { it.citationId }
        val accepted = research.evidence.filter { EvidencePolicy.applicable(it, claim, now, verifiedCitationIds,research.subject) }
            .distinctBy { it.id }.sortedBy { it.id }
        val directions = accepted.map { it.direction }.toSet()
        val conflict = Direction.SUPPORT in directions && (Direction.REFUTE in directions || Direction.MISLEAD in directions)
        val validResearch = research.rationale.isNotBlank()
        // A category proposal is not evidence. Keep only reasons attached to verified,
        // relevant research for this claim, and keep the original numeric comparison gate.
        val contextual = setOf(ClaimIssue.OVERSTATED, ClaimIssue.MISLEADING_IMPLICATION,
            ClaimIssue.MATERIAL_OMISSION, ClaimIssue.MISLEADING_CREDENTIAL, ClaimIssue.OTHER)
        val acceptedRefs = accepted.map { it.source.citationId }.toSet()
        val mismatchRefs = research.evidence.filter {
            !it.applicable && it.direction == Direction.NEUTRAL &&
                EvidencePolicy.applicable(it.copy(applicable=true),claim,now,verifiedCitationIds,research.subject)
        }.map { it.source.citationId }.toSet()
        val verifiedObservations = research.observations.filter { note ->
            note.explanation.isNotBlank() && note.explanation.length <= 800 &&
                note.sourceRefs.size in 1..8 && when(note.issue) {
                    ClaimIssue.EVIDENCE_MISMATCH -> note.sourceRefs.all { it in mismatchRefs }
                    in contextual -> note.sourceRefs.all { it in acceptedRefs } &&
                        (note.issue != ClaimIssue.MISLEADING_IMPLICATION || claim.implicit)
                    else -> false // Comparison, refutation and lack of evidence are derived below.
                }
        }.sortedWith(compareBy<ClaimObservation> { it.issue.ordinal }.thenBy { it.explanation }
            .thenBy { it.sourceRefs.sorted().joinToString("|") }).distinctBy { it.issue }
        val flaggedContext = verifiedObservations.filter { it.issue in contextual }
        val mismatch = verifiedObservations.filter { it.issue == ClaimIssue.EVIDENCE_MISMATCH }
        // Old/synthetic inputs can omit the proposal. Live inputs must validate exactly one.
        val proposal = research.assessment
        fun allows(expected: ClaimAssessment) = proposal == null || proposal == expected
        val (verdict, reason) = when {
            !validResearch || research.closure == Closure.OPEN || research.closure == Closure.LIMIT -> null to "research_not_closed"
            research.closure == Closure.INACCESSIBLE -> null to "source_inaccessible"
            conflict -> Verdict.UNVERIFIABLE to "conflicting_evidence"
            research.closure == Closure.CONFLICT && examined.isNotEmpty() && accepted.isNotEmpty() -> Verdict.UNVERIFIABLE to "unresolved_conflict"
            research.closure == Closure.SUFFICIENT && allows(ClaimAssessment.REFUTED) && Direction.REFUTE in directions -> Verdict.CONTRADICTED to "validated_refutation"
            research.closure == Closure.SUFFICIENT && allows(ClaimAssessment.MISLEADING_COMPARISON) && Direction.MISLEAD in directions && claim.pillar == Pillar.MISLEADING_TRUTH && accepted.any { it.direction == Direction.MISLEAD && (it.comparison?.let(Quantities::misleadingConcentration) ?: false) } ->
                Verdict.MISLEADING to "validated_misleading_comparison"
            research.closure == Closure.SUFFICIENT && flaggedContext.any { proposal == null || it.issue == proposal.issue } -> Verdict.MISLEADING to "validated_contextual_misleading"
            research.closure == Closure.SUFFICIENT && allows(ClaimAssessment.TRUE) && Direction.SUPPORT in directions -> Verdict.SUBSTANTIATED to "validated_support"
            research.closure in setOf(Closure.SUFFICIENT, Closure.DOCUMENTED_ABSENCE) &&
                allows(ClaimAssessment.EVIDENCE_MISMATCH) && mismatch.isNotEmpty() && Direction.SUPPORT !in directions && Direction.REFUTE !in directions ->
                Verdict.UNSUBSTANTIATED to "verified_evidence_mismatch"
            research.closure == Closure.DOCUMENTED_ABSENCE && examined.isNotEmpty() && accepted.isEmpty() ->
                Verdict.UNSUBSTANTIATED to "documented_search_no_support"
            // The search completed, but none of the verified evidence warrants a stronger verdict.
            // This is a closed evidence gap, not a refutation or a retryable technical failure.
            else -> Verdict.UNSUBSTANTIATED to "completed_search_insufficient_support"
        }
        val selectedObservations = when(reason) {
            "validated_refutation", "validated_misleading_comparison", "validated_contextual_misleading" -> flaggedContext
            "verified_evidence_mismatch" -> mismatch
            else -> emptyList()
        }
        val observations = selectedObservations.filter { proposal == null || it.issue == proposal.issue }
        val inspectedRefs = observations.flatMap { it.sourceRefs }.toSet()
        val inspected = (examined + research.evidence.filter { it.source.citationId in inspectedRefs }
            .map { it.source }).distinctBy { it.citationId }
        return Finding(claim, verdict, research.copy(evidence=accepted, examined=inspected, observations=observations),
            ruleVersion, now, conflict || research.closure == Closure.CONFLICT, reason)
    }
}
object Quantities {
    private val mc = MathContext.DECIMAL128
    private val units = mapOf("mg" to ("mass" to BigDecimal("0.001")), "g" to ("mass" to BigDecimal.ONE),
        "kg" to ("mass" to BigDecimal("1000")), "ml" to ("volume" to BigDecimal("0.001")),
        "l" to ("volume" to BigDecimal.ONE), "count" to ("count" to BigDecimal.ONE))
    fun normalize(value: BigDecimal, unit: String): Pair<String, BigDecimal>? =
        units[unit.lowercase()]?.let { it.first to value.multiply(it.second, mc) }
    fun ratio(amount: BigDecimal, basis: BigDecimal): BigDecimal? =
        if (amount.signum() < 0 || basis.signum() <= 0) null else amount.divide(basis, mc)
    fun misleadingConcentration(f: ComparisonFacts): Boolean = runCatching {
        val a = normalize(BigDecimal(f.productAmount),f.amountUnit) ?: return false
        val b = normalize(BigDecimal(f.productBasis),f.basisUnit) ?: return false
        val ra = normalize(BigDecimal(f.referenceAmount),f.amountUnit) ?: return false
        val rb = normalize(BigDecimal(f.referenceBasis),f.basisUnit) ?: return false
        if (!f.claimedGreaterConcentration || a.second <= ra.second || b.second.signum() <= 0 || rb.second.signum() <= 0 || ra.second.signum() < 0) return false
        a.second.multiply(rb.second) <= ra.second.multiply(b.second)
    }.getOrDefault(false)
    fun relativeChange(value: BigDecimal, reference: BigDecimal): BigDecimal? =
        if (reference.signum() <= 0 || value.signum() < 0) null else
            value.subtract(reference).divide(reference, mc).multiply(BigDecimal("100"), mc)
}
