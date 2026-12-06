package bsd.tokenpoc

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import androidx.browser.customtabs.CustomTabsIntent
import bsd.sdk.PlanSdk
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jwt.SignedJWT
import com.nimbusds.oauth2.sdk.id.ClientID
import com.nimbusds.oauth2.sdk.id.Issuer
import com.nimbusds.openid.connect.sdk.Nonce
import com.nimbusds.openid.connect.sdk.validators.IDTokenValidator
import kotlinx.coroutines.*
import net.openid.appauth.*
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.URI
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.coroutines.resume

/** Private technical probe. Never persists or displays credentials; not used by the product app. */
class ProbeActivity : Activity() {
    private val job = SupervisorJob()
    private val scope = CoroutineScope(job + Dispatchers.Main)
    private lateinit var oauth: AuthorizationService
    private lateinit var status: TextView
    private lateinit var modelsView: Spinner
    private lateinit var login: Button
    private lateinit var probe: Button
    private lateinit var clear: Button
    private var access: String? = null
    private var available = emptyList<Model>()
    private var busy = false
    private val sdk = PlanSdk()
    private data class Model(val slug: String, val label: String)
    private class ProbeError(val userText: String) : Exception()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        oauth = AuthorizationService(this)
        // MockWebServer normally logs the request line, which can carry an authorization code.
        // This is a separate application process; the diagnostic listener never writes request URLs.
        Logger.getLogger(MockWebServer::class.java.name).level = Level.OFF
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * resources.displayMetrics.density).toInt()
            setPadding(p, p, p, p)
        }
        status = TextView(this).apply {
            textSize = 17f
            text = "Local Token Sharing probe. Codes and credentials are kept only in memory. No product photos, paid API fallback or automatic AI request."
        }
        if (getSharedPreferences("probe_host",MODE_PRIVATE).getBoolean("registration_issued",false))
            status.text = "This one-shot probe has already received a registration. It does not keep login credentials between launches."
        login = Button(this).apply { text = "Continue with ChatGPT"; setOnClickListener { signIn() } }
        modelsView = Spinner(this)
        probe = Button(this).apply { text = "Run synthetic image and web checks"; setOnClickListener { runChecks() } }
        clear = Button(this).apply { text = "Discard this local session"; setOnClickListener { discard(); status.text = "Local session discarded. Manage the grant in your ChatGPT settings." } }
        listOf(status, login, modelsView, probe, clear).forEach { body.addView(it) }
        setContentView(ScrollView(this).apply { addView(body) })
        controls()
    }

    private fun discard() {
        access = null
        available = emptyList()
        modelsView.adapter = null
        controls()
    }

    private fun controls() {
        login.isEnabled = !busy && !getSharedPreferences("probe_host",MODE_PRIVATE).getBoolean("registration_issued",false)
        probe.isEnabled = !busy && access != null && available.isNotEmpty()
        clear.isEnabled = !busy && access != null
        modelsView.isEnabled = probe.isEnabled
    }

    private fun signIn() = work("Waiting for sign-in and permission in your browser…") {
        discard()
        val token = withTimeout(180_000) { connect() }
        status.text = "ChatGPT identity and plan permission granted. Loading available models…"
        val json = withTimeout(45_000) { runInterruptible(Dispatchers.IO) { sdk.models(token) } }
        val list = JSONObject(json).getJSONArray("models")
        available = (0 until list.length()).mapNotNull { i ->
            val m = list.optJSONObject(i) ?: return@mapNotNull null
            val slug = m.optString("slug")
            if (m.optString("visibility") != "list" || slug.isBlank()) null
            else Model(slug,m.optString("display_name",slug))
        }
        if (available.isEmpty()) throw ProbeError("Plan permission granted, but no selectable models were returned. No AI request sent.")
        access = token
        modelsView.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, available.map { it.label })
        status.text = "ChatGPT identity and plan permission verified. Choose a model before running the two synthetic checks."
    }

    private fun runChecks() {
        val token = access ?: return
        val model = available.getOrNull(modelsView.selectedItemPosition) ?: return
        work("Checking the selected model using only synthetic inputs…") {
            val imageOk = runProbe {
                val bitmap = Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888)
                val bytes = ByteArrayOutputStream()
                try {
                    bitmap.eraseColor(Color.RED)
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG,90,bytes)) error("fixture_encoding")
                } finally { bitmap.recycle() }
                val data = "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP)
                val response = sdk.complete(token,model.slug,"Look at the image. Return only the English name of its dominant color.","What is the dominant color?",data,false)
                response.text.trim().trimEnd('.').equals("red",ignoreCase=true)
            }
            status.text = "Synthetic image: " + imageOk + " • checking web search…"
            val webOk = runProbe {
                val response = sdk.complete(token,model.slug,"Use web search and cite the source. Never invent a citation.","Find the purpose of the example.com domain using a public source.",null,true)
                response.usedWeb && response.citations.keys.any {
                    val u = runCatching { URI(it) }.getOrNull()
                    u?.scheme == "https" && !u.host.isNullOrBlank()
                }
            }
            status.text = "Synthetic image: " + imageOk + "\nWeb tool + source citation: " + webOk
        }
    }

    private suspend fun runProbe(block: () -> Boolean): String = try {
        if (withTimeout(100_000) { runInterruptible(Dispatchers.IO) { block() } }) "PASS" else "not verified"
    } catch (_: TimeoutCancellationException) {
        "timed out"
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        "not verified (request failed)"
    }

    private fun work(message: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        controls()
        status.text = message
        scope.launch {
            try { block() }
            catch (_: TimeoutCancellationException) { status.text = "The probe timed out. No automatic retry." }
            catch (e: CancellationException) { throw e }
            catch (e: ProbeError) { status.text = e.userText }
            catch (_: Exception) { status.text = "The probe could not verify this step. No paid fallback was used." }
            finally { busy = false; if (!isDestroyed) controls() }
        }
    }

    private suspend fun connect(): String {
        val callback = CompletableDeferred<Callback>()
        val listener = MockWebServer()
        listener.bodyLimit = 0L
        try {
            withContext(Dispatchers.IO) { listener.start(InetAddress.getByName("127.0.0.1"),0) }
            val configuration = AuthorizationServiceConfiguration(
                Uri.parse("https://auth.openai.com/api/accounts/authorize"),
                Uri.parse("https://auth.openai.com/api/accounts/oauth/token")
            )
            val redirect = Uri.parse("http://127.0.0.1:" + listener.port + "/auth/callback")
            val prefs = getSharedPreferences("probe_host",MODE_PRIVATE)
            val hostId = prefs.getString("host",null) ?: ("urn:uuid:" + UUID.randomUUID()).also {
                check(prefs.edit().putString("host",it).commit())
            }
            val request = AuthorizationRequest.Builder(configuration,"dynamic_agent_client",ResponseTypeValues.CODE,redirect)
                .setScope("openid profile email offline_access resource.invoke chatgpt.tokens.use.direct")
                .setNonce(UUID.randomUUID().toString())
                .setAdditionalParameters(mapOf("resource" to RESOURCE,"agent_name_hint" to "BullShitDetector","ext_agent_host_id" to hostId))
                .build()
            val expectedState = requireNotNull(request.state)
            val nonce = requireNotNull(request.nonce)
            val verifier = requireNotNull(request.codeVerifier)
            require(request.codeVerifierChallengeMethod == "S256")
            listener.dispatcher = object : Dispatcher() {
                override fun dispatch(req: RecordedRequest): MockResponse {
                    val result = validateCallback(req.method,req.getHeader("Host"),req.requestUrl,listener.port,expectedState)
                    val accepted = result != null && callback.complete(result)
                    return MockResponse()
                        .setResponseCode(if (accepted) 200 else 400)
                        .setHeader("Cache-Control","no-store")
                        .setHeader("Referrer-Policy","no-referrer")
                        .setHeader("Content-Type","text/plain; charset=utf-8")
                        .setBody(if (accepted) "Callback received. Return to the BSD probe to see the result." else "This is not a valid callback for the active attempt.")
                }
            }
            CustomTabsIntent.Builder().build().launchUrl(this,request.toUri())
            val result = callback.await() as? Callback.Accepted ?: throw ProbeError("Authorization was declined. No AI request sent.")
            check(prefs.edit().putBoolean("registration_issued",true).commit())
            val exchange = TokenRequest.Builder(configuration,result.clientId)
                .setGrantType(GrantTypeValues.AUTHORIZATION_CODE)
                .setRedirectUri(redirect)
                .setAuthorizationCode(result.code)
                .setCodeVerifier(verifier)
                // AppAuth verifies the ID-token nonce against the original authorization attempt.
                .setNonce(nonce)
                .setAdditionalParameters(mapOf("resource" to RESOURCE))
                .build()
            val token = suspendCancellableCoroutine<TokenResponse?> { k ->
                oauth.performTokenRequest(exchange) { response, failure ->
                    if (k.isActive) {
                        if (response != null) k.resume(response)
                        else k.resumeWith(Result.failure(ProbeError(
                            "ChatGPT code exchange did not complete (AppAuth " +
                                (failure?.type ?: 0) + "/" + (failure?.code ?: 0) +
                                "). No AI request sent.")))
                    }
                }
            } ?: throw ProbeError("No token response. No AI request sent.")
            val scopes = token.scope.orEmpty().split(' ').toSet()
            if (!scopes.containsAll(setOf("resource.invoke","chatgpt.tokens.use.direct")))
                throw ProbeError("ChatGPT plan permission was not granted. No AI request sent.")
            val accessToken = token.accessToken?.takeIf { it.isNotBlank() && token.tokenType.equals("Bearer",ignoreCase=true) }
                ?: throw ProbeError("No usable bearer credential was issued. No AI request sent.")
            val identity = token.idToken ?: throw ProbeError("No verifiable identity was issued. No AI request sent.")
            withContext(Dispatchers.IO) {
                val signed = SignedJWT.parse(identity)
                require(signed.header.algorithm == JWSAlgorithm.RS256)
                val validator = IDTokenValidator(Issuer(ISSUER),ClientID(result.clientId),JWSAlgorithm.RS256,URI(JWKS).toURL())
                val claims = validator.validate(signed,Nonce(nonce))
                require(!claims.subject?.value.isNullOrBlank())
            }
            return accessToken
        } finally {
            callback.cancel()
            withContext(NonCancellable + Dispatchers.IO) { runCatching { listener.shutdown() } }
        }
    }

    override fun onDestroy() {
        access = null
        job.cancel()
        oauth.dispose()
        super.onDestroy()
    }

    companion object {
        private const val ISSUER = "https://auth.openai.com"
        private const val JWKS = "https://auth.openai.com/.well-known/jwks.json"
        private const val RESOURCE = "https://api.openai.com/v1"
    }
}
