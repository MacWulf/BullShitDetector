package bsd.app

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import bsd.core.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Opt-in private emulator measurement. Never persists reports, inputs or credentials. */
class ClaimConcurrencyLiveTest {
    @Test fun liveClaimConcurrency() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(BuildConfig.PLAN_PREVIEW && args.getString("bsdLiveClaimBenchmark") == "true")
        val cap = args.getString("bsdClaimConcurrency")?.toIntOrNull() ?: error("Choose a concurrency")
        require(cap in setOf(1,2,4,8))
        val app = instrumentation.targetContext.applicationContext as BsdApplication
        val graph = app.graph
        val session = withTimeout(20_000) { graph.sessions.current() } ?: error("No active test session")
        val model = "gpt-6-luna"
        check(session.planGranted && model in session.allowedModels) { "Luna not available" }
        val existing = graph.store.observe(session.accountId).first().filterNot { it.terminal }
        val manager = WorkManager.getInstance(app)
        for (job in existing) {
            val info = withContext(Dispatchers.IO) {
                manager.getWorkInfosForUniqueWork("analysis-"+job.accountId+"-"+job.id).get(10,TimeUnit.SECONDS)
            }
            check(info.none { !it.state.isFinished }) { "Existing analysis is still scheduled; never compete with it" }
            check(job.stage !in setOf(JobStage.QUEUED,JobStage.IDENTIFYING,JobStage.RESEARCHING)) { "Existing analysis is active" }
        }
        val source = "https://www.coca-cola.com/gb/en/brands/coca-cola-zero-sugar"
        val product = Product("Coca-Cola","Coca-Cola Zero Sugar","UK original standard formula",provenance=listOf(source))
        val now = System.currentTimeMillis()
        val claims = listOf("Zero grams of sugar per 100 ml", "0.3 kcal per 100 ml",
            "Zero grams of fat per 100 ml", "Zero grams of protein per 100 ml", "Contains caffeine flavouring",
            "Contains phosphoric acid", "Contains aspartame", "Contains a source of phenylalanine").map {
            Claim(product.id,it,null,false,Pillar.UNSUPPORTED_CLAIM,source,now,
                "UK original formula, not flavoured or caffeine-free",it)
        }.sortedBy { it.id }
        val store = FixtureStore(AnalysisJob("bsd-local-benchmark",session.accountId,
            ProductInput(InputKind.NAME,"Coca-Cola Zero Sugar UK"),model,"en",now,product=product,claims=claims))
        val active = AtomicInteger()
        val peak = AtomicInteger()
        val deadline = AtomicInteger()
        val quota = AtomicInteger()
        val requested = AtomicInteger()
        val research = object: ResearchPort by graph.research {
            override suspend fun research(claim:Claim,model:String,context:ResearchContext):ResearchResult {
                requested.incrementAndGet()
                val count = active.incrementAndGet()
                peak.updateAndGet { maxOf(it,count) }
                try { return graph.research.research(claim,model,context) }
                catch (e:ProviderFailure) {
                    if(e.message=="provider_timeout") deadline.incrementAndGet()
                    if(e.kind==FailureKind.QUOTA) quota.incrementAndGet()
                    throw e
                } finally { active.decrementAndGet() }
            }
        }
        withTimeout((8/cap+1)*135_000L) {
            Analyze(store,graph.sessions,research,EmptyKnowledge,DecisionEngine(),System::currentTimeMillis,cap)
                .execute(session.accountId,store.job.id)
        }
        val metrics = "cap=$cap peak=${peak.get()} planned=8 called=${requested.get()} saved=${store.job.findings.size} " +
            "deadlines=${deadline.get()} quota=${quota.get()} stage=${store.job.stage} " +
            "firstMs=${store.firstSavedAt?.minus(now) ?: -1} totalMs=${System.currentTimeMillis()-now}"
        instrumentation.sendStatus(0,Bundle().apply { putString("bsd_claim_matrix",metrics) })
        check(peak.get() in 1..cap && store.job.findings.map { it.claim.id }.let { it==it.sorted() })
    }

    private class FixtureStore(var job:AnalysisJob):JobStore {
        var firstSavedAt:Long? = null
        override fun observe(account:String)=flowOf(listOf(job))
        override suspend fun get(account:String,id:String)=job
        override suspend fun createIfIdle(job:AnalysisJob)=false
        override suspend fun replace(expected:AnalysisJob,next:AnalysisJob):Boolean {
            if(job!=expected) return false
            job=next
            if (next.findings.isNotEmpty() && firstSavedAt==null) firstSavedAt=System.currentTimeMillis()
            return true
        }
        override suspend fun delete(account:String,id:String)=Unit
        override suspend fun deleteAll(account:String)=Unit
    }
}
