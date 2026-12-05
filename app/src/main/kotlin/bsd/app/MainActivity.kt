package bsd.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bsd.app.ui.Copy
import bsd.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val colors=lightColorScheme(primary=Color(0xFF145C50),onPrimary=Color.White,
    background=Color(0xFFF4F4ED),surface=Color(0xFFFFFEFA),onSurface=Color(0xFF172B2B),
    secondaryContainer=Color(0xFFDCEBE1),error=Color(0xFF993F30))
class MainActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val graph=(application as BsdApplication).graph
        setContent { MaterialTheme(colorScheme=colors) { BsdScreen(graph) } }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun BsdScreen(graph:Graph) {
    val c=Copy()
    val scope=rememberCoroutineScope()
    var session by remember { mutableStateOf<Session?>(null) }
    LaunchedEffect(Unit) { session=graph.sessions.current() }
    val account=session?.accountId
    val jobFlow=remember(account) { if(account==null) flowOf(emptyList<AnalysisJob>()) else graph.store.observe(account) }
    val jobs by jobFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    var tab by rememberSaveable { mutableStateOf(0) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var inputKind by rememberSaveable { mutableStateOf(InputKind.NAME.name) }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var captureId by rememberSaveable { mutableStateOf<String?>(null) }
    var language by rememberSaveable { mutableStateOf(graph.settings.getString("language","en") ?: "en") }
    var model by rememberSaveable { mutableStateOf(graph.settings.getString("model","") ?: "") }
    var notice by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var removeId by remember { mutableStateOf<String?>(null) }
    val active=jobs.firstOrNull { !it.terminal }
    val detail=jobs.firstOrNull { it.id==selected }
    val authLauncher=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        scope.launch {
            try { graph.completeSignIn(result.data); session=graph.sessions.current()
                if(session==null) notice=c.t("Plan access not granted.","Az előfizetéshez tartozó hozzáférés nincs engedélyezve.")
            } catch(_:Exception){notice=c.t("Sign-in failed.","A bejelentkezés sikertelen.")}
        }
    }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val id=captureId; captureId=null
        if(id!=null && success && graph.photos.valid(id)) {
            photo?.let(graph.photos::delete); photo=id; inputKind=InputKind.PHOTO.name
        } else { id?.let(graph.photos::delete); notice=c.t("No readable photo","Nem készült olvasható kép") }
    }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if(uri!=null) scope.launch {
            runCatching { withContext(Dispatchers.IO){ graph.photos.import(uri) } }.onSuccess {
                photo?.let(graph.photos::delete); photo=it; inputKind=InputKind.PHOTO.name
            }.onFailure { notice=c.t("Image unavailable or too large","A kép nem elérhető vagy túl nagy") }
        }
    }
    fun start() {
        val kind=InputKind.valueOf(inputKind)
        val input=ProductInput(kind,if(kind==InputKind.PHOTO) photo.orEmpty() else name.trim())
        val chosen=model.ifBlank { session?.allowedModels?.sorted()?.firstOrNull().orEmpty() }
        scope.launch {
            if(graph.start(input,chosen,language)) { photo=null; name=""; selected=null; tab=1; notice="" }
            else notice=c.t("Check input, access and active analysis.","Ellenőrizd a bemenetet, jogosultságot és az aktív vizsgálatot.")
        }
    }
    Scaffold(topBar={ TopAppBar(title={Text("BullShitDetector")}) },
        bottomBar={ NavigationBar {
            listOf(c.t("Scan","Vizsgálat"),c.t("History","Előzmények"),c.t("Settings","Beállítások")).forEachIndexed { index,label ->
                NavigationBarItem(selected=tab==index,onClick={tab=index;selected=null},
                    icon={Text(listOf("◎","▤","⚙")[index])},label={Text(label)},modifier=Modifier.testTag("tab-"+index))
            }
        } }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if(BuildConfig.DEMO) ElevatedCard(Modifier.fillMaxWidth()) {
                Text(c.t("DEMO — synthetic data only. No real analysis or OpenAI access.",
                    "DEMO — kizárólag szintetikus adatok. Nincs valós elemzés vagy OpenAI-hozzáférés."),
                    Modifier.padding(12.dp),color=MaterialTheme.colorScheme.error)
            }
            if(notice.isNotBlank()) Text(notice,color=MaterialTheme.colorScheme.error)
            if(detail!=null) {
                TextButton(onClick={selected=null}) { Text(c.t("Back","Vissza")) }
                Report(detail,c,graph)
                return@Column
            }
            when(tab) {
                0 -> {
                    Card(colors=CardDefaults.cardColors(containerColor=Color(0xFFDCEBE1)),shape=RoundedCornerShape(20.dp)) {
                        Column(Modifier.padding(20.dp)) {
                            Text(c.t("See beyond the marketing.","Láss túl a marketingen."),style=MaterialTheme.typography.headlineMedium)
                            Text(c.t("Check claims using independent evidence.","Ellenőrizd az állításokat független bizonyítékokkal."))
                        }
                    }
                    if(session==null) {
                        Text(c.t("Official ChatGPT access is not connected.","A hivatalos ChatGPT-hozzáférés nincs bekötve."))
                        Button(onClick={
                            scope.launch {
                                try {
                                    val intent=graph.beginSignIn()
                                    if(intent!=null) authLauncher.launch(intent) else session=graph.sessions.current()
                                } catch(_:Exception){notice=c.t("Sign-in unavailable.","A bejelentkezés nem elérhető.")}
                            }
                        },enabled=graph.canSignIn) { Text(c.t("Sign in","Bejelentkezés")) }
                    }
                    if(active!=null) { JobCard(active,c){selected=active.id}; Text(c.t("One active analysis at a time.","Egyszerre egy vizsgálat futhat.")) }
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Button(enabled=active==null && session!=null,onClick={
                            runCatching { graph.photos.newCapture() }.onSuccess { (id,uri) ->
                                captureId=id
                                runCatching { camera.launch(uri) }.onFailure {
                                    graph.photos.delete(id);captureId=null;notice=c.t("Camera unavailable","A kamera nem elérhető")
                                }
                            }.onFailure { notice=c.t("Camera unavailable","A kamera nem elérhető") }
                        },modifier=Modifier.testTag("camera")) { Text(c.t("Camera","Kamera")) }
                        OutlinedButton(enabled=active==null && session!=null,onClick={gallery.launch("image/*")}) { Text(c.t("Photo","Fotó")) }
                    }
                    if(photo!=null) Text(c.t("Photo selected","Fotó kiválasztva"))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        FilterChip(inputKind==InputKind.NAME.name,{inputKind=InputKind.NAME.name},label={Text(c.t("Name","Név"))})
                        FilterChip(inputKind==InputKind.LINK.name,{inputKind=InputKind.LINK.name},label={Text("URL")})
                        if(photo!=null) FilterChip(inputKind==InputKind.PHOTO.name,{inputKind=InputKind.PHOTO.name},label={Text(c.t("Photo","Fotó"))})
                    }
                    if(inputKind!=InputKind.PHOTO.name) OutlinedTextField(name,{name=it},
                        Modifier.fillMaxWidth().testTag("product_input"),label={Text(if(inputKind==InputKind.LINK.name) "https://" else c.t("Brand, product, variant","Márka, termék, változat"))},singleLine=true)
                    Button(onClick=::start,enabled=session!=null && active==null,
                        modifier=Modifier.fillMaxWidth().testTag("start_analysis")) {Text(c.t("Analyze product","Termék vizsgálata"))}
                }
                1 -> {
                    Text(c.t("Reports","Jelentések"),style=MaterialTheme.typography.headlineMedium)
                    if(jobs.isEmpty()) Text(c.t("No reports yet.","Még nincs jelentés."))
                    jobs.forEach { j ->
                        JobCard(j,c){selected=j.id}
                        TextButton(onClick={removeId=j.id;confirmDelete=true}){Text(c.t("Delete report","Jelentés törlése"))}
                    }
                    if(jobs.isNotEmpty()) OutlinedButton(onClick={removeId=null;confirmDelete=true}){Text(c.t("Delete all","Összes törlése"))}
                }
                2 -> {
                    Text(c.t("Settings","Beállítások"),style=MaterialTheme.typography.headlineMedium)
                    Text(c.t("Report language (new analysis)","Jelentés nyelve (új vizsgálat)"))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf("en" to "English","hu" to "Magyar").forEach { (code,label)->
                            FilterChip(language==code,{language=code;graph.settings.edit().putString("language",code).apply()},label={Text(label)})
                        }
                    }
                    Text(c.t("Model","Modell"))
                    session?.allowedModels?.sorted()?.forEach { available ->
                        FilterChip(model==available || (model.isBlank() && session?.allowedModels?.size==1),
                            {model=available;graph.settings.edit().putString("model",model).apply()},label={Text(available)})
                    }
                    Text(c.t("Reports stay on this device. Live analysis sends product inputs and photos to OpenAI.",
                        "A jelentések helyben maradnak. Az éles elemzés a termékadatokat és fotókat az OpenAI-nak továbbítja."))
                    if(account!=null) OutlinedButton(onClick={scope.launch {graph.signOut(account);session=null;selected=null}}){
                        Text(c.t("Sign out","Kijelentkezés"))
                    }
                    Text(c.t("Alternative finder: locked until acceptance of phase 1.","Alternatívakeresés: az első fázis elfogadásáig zárolva."))
                }
            }
        }
    }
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
@Composable private fun JobCard(j:AnalysisJob,c:Copy,onClick:()->Unit) {
    Card(onClick=onClick,modifier=Modifier.fillMaxWidth().testTag("job_"+j.id)) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text((if(j.flagged) "💩 " else "")+(j.product?.let{it.brand+" "+it.name+" "+it.variant}
                ?: if(j.input.kind==InputKind.PHOTO) c.t("Photo","Fotó") else j.input.value),
                style=MaterialTheme.typography.titleMedium)
            Text(c.stage(j.stage))
            if(j.stage in setOf(JobStage.QUEUED,JobStage.IDENTIFYING,JobStage.RESEARCHING)) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("${j.findings.size} / ${j.claims.size}")
        }
    }
}
@Composable private fun Report(j:AnalysisJob,c:Copy,graph:Graph) {
    val scope=rememberCoroutineScope()
    JobCard(j,c){}
    if(j.simulated) Text(c.t("Synthetic report. Never use as purchasing evidence.","Szimulált jelentés. Vásárlási bizonyítékként nem használható."),color=MaterialTheme.colorScheme.error)
    if(j.stage==JobStage.CLARIFICATION) {
        j.candidates.forEach { p -> OutlinedButton(onClick={scope.launch{graph.confirm(j,p)}}){Text(p.brand+" "+p.name+" "+p.variant)} }
        if(j.candidates.isEmpty()) Text(c.t("No verified candidate; cancel and provide more details.","Nincs igazolt jelölt; szakítsd meg és adj pontosabb adatot."))
    }
    if(j.stage in setOf(JobStage.PAUSED_AUTH,JobStage.PAUSED_QUOTA,JobStage.PAUSED_NETWORK,JobStage.FAILED))
        Button(onClick={scope.launch {graph.resume(j)}}){Text(c.t("Retry","Újrapróbálás"))}
    if(!j.terminal) OutlinedButton(onClick={scope.launch {graph.cancel(j)}}){Text(c.t("Cancel analysis","Vizsgálat megszakítása"))}
    Text(c.t("Absence of a flag is not proof of all claims.","A jelzés hiánya nem igazolja az összes állítást."))
    j.findings.forEach { f ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(c.verdict(f.verdict),color=if(f.flagged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                Text(f.claim.original,style=MaterialTheme.typography.titleMedium)
                f.claim.interpretation?.let { Text(c.t("Implied meaning: ","Sugallt jelentés: ")+it) }
                Text(f.decisionReason)
                Text(f.research.rationale)
                Text(f.research.uncertainty)
                Text(c.t("Rule: ","Szabály: ")+f.ruleVersion)
                (f.research.evidence.map{it.source}+f.research.examined).distinctBy{it.citationId}.forEach { s ->
                    HorizontalDivider()
                    Text(s.title,style=MaterialTheme.typography.titleSmall)
                    Text(s.url)
                    Text(s.excerpt)
                    Text(java.time.Instant.ofEpochMilli(s.retrievedAt).toString())
                }
            }
        }
    }
}
