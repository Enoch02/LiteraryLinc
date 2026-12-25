package com.enoch02.resources.workers.file_scan.util

import java.io.InputStream
import java.io.OutputStream

internal const val MAX_FALLBACK_COPY_BYTES = 1024L * 1024 * 1024
internal const val MIN_FREE_CACHE_BYTES = 128L * 1024 * 1024

private const val COPY_BUFFER_BYTES = 256 * 1024

/**
 * Returns the byte limit for copying a non-seekable CBZ into the cache, or null when
 * the copy should be skipped.
 */
internal fun fallbackCopyLimit(knownSize: Long?, availableBytes: Long): Long? {
    val availableAfterCopy = availableBytes - MIN_FREE_CACHE_BYTES
    if (availableAfterCopy <= 0) return null

    val limit = minOf(MAX_FALLBACK_COPY_BYTES, availableAfterCopy)
    if (knownSize != null && knownSize > limit) return null
    return limit
}

/**
 * Copies [input] to [output] up to [limit] bytes.
 *
 * @return true when the whole stream was copied, false when the limit was exceeded.
 */
internal fun copyWithLimit(input: InputStream, output: OutputStream, limit: Long): Boolean {
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read == -1) return true
        total += read
        if (total > limit) return false
        output.write(buffer, 0, read)
    }
}
