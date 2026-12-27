package com.enoch02.resources.documents

import com.enoch02.resources.archive.convert.CbrConversionFailure
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val SCAN_SOFT_DEADLINE_MILLIS = 9 * 60 * 1000L

internal class ScanDeadline(
    private val deadlineNanos: Long,
    private val nowNanos: () -> Long = { System.nanoTime() }
) {
    fun isExpired(): Boolean = nowNanos() >= deadlineNanos

    companion object {
        fun afterMillis(
            durationMillis: Long,
            nowNanos: () -> Long = { System.nanoTime() }
        ): ScanDeadline {
            require(durationMillis > 0L)
            val durationNanos = TimeUnit.MILLISECONDS.toNanos(durationMillis)
            return ScanDeadline(nowNanos() + durationNanos, nowNanos)
        }
    }
}

internal sealed interface ScanConversionResult<out D> {
    data class Converted<D>(val document: D) : ScanConversionResult<D>
    data class Failed(val failures: List<CbrConversionFailure>) : ScanConversionResult<Nothing>
}

internal data class IncrementalScanOutcome(
    val convertedCount: Int,
    val failedCount: Int,
    val failures: List<CbrConversionFailure>,
    val timedOut: Boolean = false
)

internal suspend fun <D, C> runIncrementalScan(
    pendingDocuments: List<D>,
    cbrCandidates: List<C>,
    onProgress: suspend (Int) -> Unit,
    insertPendingDocuments: suspend (
        documents: List<D>,
        onDocumentInserted: suspend () -> Unit
    ) -> Boolean,
    convertCbr: suspend (C) -> ScanConversionResult<D>,
    insertConvertedDocument: suspend (
        document: D,
        onDocumentInserted: suspend () -> Unit
    ) -> Unit,
    deadline: ScanDeadline? = null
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

    val pendingCompleted = insertPendingDocuments(pendingDocuments) {
        advanceProgress()
    }
    var timedOut = !pendingCompleted

    var convertedCount = 0
    var failedCount = 0
    val failures = mutableListOf<CbrConversionFailure>()

    for ((index, candidate) in cbrCandidates.withIndex()) {
        val processedAnyBeforeCandidate = pendingDocuments.isNotEmpty() || index > 0
        if (deadline?.isExpired() == true && processedAnyBeforeCandidate) {
            timedOut = true
            break
        }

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
        failures = failures,
        timedOut = timedOut
    )
}
