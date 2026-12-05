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
