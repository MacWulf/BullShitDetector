package bsd.app.ui

import bsd.core.*

enum class ReportCompletion { READY, PARTIAL, NO_CLAIMS }

class Copy(private val hu:Boolean=false) {
    fun t(en:String, magyar:String)=if(hu) magyar else en
    private val positiveIcon = "✅"
    private val otherIcon = "💩"
    private fun isSupported(v: Verdict?) = v == Verdict.SUBSTANTIATED

    fun issueLabel(issue: ClaimIssue): String = when(issue) {
        ClaimIssue.NO_EVIDENCE -> t("No adequate evidence","Nincs megfelelő bizonyíték")
        ClaimIssue.EVIDENCE_MISMATCH -> t("Evidence does not apply","Nem erre vonatkozik a bizonyíték")
        ClaimIssue.OVERSTATED -> t("Overstated promise","Túlzó ígéret")
        ClaimIssue.MISLEADING_IMPLICATION -> t("Misleading implication","Félrevezető sugallat")
        ClaimIssue.MATERIAL_OMISSION -> t("Important condition omitted","Fontos feltétel elhallgatva")
        ClaimIssue.MISLEADING_COMPARISON -> t("Misleading comparison","Félrevezető összehasonlítás")
        ClaimIssue.MISLEADING_CREDENTIAL -> t("Misleading credibility cue","Megtévesztő hitelességi jelzés")
        ClaimIssue.REFUTED -> t("Refuted claim","Cáfolt állítás")
        ClaimIssue.OTHER -> t("Other","Egyéb")
    }
    fun checkIncomplete() = t("Check not completed","Az ellenőrzés nem fejeződött be")
    fun claimBadge(finding: Finding): String = when {
        !finding.resolved -> checkIncomplete()
        isSupported(finding.verdict) -> positiveIcon + " " + t("Substantiated","Alátámasztott")
        finding.verdict == Verdict.UNVERIFIABLE && finding.conflict ->
            otherIcon + " " + t("Conflicting evidence","Ellentmondó bizonyítékok")
        else -> otherIcon + " " + issueLabel(requireNotNull(finding.primaryIssue))
    }

