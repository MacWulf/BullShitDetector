package bsd.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import bsd.app.ui.Copy
import bsd.app.ui.ReportCompletion
import bsd.core.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun productTitle(j:AnalysisJob,c:Copy):String =
    if(j.photoOnly) c.t("Unidentified product photo","Azonosítatlan termékfotó")
    else j.product?.let { p ->
    val name=p.name.trim()
    val brand=p.brand.trim().takeUnless { name.equals(it,true) || name.startsWith("$it ",true) }
    listOfNotNull(brand,name,p.variant.trim()).filter { it.isNotBlank() }.joinToString(" ")
} ?: when {
    j.isUnreadableReport -> c.t("Unreadable report","Nem olvasható jelentés")
    j.input.kind==InputKind.PHOTO -> c.t("Photo","Fotó")
    else -> j.input.value
}

@Composable private fun ProductVerdictSummary(j: AnalysisJob, c: Copy) {
    val summary = remember(j.findings) { c.verdictSummary(j.findings) } ?: return
    StatusBadge(summary, Color(0xFF475D76))
}

@Composable private fun JobStatus(j:AnalysisJob,c:Copy) {
    val tint=when(c.reportCompletion(j)) {
        ReportCompletion.PARTIAL, ReportCompletion.NO_CLAIMS -> Color(0xFF79500E)
        ReportCompletion.READY -> Color(0xFF23643D)
        null -> if(j.stage==JobStage.FAILED) MaterialTheme.colorScheme.error else Color(0xFF475D76)
    }
    StatusBadge(c.jobStatus(j),tint)
}

