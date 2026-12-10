package bsd.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import bsd.app.ui.Copy
import bsd.core.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val colors=lightColorScheme(primary=Color(0xFF145C50),onPrimary=Color.White,
    background=Color(0xFFF4F4ED),surface=Color(0xFFFFFEFA),onSurface=Color(0xFF172B2B),
    onBackground=Color(0xFF172B2B),onSurfaceVariant=Color(0xFF526662),
    secondaryContainer=Color(0xFFDCEBE1),onSecondaryContainer=Color(0xFF172B2B),
    outlineVariant=Color(0xFFDCE2D9), error=Color(0xFF993F30))
class MainActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=SystemBarStyle.light(android.graphics.Color.TRANSPARENT,0xFF172B2B.toInt()),
            navigationBarStyle=SystemBarStyle.light(android.graphics.Color.TRANSPARENT,0xFF172B2B.toInt()))
        val graph=(application as BsdApplication).graph
        setContent { MaterialTheme(colorScheme=colors) { BsdScreen(graph) } }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BsdScreen(graph:Graph) {
    var uiLanguage by rememberSaveable { mutableStateOf(graph.settings.getString("ui_language","en") ?: "en") }
    val c=Copy(uiLanguage=="hu")
    val scope=rememberCoroutineScope()
    val screenLifecycle=LocalLifecycleOwner.current.lifecycle
    var session by remember { mutableStateOf<Session?>(null) }
    var accessIssue by remember { mutableStateOf<FailureKind?>(null) }
    var accessAttempt by remember { mutableIntStateOf(0) }
    var checkingAccess by remember { mutableStateOf(true) }
    LaunchedEffect(accessAttempt) {
        checkingAccess=true
        try {
            session=withContext(Dispatchers.IO) { graph.sessions.current() }
            accessIssue=null
            if (session==null) Diagnostics.record(DiagnosticEvent.SESSION_MISSING)
        } catch (e: CancellationException) { throw e }
          catch (e: ProviderFailure) { accessIssue=e.kind; Diagnostics.failure(e.kind,e.message) }
          catch (_: Exception) { Diagnostics.record(DiagnosticEvent.STARTUP_FAILED) }
          finally { checkingAccess=false }
    }
    val account=session?.accountId
    val jobFlow=remember(account) { if(account==null) flowOf(emptyList<AnalysisJob>()) else graph.store.observe(account) }
    val jobs by jobFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    var tab by rememberSaveable { mutableStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var signingIn by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var inputKind by rememberSaveable { mutableStateOf(InputKind.NAME.name) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var captureId by rememberSaveable { mutableStateOf<String?>(null) }
    var language by rememberSaveable { mutableStateOf(graph.settings.getString("language","en") ?: "en") }
    var model by rememberSaveable { mutableStateOf(graph.settings.getString("model","") ?: "") }
    var notice by remember { mutableStateOf("") }
    var modelTranscript by remember { mutableStateOf(graph.diagnostics.captureMessages) }
    var diagnosticDetail by remember { mutableStateOf(graph.diagnostics.detailed) }
    var diagnosticNotice by remember { mutableStateOf("") }
    var confirmDiagnosticClear by remember { mutableStateOf(false) }
    val exportDiagnostics = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) scope.launch {
            val saved = try { withContext(Dispatchers.IO) { graph.diagnostics.export(uri) } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { false }
            diagnosticNotice = if (saved) c.t("Diagnostic report saved.", "A diagnosztikai jelentés mentve.")
                else c.t("Diagnostic report could not be saved.", "A diagnosztikai jelentés nem menthető.")
        }
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var removeId by remember { mutableStateOf<String?>(null) }
    val active=jobs.firstOrNull { it.stage.occupiesAnalysisSlot }
    var scanId by rememberSaveable { mutableStateOf<String?>(null) }
    var startingId by remember { mutableStateOf<String?>(null) }
    val scanJob=active ?: jobs.firstOrNull { it.id==scanId } ?: jobs.firstOrNull()
    LaunchedEffect(active?.id, startingId, jobs) {
        if(active!=null) scanId=active.id
        if(jobs.any { it.id==startingId }) startingId=null
    }
    val detail=jobs.firstOrNull { it.id==selected }
    val authLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        scope.launch {
            try { graph.completeSignIn(result.data); session=graph.sessions.current(); accessIssue=null
                Diagnostics.record(if(session==null) DiagnosticEvent.SIGN_IN_FAILED else DiagnosticEvent.SIGN_IN_OK)
                if(session==null) notice=c.t("Plan access not granted.","Az előfizetéshez tartozó hozzáférés nincs engedélyezve.")
                else notice=""
            } catch(e:CancellationException){throw e}
              catch(e:ProviderFailure){
                accessIssue=e.kind; Diagnostics.failure(e.kind,e.message)
                if(e.kind==FailureKind.AUTH) session=null
                notice=if(session==null) "" else c.sessionProblem(e.kind)
            }
              catch(_:Exception){
                Diagnostics.record(DiagnosticEvent.SIGN_IN_FAILED)
                notice=c.t("Sign-in failed.","A bejelentkezés sikertelen.")
            }
        }
    }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val id=captureId; captureId=null
        if(id!=null && success && graph.photos.valid(id)) {
            photo?.let(graph.photos::delete); photo=id; inputKind=InputKind.PHOTO.name; notice=""
        } else { id?.let(graph.photos::delete); notice=c.t("No readable photo","Nem készült olvasható kép") }
    }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) scope.launch {
            runCatching { withContext(Dispatchers.IO){ graph.photos.import(uri) } }.onSuccess {
                photo?.let(graph.photos::delete); photo=it; inputKind=InputKind.PHOTO.name; notice=""
            }.onFailure {
                if(it is CancellationException) throw it
                Diagnostics.record(DiagnosticEvent.IMPORT_FAILED)
                notice=c.t("Image unavailable or too large","A kép nem elérhető vagy túl nagy")
            }
        }
    }
    fun discardPhoto() {
        photo?.let(graph.photos::delete); photo=null; inputKind=InputKind.NAME.name
    }
    fun takePhoto() {
        runCatching { graph.photos.newCapture() }.onSuccess { (id,uri) ->
            captureId=id
            runCatching { camera.launch(uri) }.onFailure {
                graph.photos.delete(id); captureId=null
                Diagnostics.record(DiagnosticEvent.CAMERA_FAILED); notice=c.t("Camera unavailable","A kamera nem elérhető")
            }
        }.onFailure { Diagnostics.record(DiagnosticEvent.CAMERA_FAILED); notice=c.t("Camera unavailable","A kamera nem elérhető") }
    }
    fun start() {
        if(submitting || startingId!=null) return
        val kind=InputKind.valueOf(inputKind)
        val input=ProductInput(kind,if(kind==InputKind.PHOTO) photo.orEmpty() else name.trim())
        if(!InputPolicy.valid(input)) {
            Diagnostics.record(DiagnosticEvent.INPUT_REJECTED)
            notice=c.t("Enter a product name or a complete HTTPS link.","Adj meg egy terméknevet vagy teljes HTTPS-linket.")
            return
        }
        val chosen=model.ifBlank { session?.allowedModels?.sorted()?.firstOrNull().orEmpty() }
        submitting=true
        scope.launch {
            try {
                val id=graph.start(input,chosen,language)
                if(id!=null) {
                    photo=null; inputKind=InputKind.NAME.name; name=""; manual=false
                    scanId=id; startingId=id.takeUnless { target -> jobs.any { it.id==target } }
                    selected=null; tab=0; notice=""
                } else notice=c.t("Check input, access and active analysis.","Ellenőrizd a bemenetet, jogosultságot és az aktív vizsgálatot.")
            } catch(e:CancellationException) { throw e }
              catch(e:ProviderFailure) { Diagnostics.failure(e.kind,e.message); notice=c.sessionProblem(e.kind) }
              catch(_:Exception) {
                Diagnostics.record(DiagnosticEvent.UNEXPECTED_FAILURE)
                notice=c.t("Could not start the analysis.", "Az elemzés nem indult el.")
            } finally { submitting=false }
        }
    }
    BackHandler(enabled=selected!=null || (tab==0 && (manual || photo!=null))) {
        when {
            selected!=null -> selected=null
            photo!=null -> discardPhoto()
            else -> manual=false
        }
        notice=""
    }
    Scaffold(containerColor=MaterialTheme.colorScheme.background,
        topBar={ TopAppBar(title={Text("BullShitDetector")}) },
        bottomBar={ NavigationBar(containerColor=MaterialTheme.colorScheme.surface) {
            listOf(c.t("Scan","Vizsgálat"),c.t("History","Előzmények"),c.t("Settings","Beállítások")).forEachIndexed { index,label ->
                NavigationBarItem(selected=tab==index,onClick={tab=index;selected=null;notice=""},
                    icon={Text(listOf("◎","▤","⚙")[index])},label={Text(label)},modifier=Modifier.testTag("tab-"+index))
            }
        } }) { padding ->
        val scroll=rememberScrollState()
        LaunchedEffect(tab,selected,manual,photo) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(BuildConfig.DEMO) ElevatedCard(Modifier.fillMaxWidth()) {
                Text(c.t("DEMO — synthetic data only. No real analysis or OpenAI access.",
                    "DEMO — kizárólag szintetikus adatok. Nincs valós elemzés vagy OpenAI-hozzáférés."),
                    Modifier.padding(12.dp),color=MaterialTheme.colorScheme.error)
            }
            if(notice.isNotBlank()) Text(notice,color=MaterialTheme.colorScheme.error)
            if(selected!=null) {
                TextButton(onClick={selected=null}) { Text(c.t("Back","Vissza")) }
                if(detail==null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    Report(detail,c,graph,fromHistory=tab==1,retryAvailable=active==null && !submitting,onRecheck=if(tab==1 && detail.stage==JobStage.COMPLETE && !detail.canRetry && session!=null && active==null) ({
                        val previous=detail.input
                        discardPhoto()
                        inputKind=if(previous.kind==InputKind.LINK) InputKind.LINK.name else InputKind.NAME.name
                        name=if(previous.kind!=InputKind.PHOTO) previous.value else detail.product?.let {
                            listOf(it.brand,it.name,it.variant).joinToString(" ")
                        }.orEmpty()
                        selected=null; tab=0; manual=true; notice=""
                    }) else null, onNewAnalysis=if(detail.stage==JobStage.NO_PRODUCT && active==null && session!=null && !submitting) ({
                        discardPhoto()
                        inputKind=InputKind.LINK.name
                        name=""
                        selected=null; tab=0; manual=true; notice=""
                    }) else null)
                }
                return@Column
            }
            when(tab) {
                0 -> {
                    val starting=submitting || startingId!=null
                    val canInput=active==null && session!=null && !starting
                    if(session==null) {
                        SectionCard {
                            val issue=accessIssue
                            val recheckOnly=issue!=null && issue!=FailureKind.AUTH
                            Text(if(checkingAccess || recheckOnly) c.t("ChatGPT access check","ChatGPT-hozzáférés ellenőrzése")
                                else c.t("Connect ChatGPT","ChatGPT csatlakoztatása"),style=MaterialTheme.typography.headlineSmall)
                            Text(c.t("Reports stay on this device. Live checks send the product input to OpenAI.",
                                "A jelentések az eszközön maradnak. Éles vizsgálatnál a termékadat az OpenAI-hoz kerül."))
                            if(issue!=null) {
                                Text(c.sessionProblem(issue))
                                OutlinedButton(onClick={notice=""; accessAttempt++},enabled=!checkingAccess && !signingIn) {
                                    Text(c.t("Check access again","Hozzáférés újraellenőrzése"))
                                }
                            }
                            if(checkingAccess) LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(!graph.canSignIn) Text(c.t("Official ChatGPT access is not available in this build.",
                                "Ebben a verzióban nincs hivatalos ChatGPT-hozzáférés."))
                            if(!checkingAccess && !recheckOnly) Button(onClick={
                                scope.launch {
                                    signingIn=true
                                    Diagnostics.record(DiagnosticEvent.SIGN_IN_STARTED)
                                    if(BuildConfig.PLAN_PREVIEW) notice=c.t("Complete sign-in in your browser, then return to the app.",
                                        "Fejezd be a belépést a böngészőben, majd térj vissza az appba.")
                                    try {
                                        val intent=graph.beginSignIn {
                                            screenLifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                                        }
                                        if(intent!=null) authLauncher.launch(intent) else {
                                            session=graph.sessions.current()
                                            accessIssue=null
                                            Diagnostics.record(if(session==null) DiagnosticEvent.SIGN_IN_FAILED else DiagnosticEvent.SIGN_IN_OK)
                                            notice=if(session!=null) "" else c.t(
                                                "ChatGPT access could not be verified. No paid fallback.",
                                                "A ChatGPT-hozzáférés nem igazolható. Nem váltunk fizetős API-ra.")
                                        }
                                    } catch(e:CancellationException) { throw e }
                                    catch(e:ProviderFailure) {
                                        accessIssue=e.kind; Diagnostics.failure(e.kind,e.message)
                                        if(e.kind==FailureKind.AUTH) session=null
                                        notice=if(session==null) "" else c.sessionProblem(e.kind)
                                    }
                                    catch(_:Exception){
                                        Diagnostics.record(DiagnosticEvent.SIGN_IN_FAILED)
                                        notice=c.t("Sign-in unavailable.","A bejelentkezés nem elérhető.")
                                    }
                                    finally { signingIn=false }
                                }
                            },enabled=graph.canSignIn && !signingIn) {
                                Text(if(BuildConfig.PLAN_PREVIEW) "Continue with ChatGPT" else c.t("Sign in","Bejelentkezés"))
                            }
                        }
                    } else if(photo!=null && active==null) {
                        val id=photo.orEmpty()
                        var preview by remember(id) {
                            mutableStateOf<Pair<Boolean,androidx.compose.ui.graphics.ImageBitmap?>>(false to null)
                        }
                        LaunchedEffect(id) {
                            val image=withContext(Dispatchers.IO) {
                                runCatching { graph.photos.preview(id).asImageBitmap() }.getOrNull()
                            }
                            preview=true to image
                        }
                        SectionCard {
                            Text(c.t("Review your photo","Ellenőrizd a fotót"),style=MaterialTheme.typography.headlineMedium)
                            val image=preview.second
                            if(image!=null) Image(image,c.t("Selected product label","Kiválasztott termékcímke"),
                                Modifier.fillMaxWidth().height(220.dp).testTag("photo_preview"),contentScale=ContentScale.Fit)
                            if(preview.first && image==null) Text(c.t("This image cannot be opened. Try another photo or enter the product manually.",
                                "Ez a kép nem nyitható meg. Próbálj másikat, vagy add meg a terméket kézzel."),
                                color=MaterialTheme.colorScheme.error)
                            if(!preview.first) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(c.t("Make sure the label and size are readable.","Ellenőrizd, hogy a címke és a kiszerelés olvasható-e."))
                        }
                        Button(onClick=::start,enabled=canInput && preview.second!=null,modifier=Modifier.fillMaxWidth()) {
                            Text(c.t("Use photo","Fotó használata"))
                        }
                        OutlinedButton(onClick=::takePhoto,enabled=canInput,modifier=Modifier.fillMaxWidth()) {
                            Text(c.t("Retake photo","Új fotó"))
                        }
                        TextButton(onClick={discardPhoto();manual=true}) { Text(c.t("Use name or link instead","Inkább név vagy link")) }
                    } else if(manual && active==null) {
                        TextButton(onClick={manual=false;notice=""}) { Text(c.t("Back","Vissza")) }
                        Text(c.t("Find a product","Termék keresése"),style=MaterialTheme.typography.headlineMedium)
                        Text(c.t("Include the brand, size or variant if you know it.","Ha tudod, add meg a márkát, a kiszerelést vagy a változatot."))
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            FilterChip(inputKind==InputKind.NAME.name,{inputKind=InputKind.NAME.name;notice=""},label={Text(c.t("Name","Név"))})
                            FilterChip(inputKind==InputKind.LINK.name,{inputKind=InputKind.LINK.name;notice=""},label={Text("URL")})
                        }
                        OutlinedTextField(name,{name=it;notice=""},
                            Modifier.fillMaxWidth().testTag("product_input"),label={Text(if(inputKind==InputKind.LINK.name) "https://" else c.t("Brand, product, variant","Márka, termék, változat"))},singleLine=true)
                        Button(onClick=::start,enabled=canInput && name.isNotBlank(),
                            modifier=Modifier.fillMaxWidth().testTag("start_analysis")) {Text(c.t("Analyze product","Termék vizsgálata"))}
                    } else {
                        SectionCard {
                            Text(c.t("PRODUCT CHECK","TERMÉKELLENŐRZÉS"),style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
                            Text(c.t("What does the product promise?","Mit ígér a termék?"),style=MaterialTheme.typography.headlineMedium)
                            Text(c.t("Photograph the label or enter the product name or link.",
                                "Fotózd le a címkét, vagy add meg a termék nevét, linkjét."))
                        }
                        if(active!=null) {
                            OutlinedButton(onClick={scope.launch{graph.cancel(active)}},
                                modifier=Modifier.fillMaxWidth().testTag("cancel_scan")) {
                                Text(c.t("Cancel","Megszakítás"))
                            }
                        } else {
                            Button(onClick=::takePhoto,enabled=canInput,modifier=Modifier.fillMaxWidth().testTag("camera")) {
                                Text(c.t("Photograph a product","Termék fotózása"))
                            }
                            FilledTonalButton(onClick={manual=true;notice=""},enabled=canInput,modifier=Modifier.fillMaxWidth().testTag("manual_input")) {
                                Text(c.t("Name or product link","Név vagy terméklink"))
                            }
                            TextButton(onClick={gallery.launch("image/*")},enabled=canInput,modifier=Modifier.testTag("gallery")) {
                                Text(c.t("Choose a photo","Fotó kiválasztása"))
                            }
                        }
                        Text(c.t("Your checks","Vizsgálataid"),style=MaterialTheme.typography.titleLarge,
                            modifier=Modifier.testTag("scan_checks"))
                        when {
                            active==null && startingId!=null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                            scanJob==null -> Text(c.t("No checks yet.","Még nincs vizsgálat."))
                            else -> key(scanJob.id) {
                                Report(scanJob,c,graph,fromHistory=false,retryAvailable=canInput,onRecheck=null,showCancel=false)
                            }
                        }
                    }
                }
                1 -> {
                    Text(c.t("Previous checks","Korábbi vizsgálatok"),style=MaterialTheme.typography.headlineMedium)
                    Text(c.t("Saved reports reflect what was known at the time.","A mentett jelentések a készítéskori állapotot mutatják."))
                    if(jobs.isEmpty()) Text(c.t("No reports yet.","Még nincs jelentés."))
                    jobs.forEach { j ->
                        JobCard(j,c,onDelete={removeId=j.id;confirmDelete=true}){selected=j.id}
                    }
                    if(jobs.isNotEmpty()) OutlinedButton(onClick={removeId=null;confirmDelete=true}){Text(c.t("Delete all","Összes törlése"))}
                }
                2 -> {
                    Text(c.t("Settings","Beállítások"),style=MaterialTheme.typography.headlineMedium)
                    Text(c.t("Interface language","Felület nyelve"),modifier=Modifier.testTag("ui_language"))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf("en" to "English","hu" to "Magyar").forEach { (code,label)->
                            FilterChip(uiLanguage==code,{
                                uiLanguage=code; graph.settings.edit().putString("ui_language",code).apply()
                                notice=""; diagnosticNotice=""
                            },modifier=Modifier.testTag("ui_language_"+code),label={Text(label)})
                        }
                    }
                    Text(c.t("Report language (new analysis)","Jelentés nyelve (új vizsgálat)"),modifier=Modifier.testTag("report_language"))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf("en" to "English","hu" to "Magyar").forEach { (code,label)->
                            FilterChip(language==code,{language=code;graph.settings.edit().putString("language",code).apply()},modifier=Modifier.testTag("report_language_"+code),label={Text(label)})
                        }
                    }
                    Text(c.t("Model","Modell"))
                    session?.allowedModels?.sorted()?.forEach { available ->
                        FilterChip(model==available || (model.isBlank() && session?.allowedModels?.size==1),
                            {model=available;graph.settings.edit().putString("model",model).apply()},label={Text(available)})
                    }
                    Text(c.t("Reports stay on this device. Live analysis sends product inputs and photos to OpenAI.",
                        "A jelentések helyben maradnak. Az éles elemzés a termékadatokat és fotókat az OpenAI-nak továbbítja."))
                    if(account!=null) OutlinedButton(onClick={scope.launch {discardPhoto();graph.signOut(account);modelTranscript=false;session=null;selected=null;scanId=null;startingId=null}}){
                        Text(c.t("Sign out","Kijelentkezés"))
                    }
                    if (BuildConfig.PLAN_PREVIEW) Text(c.t(
                        "Preview: signing out clears this device only. Manage access in ChatGPT Settings.",
                        "Próba: a kijelentkezés csak erről az eszközről törli a belépést. A hozzáférést a ChatGPT beállításaiban kezelheted."))
                    Text(c.t("Diagnostics","Diagnosztika"),style=MaterialTheme.typography.titleLarge)
                    Text(c.t("The last 2,048 events from up to 7 days stay on the device. Nothing is sent automatically.",
                        "Legfeljebb 2048 esemény marad helyben, maximum 7 napig. Az app nem küldi el automatikusan."))
                    DiagnosticDetailToggle(
                        checked=diagnosticDetail,
                        label=c.t("Detailed events","Részletes események"),
                        onCheckedChange={ graph.diagnostics.setDetailed(it); diagnosticDetail=it },
                    )
                    DiagnosticDetailToggle(
                        checked=modelTranscript,
                        tag="bsd_model_transcript",
                        label=c.t("Save model messages locally (test mode)", "Modellüzenetek mentése helyben (tesztmód)"),
                        onCheckedChange={ graph.diagnostics.setCaptureMessages(it); modelTranscript=it },
                    )
                    Text(c.t("The export may contain private product inputs. Turning this off clears stored model messages.",
                        "Az export érzékeny termékadatot is tartalmazhat. A kikapcsolás törli a mentett modellüzeneteket."))
                    OutlinedButton(onClick={
                        try { exportDiagnostics.launch("bsd-diagnostics.txt") }
                        catch (_: Exception) {
                            diagnosticNotice=c.t("Document picker unavailable.","A dokumentumválasztó nem elérhető.")
                        }
                    }) { Text(c.t("Export diagnostics","Napló exportálása")) }
                    TextButton(onClick={confirmDiagnosticClear=true}) { Text(c.t("Clear diagnostics","Napló törlése")) }
                    if(diagnosticNotice.isNotBlank()) Text(diagnosticNotice)
                    Text(c.t("Alternative finder: locked until acceptance of phase 1.","Alternatívakeresés: az első fázis elfogadásáig zárolva."))
                }
            }
        }
    }
    if(confirmDiagnosticClear) AlertDialog(onDismissRequest={confirmDiagnosticClear=false},
        title={Text(c.t("Clear local diagnostics?","Törlöd a helyi diagnosztikai naplót?"))},
        text={Text(c.t("Previously exported copies are not removed.","A korábban exportált példányok nem törlődnek."))},
        confirmButton={TextButton(onClick={
            confirmDiagnosticClear=false
            graph.diagnostics.clear()
            diagnosticNotice=c.t("Local diagnostics cleared.","A helyi napló törölve.")
        }){Text(c.t("Clear","Törlés"))}},
        dismissButton={TextButton(onClick={confirmDiagnosticClear=false}) {Text(c.t("Cancel","Mégse"))}})
    if(confirmDelete) AlertDialog(onDismissRequest={confirmDelete=false},title={Text(c.t("Delete permanently?","Véglegesen törlöd?"))},
        confirmButton={TextButton(onClick={scope.launch {
            if(account!=null) {
                val j=jobs.firstOrNull {it.id==removeId}
                if(j!=null) graph.delete(j) else if(removeId==null) graph.deleteAll(account)
            }
            confirmDelete=false
        }}) {Text(c.t("Delete","Törlés"))}},
        dismissButton={TextButton(onClick={confirmDelete=false}) {Text(c.t("Cancel","Mégse"))}})
}


@Composable private fun SectionCard(content:@Composable ColumnScope.()->Unit) {
    Card(modifier=Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer),
        shape=RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    }
}


@OptIn(ExperimentalComposeUiApi::class)
@Composable private fun DiagnosticDetailToggle(checked:Boolean,label:String,tag:String="bsd_diagnostics_detail",onCheckedChange:(Boolean)->Unit) {
    // One labelled accessible control: the surrounding text and the switch toggle the same value.
    Row(
        modifier=Modifier.fillMaxWidth()
            .semantics { testTagsAsResourceId=true }
            .testTag(tag)
            .toggleable(value=checked,role=Role.Switch,onValueChange=onCheckedChange),
        verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(12.dp),
    ) {
        Switch(checked=checked,onCheckedChange=null)
        Text(label)
    }
}
