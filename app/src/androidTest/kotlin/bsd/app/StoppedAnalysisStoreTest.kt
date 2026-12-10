package bsd.app

import androidx.room.Room
import kotlinx.coroutines.flow.first
import androidx.test.platform.app.InstrumentationRegistry
import bsd.app.data.BsdDatabase
import bsd.app.data.RoomJobStore
import bsd.app.data.JobRow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import bsd.core.*
import kotlinx.coroutines.*
import org.junit.Test

class StoppedAnalysisStoreTest {
    private fun job(id: String, stage: JobStage = JobStage.QUEUED, account: String = "fixture") =
        AnalysisJob(id, account, ProductInput(InputKind.NAME, "Fixture product"), "fixture-v1", "en", 1, stage)

    @Test fun allStoppedStagesReleaseTheSlotButDoNotLoseTheirRecord() = runBlocking {
        for (stage in JobStage.entries.filter { it.canRetry }) {
            withStore { store ->
                val old = job("old", stage).copy(message = "provider_timeout")
                val fresh = job("fresh")
                val resumed = old.copy(stage = JobStage.QUEUED, message = null)
                check(store.createIfIdle(old))
                check(store.createIfIdle(fresh))
                check(store.createIfIdle(job("other", account = "other")))
                check(!store.replace(old, resumed))
                check(store.get(old.accountId, old.id) == old)
                check(store.replace(fresh, fresh.copy(stage = JobStage.COMPLETE)))
                check(store.replace(old, resumed))
                check(!store.createIfIdle(job("third")))
            }
        }
        Unit
    }

    @Test fun simultaneousNewAndRetryHaveExactlyOneWinner() = runBlocking {
        withStore { store ->
            val old = job("stopped", JobStage.PAUSED_NETWORK)
            check(store.createIfIdle(old))
            val go = CompletableDeferred<Unit>()
            val start = async(Dispatchers.IO) { go.await(); store.createIfIdle(job("fresh")) }
            val retry = async(Dispatchers.IO) { go.await(); store.replace(old, old.copy(stage = JobStage.QUEUED)) }
            go.complete(Unit)
            check(start.await() xor retry.await())
        }
        Unit
    }

    @Test fun demoCanStartNewProductAndRetryOnlyMissingClaimsWithoutCancel() = runBlocking {
        org.junit.Assume.assumeTrue(BuildConfig.DEMO)
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as BsdApplication
        val graph = app.graph
        val session = requireNotNull(graph.sessions.current())
        val account = session.accountId
        val model = "fixture-v1"
        val id = "bsd55-" + java.util.UUID.randomUUID()
        val input = ProductInput(InputKind.NAME, "BSD55 synthetic retry")
        val context = ResearchContext(account, id, "en")
        val product = graph.research.identify(input, model, context).candidates.single()
        val claims = graph.research.claims(product, input, model, context)
        val saved = Finding(claims.first(), Verdict.SUBSTANTIATED,
            Research(emptyList(), emptyList(), Closure.OPEN, "", ""), "fixture-retained", 1,
            decisionReason = "fixture-kept")
        val stopped = AnalysisJob(id, account, input, model, "en", System.currentTimeMillis(),
            JobStage.PAUSED_NETWORK, product, claims, listOf(saved), message = "provider_timeout", simulated = true)
        var newId: String? = null
        check(graph.store.createIfIdle(stopped))
        try {
            val actualNewId = requireNotNull(graph.start(ProductInput(InputKind.LINK,
                "https://example.org/bsd55-synthetic-product"), model, "en"))
            newId = actualNewId
            check(!graph.resume(stopped))
            val fresh = awaitDone(graph, account, actualNewId)
            check(fresh.findings.size == 3)
            check(graph.store.get(account, id) == stopped)
            check(graph.resume(stopped))
            val finished = awaitDone(graph, account, id)
            check(finished.findings.size == claims.size)
            check(finished.findings.single { it.claim.id == saved.claim.id } == saved)
        } finally {
            listOfNotNull(newId, id).forEach { key ->
                graph.store.get(account, key)?.let { graph.delete(it) }
            }
        }
        Unit
    }

