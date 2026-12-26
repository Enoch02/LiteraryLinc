package com.enoch02.resources.documents

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.InputStream
import java.security.MessageDigest

private const val TAG = "DocumentId"

internal fun getDirectoryDocumentMd5(uri: Uri): String? {
    return try {
        val md = MessageDigest.getInstance("MD5")
        md.update(uri.toString().toByteArray(Charsets.UTF_8))
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        Log.e(TAG, "Could not generate MD5 for directory $uri: ${e.message}")
        null
    }
}

/**
 * Generate document file MD5
 *
 * @param contentResolver The content resolver.
 * @return A [String] of the MD5 or null if no MD5 can be obtained.
 */
fun DocumentFile.getDocumentFileMd5(contentResolver: ContentResolver): String? {
    return try {
        val md = MessageDigest.getInstance("MD5")
        val inputStream: InputStream = contentResolver.openInputStream(this.uri) ?: return null

        inputStream.use { stream ->
            val buffer = ByteArray(1024)
            var bytesRead: Int

            while (stream.read(buffer).also { bytesRead = it } != -1) {
                md.update(buffer, 0, bytesRead)
            }
        }

        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        Log.e(TAG, "Could not generate MD5 for ${this.name}: ${e.message}")
        null
    }
}
