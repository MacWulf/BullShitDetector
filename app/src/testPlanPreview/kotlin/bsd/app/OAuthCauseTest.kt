package bsd.app

import java.io.IOException
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Test

class OAuthCauseTest {
    @Test fun distinguishesTransportCausesWithoutMessages() {
        assertEquals(0, classifyOAuthCause(null))
        assertEquals(1, classifyOAuthCause(IOException("sensitive fixture", UnknownHostException("test.invalid"))))
        assertEquals(3, classifyOAuthCause(SSLHandshakeException("sensitive fixture")))
        assertEquals(4, classifyOAuthCause(SocketTimeoutException("sensitive fixture")))
        assertEquals(6, classifyOAuthCause(ProtocolException("sensitive fixture")))
        assertEquals(9, classifyOAuthCause(IOException("sensitive fixture")))
        assertEquals(10, classifyOAuthCause(IllegalStateException("sensitive fixture")))
    }
}