@Composable internal fun JobCard(j:AnalysisJob,c:Copy,onDelete:(()->Unit)?=null,onClick:()->Unit) {
    OutlinedCard(onClick=onClick,modifier=Modifier.fillMaxWidth().testTag("job_"+j.id),
        colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface),
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            if(onDelete==null) {
                Text(productTitle(j,c),style=MaterialTheme.typography.titleMedium)
            } else {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(productTitle(j,c),modifier=Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    IconButton(onClick=onDelete,modifier=Modifier.size(48.dp).testTag("delete_job_"+j.id)) {
                        Icon(painterResource(R.drawable.ic_delete_report),
                            contentDescription=c.t("Delete report","Jelentés törlése"),
                            modifier=Modifier.size(22.dp),
                            tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            ProductVerdictSummary(j,c)
            JobStatus(j,c)
            if(j.photoOnly) StatusBadge(c.t("Photo only","Csak fotó alapján"), Color(0xFF475D76))
            if(j.stage in setOf(JobStage.QUEUED,JobStage.IDENTIFYING,JobStage.RESEARCHING)) LinearProgressIndicator(Modifier.fillMaxWidth())
            c.progress(j)?.let { Text(it,style=MaterialTheme.typography.bodySmall) }
        }
    }
}
@Composable internal fun Report(j:AnalysisJob,c:Copy,graph:Graph,fromHistory:Boolean,retryAvailable:Boolean,onRecheck:(()->Unit)?,onNewAnalysis:(()->Unit)?=null,showCancel:Boolean=true) {
    val scope=rememberCoroutineScope()
    var retryBusy by remember(j.id) { mutableStateOf(false) }
    var retryRejected by remember(j.id) { mutableStateOf(false) }
    var selectedClaim by remember(j.id) { mutableStateOf<Finding?>(null) }
    var selectedSource by remember(j.id) { mutableStateOf<Source?>(null) }
    if(fromHistory && j.stage==JobStage.COMPLETE) {
        Text(c.t("Saved report · not a fresh check","Mentett jelentés · nem friss ellenőrzés"),
            style=MaterialTheme.typography.labelLarge)
    }
    OutlinedCard(
        modifier=Modifier.fillMaxWidth(),
        colors=CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface),
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text(productTitle(j,c),style=MaterialTheme.typography.headlineSmall)
            ProductVerdictSummary(j,c)
            JobStatus(j,c)
            if(j.photoOnly) StatusBadge(c.t("Photo only","Csak fotó alapján"), Color(0xFF475D76))
            c.problem(j)?.let { Text(it,style=MaterialTheme.typography.bodyMedium) }
            c.progress(j)?.let { Text(it,style=MaterialTheme.typography.labelLarge) }
            if(j.stage in setOf(JobStage.QUEUED,JobStage.IDENTIFYING,JobStage.RESEARCHING)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
    if(j.photoOnly) Text(c.t("No matching product was verified online. Only legible text from the photo was checked.",
        "Nem találtunk ellenőrizhető online termékegyezést. Csak a fotón olvasható állításokat értékeltük."))
    if(j.simulated) Text(c.t("Synthetic report. Never use as purchasing evidence.","Szimulált jelentés. Vásárlási bizonyítékként nem használható."),color=MaterialTheme.colorScheme.error)
    if(j.stage==JobStage.CLARIFICATION) {
        j.candidates.forEach { p -> OutlinedButton(onClick={scope.launch{graph.confirm(j,p)}}){Text(p.brand+" "+p.name+" "+p.variant)} }
    }
    if(j.canRetry) {
        Button(enabled=retryAvailable && !retryBusy,modifier=Modifier.testTag("retry_analysis"),onClick={
            retryBusy=true
            retryRejected=false
            scope.launch {
                try { retryRejected=!graph.resume(j) }
                catch(e:CancellationException) { throw e }
                catch(_:Exception) {
                    Diagnostics.record(DiagnosticEvent.UNEXPECTED_FAILURE)
                    retryRejected=true
                }
                finally { retryBusy=false }
            }
        }) { Text(c.t("Retry","Újrapróbálás")) }
        if(!retryAvailable) Text(c.t("Retry is available after the active analysis finishes.",
            "Az aktív vizsgálat befejezése után próbálhatod újra."))
        else if(retryRejected) Text(c.t("Could not resume. Check the current analysis status.",
            "Nem indult újra. Ellenőrizd a vizsgálat állapotát."))
    }
    if(showCancel && j.stage.occupiesAnalysisSlot) OutlinedButton(onClick={scope.launch {graph.cancel(j)}}){
        Text(c.t("Cancel analysis","Vizsgálat megszakítása"))
    }
    if (j.stage==JobStage.NO_PRODUCT) {
        if(onNewAnalysis!=null) Button(onClick=onNewAnalysis,modifier=Modifier.testTag("new_analysis_after_no_product")) {
            Text(c.t("Start a new analysis","Új vizsgálat indítása"))
        }
        return
    }
    Text(c.t("Absence of a flag is not proof of all claims.","A jelzés hiánya nem igazolja az összes állítást."))
    ClaimCards(j,c) { selectedClaim=it }
    if(onRecheck!=null) FilledTonalButton(onClick=onRecheck,modifier=Modifier.fillMaxWidth()) {
        Text(c.t("Check again","Új ellenőrzés"))
    }
    val finding=selectedClaim
    val source=selectedSource
    if(finding!=null && source!=null) {
        val evidence=finding.research.evidence.filter{it.source.citationId==source.citationId}
        DetailDialog(c.t("Source details","Forrás részletei"),c,{selectedSource=null}) {
            if(j.simulated) Text(c.t("Synthetic source","Szintetikus forrás"),color=MaterialTheme.colorScheme.error)
            Text(if(source.url==PHOTO_VISIBLE_SOURCE) c.t("Product photo","Termékfotó") else source.title,
                style=MaterialTheme.typography.titleMedium)
            if(!j.simulated && source.url!=PHOTO_VISIBLE_SOURCE) Text(source.url)
            Text(source.excerpt)
            if(!j.simulated) Text(java.time.Instant.ofEpochMilli(source.retrievedAt).toString())
            evidence.forEach { item ->
                Text(if(item.independent) c.t("Independent","Független") else c.t("Not independent","Nem független"))
                Text(if(item.applicable) c.t("Applies to this product","Erre a termékre alkalmazható") else c.t("Does not apply to this product","Erre a termékre nem alkalmazható"))
                if(item.conditions.isNotBlank()) Text(item.conditions)
                if(item.uncertainty.isNotBlank()) Text(item.uncertainty)
            }
            if(evidence.isEmpty()) Text(c.t("Examined source; not used as evidence.","Átnézett forrás; nem szolgált bizonyítékként."))
        }
    } else if(finding!=null) {
        val sources=(finding.research.evidence.map{it.source}+finding.research.examined).distinctBy{it.citationId}
        DetailDialog(c.t("Claim details","Állítás részletei"),c,{selectedClaim=null}) {
            VerdictBadge(finding,c)
            Text(finding.claim.original,style=MaterialTheme.typography.titleMedium)
            finding.claim.interpretation?.let { Text(c.t("Implied meaning: ","Sugallt jelentés: ")+it) }
            Text(c.t("Explanation","Indoklás"),style=MaterialTheme.typography.titleSmall)
            Text(c.primaryExplanation(finding))
            if(finding.resolved) finding.research.observations.filter { it.issue != finding.primaryIssue }.forEach { note ->
                Text(c.issueLabel(note.issue) + ": " + note.explanation)
            }
            if(finding.research.rationale.isNotBlank()) Text(finding.research.rationale)
            if(finding.research.uncertainty.isNotBlank() && finding.research.uncertainty!="research_response_inconclusive") {
                Text(c.t("Applicability and uncertainty","Alkalmazhatóság és bizonytalanság"),style=MaterialTheme.typography.titleSmall)
                Text(finding.research.uncertainty)
            }
            Text(c.t("Rule: ","Szabály: ")+finding.ruleVersion)
            Text(c.t("Sources","Források"),style=MaterialTheme.typography.titleSmall)
            if(sources.isEmpty()) Text(c.t("No source recorded for this claim.","Ehhez az állításhoz nincs rögzített forrás."))
            sources.forEach { item ->
                OutlinedButton(onClick={selectedSource=item},modifier=Modifier.fillMaxWidth()) {
                    Text(if(item.url==PHOTO_VISIBLE_SOURCE) c.t("Product photo","Termékfotó") else item.title)
                }
            }
        }
    }
}

/** Render the durable extraction list, then update cards in place as findings arrive. */
@Composable internal fun ClaimCards(job: AnalysisJob, c: Copy, onFinding: (Finding) -> Unit) {
    val findings = remember(job.findings) { job.findings.associateBy { it.claim.id } }
    val claims = remember(job.claims, findings) {
        // Keep evidence from old snapshots even if their extracted lists are incomplete.
        (job.claims + findings.values.map { it.claim }).distinctBy { it.id }.sortedBy { it.id }
    }
    if(claims.isEmpty()) return
    Text(c.t("Claims","Állítások"),style=MaterialTheme.typography.titleLarge)
    val researching = job.stage == JobStage.RESEARCHING
    val rotation = if(researching && claims.any { findings[it.id]?.resolved != true }) {
        rememberInfiniteTransition(label="claim progress").animateFloat(
            initialValue=0f,targetValue=360f,
            animationSpec=infiniteRepeatable(tween(1600,easing=LinearEasing)),label="gear rotation")
    } else null
    for(claim in claims) key(claim.id) {
        val finding = findings[claim.id]
        val modifier = Modifier.fillMaxWidth().testTag("claim_"+claim.id)
        val border = BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)
        val colors = CardDefaults.outlinedCardColors(containerColor=MaterialTheme.colorScheme.surface)
        if(finding == null || (!finding.resolved && job.stage.runsWorker)) {
            OutlinedCard(modifier=modifier,colors=colors,border=border) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(rotation != null) {
                        val tint = MaterialTheme.colorScheme.primary
                        Surface(color=tint.copy(alpha=0.1f),contentColor=tint,shape=MaterialTheme.shapes.small) {
                            Row(Modifier.padding(horizontal=10.dp,vertical=5.dp),
                                verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                                Icon(painterResource(R.drawable.ic_claim_gear),contentDescription=null,
                                    modifier=Modifier.size(18.dp).testTag("claim_gear_"+claim.id)
                                        .graphicsLayer { rotationZ=rotation.value })
                                Text(c.t("Verification in progress","Ellenőrzés folyamatban"),
                                    style=MaterialTheme.typography.labelLarge)
                            }
                        }
                    } else {
                        val label = if(job.stage.runsWorker) c.t("Waiting to be checked","Ellenőrzésre vár")
                            else c.t("Not checked","Nem lett ellenőrizve")
                        StatusBadge(label,Color(0xFF475D76))
                    }
                    Text(claim.original,style=MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            OutlinedCard(onClick={onFinding(finding)},modifier=modifier,colors=colors,border=border) {
                Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    VerdictBadge(finding,c)
                    Text(claim.original,style=MaterialTheme.typography.titleMedium)
                    Text(c.primaryExplanation(finding),style=MaterialTheme.typography.bodyMedium)
                    Text(c.t("Claim details","Állítás részletei"),color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable private fun DetailDialog(title:String,c:Copy,onClose:()->Unit,content:@Composable ColumnScope.()->Unit) {
    AlertDialog(onDismissRequest=onClose,title={Text(title)},
        text={Column(Modifier.heightIn(max=370.dp).verticalScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(10.dp),content=content)},
        confirmButton={TextButton(onClick=onClose){Text(c.t("Back","Vissza"))}})
}

@Composable private fun VerdictBadge(finding:Finding,c:Copy) {
    val tint=when(finding.verdict) {
        Verdict.SUBSTANTIATED -> Color(0xFF23643D)
        Verdict.MISLEADING -> Color(0xFF79500E)
        Verdict.CONTRADICTED,Verdict.UNSUBSTANTIATED -> Color(0xFF993F30)
        Verdict.UNVERIFIABLE,null -> Color(0xFF475D76)
    }
    StatusBadge(c.claimBadge(finding),tint)
}

@Composable private fun StatusBadge(label:String,tint:Color) {
    Surface(color=tint.copy(alpha=0.1f),contentColor=tint,shape=MaterialTheme.shapes.small) {
        Text(label,Modifier.padding(horizontal=10.dp,vertical=5.dp),style=MaterialTheme.typography.labelLarge)
    }
}
