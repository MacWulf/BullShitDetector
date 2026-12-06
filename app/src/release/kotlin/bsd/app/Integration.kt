package bsd.app

import android.content.Context
import android.content.Intent
import bsd.app.data.PhotoStore
import bsd.core.*
import bsd.provider.*

internal class BuildProviders(context:Context,photos:PhotoStore) {
    val canSignIn=BuildConfig.LIVE_ENABLED
    private val oauth=if(canSignIn) NativeOAuth(context) else null
    private val transport=oauth?.let { SdkTransport(it,photos::dataUrl) }
    val sessions:SessionPort=if(oauth!=null && transport!=null) object:SessionPort {
        override suspend fun current():Session? {
            val credentials=oauth.fresh() ?: return null
            return try {
                val grant=transport.grant(credentials.accountId) ?: return null
                Session(grant.accountId,true,grant.models)
            } catch(e:kotlinx.coroutines.CancellationException){throw e}
              catch(_:ProviderFailure){null}
        }
        override suspend fun signOut(){oauth.signOut()}
    } else LockedSession
    val research:ResearchPort=transport?.let {OpenAiResearchAdapter(it,System::currentTimeMillis)} ?: LockedResearch
    suspend fun beginSignIn(@Suppress("UNUSED_PARAMETER") awaitUi: suspend () -> Unit):Intent?=oauth?.begin()
    suspend fun completeSignIn(intent:Intent?){oauth?.finish(intent)}
}
