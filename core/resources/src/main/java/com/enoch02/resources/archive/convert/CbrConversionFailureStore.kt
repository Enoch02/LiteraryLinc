package com.enoch02.resources.archive.convert

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

internal const val CBR_FAILURE_PREFS_NAME = "cbr_conversion_failures"
private const val RECORD_DELIMITER = '|'
private const val REASON_DELIMITER = ','

internal data class CbrConversionFailureRecord(
    val uri: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val reasons: List<CbrConversionReason>
)

internal fun encodeCbrConversionFailureRecord(record: CbrConversionFailureRecord): String =
    listOf(
        record.sizeBytes.toString(),
        record.lastModifiedMillis.toString(),
        record.reasons.joinToString(REASON_DELIMITER.toString()) { it.name }
    ).joinToString(RECORD_DELIMITER.toString())

internal fun decodeCbrConversionFailureRecord(
    uri: String,
    encoded: String?
): CbrConversionFailureRecord? {
    if (uri.isBlank() || encoded.isNullOrBlank()) return null

    val parts = encoded.split(RECORD_DELIMITER, limit = 3)
    if (parts.size != 3) return null

    val sizeBytes = parts[0].toLongOrNull() ?: return null
    val lastModifiedMillis = parts[1].toLongOrNull() ?: return null
    val reasons = parts[2]
        .split(REASON_DELIMITER)
        .mapNotNull { name ->
            CbrConversionReason.entries.firstOrNull { reason -> reason.name == name }
        }
        .distinct()
    if (reasons.isEmpty()) return null

    return CbrConversionFailureRecord(
        uri = uri,
        sizeBytes = sizeBytes,
        lastModifiedMillis = lastModifiedMillis,
        reasons = reasons
    )
}

internal fun shouldRememberCbrConversionFailure(
    reasons: List<CbrConversionReason>
): Boolean {
    if (reasons.isEmpty()) return false
    return reasons.all { reason ->
        when (reason) {
            CbrConversionReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE,
            CbrConversionReason.CORRUPT_ARCHIVE,
            CbrConversionReason.NO_IMAGES -> true

            CbrConversionReason.INSUFFICIENT_STORAGE,
            CbrConversionReason.TARGET_EXISTS,
            CbrConversionReason.WRITE_PERMISSION_DENIED,
            CbrConversionReason.SOURCE_DELETE_FAILED,
            CbrConversionReason.IO_FAILURE -> false
        }
    }
}

internal fun isSameCbrFile(
    record: CbrConversionFailureRecord,
    uri: String,
    sizeBytes: Long,
    lastModifiedMillis: Long
): Boolean =
    record.uri == uri &&
            record.sizeBytes == sizeBytes &&
            record.lastModifiedMillis == lastModifiedMillis

internal class CbrConversionFailureStore(
    private val preferences: SharedPreferences
) {
    constructor(context: Context) : this(
        context.getSharedPreferences(CBR_FAILURE_PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun isKnownFailure(
        uri: String,
        sizeBytes: Long,
        lastModifiedMillis: Long
    ): Boolean {
        val record = decodeCbrConversionFailureRecord(uri, preferences.getString(uri, null))
            ?: return false
        if (isSameCbrFile(record, uri, sizeBytes, lastModifiedMillis)) return true
        clear(uri)
        return false
    }

    fun recordFailure(
        uri: String,
        sizeBytes: Long,
        lastModifiedMillis: Long,
        reasons: List<CbrConversionReason>
    ): Boolean {
        if (!shouldRememberCbrConversionFailure(reasons)) {
            clear(uri)
            return false
        }
        val record = CbrConversionFailureRecord(
            uri = uri,
            sizeBytes = sizeBytes,
            lastModifiedMillis = lastModifiedMillis,
            reasons = reasons.distinct()
        )
        preferences.edit(commit = true) {
            putString(uri, encodeCbrConversionFailureRecord(record))
        }
        return true
    }

    fun clear(uri: String) {
        if (!preferences.contains(uri)) {
            return
        }
        preferences.edit(commit = true) { remove(uri) }
    }

    fun clearAll() {
        preferences.edit(commit = true) { clear() }
    }
}
