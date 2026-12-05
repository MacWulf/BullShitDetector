package bsd.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import bsd.app.ui.Copy
import bsd.core.*
import kotlinx.coroutines.launch

@Composable internal fun JobCard(j:AnalysisJob,c:Copy,onClick:()->Unit) {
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
@Composable internal fun Report(j:AnalysisJob,c:Copy,graph:Graph) {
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
