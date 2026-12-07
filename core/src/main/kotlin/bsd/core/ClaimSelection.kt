package bsd.core

import java.text.Normalizer
import java.util.Locale

private fun displayKey(value: String) = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .trim().replace(Regex("""\s+"""), " ").lowercase(Locale.ROOT)

private fun identityLabel(value: String) = displayKey(value)
    .replace(Regex("""[\p{P}\s]+"""), " ").trim()

/** Keep dosage, applicability and implied meaning in the key: no fuzzy merge of unlike claims. */
internal fun uniqueClaims(product: Product, claims: List<Claim>): List<Claim> {
    val labels = listOf(product.name, "${product.brand} ${product.name}",
        "${product.name} ${product.variant}", "${product.brand} ${product.name} ${product.variant}")
        .map(::identityLabel).toSet()
    val seen = mutableSetOf<List<String>>()
    return claims.sortedWith(compareBy<Claim> { it.id }.thenBy { it.source }.thenBy { it.original }
        .thenBy { it.interpretation.orEmpty() }.thenBy { it.pillar.name }.thenBy { it.capturedAt })
        .filterNot { identityLabel(it.original) in labels }
        .distinctBy { it.id }
        .filter { seen.add(listOf(it.productId, displayKey(it.original), displayKey(it.conditions),
            it.implicit.toString(), if (it.implicit) displayKey(it.interpretation.orEmpty()) else "")) }
}