    @Test fun legacyPartialJsonCanRetryWithAtomicAdmission() = runBlocking {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,BsdDatabase::class.java).build()
        try {
            val store=RoomJobStore(db)
            val claim=Claim("product","Claim",null,false,Pillar.UNSUPPORTED_CLAIM,"fixture",1,"scope","claim")
            val finding=Finding(claim,null,Research(emptyList(),emptyList(),Closure.OPEN,"",""),
                "old",2,decisionReason="research_response_inconclusive")
            val partial=job("legacy",JobStage.COMPLETE).copy(claims=listOf(claim),findings=listOf(finding),message="partial")
            val oldJson=Json { encodeDefaults=true }.encodeToString(partial).replace(",\"observations\":[]","")
            check("observations" !in oldJson)
            db.jobs().insert(JobRow(partial.accountId,partial.id,partial.stage.name,partial.createdAt,oldJson))
            val resumed=requireNotNull(partial.retryRequest())
            val fresh=job("blocking")
            check(store.createIfIdle(fresh))
            check(!store.replace(partial,resumed))
            check(store.replace(fresh,fresh.copy(stage=JobStage.COMPLETE)))
            check(store.replace(partial,resumed))
            check(store.get(partial.accountId,partial.id)==resumed)
            check(!store.replace(partial,resumed))
        } finally { db.close() }
        Unit
    }

    @Test fun legacyEmptyClarificationReleasesSlotButActionableClarificationDoesNot() = runBlocking {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,BsdDatabase::class.java).build()
        try {
            val store=RoomJobStore(db)
            val legacy=job("legacy-article",JobStage.CLARIFICATION).copy(message="confirm_product")
            val payload=Json { encodeDefaults=true }.encodeToString(legacy)
            db.jobs().insert(JobRow(legacy.accountId,legacy.id,legacy.stage.name,legacy.createdAt,payload))
            val recovered=store.observe(legacy.accountId).first().single()
            check(recovered.stage==JobStage.NO_PRODUCT && recovered.terminal && !recovered.canRetry)
            val fresh=job("fresh-after-article")
            check(store.createIfIdle(fresh))
            check(!store.createIfIdle(job("concurrent")))
            val awaiting=fresh.copy(stage=JobStage.CLARIFICATION,candidates=listOf(
                Product("Fixture","Product","Standard",provenance=listOf("https://example.org/product"))))
            check(store.replace(fresh,awaiting))
            check(!store.createIfIdle(job("concurrent")))
            check(store.replace(awaiting,awaiting.copy(stage=JobStage.COMPLETE,candidates=emptyList())))
            check(store.createIfIdle(job("next")))
        } finally { db.close() }
        Unit
    }

    @Test fun unreadableRowsAreIsolatedRetainedAndDeletable() = runBlocking {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val db=Room.inMemoryDatabaseBuilder(ctx,BsdDatabase::class.java).build()
        try {
            val store=RoomJobStore(db)
            val corrupt=JobRow("fixture","broken",JobStage.QUEUED.name,2,"{")
            val future=JobRow("fixture","future",JobStage.CLARIFICATION.name,3,
                Json.encodeToString(job("future",JobStage.CLARIFICATION)).replace("CLARIFICATION","FUTURE_STAGE"))
            db.jobs().insert(corrupt)
            db.jobs().insert(future)
            val history=store.observe("fixture").first()
            check(history.size==2 && history.all { it.isUnreadableReport && it.terminal && !it.canRetry })
            check(history.none { it.stage.occupiesAnalysisSlot || it.stage.runsWorker })
            check(store.createIfIdle(job("new")))
            check(!store.createIfIdle(job("second")))
            check(store.observe("fixture").first().size==3)
            check(db.jobs().get("fixture","broken")==corrupt)
            check(db.jobs().get("fixture","future")==future)
            store.delete("fixture","broken")
            check(store.get("fixture","broken")==null)
        } finally { db.close() }
        Unit
    }

    @Test fun failedWorkerStopsOnlyItsRunnableJobAndKeepsFindings() = runBlocking {
        withStore { store ->
            val claim=Claim("product","Claim",null,false,Pillar.UNSUPPORTED_CLAIM,"fixture",1,"scope","claim")
            val finding=Finding(claim,null,Research(emptyList(),emptyList(),Closure.OPEN,"",""),"saved",2,
                decisionReason="research_response_inconclusive")
            val old=job("interrupted",JobStage.RESEARCHING).copy(claims=listOf(claim),findings=listOf(finding))
            check(store.createIfIdle(old))
            store.stopFailedWorker("other",old.id)
            check(store.get(old.accountId,old.id)==old)
            store.stopFailedWorker(old.accountId,old.id)
            val stopped=requireNotNull(store.get(old.accountId,old.id))
            check(stopped.stage==JobStage.FAILED && stopped.canRetry && stopped.findings==old.findings)
            check(store.createIfIdle(job("new")))
            check(!store.replace(stopped,requireNotNull(stopped.retryRequest())))
            val cancelled=job("cancelled",JobStage.CANCELLED,account="other")
            check(store.createIfIdle(cancelled))
            store.stopFailedWorker(cancelled.accountId,cancelled.id)
            check(store.get(cancelled.accountId,cancelled.id)==cancelled)
        }
        Unit
    }

    private suspend fun withStore(run: suspend (RoomJobStore) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, BsdDatabase::class.java).build()
        try { run(RoomJobStore(db)) } finally { db.close() }
    }

    private suspend fun awaitDone(graph: Graph, account: String, id: String): AnalysisJob = withTimeout(20_000) {
        graph.store.observe(account).first { jobs ->
            jobs.any { it.id == id && !it.stage.runsWorker }
        }.single { it.id == id }.also { check(it.stage == JobStage.COMPLETE) }
    }
}
