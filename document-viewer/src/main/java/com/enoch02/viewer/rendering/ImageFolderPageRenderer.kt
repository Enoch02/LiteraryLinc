package com.enoch02.viewer.rendering

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.core.graphics.scale

private const val TAG = "ImageFolderRenderer"
private const val MAX_BITMAP_SAMPLE_SIZE = 64

internal data class ImageSourceSize(
    val width: Int,
    val height: Int,
)

internal fun fitWidthPageSize(
    sourceWidth: Int,
    sourceHeight: Int,
    fitWidth: Int,
    scale: Int,
): PagePixelSize? {
    if (sourceWidth <= 0 || sourceHeight <= 0 || fitWidth <= 0 || scale <= 0) return null

    val width = fitWidth * scale
    val height = max(
        1,
        (sourceHeight.toDouble() * width / sourceWidth).roundToInt(),
    )
    return PagePixelSize(width = width, height = height)
}

internal fun bitmapSampleSize(
    sourceWidth: Int,
    sourceHeight: Int,
    targetWidth: Int,
    targetHeight: Int,
): Int {
    if (
        sourceWidth <= 0 ||
        sourceHeight <= 0 ||
        targetWidth <= 0 ||
        targetHeight <= 0
    ) return 1

    var sampleSize = 1
    while (
        sampleSize < MAX_BITMAP_SAMPLE_SIZE &&
        sourceWidth / (sampleSize * 2) >= targetWidth &&
        sourceHeight / (sampleSize * 2) >= targetHeight
    ) {
        sampleSize *= 2
    }
    return sampleSize
}

/** Decodes and scales image pages from a folder as single-bitmap tiles. */
class ImageFolderPageRenderer(
    private val contentResolver: ContentResolver,
    private val imageUri: Uri,
    private val fitWidth: Int,
) {
    private val lock = Any()
    private var sourceSize: ImageSourceSize? = null

    fun getPixelSize(scale: Int = 1): PagePixelSize? = synchronized(lock) {
        val source = loadSourceSizeLocked() ?: return null
        return fitWidthPageSize(source.width, source.height, fitWidth, scale)
    }

    fun getSourceSize(): PagePixelSize? = synchronized(lock) {
        val source = loadSourceSizeLocked() ?: return null
        PagePixelSize(source.width, source.height)
    }

    fun renderPage(scale: Int = 1): Bitmap? = synchronized(lock) {
        require(scale > 0) { "scale must be positive" }
        val source = loadSourceSizeLocked() ?: return null
        val target = fitWidthPageSize(source.width, source.height, fitWidth, scale)
            ?: return null
        return decodeScaledLocked(source, target)
    }

    fun renderToFit(target: PagePixelSize): Bitmap? = synchronized(lock) {
        if (target.width <= 0 || target.height <= 0) return null
        val source = loadSourceSizeLocked() ?: return null
        return decodeScaledLocked(source, target)
    }

    private fun loadSourceSizeLocked(): ImageSourceSize? {
        sourceSize?.let { return it }

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            val stream = contentResolver.openInputStream(imageUri) ?: return null
            stream.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read image bounds for $imageUri", e)
            return null
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Out of memory reading image bounds for $imageUri", e)
            return null
        }

        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return ImageSourceSize(options.outWidth, options.outHeight).also {
            sourceSize = it
        }
    }

    private fun decodeScaledLocked(
        source: ImageSourceSize,
        target: PagePixelSize,
    ): Bitmap? {
        val options = BitmapFactory.Options().apply {
            inSampleSize = bitmapSampleSize(
                sourceWidth = source.width,
                sourceHeight = source.height,
                targetWidth = target.width,
                targetHeight = target.height,
            )
        }
        val decoded = try {
            contentResolver.openInputStream(imageUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not decode image $imageUri", e)
            null
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Out of memory decoding image $imageUri", e)
            null
        } ?: return null

        if (decoded.width == target.width && decoded.height == target.height) return decoded

        return try {
            val scaled = decoded.scale(target.width, target.height)

            if (scaled !== decoded) decoded.recycle()
            scaled
        } catch (e: OutOfMemoryError) {
            Log.e(TAG, "Out of memory scaling image $imageUri", e)
            decoded.recycle()
            null
        }
    }
}
