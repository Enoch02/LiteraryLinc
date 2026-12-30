package com.enoch02.viewer.rendering

import com.enoch02.settings.PageScaleMode
import kotlin.math.min

data class PagePlacement(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

fun computePagePlacement(
    pageWidth: Int,
    pageHeight: Int,
    viewportWidth: Float,
    viewportHeight: Float,
    scaleMode: PageScaleMode,
): PagePlacement? {
    if (pageWidth <= 0 || pageHeight <= 0 || viewportWidth <= 0f || viewportHeight <= 0f) {
        return null
    }

    val scale = when (scaleMode) {
        PageScaleMode.FIT_SCREEN -> min(
            viewportWidth / pageWidth,
            viewportHeight / pageHeight,
        )
        PageScaleMode.FIT_WIDTH -> viewportWidth / pageWidth
        PageScaleMode.FIT_HEIGHT -> viewportHeight / pageHeight
    }
    val width = pageWidth * scale
    val height = pageHeight * scale
    val left = when (scaleMode) {
        PageScaleMode.FIT_SCREEN, PageScaleMode.FIT_HEIGHT -> (viewportWidth - width) / 2f
        PageScaleMode.FIT_WIDTH -> 0f
    }
    val top = when (scaleMode) {
        PageScaleMode.FIT_SCREEN -> (viewportHeight - height) / 2f
        PageScaleMode.FIT_WIDTH -> if (height < viewportHeight) {
            (viewportHeight - height) / 2f
        } else {
            0f
        }
        PageScaleMode.FIT_HEIGHT -> 0f
    }
    return PagePlacement(left = left, top = top, width = width, height = height)
}
