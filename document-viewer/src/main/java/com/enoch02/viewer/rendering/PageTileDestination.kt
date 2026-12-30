package com.enoch02.viewer.rendering

import kotlin.math.roundToInt

/** Pixel-aligned destination bounds for a rendered tile inside the viewport. */
data class TileDestination(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * Computes integer destination bounds for a tile, including its render bleed. Adjacent
 * destinations overlap so bilinear filtering near a tile edge samples real neighbour
 * pixels instead of clamped edge pixels, while shared logical edges still map to the
 * same destination pixel.
 */
fun computeTileDestination(
    tile: PageTile,
    basePageSize: PagePixelSize,
    frameScale: Int,
    pageLeft: Float,
    pageTop: Float,
    pageWidth: Float,
    pageHeight: Float,
): TileDestination {
    val outputSize = PagePixelSize(
        width = basePageSize.width * frameScale,
        height = basePageSize.height * frameScale,
    )
    val scaleX = pageWidth / outputSize.width
    val scaleY = pageHeight / outputSize.height
    val renderBounds = tile.renderBounds(outputSize)

    return TileDestination(
        left = (pageLeft + renderBounds.left * scaleX).roundToInt(),
        top = (pageTop + renderBounds.top * scaleY).roundToInt(),
        right = (pageLeft + renderBounds.right * scaleX).roundToInt(),
        bottom = (pageTop + renderBounds.bottom * scaleY).roundToInt(),
    )
}
