package bsd.core

const val PHOTO_VISIBLE_SOURCE = "photo:visible"

internal fun photoScopeProduct(jobId: String) = Product(
    "Photo", "Unidentified product", stableId("photo-only", jobId), provenance=listOf(PHOTO_VISIBLE_SOURCE),
)

/** A photographed label attests to wording, not a lab measurement or marketing efficacy. */
internal fun evaluatePhotoOnly(claim: Claim, now: Long): Finding {
    if (claim.source != PHOTO_VISIBLE_SOURCE)
        throw ProviderFailure(FailureKind.INVALID_RESPONSE, "invalid_claim_provenance")
    val declaration = claim.photoDeclaredData && !claim.implicit && claim.interpretation == null
    val source = Source(PHOTO_VISIBLE_SOURCE, "Product photo", claim.capturedAt,
        SourceKind.OTHER, claim.original, PHOTO_VISIBLE_SOURCE)
    val evidence = if (declaration) listOf(Evidence(claim.id, claim.productId, source, Direction.SUPPORT,
        EvidenceKind.PRODUCT_SPEC, independent=false, relevant=true, applicable=true, qualityAdequate=true,
        conditions=claim.conditions, uncertainty="")) else emptyList()
    val research = Research(evidence, listOf(source), Closure.SUFFICIENT, "", "")
    return Finding(claim, if (declaration) Verdict.SUBSTANTIATED else Verdict.UNSUBSTANTIATED,
        research, "bsd-photo-only-1", now,
        decisionReason=if (declaration) "photo_declared_data" else "photo_no_independent_evidence")
}
