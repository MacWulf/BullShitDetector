package bsd.app.ui

import bsd.core.*
import java.util.Locale

class Copy(private val hu:Boolean=Locale.getDefault().language=="hu") {
    fun t(en:String, magyar:String)=if(hu) magyar else en
    fun verdict(v:Verdict?)=when(v) {
        Verdict.SUBSTANTIATED -> t("Substantiated","Alátámasztott")
        Verdict.MISLEADING -> t("Misleading","Félrevezető")
        Verdict.UNSUBSTANTIATED -> t("Unsubstantiated","Alátámasztatlan")
        Verdict.CONTRADICTED -> t("Contradicted","Cáfolt")
        Verdict.UNVERIFIABLE -> t("Unverifiable","Ellenőrizhetetlen")
        null -> t("Not resolved","Nem lezárt")
    }
    // Only fixed diagnoses are exposed, never upstream bodies, inputs, URLs or exception text.
    fun problem(job:AnalysisJob):String? {
        if(job.stage !in setOf(JobStage.FAILED,JobStage.PAUSED_AUTH,JobStage.PAUSED_QUOTA,JobStage.PAUSED_NETWORK)) return null
        val step=when {
            job.product==null -> t("Product identification","Termékazonosítás")
            job.claims.isEmpty() -> t("Finding claims","Állítások keresése")
            else -> t("Checking evidence","Bizonyítékok vizsgálata")
        }
        val reason=when(job.message) {
            "missing_web_search" -> t("The model did not perform the required web search.","A modell nem végezte el a szükséges webes keresést.")
            "incomplete_or_missing_search", "incomplete_response", "stream_not_completed" ->
                t("The AI response did not complete as required.","Az AI válasza nem a várt módon fejeződött be.")
            "invalid_structured_output" -> t("The AI response was not in the expected format.","Az AI válasza nem a várt formátumban érkezett.")
            "invalid_claim_provenance", "invalid_claim" ->
                t("A claim could not be tied to a verified source or product.","Egy állítást nem sikerült igazolt forráshoz vagy termékhez kötni.")
            "server_bad_request" -> t("OpenAI rejected the analysis request (400).","Az OpenAI elutasította az elemzési kérést (400).")
            "server_not_found" -> t("OpenAI could not find the requested model or route (404).","Az OpenAI nem találta a kért modellt vagy útvonalat (404).")
            "server_unprocessable" -> t("OpenAI could not process the analysis request (422).","Az OpenAI nem tudta feldolgozni az elemzési kérést (422).")
            "official_provider_error","official_provider_request_failed" -> t("The AI request failed.","Az AI-kérés sikertelen volt.")
            "session_or_model_unavailable","plan_grant_or_model_missing" ->
                t("The current session or selected model is unavailable.","A munkamenet vagy a kiválasztott modell nem érhető el.")
            "invalid_input" -> t("The input is invalid.","A bemenet nem megfelelő.")
            "unexpected_error" -> t("An unexpected error occurred in the app.","Váratlan alkalmazáshiba történt.")
            else -> return null
        }
        return "$step: $reason"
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
        JobStage.CANCELLED -> t("Cancelled","Megszakítva")
    }
}
