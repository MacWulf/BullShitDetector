package bsd.provider

import org.junit.Assert.*
import org.junit.Test

class StructuredObjectTest {
    @Test fun labelNeverCreatesNewProvenance() {
        val source = RetrievedCitation("https://example.com/", "Example")
        val r = CompletedResponse("{}", setOf(source), true, true, mapOf("E1" to source.url, "E2" to "https://unverified.test/"))
        assertEquals(source, r.source("E1"))
        assertEquals(source, r.source(source.url))
        assertNull(r.source("E2"))
        assertNull(r.source("E3"))
    }
    @Test fun evidenceIsNotPartOfTheJsonAndBareJsonStillWorks() {
        val json = "{\"candidates\":[]}"
        assertEquals(json, structuredObject("Evidence with citations.\n```json\n$json\n```"))
        assertEquals(json, structuredObject(" $json\n"))
    }

    @Test fun ambiguousOrTrailingFencesFailClosed() {
        for (invalid in listOf("```json\n{}\n```\ntrailing", "```json\n[]\n```", "```json\n{}\n```\n```json\n{}\n```")) {
            assertThrows(IllegalArgumentException::class.java) { structuredObject(invalid) }
        }
    }
}
