package com.enoch02.viewer.rendering

import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.createBitmap
import com.artifex.mupdf.fitz.Cookie
import com.artifex.mupdf.fitz.DisplayList
import com.artifex.mupdf.fitz.Page
import com.artifex.mupdf.fitz.RectI
import com.artifex.mupdf.fitz.android.AndroidDrawDevice
import java.io.Closeable
import kotlin.math.min

/** Extra pixels rendered around each tile so bilinear filtering has neighbour data at tile edges. */
const val PAGE_TILE_BLEED_PIXELS = 1

/** Renders fixed-size bitmap tiles from a MuPDF page at the requested scale. */
class MuPdfPageTileRenderer(
    private val page: Page,
    private val fitWidth: Int,
) : Closeable {
    private val lock = Any()
    private val displayList: DisplayList = page.toDisplayList()

    init {
        require(fitWidth > 0) { "fitWidth must be positive" }
    }

    fun getPixelSize(scale: Int): PagePixelSize = synchronized(lock) {
        val bounds = transformedBounds(scale)
        PagePixelSize(bounds.x1 - bounds.x0, bounds.y1 - bounds.y0)
    }

    fun renderTile(tile: PageTile, scale: Int): Bitmap = synchronized(lock) {
        require(scale > 0) { "scale must be positive" }
        val bounds = transformedBounds(scale)
        val pageSize = PagePixelSize(bounds.x1 - bounds.x0, bounds.y1 - bounds.y0)
        require(tile.left >= 0 && tile.top >= 0) { "Tile origin must be non-negative" }
        require(tile.left < pageSize.width && tile.top < pageSize.height) {
            "Tile origin falls outside the page"
        }

        val renderBounds = tile.renderBounds(pageSize)
        require(renderBounds.width > 0 && renderBounds.height > 0) {
            "Tile dimensions must be positive"
        }

        val bitmap = createBitmap(renderBounds.width, renderBounds.height)
        val matrix = AndroidDrawDevice.fitPageWidth(page, fitWidth).scale(scale.toFloat())
        val device = AndroidDrawDevice(bitmap, renderBounds.left, renderBounds.top)

        try {
            displayList.run(device, matrix, null as Cookie?)
            device.close()
        } catch (exception: Exception) {
            bitmap.recycle()
            throw exception
        } finally {
            device.destroy()
        }

        bitmap
    }

    override fun close() = synchronized(lock) {
        displayList.destroy()
    }

    private fun transformedBounds(scale: Int): RectI {
        require(scale > 0) { "scale must be positive" }
        val matrix = AndroidDrawDevice.fitPageWidth(page, fitWidth).scale(scale.toFloat())
        return RectI(page.bounds.transform(matrix))
    }
}

data class PagePixelSize(
    val width: Int,
    val height: Int,
)

data class PageTileRenderBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** Bounds of the bitmap rendered for a tile, including bleed into neighbour tiles. */
fun PageTile.renderBounds(
    pageSize: PagePixelSize,
    bleed: Int = PAGE_TILE_BLEED_PIXELS,
): PageTileRenderBounds {
    require(bleed >= 0) { "bleed must be non-negative" }
    return PageTileRenderBounds(
        left = (left - bleed).coerceAtLeast(0),
        top = (top - bleed).coerceAtLeast(0),
        right = (left + width + bleed).coerceAtMost(pageSize.width),
        bottom = (top + height + bleed).coerceAtMost(pageSize.height),
    )
}

data class PageTile(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
) {
    init {
        require(width > 0 && height > 0) { "Tile dimensions must be positive" }
    }

    companion object {
        fun covering(pageSize: PagePixelSize, tileSize: Int): List<PageTile> {
            require(pageSize.width > 0 && pageSize.height > 0) { "Page dimensions must be positive" }
            require(tileSize > 0) { "tileSize must be positive" }

            return buildList {
                var top = 0
                while (top < pageSize.height) {
                    var left = 0
                    val height = min(tileSize, pageSize.height - top)
                    while (left < pageSize.width) {
                        val width = min(tileSize, pageSize.width - left)
                        add(PageTile(left, top, width, height))
                        left += tileSize
                    }
                    top += tileSize
                }
            }
        }
    }
}

data class PageTileKey(
    val documentKey: String,
    val pageIndex: Int,
    val fitWidth: Int,
    val scale: Int,
    val left: Int,
    val top: Int,
)

/** A byte-bounded cache for rendered page tiles. Evicted bitmaps are left for GC. */
class PageTileBitmapCache(
    maxSizeBytes: Int = defaultCacheSizeBytes(),
) {
    private val cache = object : LruCache<PageTileKey, Bitmap>(maxSizeBytes) {
        override fun sizeOf(key: PageTileKey, bitmap: Bitmap): Int = bitmap.allocationByteCount
    }

    init {
        require(maxSizeBytes > 0) { "maxSizeBytes must be positive" }
    }

    fun get(key: PageTileKey): Bitmap? = cache.get(key)?.takeUnless(Bitmap::isRecycled)

    fun put(key: PageTileKey, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    fun removePagesOutside(documentKey: String, retainedPages: Set<Int>) {
        cache.snapshot().keys
            .filter { key -> key.documentKey == documentKey && key.pageIndex !in retainedPages }
            .forEach(cache::remove)
    }

    fun clear() {
        cache.evictAll()
    }

    companion object {
        private fun defaultCacheSizeBytes(): Int {
            val maxMemoryBytes = Runtime.getRuntime().maxMemory().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            return (maxMemoryBytes / 16).coerceIn(8 * 1024 * 1024, 32 * 1024 * 1024)
        }
    }
}
