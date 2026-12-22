package com.enoch02.coverfile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

internal fun decodeCoverBitmap(file: File): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val options = BitmapFactory.Options().apply {
        inSampleSize = coverSampleSize(bounds.outWidth, bounds.outHeight)
    }
    val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
    return decoded.applyExifOrientation(file)
}

internal fun saveCoverBitmap(bitmap: Bitmap, destination: File) {
    destination.parentFile?.mkdirs()

    val target = targetCoverSize(bitmap.width, bitmap.height)
    var scaled = if (target.width == bitmap.width && target.height == bitmap.height) {
        bitmap
    } else {
        Bitmap.createScaledBitmap(bitmap, target.width, target.height, true)
    }

    if (scaled.hasAlpha()) {
        val opaque = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        Canvas(opaque).apply {
            drawColor(Color.WHITE)
            drawBitmap(scaled, 0f, 0f, null)
        }
        if (scaled !== bitmap) scaled.recycle()
        scaled = opaque
    }

    val temporary = File(destination.parentFile, "${destination.name}.tmp")
    try {
        val saved = FileOutputStream(temporary).use { output ->
            scaled.compress(Bitmap.CompressFormat.JPEG, COVER_JPEG_QUALITY, output)
        }
        if (!saved) throw IOException("Failed to compress cover image")

        if (!temporary.renameTo(destination)) {
            temporary.copyTo(destination, overwrite = true)
            temporary.delete()
        }
    } catch (e: IOException) {
        temporary.delete()
        throw e
    } finally {
        if (scaled !== bitmap) scaled.recycle()
    }
}

internal fun optimizeCoverFile(file: File): Boolean {
    if (!file.isFile || file.name.endsWith(".tmp")) return false

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (!coverNeedsOptimization(
            width = bounds.outWidth,
            height = bounds.outHeight,
            fileSizeBytes = file.length(),
            isJpeg = file.hasJpegSignature()
        )
    ) {
        return false
    }

    val bitmap = decodeCoverBitmap(file) ?: return false
    return try {
        saveCoverBitmap(bitmap, file)
        true
    } catch (e: Exception) {
        false
    } finally {
        bitmap.recycle()
    }
}

private fun Bitmap.applyExifOrientation(file: File): Bitmap {
    val rotation = try {
        when (
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } catch (e: Exception) {
        0f
    }
    if (rotation == 0f) return this

    val rotated = Bitmap.createBitmap(
        this,
        0,
        0,
        width,
        height,
        Matrix().apply { postRotate(rotation) },
        true
    )
    if (rotated !== this) recycle()
    return rotated
}

private fun File.hasJpegSignature(): Boolean {
    return try {
        inputStream().use { stream ->
            val header = ByteArray(2)
            stream.read(header) == 2 &&
                header[0] == 0xFF.toByte() &&
                header[1] == 0xD8.toByte()
        }
    } catch (e: IOException) {
        false
    }
}
