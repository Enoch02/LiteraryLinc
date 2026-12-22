package com.enoch02.viewer.model

import com.enoch02.viewer.rendering.PagePixelSize
import kotlin.math.roundToInt

object PageImageExport {
    const val DEFAULT_MAX_DIMENSION = 2400
    const val PNG_MIME_TYPE = "image/png"

    private val invalidFileNameChars = Regex("""[\\/:*?"<>|]""")

    fun buildFileName(title: String, pageNumber: Int): String {
        val baseName = title
            .substringBeforeLast('.')
            .replace(invalidFileNameChars, "_")
            .trim()
            .ifBlank { "document" }

        return "${baseName}_page_${pageNumber.coerceAtLeast(1)}.png"
    }

    fun targetPixelSize(width: Float, height: Float, maxDimension: Int): PagePixelSize? {
        if (width <= 0f || height <= 0f || maxDimension <= 0) return null

        val scale = maxDimension / maxOf(width, height)
        return PagePixelSize(
            width = (width * scale).roundToInt().coerceAtLeast(1),
            height = (height * scale).roundToInt().coerceAtLeast(1),
        )
    }
}
