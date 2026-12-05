package bsd.app
import bsd.core.*
internal class BuildProviders {
    val sessions: SessionPort=LockedSession
    val research: ResearchPort=LockedResearch
    fun signInDemo() {}
}
