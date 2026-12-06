package bsd.app

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class CallbackGateTest {
    private fun call(query:String, method:String="GET", host:String="127.0.0.1:1455", path:String="/auth/callback") =
        validateCallback(method,host,("http://127.0.0.1:1455"+path+"?"+query).toHttpUrl(),1455,"test-state")
    @Test fun exactCallbackAcceptsIssuedClientOnly() {
        assertEquals(Callback.Accepted("fake-code","oaiapp_test"),call("state=test-state&code=fake-code&client_id=oaiapp_test"))
        assertNull(call("state=test-state&code=fake-code&client_id=dynamic_agent_client"))
    }
    @Test fun rejectsWrongStatePathMethodHostAndDuplicates() {
        val q="state=test-state&code=fake-code&client_id=oaiapp_test"
        assertNull(call(q,path="/other")); assertNull(call(q,method="POST")); assertNull(call(q,host="localhost:1455"))
        assertNull(call(q.replace("test-state","wrong"))); assertNull(call(q+"&code=other")); assertNull(call(q+"&state=test-state"))
    }
    @Test fun returningCallbackKeepsItsOwnIssuedClient() {
        fun returning(suffix: String) = validateCallback("GET","127.0.0.1:1455",
            ("http://127.0.0.1:1455/auth/callback?state=test-state&code=fake-code"+suffix).toHttpUrl(),
            1455,"test-state","oaiapp_original")
        assertEquals(Callback.Accepted("fake-code","oaiapp_original"),returning(""))
        assertEquals(Callback.Accepted("fake-code","oaiapp_original"),returning("&client_id=oaiapp_original"))
        assertNull(returning("&client_id=oaiapp_other"))
        assertNull(returning("&client_id=oaiapp_original&client_id=oaiapp_original"))
    }
    @Test fun denialDoesNotReturnCredentials() {
        assertEquals(Callback.Denied,call("state=test-state&error=access_denied"))
        assertNull(call("state=test-state&error=access_denied&code=fake-code"))
    }
}

