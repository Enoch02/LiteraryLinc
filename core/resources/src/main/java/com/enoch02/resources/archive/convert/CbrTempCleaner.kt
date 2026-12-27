package com.enoch02.resources.archive.convert

import androidx.documentfile.provider.DocumentFile
import java.io.File

internal const val CBR_TEMP_SOURCE_PREFIX = "cbr-convert-"
internal const val CBR_TEMP_SOURCE_SUFFIX = ".cbr"
internal const val CBR_TEMP_STAGED_SUFFIX = ".cbr-convert.tmp"
internal const val CBR_TEMP_STALE_AGE_MILLIS = 60 * 60 * 1000L

internal fun isCbrCacheTempName(name: String?): Boolean {
    if (name == null) return false
    return name.startsWith(CBR_TEMP_SOURCE_PREFIX) &&
        name.endsWith(CBR_TEMP_SOURCE_SUFFIX, ignoreCase = true)
}

private val cbrStagedTempNameRegex = Regex(
    """\.cbr-convert(?: \(\d+\))?\.tmp$""",
    RegexOption.IGNORE_CASE
)

internal fun isCbrStagedTempName(name: String?): Boolean =
    name != null && cbrStagedTempNameRegex.containsMatchIn(name)

private fun isOlderThan(
    lastModifiedMillis: Long,
    nowMillis: Long,
    staleAgeMillis: Long
): Boolean =
    lastModifiedMillis > 0L && nowMillis - lastModifiedMillis > staleAgeMillis

internal fun isStaleCbrCacheTemp(
    file: File,
    nowMillis: Long,
    staleAgeMillis: Long = CBR_TEMP_STALE_AGE_MILLIS
): Boolean =
    isCbrCacheTempName(file.name) &&
        isOlderThan(file.lastModified(), nowMillis, staleAgeMillis)

internal fun isStaleCbrStagedTemp(
    name: String?,
    lastModifiedMillis: Long,
    nowMillis: Long,
    staleAgeMillis: Long = CBR_TEMP_STALE_AGE_MILLIS
): Boolean =
    isCbrStagedTempName(name) &&
        isOlderThan(lastModifiedMillis, nowMillis, staleAgeMillis)

internal fun cleanStaleCbrCacheFiles(
    cacheDir: File,
    nowMillis: Long = System.currentTimeMillis(),
    staleAgeMillis: Long = CBR_TEMP_STALE_AGE_MILLIS
): Long {
    val files = cacheDir.listFiles() ?: return 0L
    var reclaimedBytes = 0L
    for (file in files) {
        if (!file.isFile || !isStaleCbrCacheTemp(file, nowMillis, staleAgeMillis)) continue
        val size = file.length()
        val deleted = try {
            file.delete()
        } catch (_: Exception) {
            false
        }
        if (deleted) reclaimedBytes += size
    }
    return reclaimedBytes
}

internal fun deleteStaleCbrStagedTempFile(
    document: DocumentFile,
    nowMillis: Long = System.currentTimeMillis()
): Boolean {
    if (!isStaleCbrStagedTemp(document.name, document.lastModified(), nowMillis)) return false
    return try {
        document.delete()
    } catch (_: Exception) {
        false
    }
}
