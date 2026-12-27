package com.enoch02.resources.documents

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest

private const val TAG = "DocumentId"
private const val HASH_BUFFER_BYTES = 256 * 1024

internal fun md5Hex(input: InputStream): String {
    val md = MessageDigest.getInstance("MD5")
    val buffer = ByteArray(HASH_BUFFER_BYTES)

    while (true) {
        val bytesRead = input.read(buffer)
        if (bytesRead == -1) break
        md.update(buffer, 0, bytesRead)
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

internal fun getDirectoryDocumentMd5(uri: Uri): String? {
    return try {
        md5Hex(ByteArrayInputStream(uri.toString().toByteArray(Charsets.UTF_8)))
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
        val inputStream: InputStream = contentResolver.openInputStream(this.uri) ?: return null

        inputStream.use { stream ->
            md5Hex(stream)
        }
    } catch (e: Exception) {
        Log.e(TAG, "Could not generate MD5 for ${this.name}: ${e.message}")
        null
    }
}
