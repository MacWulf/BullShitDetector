package bsd.app

import android.content.Context
import android.content.Intent
import bsd.app.data.PhotoStore
import bsd.core.*
import bsd.provider.*
import kotlinx.coroutines.CancellationException

internal class BuildProviders(context: Context, photos: PhotoStore) {
    val canSignIn = true
    private val oauth = TokenSharingOAuth(context)
    private val transport = SdkTransport(oauth, photos::dataUrl)
    val sessions: SessionPort = object : SessionPort {
        override suspend fun current(): Session? {
            val credentials = oauth.fresh() ?: return null
            return try {
                val grant = transport.grant(credentials.accountId) ?: return null
                Session(grant.accountId, true, grant.models)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ProviderFailure) {
                Diagnostics.failure(e.kind, e.message)
                if (e.kind==FailureKind.AUTH) null else throw e
            }
        }
        override suspend fun signOut() {
            oauth.signOut()
            transport.clearCatalog()
        }
    }
    val research: ResearchPort = OpenAiResearchAdapter(transport, System::currentTimeMillis)
    suspend fun beginSignIn(awaitUi: suspend () -> Unit): Intent? {
        oauth.connect(awaitUi)
        return null // connect owns the callback from the external system browser.
    }
    @Suppress("UNUSED_PARAMETER")
    suspend fun completeSignIn(intent: Intent?) = Unit
}
