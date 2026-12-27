package com.enoch02.resources.documents

import com.enoch02.resources.archive.convert.CbrConversionFailure
import com.enoch02.resources.archive.convert.CbrConversionReason
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncrementalScanPipelineTest {

    @Test
    fun insertsPendingDocumentsBeforeConvertingAndInsertsEachConversionImmediately() = runBlocking {
        val events = mutableListOf<String>()
        val progress = mutableListOf<Int>()
        val failure = CbrConversionFailure("broken.cbr", CbrConversionReason.CORRUPT_ARCHIVE)

        val outcome = runIncrementalScan(
            pendingDocuments = listOf("book-1", "book-2"),
            cbrCandidates = listOf("first.cbr", "broken.cbr", "second.cbr"),
            onProgress = { progress += it },
            insertPendingDocuments = { documents, onInserted ->
                for (document in documents) {
                    events += "insert:$document"
                    onInserted()
                }
                true
            },
            convertCbr = { candidate ->
                events += "convert:$candidate"
                when (candidate) {
                    "first.cbr" -> ScanConversionResult.Converted("first.cbz")
                    "broken.cbr" -> ScanConversionResult.Failed(listOf(failure))
                    else -> ScanConversionResult.Converted("second.cbz")
                }
            },
            insertConvertedDocument = { document, onInserted ->
                events += "insert:$document"
                onInserted()
            }
        )

        assertEquals(
            listOf(
                "insert:book-1",
                "insert:book-2",
                "convert:first.cbr",
                "insert:first.cbz",
                "convert:broken.cbr",
                "convert:second.cbr",
                "insert:second.cbz"
            ),
            events
        )
        assertEquals(2, outcome.convertedCount)
        assertEquals(1, outcome.failedCount)
        assertEquals(listOf(failure), outcome.failures)
        assertFalse(outcome.timedOut)
        assertEquals(0, progress.first())
        assertEquals(100, progress.last())
        assertTrue(progress.zipWithNext().all { (first, second) -> first <= second })
    }

    @Test
    fun skipsProgressWhenThereIsNoScanWork() = runBlocking {
        val progress = mutableListOf<Int>()

        val outcome = runIncrementalScan(
            pendingDocuments = emptyList<String>(),
            cbrCandidates = emptyList<String>(),
            onProgress = { progress += it },
            insertPendingDocuments = { _, _ -> error("should not insert") },
            convertCbr = { error("should not convert") },
            insertConvertedDocument = { _, _ -> error("should not insert") }
        )

        assertEquals(0, outcome.convertedCount)
        assertEquals(0, outcome.failedCount)
        assertTrue(outcome.failures.isEmpty())
        assertFalse(outcome.timedOut)
        assertTrue(progress.isEmpty())
    }

    @Test
    fun stopsBeforeNextConversionWhenDeadlineExpires() = runBlocking {
        var nowNanos = 0L
        val deadline = ScanDeadline.afterMillis(10L, nowNanos = { nowNanos })
        val events = mutableListOf<String>()

        val outcome = runIncrementalScan(
            pendingDocuments = emptyList<String>(),
            cbrCandidates = listOf("first.cbr", "second.cbr"),
            onProgress = {},
            insertPendingDocuments = { _, _ -> true },
            convertCbr = { candidate ->
                events += "convert:$candidate"
                nowNanos = 10_000_000L
                ScanConversionResult.Converted("$candidate.cbz")
            },
            insertConvertedDocument = { document, onInserted ->
                events += "insert:$document"
                onInserted()
            },
            deadline = deadline
        )

        assertEquals(listOf("convert:first.cbr", "insert:first.cbr.cbz"), events)
        assertEquals(1, outcome.convertedCount)
        assertTrue(outcome.timedOut)
    }

    @Test
    fun reportsTimeoutWhenPendingInsertionsStopEarly() = runBlocking {
        var nowNanos = 0L
        val deadline = ScanDeadline.afterMillis(10L, nowNanos = { nowNanos })
        val inserted = mutableListOf<String>()

        val outcome = runIncrementalScan(
            pendingDocuments = listOf("book-1", "book-2"),
            cbrCandidates = listOf("first.cbr"),
            onProgress = {},
            insertPendingDocuments = { documents, onInserted ->
                var launched = 0
                for (document in documents) {
                    if (launched > 0 && deadline.isExpired()) break
                    launched++
                    inserted += document
                    onInserted()
                    nowNanos = 10_000_000L
                }
                launched == documents.size
            },
            convertCbr = { error("should not convert after timeout") },
            insertConvertedDocument = { _, _ -> error("should not insert") },
            deadline = deadline
        )

        assertEquals(listOf("book-1"), inserted)
        assertTrue(outcome.timedOut)
    }
}
