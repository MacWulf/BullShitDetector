package bsd.core

/** Best-effort masking for test transcripts; never pass HTTP or auth objects to this layer. */
object ModelMessageRedaction {
    private val secretFields = Regex("""(?i)("(?:authorization|password|passwd|secret|client_secret|api[_-]?key|access[_-]?token|refresh[_-]?token|id[_-]?token|cookie|set-cookie|code_verifier)"\s*:\s*)"(?:\\.|[^"\\])*"?""")
    private val header = Regex("""(?im)(\b(?:authorization|cookie|set-cookie|x-api-key)\s*:\s*)[^\r\n]+""")
    private val token = Regex("""(?i)\b(?:bearer\s+[a-z0-9._~+/\-=]+|(?:sk|sess|rt)-[a-z0-9_\-]{8,}|eyJ[a-z0-9_-]+\.[a-z0-9_-]+\.[a-z0-9_-]+)\b""")
    private val url = Regex("""(?i)\bhttps?://[^\s"'<>\\]+""")
    private val email = Regex("""(?i)\b[a-z0-9.!#$%&'*+/=?^_{}|~-]+@[a-z0-9.-]+\.[a-z]{2,}\b""")
    private val imageData = Regex("""(?i)\bdata:image/[^;,\s]+;base64,[a-z0-9+/=]+""")

    fun redact(text: String): String {
        val bounded = text.take(500_000)
        val fields = secretFields.replace(bounded) { it.groupValues[1] + "\"[redacted]\"" }
        val clean = email.replace(imageData.replace(url.replace(token.replace(header.replace(fields) {
            it.groupValues[1] + "[redacted]"
        }, "[redacted]")) {
            val value=it.value.substringBefore('?').substringBefore('#')
            val authority=value.substringAfter("://").substringBefore('/')
            if ('@' in authority) "[redacted URL]" else value
        }, "[redacted image]"), "[redacted email]")
        return clean + if (bounded.length < text.length) "\n[truncated]" else ""
    }
}
