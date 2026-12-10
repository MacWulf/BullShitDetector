package bsd.app.data

import android.content.Context
import androidx.room.*
import bsd.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName="jobs", primaryKeys=["account","id"])
data class JobRow(val account: String, val id: String, val stage: String, val created: Long, val payload: String)

@Dao
interface Jobs {
    @Query("SELECT * FROM jobs WHERE account = :account ORDER BY created DESC, id") fun watch(account: String): Flow<List<JobRow>>
    @Query("SELECT * FROM jobs WHERE account = :account AND id = :id") suspend fun get(account: String, id: String): JobRow?
    @Query("SELECT * FROM jobs WHERE account = :account AND stage IN (:stages)")
    suspend fun slotRows(account: String, stages: List<String>): List<JobRow>
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insert(row: JobRow)
    @Query("UPDATE jobs SET stage=:stage,payload=:newPayload WHERE account=:account AND id=:id AND payload=:oldPayload")
    suspend fun cas(account: String,id: String,stage: String,oldPayload: String,newPayload: String): Int
    @Query("DELETE FROM jobs WHERE account=:account AND id=:id") suspend fun delete(account: String,id: String)
    @Query("DELETE FROM jobs WHERE account=:account") suspend fun deleteAll(account: String)
}
@Entity(tableName="knowledge",primaryKeys=["account","claimId"])
data class KnowledgeRow(val account: String,val claimId: String,val evidence: String,val citationIds: String,val approvedAt:Long,val approvalRef:String,val ruleVersion:String)
@Dao interface KnowledgeDao {
    @Query("SELECT * FROM knowledge WHERE account=:account AND claimId=:claimId") suspend fun get(account:String,claimId:String): KnowledgeRow?
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun save(row:KnowledgeRow)
    @Query("DELETE FROM knowledge WHERE account=:account AND claimId=:claimId") suspend fun revoke(account:String,claimId:String)
    @Query("DELETE FROM knowledge WHERE account=:account") suspend fun deleteAccount(account:String)
}
@Database(entities=[JobRow::class,KnowledgeRow::class],version=1,exportSchema=true)
abstract class BsdDatabase : RoomDatabase() {
    abstract fun jobs(): Jobs
    abstract fun knowledge(): KnowledgeDao
}
private val codec = Json { encodeDefaults = true; ignoreUnknownKeys = false }
class RoomJobStore(private val db: BsdDatabase) : JobStore {
    private val dao = db.jobs()
    private fun row(j: AnalysisJob) = JobRow(j.accountId,j.id,j.stage.name,j.createdAt,codec.encodeToString(j))
    private fun decode(r: JobRow): AnalysisJob = try {
        codec.decodeFromString<AnalysisJob>(r.payload).also {
            require(it.id == r.id && it.accountId == r.account && it.stage.name == r.stage)
        }.normalizeStoppedIdentification()
    } catch (e: IllegalArgumentException) {
        // Keep the original payload for a compatible app version, but isolate this record.
        Diagnostics.exception(4,e)
        AnalysisJob(r.id,r.account,ProductInput(InputKind.NAME,""),"","en",r.created,
            stage=JobStage.FAILED,message=AnalysisJob.UNREADABLE_REPORT)
    }
    // Called only inside admission transactions. Empty legacy clarification cannot hold the slot,
    // but actual work and a clarification with actionable candidates still block another start.
    private suspend fun hasActive(account: String): Boolean =
        dao.slotRows(account, JobStage.workerNames + JobStage.CLARIFICATION.name)
            .any { decode(it).stage.occupiesAnalysisSlot }
    override fun observe(account: String) = dao.watch(account).map { rows -> rows.map(::decode) }
    override suspend fun get(account: String,id: String) = dao.get(account,id)?.let(::decode)
    override suspend fun createIfIdle(job: AnalysisJob): Boolean = db.withTransaction {
        if (hasActive(job.accountId)) false else { dao.insert(row(job)); true }
    }
    override suspend fun replace(expected: AnalysisJob,next: AnalysisJob): Boolean {
        require(expected.id == next.id && expected.accountId == next.accountId)
        if (expected.isUnreadableReport) return false
        if (expected.terminal && expected != next && expected.retryRequest() != next) return false
        suspend fun swap(): Boolean {
            // Compare the decoded state, then use the exact raw payload for CAS (pre-upgrade JSON
            // will not contain newly added optional fields).
            val current = dao.get(expected.accountId,expected.id) ?: return false
            if (decode(current) != expected) return false
            return dao.cas(expected.accountId,expected.id,next.stage.name,current.payload,row(next).payload)==1
        }
        // Retry and new admission compete in the same Room transaction boundary.
        return if (!expected.stage.occupiesAnalysisSlot && next.stage.occupiesAnalysisSlot) db.withTransaction {
            !hasActive(next.accountId) && swap()
        } else swap()
    }
    override suspend fun delete(account: String,id: String) = dao.delete(account,id)

    suspend fun stopFailedWorker(account: String,id: String) = db.withTransaction {
        val job=get(account,id) ?: return@withTransaction
        if (job.stage.runsWorker) replace(job,job.copy(stage=JobStage.FAILED,message="unexpected_error"))
        Unit
    }
    override suspend fun deleteAll(account: String) = dao.deleteAll(account)
}
class LocalKnowledge(private val dao: KnowledgeDao, private val account: String): KnowledgePort {
    override suspend fun lookup(claim: Claim,at: Long): ResearchResult? {
        val record = dao.get(account,claim.id) ?: return null
        return runCatching {
            if(record.approvedAt<=0 || record.approvedAt>at || record.approvalRef.isBlank() || record.ruleVersion!=DecisionEngine().ruleVersion) return null
            val r = codec.decodeFromString<Research>(record.evidence)
            val ids = codec.decodeFromString<Set<String>>(record.citationIds)
            if (r.evidence.none { EvidencePolicy.applicable(it,claim,at,ids) }) null
            else ResearchResult(r,ids)
        }.getOrNull()
    }
}
// Deliberate approval only; model output never grants its own approval.
class KnowledgeApproval(private val dao:KnowledgeDao,private val account:String,private val engine:DecisionEngine) {
    suspend fun approve(claim:Claim,result:ResearchResult,at:Long,approvalRef:String) {
        require(approvalRef.isNotBlank() && at>0)
        val finding=engine.evaluate(claim,result.research,at,result.verifiedCitationIds)
        require(finding.verdict!=null && finding.research.evidence.isNotEmpty() && !finding.conflict)
        val safe=finding.research.evidence.filter{it.kind!=EvidenceKind.PRICE}
        require(safe.isNotEmpty())
        dao.save(KnowledgeRow(account,claim.id,codec.encodeToString(finding.research.copy(evidence=safe)),
            codec.encodeToString(result.verifiedCitationIds),at,approvalRef,engine.ruleVersion))
    }
    suspend fun revoke(claimId:String)=dao.revoke(account,claimId)
}
fun database(context: Context) = Room.databaseBuilder(context,BsdDatabase::class.java,"bsd-local-v1.db").build()
