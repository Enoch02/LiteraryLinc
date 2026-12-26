package com.enoch02.resources.workers.file_scan

import androidx.work.Data
import androidx.work.workDataOf
import com.enoch02.resources.archive.convert.encodeConversionFailures
import com.enoch02.resources.documents.CbrConversionSummary

internal fun CbrConversionSummary.toWorkData(): Data = workDataOf(
    CBR_CONVERSION_CONVERTED_COUNT_KEY to convertedCount,
    CBR_CONVERSION_FAILED_COUNT_KEY to failedCount,
    CBR_CONVERSION_FAILURES_KEY to encodeConversionFailures(failures)
)
