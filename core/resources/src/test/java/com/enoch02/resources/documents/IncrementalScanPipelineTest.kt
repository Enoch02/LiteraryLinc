package com.enoch02.resources.documents

import com.enoch02.resources.archive.convert.CbrConversionFailure
import com.enoch02.resources.archive.convert.CbrConversionReason
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
        assertTrue(progress.isEmpty())
    }
}
