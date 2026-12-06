package bsd.app

import org.junit.Assert.*
import org.junit.Test

class PlanSessionTest {
    @Test fun usableOnlyWithBothDirectGrants() {
        assertTrue(eligible(setOf("resource.invoke", "chatgpt.tokens.use.direct", "openid")))
        assertFalse(eligible(setOf("resource.invoke", "openid")))
        assertFalse(eligible(setOf("chatgpt.tokens.use.direct")))
        assertFalse(eligible(emptySet()))
    }
    @Test fun refreshesAtTheBoundaryAndWhenAlreadyExpired() {
        val now = 1_000_000L
        assertFalse(mustRefresh(now + 60_001, now))
        assertTrue(mustRefresh(now + 60_000, now))
        assertTrue(mustRefresh(now, now))
        assertTrue(mustRefresh(0, now))
    }
    @Test fun transientFailureDoesNotInvalidateSavedSession() {
        assertTrue(isTerminalRefresh("invalid_grant"))
        assertTrue(isTerminalRefresh("refresh_token_reused"))
        assertFalse(isTerminalRefresh("server_error"))
        assertFalse(isTerminalRefresh(null))
    }
}
