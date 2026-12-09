package bsd.audit

import bsd.core.*
import bsd.provider.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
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
private fun researchBody(c:Claim,category: ClaimAssessment=ClaimAssessment.TRUE)=evidence(c).let { e ->
    json.encodeToString(ClaimResearchReply(category,"fixture reasoning","fixture uncertainty",listOf(e),listOf(e.source)))
}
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
    val sentInstructions=mutableListOf<String>()
    private val responses=java.util.ArrayDeque<() -> CompletedResponse>()
    fun response(text:String,citations:Set<RetrievedCitation> = verified, web:Boolean=true) { responses.add { CompletedResponse(text,citations,true,web) } }
    fun failure(kind:FailureKind,reason:String="fixture"){responses.add { throw ProviderFailure(kind,reason) }}
    override suspend fun grant(accountId:String)=if(granted) PlanGrant(code,code,setOf("resource.invoke","chatgpt.tokens.use.direct"),setOf(code)) else null
    override suspend fun complete(accountId:String,model:String,instructions:String,data:String,photoId:String?,web:Boolean):CompletedResponse {
        count++; webFlags.add(web); sentInstructions.add(instructions); if(photoId!=null)photoCalls++; return responses.removeFirst().invoke()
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
private suspend fun runEvidenceCase(
    label: String, kind: SourceKind, excerpt: String, assessment: ClaimAssessment,
    expected: Verdict?, attested: Boolean = true, applicable: Boolean = true, timeout: Boolean = false,
    conditions: String = "fixture", evidenceConditions: String = conditions,
    evidenceKind: EvidenceKind = EvidenceKind.PRODUCT_SPEC, reviewBy: Long? = null,
    direction: Direction = Direction.SUPPORT,
    evidenceExtra: Map<String, JsonElement> = emptyMap(), replyExtra: Map<String, JsonElement> = emptyMap(),
) {
    val c = makeClaim(label).copy(conditions=conditions)
    val rawEvidence = evidence(c).let {
        it.copy(source=it.source.copy(kind=kind,excerpt=excerpt),kind=evidenceKind,reviewBy=reviewBy,
            direction=direction,independent=kind in setOf(SourceKind.INDEPENDENT_TEST,SourceKind.INDEPENDENT_STUDY,SourceKind.STANDARD,SourceKind.REGULATOR),
            applicable=applicable,conditions=evidenceConditions)
    }
    val f=Fake()
    f.response(idBody())
    f.response(claimsBody(listOf(c)))
    if(timeout) {
        f.failure(FailureKind.NETWORK,"provider_timeout")
    } else {
        val response=json.encodeToJsonElement(ClaimResearchReply(assessment,"Research rationale","",listOf(rawEvidence),listOf(rawEvidence.source))).jsonObject
        val body=JsonObject(response + replyExtra + ("evidence" to JsonArray(listOf(
            JsonObject(json.encodeToJsonElement(rawEvidence).jsonObject + evidenceExtra)))))
        f.response(body.toString(),if(attested) verified else emptySet())
    }
    val s=state(InputKind.LINK)
    exec(s,f)
    check(f.count==3) { "$label: expected exactly three mocked requests" }
    if(timeout) {
        check(s.job.stage==JobStage.PAUSED_NETWORK && s.job.findings.isEmpty()) { label }
    } else {
        val finding=s.job.findings.single()
        check(s.job.stage==JobStage.COMPLETE && finding.claim.original==label) { label }
        check(finding.verdict==expected) { "$label: expected $expected, got ${finding.verdict}" }
        check(json.decodeFromString<AnalysisJob>(json.encodeToString(s.job))==s.job) { label }
    }
    println("PASS: $label -> ${expected ?: "retryable timeout"}")
}

@Test fun withoutBlanketSourceFilterFiveFullMockedAnalyses() = runBlocking {
    runEvidenceCase("Nutrition panel: 0 g sugars per 100 g",SourceKind.MANUFACTURER,
        "Sugars: 0 g per 100 g",ClaimAssessment.TRUE,Verdict.SUBSTANTIATED)
    runEvidenceCase("Device dimensions quoted from manual",SourceKind.MANUFACTURER,
        "Device width: 18 cm",ClaimAssessment.TRUE,Verdict.SUBSTANTIATED)
    runEvidenceCase("Advertised health effect without support",SourceKind.MANUFACTURER,
        "Advertiser repeats the claimed effect",ClaimAssessment.NO_EVIDENCE,Verdict.UNSUBSTANTIATED)
    runEvidenceCase("Citation not returned by search",SourceKind.INDEPENDENT_TEST,
        "Measured performance",ClaimAssessment.TRUE,Verdict.UNSUBSTANTIATED,attested=false)
    runEvidenceCase("Research times out",SourceKind.MANUFACTURER,
        "Unused",ClaimAssessment.TRUE,null,timeout=true)
}
@Test fun fullTraceShowsWireRowsAndAllFailedChecksWithoutSensitiveValues() = runBlocking {
    val clock={200L}
    var persisted=""
    val journal=DiagnosticJournal(clock,{persisted},{persisted=it})
    Diagnostics.install { event,a,b,c ->
        journal.append(event,true,a,b,c,Diagnostics.runNumber(),Diagnostics.claimNumber())
    }
    try {
        runEvidenceCase("sensitive-title-17062",SourceKind.MANUFACTURER,"private-excerpt-8293",
            ClaimAssessment.TRUE,Verdict.UNSUBSTANTIATED,evidenceConditions="",
            evidenceExtra=mapOf("qualityAdequate" to JsonPrimitive("bad-private-value")))
        val report=journal.snapshot()
        val checks=(1 shl EvidenceCheck.CONDITIONS.bit) or (1 shl EvidenceCheck.QUALITY.bit)
        check(report.contains("|EVIDENCE_POLICY|1|$checks|0|"))
        check(report.contains("|EVIDENCE_ATTESTATION|1|1|1|"))
        check(report.contains("|CLAIM_DECISION|1|3|1|"))
        check(report.contains("|DECISION_PATH|11|3|0|"))
        check(listOf("sensitive-title","private-excerpt","bad-private-value","example.com").none(report::contains))
    } finally { Diagnostics.install { _,_,_,_ -> } }
}
@Test fun dropsUnknownFieldsAcrossEveryStageAndCapturesMessagesWithCorrelation() = runBlocking {
    val f=Fake()
    fun extras(value: JsonObject):JsonObject = JsonObject(value + ("modelSurprise" to JsonPrimitive("unused")))
    val id=json.parseToJsonElement(idBody()).jsonObject
    f.response(extras(JsonObject(id + ("candidates" to JsonArray(id.getValue("candidates").jsonArray.map { extras(it.jsonObject) })))).toString())
    val claims=json.parseToJsonElement(claimsBody(listOf(c1))).jsonObject
    f.response(extras(JsonObject(claims + ("claims" to JsonArray(claims.getValue("claims").jsonArray.map { extras(it.jsonObject) })))).toString())
    val research=json.parseToJsonElement(researchBody(c1)).jsonObject
    val row=research.getValue("evidence").jsonArray.single().jsonObject
    f.response(extras(JsonObject(research + ("evidence" to JsonArray(listOf(
        extras(JsonObject(row + ("source" to extras(row.getValue("source").jsonObject))))))))).toString())
    val messages=java.util.concurrent.ConcurrentLinkedQueue<Triple<Int,ModelMessageKind,Int>>()
    val filters=java.util.concurrent.ConcurrentLinkedQueue<Pair<Int,Int>>()
    Diagnostics.install { event,a,b,_ -> if(event==DiagnosticEvent.STRUCTURED_REPLY_FILTERED) filters.add(a to b) }
    Diagnostics.installModelMessages { stage,kind,text ->
        check(text.isNotBlank())
        messages.add(Triple(stage,kind,Diagnostics.runNumber()))
    }
    try {
        val s=state()
        exec(s,f)
        check(s.job.stage==JobStage.COMPLETE && s.job.findings.single().verdict==Verdict.SUBSTANTIATED)
        check(filters.map { it.first }==listOf(1,2,3) && filters.all { it.second>=2 })
        check(messages.size==12)
        check((1..3).all { stage -> messages.filter { it.first==stage }.map { it.second }.toSet() == ModelMessageKind.entries.toSet() })
        check(messages.map{it.third}.distinct().single()>0)
    } finally { Diagnostics.install { _,_,_,_ -> }; Diagnostics.installModelMessages { _,_,_ -> } }
}

@Test fun linkWithNoVerifiedProductStopsWithoutClaimsOrRetry() = runBlocking {
    val f=Fake()
    f.response("""{"candidates":[],"definitive":false}""")
    val s=state(InputKind.LINK)
    exec(s,f)
    check(f.count==1 && "passing mention" in f.sentInstructions.single())
    check(s.job.stage==JobStage.NO_PRODUCT && s.job.terminal && !s.job.stage.occupiesAnalysisSlot)
    check(s.job.retryRequest()==null && s.job.claims.isEmpty() && s.job.findings.isEmpty())
}

@Test fun actualProductCandidateStillWaitsForConfirmation() = runBlocking {
    val f=Fake()
    f.response(idBody().replace("\"definitive\":true","\"definitive\":false"))
    val s=state(InputKind.LINK)
    exec(s,f)
    check(f.count==1 && s.job.stage==JobStage.CLARIFICATION && s.job.stage.occupiesAnalysisSlot)
    check(s.job.candidates.single()==product)
}
@Test fun unknownFieldsCannotReplaceRequiredFieldsOrAttestAnInventedSource() = runBlocking {
    suspend fun failAt(reply:String, extraction:Boolean) {
        val f=Fake()
        if(extraction) f.response(idBody())
        f.response(reply)
        val s=state()
        exec(s,f)
        check(s.job.stage==JobStage.FAILED && s.job.findings.isEmpty())
    }
    failAt("""{"definitive":true,"otherCandidates":[]}""",false)
    failAt("""{"claimsTypo":[],"ignored":"still not claims"}""",true)
    failAt("""{"claims":{},"ignored":true}""",true)
    failAt("""{"claims":[{"original":"claim","source":"https://example.net/not-attested","extra":true}],"extra":true}""",true)
    val f=Fake()
    f.response(idBody())
    f.response(claimsBody(listOf(c1)))
    f.response("""{"assessment":"TRUE","rationale":"reason","extra":true}""")
    val s=state()
    exec(s,f)
    check(s.job.findings.single().verdict==null && s.job.findings.single().decisionReason=="research_response_inconclusive")
}
@Test fun semanticScopeDoesNotRequireIdenticalProseOrAllowUnsupportedScope() = runBlocking {
    runEvidenceCase("Sugar-free",SourceKind.MANUFACTURER,"0 g per 100 ml",ClaimAssessment.TRUE,
        Verdict.SUBSTANTIATED,conditions="",evidenceConditions="manufacturer table, 100 ml")
    runEvidenceCase("3 mg per dose",SourceKind.MANUFACTURER,"three milligrams per serving",ClaimAssessment.TRUE,
        Verdict.SUBSTANTIATED,conditions="per dose",evidenceConditions="one serving declared on the label")
    for ((label, scope) in listOf("Different variant" to "Cherry flavour",
        "Different dose" to "6 mg serving", "Different population" to "children")) {
        runEvidenceCase(label,SourceKind.MANUFACTURER,"scope is not covered",ClaimAssessment.TRUE,
            Verdict.UNSUBSTANTIATED,applicable=false,conditions="specific target",evidenceConditions=scope)
    }
    runEvidenceCase("Unverified conditions",SourceKind.MANUFACTURER,"incomplete evidence",ClaimAssessment.TRUE,
        Verdict.UNSUBSTANTIATED,conditions="only at maximum setting",evidenceConditions="")
    runEvidenceCase("Missing applicability",SourceKind.MANUFACTURER,"otherwise verified",ClaimAssessment.TRUE,
        Verdict.UNSUBSTANTIATED,conditions="",evidenceExtra=mapOf("applicable" to JsonNull))
}
@Test fun contextualImplicationDoesNotNeedAFakeNumericComparison() = runBlocking {
    val c=c1.copy(implicit=true,interpretation="An advertised benefit goes beyond the source",conditions="")
    val row=evidence(c).copy(direction=Direction.NEUTRAL,conditions="applies to actual marketing context")
    val f=Fake()
    f.response(idBody())
    f.response(claimsBody(listOf(c)))
    f.response(json.encodeToString(ClaimResearchReply(ClaimAssessment.MISLEADING_IMPLICATION,
        "An in-scope source explains the implication","",listOf(row),listOf(row.source),listOf(source))))
    val s=state(InputKind.LINK)
    exec(s,f)
    val result=s.job.findings.single()
    check(result.primaryIssue==ClaimIssue.MISLEADING_IMPLICATION && result.verdict==Verdict.MISLEADING)
    check(f.count==3)
}
@Test fun factualFragmentFromSloganRemainsCheckableWithItsMaterialBasis() = runBlocking {
    val sugar=makeClaim("Zero sugar").copy(conditions="as sold, per 100 ml")
    val f=Fake()
    f.response(idBody())
    f.response(claimsBody(listOf(sugar)))
    val row=evidence(sugar).copy(conditions="original formula, label reports 0 g / 100 mL",
        source=evidence(sugar).source.copy(kind=SourceKind.MANUFACTURER))
    f.response(json.encodeToString(ClaimResearchReply(ClaimAssessment.TRUE,"Label confirms the declared value",
        "",listOf(row),listOf(row.source))))
    val s=state(InputKind.LINK)
    exec(s,f)
    val prompt=f.sentInstructions[1]
    check("omit the subjective phrase" in prompt && "keep the necessary qualifiers, units and basis" in prompt)
    val finding=s.job.findings.single()
    check(f.count==3 && finding.claim.original=="Zero sugar" && finding.claim.conditions==sugar.conditions)
    check(finding.verdict==Verdict.SUBSTANTIATED)
}
@Test fun optionalFieldsDoNotBreakReportOrManufactureSupport() = runBlocking {
    val s=state(InputKind.LINK)
    val f=Fake()
    val unqualified=c1.copy(conditions="")
    val qualified=c2.copy(conditions="At setting 2")
    f.response(idBody())
    f.response(buildJsonObject {
        put("claims",JsonArray(listOf(
            buildJsonObject { put("original",c1.original);put("source",source);put("conditions",buildJsonObject { put("unused",true) });put("synonyms",false) },
            buildJsonObject { put("original",c2.original);put("source",source);put("conditions",JsonArray(listOf(JsonPrimitive("At setting 2")))) }
        )))
    }.toString())
    for(c in listOf(unqualified,qualified).sortedBy { it.id }) {
        val supported=evidence(c)
        val src=json.encodeToJsonElement(supported.source).jsonObject - setOf("retrievedAt","citationId")
        val item=(json.encodeToJsonElement(supported).jsonObject - setOf("claimId","productId","conditions","uncertainty")) +
            mapOf("source" to JsonObject(src),"comparison" to JsonPrimitive("malformed"))
        f.response(buildJsonObject {
            put("category","TRUE");put("rationale","Fixture verdict")
            put("uncertainty",JsonNull);put("examined",false)
            put("evidence",JsonArray(listOf(JsonNull,JsonObject(item))))
        }.toString())
    }
    exec(s,f)
    check(f.count==4 && s.job.stage==JobStage.COMPLETE && s.job.findings.size==2)
    val findings=s.job.findings.associateBy { it.claim.original }
    check(findings.getValue(c1.original).verdict==Verdict.SUBSTANTIATED)
    check(findings.getValue(c2.original).verdict==Verdict.UNSUBSTANTIATED)
    check(findings.getValue(c2.original).claim.conditions=="At setting 2")
    check(s.job.claims.all { it.productId==product.id && it.capturedAt==200L })
    check(json.decodeFromString<AnalysisJob>(json.encodeToString(s.job))==s.job)
}
@Test fun optionalVariantKeepsTheWholeFlowWorking() = runBlocking {
    val context=ResearchContext(code,code,"en")
    val options=listOf(null,JsonNull,JsonPrimitive(""),JsonPrimitive("   "),JsonArray(emptyList()),
        buildJsonObject { put("irrelevant",true) },JsonPrimitive(2),JsonPrimitive(false),JsonPrimitive("  standard  "))
    for (variant in options) {
        val expected = product.copy(variant=if (variant==JsonPrimitive("  standard  ")) "standard" else "Variant not specified")
        val claim = c1.copy(productId=expected.id)
        val candidate=json.encodeToJsonElement(product).jsonObject.toMutableMap().apply {
            if(variant==null) remove("variant") else put("variant",variant)
        }
        val f=Fake()
        f.response(buildJsonObject { put("candidates", JsonArray(listOf(JsonObject(candidate)))); put("definitive",true) }.toString())
        f.response(claimsBody(listOf(claim)))
        val support=evidence(claim).copy(productId=expected.id)
        f.response(json.encodeToString(ClaimResearchReply(ClaimAssessment.TRUE,"reason","limits",listOf(support),listOf(support.source))))
        val s=state(InputKind.LINK)
        exec(s,f)
        check(s.job.stage==JobStage.COMPLETE && s.job.product==expected && f.count==3)
        check(s.job.claims.single().productId==expected.id && s.job.findings.single().claim.productId==expected.id)
        check(s.job.findings.single().verdict==Verdict.SUBSTANTIATED)
        val saved=json.encodeToString(s.job)
        check(json.decodeFromString<AnalysisJob>(saved)==s.job)
    }
    val raw=json.encodeToJsonElement(product).jsonObject + ("variant" to JsonNull)
    val multi=Fake()
    multi.response(buildJsonObject {
        put("candidates",JsonArray(listOf(JsonObject(raw),JsonObject(raw + ("name" to JsonPrimitive("other product"))))))
        put("definitive",true)
    }.toString())
    val uncertain=OpenAiResearchAdapter(multi,{200}).identify(ProductInput(InputKind.LINK,source),code,context)
    check(!uncertain.definitive && uncertain.candidates.size==2)
    val noSource=Fake()
    noSource.response(buildJsonObject {
        put("candidates",JsonArray(listOf(JsonObject(raw))))
        put("definitive",true)
    }.toString(),citations=emptySet())
    val failure=runCatching { OpenAiResearchAdapter(noSource,{200}).identify(ProductInput(InputKind.LINK,source),code,context) }.exceptionOrNull()
    check(failure is ProviderFailure && failure.message=="missing_verified_sources")
}
@Test fun productionResearchUsesTheApprovedPrompt() = runBlocking {
    val f=Fake()
    f.response(researchBody(c1,ClaimAssessment.NO_EVIDENCE))
    val result=OpenAiResearchAdapter(f,{200}).research(c1,code,ResearchContext(code,code,"en"))
    val instructions=f.sentInstructions.single()
    val researchInstructions=instructions.substringAfter('\n').substringBefore("\nIn the final answer,")
    val digest=java.security.MessageDigest.getInstance("SHA-256")
        .digest(researchInstructions.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
    check(digest=="7acc77f4858d22111e590b22c2c4b7455ca81603eb2ebe21e007b9ab86c702dc")
    check(f.webFlags==listOf(true) && result.research.assessment==ClaimAssessment.NO_EVIDENCE)
}
@Test fun wrappedTimeoutAfterFirstClaimPausesAndResumesSameJob() = runBlocking {
    val s=state()
    val f=Fake()
    val claims=(1..8).map { makeClaim("Fixture claim "+it) }.sortedBy { it.id }
    f.response(idBody())
    f.response(claimsBody(claims))
    f.response(researchBody(claims[0]))
    val failure=classifySdkException(IllegalStateException(java.io.InterruptedIOException("timeout")))
    f.failure(failure.kind,failure.message!!)
    claims.drop(2).forEach { f.response(researchBody(it)) }
    exec(s,f)
    check(s.job.stage==JobStage.PAUSED_NETWORK && s.job.message=="provider_timeout")
    check(s.job.findings.size==7)
    val saved=s.job.findings.first()
    f.response(researchBody(claims[1]))
    val paused=s.job
    check(s.replace(paused, paused.copy(stage=JobStage.QUEUED,message=null)))
    exec(s,f)
    check(s.job.stage==JobStage.COMPLETE && s.job.findings.size==8 && s.job.findings.first()==saved)
    check(f.count==11) // identification, extraction, 8 successful requests, 1 timeout
}
@Test fun parallelMatrixKeepsOneWriterAndStableOrder() = runBlocking {
    val claims=(1..8).map { makeClaim("Fixture claim "+it) }.sortedBy { it.id }
    val expected=claims.map { it.id }
    for (limit in listOf(1,2,4,8)) {
        val s=state(); var count=0; var peak=0; var total=0
        val observed=mutableListOf<String>()
        val research=object: ResearchPort {
            override suspend fun identify(input: ProductInput, model: String, context: ResearchContext)=Identification(listOf(product),true)
            override suspend fun claims(product: Product,input: ProductInput,model: String,context: ResearchContext)=claims.reversed()
            override suspend fun research(claim: Claim,model: String,context: ResearchContext): ResearchResult {
                total++; count++; peak=maxOf(peak,count)
                try {
                    delay(if(claim.id==expected.first()) 160 else 30)
                    observed.add(claim.id)
                    return ResearchResult(Research(listOf(evidence(claim)),emptyList(),Closure.SUFFICIENT,"fixture","fixture"),verified.map{it.url}.toSet())
                } finally { count-- }
            }
        }
        val started=System.nanoTime()
        Analyze(s,active,research,EmptyKnowledge,DecisionEngine(),{200},limit).execute(code,code)
        check(s.job.stage==JobStage.COMPLETE && s.job.findings.map { it.claim.id } == expected)
        check(total==8 && peak==limit) { "limit=$limit peak=$peak total=$total" }
        if(limit>1) check(observed.first()!=expected.first())
        println("BSD-53 matrix: limit=$limit observed=$peak elapsedMs="+(System.nanoTime()-started)/1_000_000)
    }
}
@Test fun parallelTimeoutAndQuotaPreserveProgressAndResumeOnlyMissingClaims() = runBlocking {
    val rows=(1..8).map { makeClaim("Fixture failure "+it) }.sortedBy { it.id }
    for(kind in listOf(FailureKind.NETWORK,FailureKind.QUOTA)) {
        val s=state(); val calls=mutableListOf<String>(); var failed=false
        val port = object: ResearchPort {
            override suspend fun identify(input:ProductInput,model:String,context:ResearchContext)=Identification(listOf(product),true)
            override suspend fun claims(product:Product,input:ProductInput,model:String,context:ResearchContext)=rows
            override suspend fun research(claim:Claim,model:String,context:ResearchContext):ResearchResult {
                calls.add(claim.id)
                if(!failed && claim==rows.first()) {
                    delay(30)
                    failed=true
                    throw ProviderFailure(kind,if(kind==FailureKind.NETWORK) "provider_timeout" else "fixture_quota")
                }
                delay(65)
                return ResearchResult(Research(listOf(evidence(claim)),emptyList(),Closure.SUFFICIENT,"fixture","fixture"),verified.map{it.url}.toSet())
            }
        }
        val analyze=Analyze(s,active,port,EmptyKnowledge,DecisionEngine(),{200},4)
        analyze.execute(code,code)
        val count=if(kind==FailureKind.NETWORK) 8 else 4
        check(s.job.stage==(if(kind==FailureKind.NETWORK) JobStage.PAUSED_NETWORK else JobStage.PAUSED_QUOTA))
        check(calls.size==count && s.job.findings.size==count-1)
        val saved=s.job.findings
        val stopped=s.job
        analyze.execute(code,code) // A stale or previously scheduled worker must do nothing.
        check(s.job==stopped && calls.size==count)
        check(s.replace(stopped, stopped.copy(stage=JobStage.QUEUED,message=null)))
        analyze.execute(code,code)
        check(s.job.stage==JobStage.COMPLETE && s.job.findings.size==8 && s.job.findings.containsAll(saved))
        check(calls.groupingBy { it }.eachCount().values.sorted()==List(7){1}+2)
    }
}
@Test fun cancellationDoesNotPersistLateResults() = runBlocking {
    val s=state(); val started=CompletableDeferred<Unit>(); val waiting=CompletableDeferred<Unit>()
    var workers=0
    val port = object: ResearchPort {
        override suspend fun identify(input:ProductInput,model:String,context:ResearchContext)=Identification(listOf(product),true)
        override suspend fun claims(product:Product,input:ProductInput,model:String,context:ResearchContext)=listOf(c1,c2)
        override suspend fun research(claim:Claim,model:String,context:ResearchContext):ResearchResult {
            if (++workers==2) started.complete(Unit)
            waiting.await()
            error("Cancelled workers must not reach this point")
        }
    }
    val w=launch { Analyze(s,active,port,EmptyKnowledge,DecisionEngine(),{200},2).execute(code,code) }
    withTimeout(3_000) { started.await() }
    s.job=s.job.copy(stage=JobStage.CANCELLED)
    w.cancelAndJoin()
    check(s.job.stage==JobStage.CANCELLED && s.job.findings.isEmpty())
}
@Test fun duplicateDisplayClaimUsesOneSearchButDifferentConditionsRemainSeparate() = runBlocking {
    val s=state(); val f=Fake()
    val main=c1
    val duplicate=main.copy(original="  FIXTURE  CLAIM A ",canonical="Another canonical string")
    val distinct=main.copy(conditions="another verified dose")
    val title=main.copy(original="Example Fixture - standard",canonical="not a claim")
    val unique=listOf(minOf(main,duplicate,compareBy { it.id }),distinct).sortedBy { it.id }
    f.response(idBody())
    f.response(claimsBody(listOf(duplicate,title,main,distinct)))
    unique.forEach { f.response(researchBody(it)) }
    exec(s,f)
    check(s.job.stage==JobStage.COMPLETE && s.job.claims.map {it.id}==unique.map{it.id} && f.count==4)
}
@Test fun researchObservationCannotInventItsCitation() = runBlocking {
    val e=evidence(c1).copy(direction=Direction.NEUTRAL)
    for (ref in listOf(source,"https://example.com/not-attested")) {
        val f=Fake()
        f.response(json.encodeToString(ClaimResearchReply(ClaimAssessment.OTHER,
            "Specific innovative misleading presentation","fixture uncertainty",listOf(e),listOf(e.source),listOf(ref))))
        val result=OpenAiResearchAdapter(f,{200}).research(c1,code,ResearchContext(code,code,"en"))
        val finding=DecisionEngine().evaluate(c1,result.research,200,result.verifiedCitationIds)
        check(finding.primaryIssue==(if(ref==source) ClaimIssue.OTHER else ClaimIssue.NO_EVIDENCE))
        if(ref!=source) {
            check(finding.verdict==Verdict.UNSUBSTANTIATED)
            check(finding.research.observations.isEmpty())
        }
    }
}
@Test fun modelMustReturnOneKnownCategoryAndCannotSetTechnicalStatus() = runBlocking {
    val context=ResearchContext(code,code,"en")
    val valid=Json.parseToJsonElement(researchBody(c1)).jsonObject
    val bad=listOf(
        valid - "category",
        valid + ("category" to JsonPrimitive("OPEN")),
        valid + ("category" to JsonPrimitive("LIMIT")),
        valid + ("category" to JsonPrimitive("CHECK_NOT_COMPLETED")),
        valid + ("category" to JsonArray(listOf(JsonPrimitive("TRUE"),JsonPrimitive("REFUTED")))),
        valid + ("rationale" to JsonPrimitive(" "))
    )
    for(fields in bad) {
        val fake=Fake().apply { response(JsonObject(fields).toString()) }
        val error=runCatching { OpenAiResearchAdapter(fake,{200}).research(c1,code,context) }.exceptionOrNull()
        check(error is ProviderFailure && error.kind==FailureKind.INVALID_RESPONSE)
    }
    val withInjectedClosure=Fake().apply {
        response(JsonObject(valid + ("closure" to JsonPrimitive("OPEN"))).toString())
    }
    val controlled=OpenAiResearchAdapter(withInjectedClosure,{200}).research(c1,code,context)
    check(controlled.research.closure==Closure.SUFFICIENT)
    for(category in ClaimAssessment.entries) {
        val fake=Fake().apply { response(researchBody(c1,category)) }
        val result=OpenAiResearchAdapter(fake,{200}).research(c1,code,context)
        val finding=DecisionEngine().evaluate(c1,result.research,200,result.verifiedCitationIds)
        check(finding.resolved)
        check((finding.verdict==Verdict.SUBSTANTIATED)==(category==ClaimAssessment.TRUE))
    }
}
@Test fun unsupportedRegulatoryEligibilityIsFinishedAndCannotGetGreenCheck() = runBlocking {
    val e=evidence(c1)
    val manufacturer=e.copy(source=e.source.copy(kind=SourceKind.MANUFACTURER),independent=false,direction=Direction.NEUTRAL,applicable=false)
    val fake=Fake().apply {
        response(json.encodeToString(ClaimResearchReply(ClaimAssessment.NO_EVIDENCE,
            "The nutrient claim is known, but the product amount was not independently confirmed.",
            "Product-specific threshold not verified",listOf(manufacturer),listOf(manufacturer.source))))
    }
    val result=OpenAiResearchAdapter(fake,{200}).research(c1,code,ResearchContext(code,code,"en"))
    val finding=DecisionEngine().evaluate(c1,result.research,200,result.verifiedCitationIds)
    check(finding.resolved && finding.verdict==Verdict.UNSUBSTANTIATED && finding.flagged)
    check(finding.research.evidence.isEmpty())
}
@Test fun transportClassificationDoesNotReuseExceptionText() {
    val socket=classifySdkException(IllegalStateException(java.net.SocketTimeoutException("private text")))
    check(socket.kind==FailureKind.NETWORK && socket.message=="provider_timeout")
    val io=classifySdkException(IllegalStateException(java.net.ConnectException("private text")))
    check(io.kind==FailureKind.NETWORK && io.message=="official_provider_request_failed")
    val badData=classifySdkException(IllegalArgumentException("timeout"))
    check(badData.kind==FailureKind.INVALID_RESPONSE && badData.message=="official_provider_request_failed")
}
@Test fun photoOnlyUsesTheImageThenClosesFindingsWithoutMoreWebRequests() = runBlocking {
    val s=state(InputKind.PHOTO); val f=Fake()
    // A picture-only candidate is not an attested product match, even with definitive=true.
    f.response(buildJsonObject {
        put("candidates",json.encodeToJsonElement(listOf(product.copy(provenance=listOf(PHOTO_VISIBLE_SOURCE)))))
        put("definitive",true)
    }.toString(),emptySet())
    val declared=c1.copy(original="10 g/100 ml protein",source=PHOTO_VISIBLE_SOURCE,photoDeclaredData=true)
    val marketing=c2.copy(original="Doubles energy",source=PHOTO_VISIBLE_SOURCE)
    val implied=c2.copy(original="Power all day",interpretation="lasts all day",implicit=true,
        canonical="implied duration",source=PHOTO_VISIBLE_SOURCE,photoDeclaredData=true)
    f.response(claimsBody(listOf(declared,marketing,implied)),emptySet(),web=false)
    exec(s,f)
    check(s.job.photoOnly && s.job.stage==JobStage.COMPLETE && !s.job.canRetry)
    check(f.count==2 && f.photoCalls==2 && f.webFlags==listOf(true,false))
    val results=s.job.findings.associateBy { it.claim.original }
    check(results[declared.original]?.verdict==Verdict.SUBSTANTIATED)
    check(results[declared.original]?.research?.evidence?.single()?.source?.url==PHOTO_VISIBLE_SOURCE)
    check(results[marketing.original]?.verdict==Verdict.UNSUBSTANTIATED)
    check(results[implied.original]?.verdict==Verdict.UNSUBSTANTIATED)
    check(s.job.findings.all { it.resolved && it.ruleVersion=="bsd-photo-only-1" })
    check(json.decodeFromString<AnalysisJob>(json.encodeToString(s.job))==s.job)
}
@Test fun photoCandidatesWaitAndSelectedVariantUsesTheWebPath() = runBlocking {
    val s=state(InputKind.PHOTO); val f=Fake()
    val other=product.copy(variant="XL")
    f.response(buildJsonObject {
        put("candidates",json.encodeToJsonElement(listOf(product,other)))
        put("definitive",false)
    }.toString())
    exec(s,f)
    check(s.job.stage==JobStage.CLARIFICATION && s.job.candidates.toSet()==setOf(product,other))
    check(f.count==1 && s.job.findings.isEmpty())
    // Same persisted confirmation shape as Graph.confirm.
    s.job=s.job.copy(product=other,candidates=emptyList(),stage=JobStage.QUEUED,message=null)
    f.response(claimsBody(listOf(c1)))
    f.response(researchBody(c1))
    exec(s,f)
    check(s.job.stage==JobStage.COMPLETE && s.job.product==other && !s.job.photoOnly)
    check(s.job.claims.single().productId==other.id)
    check(f.photoCalls==1 && f.webFlags==listOf(true,true,true))
}
@Test fun photoTechnicalFailuresDoNotMasqueradeAsNoMatch() = runBlocking {
    for((failure,expected) in listOf(FailureKind.NETWORK to JobStage.PAUSED_NETWORK,
        FailureKind.INVALID_RESPONSE to JobStage.FAILED, FailureKind.AUTH to JobStage.PAUSED_AUTH)) {
        val s=state(InputKind.PHOTO); val f=Fake()
        f.failure(failure); exec(s,f)
        check(s.job.stage==expected && !s.job.photoOnly && f.count==1 && s.job.findings.isEmpty())
    }
    val s=state(InputKind.PHOTO); val f=Fake()
    f.response("""{"candidates":[],"definitive":false}""",emptySet())
    f.response(claimsBody(listOf(c1)),verified,web=false)
    exec(s,f)
    check(s.job.stage==JobStage.FAILED && s.job.message=="invalid_claim_provenance" && s.job.findings.isEmpty())
}
@Test fun auditedResponsesToReportMatrix() = runBlocking {
    for(kind in InputKind.entries){
        val s=state(kind);val f=Fake()
        f.response(idBody())
        f.response(claimsBody(listOf(c1)))
        f.response(researchBody(c1))
        exec(s,f)
        check(s.job.stage==JobStage.COMPLETE && s.job.findings.single().verdict==Verdict.SUBSTANTIATED){s.job.toString()}
        check(f.count==3 && f.photoCalls==(if (kind==InputKind.PHOTO) 1 else 0))
        check(f.webFlags==listOf(true,true,true) && !s.job.photoOnly)
        check(s.job.findings.single().research.evidence.single().source.url==source)
        check(json.decodeFromString<AnalysisJob>(json.encodeToString(s.job))==s.job)
        println("PASS ${kind.name}: identify -> claims -> research -> persisted-model report roundtrip")
    }
    run {
        val s=state(InputKind.PHOTO); val f=Fake()
        f.response("""{"candidates":[],"definitive":false}""",emptySet()); f.response(claimsBody(emptyList()),emptySet(),web=false)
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
        exec(s,f)
        val finding=s.job.findings.single()
        check(s.job.stage==JobStage.COMPLETE && s.job.message==null && !s.job.canRetry)
        check(finding.verdict==Verdict.UNSUBSTANTIATED && finding.research.evidence.isEmpty())
        println("PASS unattested research citation: completed negative, not a technical failure")
    }
    run {
        val s=state();val f=Fake();val sorted=listOf(c1,c2).sortedBy{it.id}
        f.response(idBody()); f.response(claimsBody(sorted)); f.response("not JSON"); f.response(researchBody(sorted[1]))
        exec(s,f)
        check(s.job.stage==JobStage.COMPLETE && s.job.message=="partial" && s.job.findings.size==2)
        check(s.job.findings[0].verdict==null && s.job.findings[0].decisionReason=="research_response_inconclusive")
        check(s.job.findings[1].verdict==Verdict.SUBSTANTIATED && f.count==4)
        val previous=s.job.findings[1]
        s.job=requireNotNull(s.job.retryRequest())
        f.response(researchBody(sorted[0]))
        exec(s,f)
        check(!s.job.canRetry && s.job.message==null && s.job.findings.size==2 &&
            s.job.findings[1]==previous && f.count==5)
        println("PASS targeted retry replaces only the technical failure on a partial report")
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