    fun verdictSummary(findings: List<Finding>): String? {
        val visible = findings.associateBy { it.claim.id }.values.filter { it.resolved }
        val supported = visible.count { isSupported(it.verdict) }
        fun count(n: Int, icon: String) = when(n) {
            0 -> null
            1 -> icon
            else -> n.toString() + "x" + icon
        }
        return listOfNotNull(count(visible.size-supported,otherIcon),count(supported,positiveIcon))
            .takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
    fun primaryExplanation(finding: Finding): String =
        finding.research.observations.firstOrNull { it.issue == finding.primaryIssue }?.explanation
            ?: claimExplanation(finding.verdict,finding.decisionReason)
    fun claimExplanation(v:Verdict?,reason:String):String = decision(reason) ?: when(v) {
        Verdict.SUBSTANTIATED -> t("Verified evidence supports the claim.", "Igazolt bizonyíték támasztja alá az állítást.")
        Verdict.CONTRADICTED -> t("Verified evidence contradicts the claim.", "Igazolt bizonyíték cáfolja az állítást.")
        Verdict.MISLEADING -> t("The claim gives a misleading impression.", "Az állítás félrevezető benyomást kelt.")
        Verdict.UNSUBSTANTIATED, Verdict.UNVERIFIABLE, null -> t("The claim could not be substantiated.", "Az állítást nem sikerült igazolni.")
    }
    /** UI-only classification, also valid for reports saved before message codes existed. */
    fun reportCompletion(job:AnalysisJob):ReportCompletion? = when {
        job.stage!=JobStage.COMPLETE -> null
        job.claims.isEmpty() || job.message=="no_checkable_claims" -> ReportCompletion.NO_CLAIMS
        job.hasUnfinishedClaims -> ReportCompletion.PARTIAL
        else -> ReportCompletion.READY
    }

    fun jobStatus(job:AnalysisJob)=when(reportCompletion(job)) {
        ReportCompletion.NO_CLAIMS -> t("No checkable claims","Nincs ellenőrizhető állítás")
        ReportCompletion.PARTIAL -> t("Partial report","Részleges jelentés")
        ReportCompletion.READY -> stage(job.stage)
        null -> if(job.stage==JobStage.PAUSED_NETWORK && job.message=="provider_timeout")
            t("AI request timed out","Az AI-kérés túllépte az időkorlátot") else stage(job.stage)
    }

    fun progress(job:AnalysisJob):String? = job.claims.size.takeIf { it>0 }?.let { total ->
        val checked=job.resolvedFindings.size
        t("$checked of $total claims reviewed","Átnézve: $checked / $total állítás")
    }

    // Only fixed diagnoses are exposed, never upstream bodies, inputs, URLs or exception text.
    fun problem(job:AnalysisJob):String? {
        if (job.stage==JobStage.NO_PRODUCT) return t(
            "No verified product was found. Start a new analysis with a product name or product page.",
            "Nem sikerült igazolt terméket azonosítani. Indíts új vizsgálatot terméknévvel vagy termékoldallal.")

        if(job.stage==JobStage.COMPLETE) return when (reportCompletion(job)) {
            ReportCompletion.NO_CLAIMS -> t("No checkable claims were found; this is not a positive verdict.",
                "Nem találtunk ellenőrizhető állítást. Ez nem pozitív minősítés.")
            ReportCompletion.PARTIAL -> t("Some checks did not finish. Retry continues only the unfinished claims.",
                "Néhány ellenőrzés nem fejeződött be. Az újrapróbálás csak ezeket folytatja.")
            else -> null
        }
        if(!job.stage.canRetry) return null
        val step=when {
            job.product==null -> t("Product identification","Termékazonosítás")
            job.claims.isEmpty() -> t("Finding claims","Állítások keresése")
            else -> t("Checking evidence","Bizonyítékok vizsgálata")
        }
        val reason=when(job.message) {
            "missing_web_search" -> t("The model did not perform the required web search.","A modell nem végezte el a szükséges webes keresést.")
            "incomplete_or_missing_search", "incomplete_response", "stream_not_completed" ->
                t("The AI response did not complete as required.","Az AI válasza nem a várt módon fejeződött be.")
            "missing_verified_sources" -> t("The search completed, but did not supply verifiable citations.",
                "A keresés lefutott, de nem érkezett ellenőrizhető forráshivatkozás.")
            "model_refusal" -> t("The provider declined to answer.", "A szolgáltató nem adott választ.")
            "empty_structured_output" -> t("The provider returned no usable text.", "A szolgáltató nem adott feldolgozható szöveget.")
            "invalid_structured_output" -> t("The AI response was not in the expected format.","Az AI válasza nem a várt formátumban érkezett.")
            "invalid_claim_provenance", "invalid_claim" ->
                t("A claim could not be tied to a verified source or product.","Egy állítást nem sikerült igazolt forráshoz vagy termékhez kötni.")
            "server_bad_request" -> t("OpenAI rejected the analysis request (400).","Az OpenAI elutasította az elemzési kérést (400).")
            "server_not_found" -> t("OpenAI could not find the requested model or route (404).","Az OpenAI nem találta a kért modellt vagy útvonalat (404).")
            "server_unprocessable" -> t("OpenAI could not process the analysis request (422).","Az OpenAI nem tudta feldolgozni az elemzési kérést (422).")
            "provider_timeout" -> t("The AI request timed out. Your progress is saved.",
                "Az AI-kérés túllépte az időkorlátot. Az eddigi eredmények megmaradtak.")
            "official_provider_error","official_provider_request_failed" -> t("The AI request failed.","Az AI-kérés sikertelen volt.")
            "session_or_model_unavailable","plan_grant_or_model_missing" ->
                t("The current session or selected model is unavailable.","A munkamenet vagy a kiválasztott modell nem érhető el.")
            "invalid_input" -> t("The input is invalid.","A bemenet nem megfelelő.")
            "unexpected_error" -> t("An unexpected error occurred in the app.","Váratlan alkalmazáshiba történt.")
            AnalysisJob.UNREADABLE_REPORT -> t("This saved report cannot be opened in this version. You can delete it or start a new analysis.",
                "A mentett jelentés ebben a verzióban nem nyitható meg. Törölheted vagy indíthatsz új elemzést.")
            else -> return null
        }
        return "$step: $reason"
    }
    fun decision(reason:String):String? = when(reason) {
        "photo_declared_data" -> t("This exact information appears on the photographed label. It was not independently verified.",
            "Ez az adat olvasható a lefotózott címkén. Független ellenőrzés nem történt.")
        "photo_no_independent_evidence" -> t("The photo shows the claim, but does not independently substantiate it.",
            "Az állítás szerepel a fotón, de a kép önmagában nem támasztja alá.")
        "research_not_closed" -> t("The research did not reach a conclusion.", "A kutatás nem jutott következtetésre.")
        "insufficient_validated_evidence" -> t("Not enough verified evidence for a verdict.",
            "Nincs elég igazolt bizonyíték a minősítéshez.")
        "research_response_inconclusive" -> t("The evidence response could not be verified. No verdict was issued.",
            "A bizonyítékokra kapott válasz nem volt ellenőrizhető. Nincs minősítés.")
        "conflicting_evidence", "unresolved_conflict" -> t("The evidence is conflicting.", "A bizonyítékok ellentmondanak egymásnak.")
        "source_inaccessible" -> t("A source needed for verification was unavailable.", "Az ellenőrzéshez szükséges egyik forrás nem volt elérhető.")
        "validated_refutation" -> t("Verified evidence contradicts the claim.", "Igazolt bizonyíték cáfolja az állítást.")
        "verified_evidence_mismatch" -> t("The cited evidence does not apply to this product or claim.",
            "A hivatkozott bizonyíték nem erre a termékre vagy állításra vonatkozik.")
        "validated_contextual_misleading" -> t("The cited evidence demonstrates a misleading presentation.",
            "Az igazolt bizonyíték félrevezető bemutatást mutat.")
        "validated_misleading_comparison" -> t("The comparison is misleading on an equivalent basis.",
            "Azonos alapra vetítve az összehasonlítás félrevezető.")
        "validated_support" -> t("Verified evidence supports the claim.", "Igazolt bizonyíték támasztja alá az állítást.")
        "completed_search_insufficient_support" -> t("The completed check found no adequate verified support for this claim.",
            "A lezárt ellenőrzés nem talált megfelelő, igazolt alátámasztást erre az állításra.")
        "documented_search_no_support" -> t("The documented search found no supporting evidence.",
            "A dokumentált keresés nem talált alátámasztó bizonyítékot.")
        else -> null  // Unrecognized codes are never displayed as copy.
    }

    fun sessionProblem(kind:FailureKind):String = when (kind) {
        FailureKind.NETWORK -> t("Could not check access. Check your connection and try again.",
            "A hozzáférés nem ellenőrizhető. Nézd meg a kapcsolatot és próbáld újra.")
        FailureKind.QUOTA -> t("The plan limit is reached.", "A keret kimerült.")
        FailureKind.AUTH, FailureKind.UNAVAILABLE -> t("Sign-in or plan access is required.",
            "Belépés vagy előfizetési jogosultság szükséges.")
        FailureKind.INVALID_RESPONSE -> t("The access check returned an unexpected answer.",
            "A hozzáférés ellenőrzése váratlan választ adott.")
    }
    fun stage(s:JobStage)=when(s) {
        JobStage.QUEUED -> t("Queued","Indítás")
        JobStage.IDENTIFYING -> t("Identifying product","Termékazonosítás")
        JobStage.CLARIFICATION -> t("Confirmation required","Pontosítás szükséges")
        JobStage.RESEARCHING -> t("Researching claims","Állítások vizsgálata")
        JobStage.COMPLETE -> t("Report ready","Jelentés elkészült")
        JobStage.PAUSED_AUTH -> t("Sign-in or access required","Belépés vagy jogosultság szükséges")
        JobStage.PAUSED_QUOTA -> t("Plan limit reached","Keret kimerült")
        JobStage.PAUSED_NETWORK -> t("Network interrupted","Hálózati hiba")
        JobStage.FAILED -> t("Analysis failed","Elemzési hiba")
        JobStage.NO_PRODUCT -> t("No product identified","Nem azonosítható termék")
        JobStage.CANCELLED -> t("Cancelled","Megszakítva")
    }
}
