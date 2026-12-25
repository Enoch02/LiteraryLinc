package com.enoch02.coverfile

import java.io.File

const val COVER_CLEANUP_GRACE_PERIOD_MILLIS = 60_000L

data class CoverCleanupSummary(
    val fileCount: Int,
    val totalBytes: Long
) {
    val isEmpty: Boolean
        get() = fileCount == 0

    companion object {
        val EMPTY = CoverCleanupSummary(fileCount = 0, totalBytes = 0L)
    }
}

internal fun findUnusedCoverFiles(
    coverFiles: List<File>,
    referencedNames: Collection<String?>,
    nowMillis: Long = System.currentTimeMillis(),
    gracePeriodMillis: Long = COVER_CLEANUP_GRACE_PERIOD_MILLIS
): List<File> {
    val referenced = referencedNames
        .filterNot { it.isNullOrBlank() }
        .toSet()
    val cutoffMillis = nowMillis - gracePeriodMillis

    return coverFiles.filter { file ->
        file.isFile &&
            file.name !in referenced &&
            file.lastModified() <= cutoffMillis
    }
}

internal fun summarizeCoverFiles(files: List<File>): CoverCleanupSummary {
    return CoverCleanupSummary(
        fileCount = files.size,
        totalBytes = files.sumOf { it.length() }
    )
}
