package com.enoch02.coverfile

import kotlin.math.roundToInt

internal const val MAX_COVER_WIDTH = 612
internal const val MAX_COVER_HEIGHT = 816
internal const val COVER_JPEG_QUALITY = 80
internal const val MAX_COVER_FILE_BYTES = 200L * 1024

internal data class CoverDimensions(val width: Int, val height: Int)

internal fun targetCoverSize(width: Int, height: Int): CoverDimensions {
    if (width <= 0 || height <= 0) return CoverDimensions(width, height)

    val scale = minOf(
        MAX_COVER_WIDTH.toDouble() / width,
        MAX_COVER_HEIGHT.toDouble() / height,
        1.0
    )
    if (scale >= 1.0) return CoverDimensions(width, height)

    return CoverDimensions(
        width = (width * scale).roundToInt().coerceAtLeast(1),
        height = (height * scale).roundToInt().coerceAtLeast(1)
    )
}

internal fun coverSampleSize(width: Int, height: Int): Int {
    var sampleSize = 1
    while (
        width / sampleSize > MAX_COVER_WIDTH * 2 ||
        height / sampleSize > MAX_COVER_HEIGHT * 2
    ) {
        sampleSize *= 2
    }
    return sampleSize
}

internal fun coverNeedsOptimization(
    width: Int,
    height: Int,
    fileSizeBytes: Long,
    isJpeg: Boolean
): Boolean {
    if (width <= 0 || height <= 0) return false
    if (width > MAX_COVER_WIDTH || height > MAX_COVER_HEIGHT) return true
    return fileSizeBytes > MAX_COVER_FILE_BYTES && !isJpeg
}
