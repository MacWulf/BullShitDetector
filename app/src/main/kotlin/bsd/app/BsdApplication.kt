package bsd.app

import android.app.Application
import android.content.Context
import androidx.work.*
import bsd.app.data.*
import bsd.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import java.util.UUID

class BsdApplication : Application() {
    lateinit var graph: Graph
        private set
    override fun onCreate() {
        super.onCreate()
        val diagnostics = DeviceDiagnostics(this)
        Diagnostics.install(diagnostics::record)
        Diagnostics.installModelMessages({ diagnostics.captureMessages },diagnostics::recordModelMessage)
        runCatching { diagnostics.captureUnhandled() }
        Diagnostics.record(DiagnosticEvent.APP_STARTED)
        graph=Graph(this, diagnostics)
        graph.scope.launch {
            try {
                val account=graph.sessions.current()?.accountId ?: return@launch
                graph.store.observe(account).first().filter {
                    // Only interrupted active work is recovered; stopped reports require explicit Retry.
                    it.stage.runsWorker
                }.forEach { graph.enqueue(it) }
            } catch (e: CancellationException) { throw e }
              catch (e: Exception) { Diagnostics.exception(2,e); Diagnostics.record(DiagnosticEvent.STARTUP_FAILED) }
        }
    }
}
class Graph(val context: Context, val diagnostics: DeviceDiagnostics = DeviceDiagnostics(context)) {
    val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private val db=database(context)
    val store=RoomJobStore(db)
    val photos=PhotoStore(context)
    private val providers=BuildProviders(context,photos)
    val sessions: SessionPort=providers.sessions
    internal val research: ResearchPort=providers.research
    val canSignIn get()=providers.canSignIn
    suspend fun beginSignIn(awaitUi: suspend () -> Unit)=providers.beginSignIn(awaitUi)
    suspend fun completeSignIn(intent:android.content.Intent?)=providers.completeSignIn(intent)
    private val work=WorkManager.getInstance(context)
    val settings=context.getSharedPreferences("bsd-settings",Context.MODE_PRIVATE)
    fun analyzer(account:String)=Analyze(store,sessions,research,LocalKnowledge(db.knowledge(),account),DecisionEngine(),System::currentTimeMillis,BuildConfig.CLAIM_CONCURRENCY)
    private fun workName(j:AnalysisJob)="analysis-"+j.accountId+"-"+j.id
    fun enqueue(j:AnalysisJob,afterCurrent:Boolean=false) {
        val request=OneTimeWorkRequestBuilder<AnalysisWorker>()
            .setInputData(workDataOf("account" to j.accountId,"id" to j.id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if(j.simulated) NetworkType.NOT_REQUIRED else NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniqueWork(workName(j),if(afterCurrent) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,request)
        Diagnostics.record(DiagnosticEvent.JOB_QUEUED)
    }
    suspend fun start(input:ProductInput,model:String,language:String):String? {
        val s=sessions.current() ?: return null
        if(!s.planGranted || model !in s.allowedModels || !InputPolicy.valid(input)) return null
        if(input.kind==InputKind.PHOTO && !photos.valid(input.value)) return null
        val j=AnalysisJob(UUID.randomUUID().toString(),s.accountId,input,model,language,System.currentTimeMillis(),simulated=BuildConfig.DEMO)
        if(!store.createIfIdle(j)) return null
        enqueue(j); return j.id
    }
    suspend fun confirm(j:AnalysisJob,product:Product) {
        if(j.stage!=JobStage.CLARIFICATION || !product.valid() || product !in j.candidates) return
        val next=j.copy(product=product,candidates=emptyList(),stage=JobStage.QUEUED,message=null)
        if(store.replace(j,next)) enqueue(next,true)
    }
    suspend fun resume(j:AnalysisJob):Boolean {
        val next=j.retryRequest() ?: return false
        if(!store.replace(j,next)) return false
        enqueue(next,true)
        return true
    }
    suspend fun cancel(j:AnalysisJob) {
        // A worker can persist a finding between the read and the compare-and-set.
        while(true) {
            val current=store.get(j.accountId,j.id) ?: return
            if(current.terminal) return
            if(!store.replace(current,current.copy(stage=JobStage.CANCELLED))) continue
            work.cancelUniqueWork(workName(current))
            Diagnostics.record(DiagnosticEvent.CANCELLED)
            if(current.input.kind==InputKind.PHOTO) photos.delete(current.input.value)
            return
        }
    }
    suspend fun delete(j:AnalysisJob) {
        cancel(j); work.cancelUniqueWork(workName(j))
        store.delete(j.accountId,j.id)
        if(j.input.kind==InputKind.PHOTO) photos.delete(j.input.value)
    }
    suspend fun deleteAll(account:String) {
        store.observe(account).first().forEach { delete(it) }
        db.knowledge().deleteAccount(account)
    }
    suspend fun signOut(account:String) {
        store.observe(account).first().filterNot { it.terminal }.forEach { cancel(it) }
        sessions.signOut()
        runCatching { diagnostics.setCaptureMessages(false); diagnostics.clear() }
        Diagnostics.record(DiagnosticEvent.SIGN_OUT)
    }
}
class AnalysisWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        val account=inputData.getString("account") ?: return Result.failure()
        val id=inputData.getString("id") ?: return Result.failure()
        val graph=(applicationContext as BsdApplication).graph
        Diagnostics.record(DiagnosticEvent.WORK_STARTED, runAttemptCount)
        return try {
            graph.analyzer(account).execute(account,id)
            val job=graph.store.get(account,id) ?: return Result.success()
            if(job.input.kind==InputKind.PHOTO && (job.terminal || job.claims.isNotEmpty())) graph.photos.delete(job.input.value)
            Result.success()
        } catch (e: CancellationException) {
            Diagnostics.record(DiagnosticEvent.WORK_CANCELLED)
            throw e
        } catch (e: Exception) {
            Diagnostics.exception(3,e)
            Diagnostics.record(DiagnosticEvent.WORK_FAILED)
            try {
                graph.store.stopFailedWorker(account,id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (stopFailure: Exception) {
                Diagnostics.exception(3,stopFailure)
            }
            Result.failure()
        }
    }
}
