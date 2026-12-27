package com.enoch02.resources.documents

import com.enoch02.resources.archive.convert.CbrConversionFailure
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface ScanConversionResult<out D> {
    data class Converted<D>(val document: D) : ScanConversionResult<D>
    data class Failed(val failures: List<CbrConversionFailure>) : ScanConversionResult<Nothing>
}

internal data class IncrementalScanOutcome(
    val convertedCount: Int,
    val failedCount: Int,
    val failures: List<CbrConversionFailure>
)

internal suspend fun <D, C> runIncrementalScan(
    pendingDocuments: List<D>,
    cbrCandidates: List<C>,
    onProgress: suspend (Int) -> Unit,
    insertPendingDocuments: suspend (
        documents: List<D>,
        onDocumentInserted: suspend () -> Unit
    ) -> Unit,
    convertCbr: suspend (C) -> ScanConversionResult<D>,
    insertConvertedDocument: suspend (
        document: D,
        onDocumentInserted: suspend () -> Unit
    ) -> Unit
): IncrementalScanOutcome {
    val totalUnits = pendingDocuments.size + cbrCandidates.size * 2
    if (totalUnits == 0) {
        return IncrementalScanOutcome(0, 0, emptyList())
    }

    val progressMutex = Mutex()
    var completedUnits = 0
    var lastReportedProgress = 0

    suspend fun advanceProgress(units: Int = 1) {
        progressMutex.withLock {
            completedUnits += units
            val progress = ((completedUnits.toDouble() / totalUnits) * 100).toInt()
            if (progress > lastReportedProgress) {
                lastReportedProgress = progress
                onProgress(progress)
            }
        }
    }

    onProgress(0)

    insertPendingDocuments(pendingDocuments) {
        advanceProgress()
    }

    var convertedCount = 0
    var failedCount = 0
    val failures = mutableListOf<CbrConversionFailure>()

    for (candidate in cbrCandidates) {
        when (val result = convertCbr(candidate)) {
            is ScanConversionResult.Converted -> {
                convertedCount++
                advanceProgress()
                insertConvertedDocument(result.document) {
                    advanceProgress()
                }
            }

            is ScanConversionResult.Failed -> {
                failedCount++
                failures += result.failures
                advanceProgress(units = 2)
            }
        }
    }

    return IncrementalScanOutcome(
        convertedCount = convertedCount,
        failedCount = failedCount,
        failures = failures
    )
}
