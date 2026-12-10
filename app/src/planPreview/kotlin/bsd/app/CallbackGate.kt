package bsd.app

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import okhttp3.HttpUrl

internal sealed interface Callback {
    data class Accepted(val code: String, val clientId: String): Callback {
        override fun toString() = "Accepted(redacted)"
    }
    data object Denied: Callback
}

internal fun validateCallback(method: String?, host: String?, url: HttpUrl?, port: Int, expectedState: String, savedClient: String? = null): Callback? {
    if (method != "GET" || host != "127.0.0.1:$port" || url?.encodedPath != "/auth/callback") return null
    if (url.encodedQuery.orEmpty().length > 8192) return null
    val state = url.queryParameterValues("state").singleOrNull() ?: return null
    if (state.length > 256 || !MessageDigest.isEqual(state.toByteArray(StandardCharsets.UTF_8),
            expectedState.toByteArray(StandardCharsets.UTF_8))) return null
    val errors = url.queryParameterValues("error")
    if (errors.isNotEmpty())
        return if (errors.size == 1 && errors.single()?.isNotBlank() == true && url.queryParameterValues("code").isEmpty()) Callback.Denied else null
    val code = url.queryParameterValues("code").singleOrNull()?.takeIf { it.isNotBlank() && it.length <= 2048 } ?: return null
    val ids = url.queryParameterValues("client_id")
    if (ids.isEmpty() && savedClient != null) return Callback.Accepted(code, savedClient)
    val client = ids.singleOrNull()
        ?.takeIf { it.matches(Regex("oaiapp_[A-Za-z0-9._-]{1,160}")) } ?: return null
    if (savedClient != null && client != savedClient) return null
    return Callback.Accepted(code, client)
}

