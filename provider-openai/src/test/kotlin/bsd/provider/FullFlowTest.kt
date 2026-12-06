package bsd.audit

import bsd.core.*
import bsd.provider.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Test

private val code="fixture"
private val source="https://example.com/fixture"
private val product=Product("Example","Fixture","standard",provenance=listOf(source))
private fun makeClaim(canonical:String)=Claim(product.id,canonical,null,false,Pillar.UNSUPPORTED_CLAIM,source,100,"fixture",canonical)
private val c1=makeClaim("Fixture claim A")
private val c2=makeClaim("Fixture claim B")
private val json=Json { encodeDefaults=true }
private val verified=setOf(RetrievedCitation(source,"Fixture source"))
private fun idBody()=buildJsonObject {
    put("candidates",json.encodeToJsonElement(listOf(product)))
    put("definitive",true)
}.toString()
private fun claimsBody(cs:List<Claim>)=buildJsonObject {
    put("claims",json.encodeToJsonElement(cs))
}.toString()
private fun evidence(c:Claim)=Source(source,"Fixture source",100,SourceKind.INDEPENDENT_TEST,"Fixture excerpt",source).let { s ->
    Evidence(c.id,product.id,s,Direction.SUPPORT,EvidenceKind.PRODUCT_SPEC,true,true,true,true,"fixture","fixture uncertainty")
}
private fun researchBody(c:Claim)=evidence(c).let { e -> json.encodeToString(Research(listOf(e),listOf(e.source),Closure.SUFFICIENT,"fixture reasoning","fixture uncertainty")) }
private class MemoryStore(var job:AnalysisJob):JobStore {
    override fun observe(account:String)=flowOf(listOf(job).filter{it.accountId==account})
    override suspend fun get(account:String,id:String)=job.takeIf{it.accountId==account && it.id==id}
    override suspend fun replace(expected:AnalysisJob,next:AnalysisJob):Boolean { if(job!=expected)return false;job=next;return true }
    override suspend fun createIfIdle(job:AnalysisJob)=false
    override suspend fun delete(account:String,id:String)=Unit
    override suspend fun deleteAll(account:String)=Unit
}
private val active=object:SessionPort {
    override suspend fun current()=Session(code,true,setOf(code))
    override suspend fun signOut()=Unit
}
private class Fake:OfficialResponsesTransport {
    var count=0
    var granted=true
    var photoCalls=0
    val webFlags=mutableListOf<Boolean>()
    private val responses=java.util.ArrayDeque<() -> CompletedResponse>()
    fun response(text:String,citations:Set<RetrievedCitation> = verified, web:Boolean=true) { responses.add { CompletedResponse(text,citations,true,web) } }
    fun failure(kind:FailureKind,reason:String="fixture"){responses.add { throw ProviderFailure(kind,reason) }}
    override suspend fun grant(accountId:String)=if(granted) PlanGrant(code,code,setOf("resource.invoke","chatgpt.tokens.use.direct"),setOf(code)) else null
    override suspend fun complete(accountId:String,model:String,instructions:String,data:String,photoId:String?,web:Boolean):CompletedResponse {
        count++; webFlags.add(web); if(photoId!=null)photoCalls++; return responses.removeFirst().invoke()
    }
}
private fun state(kind:InputKind=InputKind.NAME):MemoryStore {
    val v=when(kind) { InputKind.NAME->"Example Fixture"; InputKind.LINK->source; InputKind.PHOTO->"11111111-2222-4333-8444-555555555555.jpg" }
    return MemoryStore(AnalysisJob(code,code,ProductInput(kind,v),code,"en",100))
}
private suspend fun exec(s:MemoryStore,f:Fake,session:SessionPort=active) {
    Analyze(s,session,OpenAiResearchAdapter(f,{200}),EmptyKnowledge,DecisionEngine(),{200}).execute(code,code)
}
class FullFlowTest {
@Test fun wrappedTimeoutAfterFirstClaimPausesAndResumesSameJob() = runBlocking {
    val s=state()
    val f=Fake()
    val claims=(1..8).map { makeClaim("Fixture claim "+it) }.sortedBy { it.id }
    f.response(idBody())
    f.response(claimsBody(claims))
    f.response(researchBody(claims[0]))
    val failure=classifySdkException(IllegalStateException(java.io.InterruptedIOException("timeout")))
    f.failure(failure.kind,failure.message!!)
    exec(s,f)
    check(s.job.stage==JobStage.PAUSED_NETWORK && s.job.message=="provider_timeout")
    val saved=s.job.findings.single()
    claims.drop(1).forEach { f.response(researchBody(it)) }
    exec(s,f)
    check(s.job.stage==JobStage.COMPLETE && s.job.findings.size==8 && s.job.findings.first()==saved)
    check(f.count==11) // identification, extraction, 8 successful requests, 1 timeout
}
@Test fun transportClassificationDoesNotReuseExceptionText() {
    val socket=classifySdkException(IllegalStateException(java.net.SocketTimeoutException("private text")))
    check(socket.kind==FailureKind.NETWORK && socket.message=="provider_timeout")
    val io=classifySdkException(IllegalStateException(java.net.ConnectException("private text")))
    check(io.kind==FailureKind.NETWORK && io.message=="official_provider_request_failed")
    val badData=classifySdkException(IllegalArgumentException("timeout"))
    check(badData.kind==FailureKind.INVALID_RESPONSE && badData.message=="official_provider_request_failed")
}
@Test fun auditedResponsesToReportMatrix() = runBlocking {
    for(kind in InputKind.entries){
        val s=state(kind);val f=Fake()
        f.response(idBody())
        if(kind==InputKind.PHOTO) {
            f.response(claimsBody(listOf(c1.copy(source="photo:visible"))),emptySet(),web=false)
        } else f.response(claimsBody(listOf(c1)))
        f.response(researchBody(c1))
        exec(s,f)
        check(s.job.stage==JobStage.COMPLETE && s.job.findings.single().verdict==Verdict.SUBSTANTIATED){s.job.toString()}
        check(f.count==3 && f.photoCalls==(if (kind==InputKind.PHOTO) 2 else 0))
        check(f.webFlags==listOf(true,kind!=InputKind.PHOTO,true))
        check(s.job.findings.single().research.evidence.single().source.url==source)
        check(json.decodeFromString<AnalysisJob>(json.encodeToString(s.job))==s.job)
        println("PASS ${kind.name}: identify -> claims -> research -> persisted-model report roundtrip")
    }
    run {
        val s=state(InputKind.PHOTO); val f=Fake()
        f.response(idBody()); f.response(claimsBody(emptyList()),emptySet(),web=false)
        exec(s,f)
        check(f.webFlags==listOf(true,false) && s.job.stage==JobStage.COMPLETE && s.job.message=="no_checkable_claims")
    }
    run {
        val s=state();val f=Fake();f.response(idBody(),emptySet());exec(s,f)
        check(s.job.stage==JobStage.FAILED && s.job.message=="missing_verified_sources" && s.job.findings.isEmpty() && f.count==1)
        println("PASS web without attested citation: dedicated failure, no verdict")
    }
    run {
        val s=state();val f=Fake();f.response("not JSON");exec(s,f)
        check(s.job.stage==JobStage.FAILED && s.job.message=="invalid_structured_output")
        println("PASS invalid structured response: exact independent failure")
    }
    run {
        val s=state();val f=Fake();f.response(idBody(),web=false);exec(s,f)
        check(s.job.stage==JobStage.FAILED && s.job.message=="missing_web_search")
        println("PASS web not observed: no report")
    }
    run {
        val s=state();val f=Fake();f.granted=false;exec(s,f)
        check(s.job.stage==JobStage.PAUSED_AUTH && f.count==0)
        println("PASS missing grant: no AI call")
    }
    run {
        val s=state();val f=Fake();val sorted=listOf(c1,c2).sortedBy{it.id}
        f.response(idBody());f.response(claimsBody(sorted));f.response(researchBody(sorted[0]));f.failure(FailureKind.QUOTA)
        exec(s,f);check(s.job.stage==JobStage.PAUSED_QUOTA && s.job.findings.size==1)
        s.job=s.job.copy(stage=JobStage.QUEUED)
        f.response(researchBody(sorted[1]));exec(s,f)
        check(s.job.stage==JobStage.COMPLETE && s.job.findings.size==2 && f.count==5)
        println("PASS quota after first finding: resume only unfinished work")
    }
    run {
        val s=state();val f=Fake();f.response(idBody());f.response(claimsBody(listOf(c1)));f.response(researchBody(c1),emptySet())
        exec(s,f);check(s.job.stage==JobStage.COMPLETE && s.job.message=="partial" && s.job.findings.single().verdict==null)
        println("PASS missing research citation: partial report, no verdict")
    }
    run {
        val s=state();val f=Fake();val sorted=listOf(c1,c2).sortedBy{it.id}
        f.response(idBody()); f.response(claimsBody(sorted)); f.response("not JSON"); f.response(researchBody(sorted[1]))
        exec(s,f)
        check(s.job.stage==JobStage.COMPLETE && s.job.message=="partial" && s.job.findings.size==2)
        check(s.job.findings[0].verdict==null && s.job.findings[0].decisionReason=="research_response_inconclusive")
        check(s.job.findings[1].verdict==Verdict.SUBSTANTIATED && f.count==4)
        println("PASS malformed evidence for one claim preserves completion and verified verdict for other claims")
    }
    run {
        val s=state();val f=Fake();f.response(idBody());f.response(claimsBody(emptyList()))
        exec(s,f);check(s.job.stage==JobStage.COMPLETE && s.job.message=="no_checkable_claims" && s.job.findings.isEmpty())
        println("PASS no claims: not reported as an unqualified success")
    }
    run {
        val s=state();val f=Fake()
        val disconnected=object:SessionPort {
            override suspend fun current():Session? = throw ProviderFailure(FailureKind.NETWORK,"fixture_offline")
            override suspend fun signOut()=Unit
        }
        exec(s,f,disconnected); check(s.job.stage==JobStage.PAUSED_NETWORK && f.count==0)
        s.job=s.job.copy(stage=JobStage.QUEUED)
        f.response(idBody());f.response(claimsBody(listOf(c1)));f.response(researchBody(c1))
        exec(s,f);check(s.job.stage==JobStage.COMPLETE && s.job.findings.single().verdict==Verdict.SUBSTANTIATED)
        println("PASS network lost during session validation: pause, no inference, resume after recovery")
    }
    run {
        val s=state();s.job=s.job.copy(stage=JobStage.CANCELLED)
        val f=Fake();exec(s,f)
        check(s.job.stage==JobStage.CANCELLED && f.count==0)
        println("PASS cancelled state is never re-executed")
    }
}
}
