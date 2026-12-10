package bsd.app

/** Fixed codes only. No cause class name, message, or request leaves the app. */
internal fun classifyOAuthCause(error: Throwable?): Int {
    var cause = error
    var fallback = if (error == null) 0 else 10
    repeat(8) {
        val current = cause ?: return fallback
        when (current) {
            is java.net.UnknownHostException -> return 1
            is javax.net.ssl.SSLPeerUnverifiedException -> return 2
            is javax.net.ssl.SSLException -> return 3
            is java.net.SocketTimeoutException -> return 4
            is java.net.ConnectException -> return 5
            is java.net.ProtocolException -> return 6
            is java.io.InterruptedIOException -> return 7
            is java.net.SocketException -> return 8
            is java.io.IOException -> fallback = 9
        }
        cause = current.cause
    }
    return fallback
}
