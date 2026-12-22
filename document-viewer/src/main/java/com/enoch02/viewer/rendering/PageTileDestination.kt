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
 * Computes integer destination bounds for a tile. Adjacent tiles round their shared
 * edges to the same pixel, which prevents subpixel seams when the page is scaled down.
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
    val outputWidth = basePageSize.width * frameScale
    val outputHeight = basePageSize.height * frameScale
    val scaleX = pageWidth / outputWidth
    val scaleY = pageHeight / outputHeight

    return TileDestination(
        left = (pageLeft + tile.left * scaleX).roundToInt(),
        top = (pageTop + tile.top * scaleY).roundToInt(),
        right = (pageLeft + (tile.left + tile.width) * scaleX).roundToInt(),
        bottom = (pageTop + (tile.top + tile.height) * scaleY).roundToInt(),
    )
}
