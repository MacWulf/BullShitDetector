package bsd.app

import bsd.core.Diagnostics
import bsd.core.FailureKind
import bsd.core.ProviderFailure
import bsd.core.Session

// SessionPort uses null for absent/unauthorized sessions, not for temporarily unavailable access checks.
internal suspend fun resolvePlanSession(resolve: suspend () -> Session?): Session? = try {
    resolve()
} catch (e: ProviderFailure) {
    Diagnostics.failure(e.kind,e.message)
    if (e.kind == FailureKind.AUTH) null else throw e
}
