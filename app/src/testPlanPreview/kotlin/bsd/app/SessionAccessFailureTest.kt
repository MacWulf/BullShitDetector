package bsd.app

import bsd.app.ui.Copy
import bsd.core.FailureKind
import bsd.core.ProviderFailure
import bsd.core.Session
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SessionAccessFailureTest {
    @Test fun absentOrUnauthorizedIsNotAnAvailableSession() = runBlocking {
        assertNull(resolvePlanSession { null })
        assertNull(resolvePlanSession { throw ProviderFailure(FailureKind.AUTH,"fixture") })
    }

    @Test fun preservesSessionSuccessAndDistinctTransientFailures() = runBlocking {
        val saved = Session("fixture",true,setOf("fixture-v1"))
        assertSame(saved,resolvePlanSession { saved })
        val signedOut = Copy(false).sessionProblem(FailureKind.AUTH)
        for (kind in listOf(FailureKind.NETWORK,FailureKind.QUOTA,FailureKind.INVALID_RESPONSE)) {
            val failure = ProviderFailure(kind,"fixture")
            assertSame(failure,runCatching { resolvePlanSession { throw failure } }.exceptionOrNull())
            assertNotEquals(signedOut,Copy(false).sessionProblem(kind))
        }
    }

    @Test fun neverTurnsCancellationIntoSignedOut() = runBlocking {
        val cancelled = CancellationException("fixture")
        assertSame(cancelled,runCatching { resolvePlanSession { throw cancelled } }.exceptionOrNull())
    }
}
