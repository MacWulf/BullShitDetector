package bsd.core

import org.junit.Assert.*
import org.junit.Test

class DiagnosticJournalTest {
    @Test fun v2MigrationAndScopedCorrelation() = kotlinx.coroutines.runBlocking {
        var data = "100|WEB_EVIDENCE|2|0|1"
        val j = DiagnosticJournal({ 100 }, { data }, { data = it })
        assertEquals("100|WEB_EVIDENCE|2|0|1|0|0", j.snapshot())
        Diagnostics.run {
            val scopedRun = Diagnostics.runNumber()
            assertTrue(scopedRun > 0)
            Diagnostics.claim(4) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    j.append(DiagnosticEvent.STRUCTURED_SCHEMA_DETAIL, true, 1, 5, 6,
                        Diagnostics.runNumber(), Diagnostics.claimNumber())
                }
            }
            assertEquals(0, Diagnostics.claimNumber())
            assertTrue(j.snapshot().endsWith("|1|5|6|"+scopedRun+"|4"))
        }
        assertEquals(0,Diagnostics.runNumber())
    }

    @Test fun boundedRetainedRowsAndRestart() {
        var value = ""
        var now = 1_000_000_000L
        fun journal() = DiagnosticJournal({ now }, { value }, { value = it })
        val first = journal()
        repeat(2070) { first.append(DiagnosticEvent.WEB_EVIDENCE, false, it, 1, 2) }
        val rows = journal().snapshot().lines()
        assertEquals(2048, rows.size)
        assertTrue(rows.first().endsWith("|22|1|2|0|0"))
        assertTrue(rows.last().endsWith("|2069|1|2|0|0"))
        now += 8L * 24 * 60 * 60 * 1000
        assertEquals("", journal().snapshot())
        assertEquals("", value)
    }

    @Test fun modeAndClear() {
        var data = ""
        val j = DiagnosticJournal({ 100 }, { data }, { data = it })
        j.append(DiagnosticEvent.WORK_STARTED, false, 1, 0, 0)
        assertEquals("", j.snapshot())
        j.append(DiagnosticEvent.WORK_STARTED, true, 1, 0, 0)
        assertTrue(j.snapshot().contains("WORK_STARTED"))
        j.append(DiagnosticEvent.NETWORK_FAILURE, false, -1, 100000, 0)
        assertTrue(j.snapshot().endsWith("|0|10000|0|0|0"))
        j.clear()
        assertEquals("", j.snapshot())
    }

    @Test fun privateTextAndCorruptRowsAreNotExported() {
        var data = "100|Bearer-token-abc|0|0|0\n100|WEB_EVIDENCE|https://example.com/secret|1|0"
        val j = DiagnosticJournal({ 100 }, { data }, { data = it })
        j.append(DiagnosticEvent.WEB_EVIDENCE, false, 1, 0, 2)
        assertEquals("100|WEB_EVIDENCE|1|0|2|0|0", j.snapshot())
    }

    @Test fun detailedProviderMetadataUsesOnlyAllowlistedBoundedNumbers() {
        var data = "100|SDK_ANSWER|test@example.com|1|0"
        val j = DiagnosticJournal({ 100 }, { data }, { data = it })
        j.append(DiagnosticEvent.SDK_STREAM, false, 1, 1, 1)
        assertEquals("", j.snapshot())
        j.append(DiagnosticEvent.SDK_CITATION_REJECT, true, -1, 99999, 2)
        assertEquals("100|SDK_CITATION_REJECT|0|10000|2|0|0", j.snapshot())
    }
}
