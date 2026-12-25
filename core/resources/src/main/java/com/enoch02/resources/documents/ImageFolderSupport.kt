package com.enoch02.resources.documents

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.enoch02.resources.extensions.naturalCompare
import java.util.Locale

private const val TAG = "ImageFolderSupport"

private val folderImageExtensions = setOf(
    "jpg",
    "jpeg",
    "png",
    "webp",
    "avif"
)

internal fun isFolderImageName(name: String?): Boolean {
    val fileName = name?.trim().orEmpty()

    if (fileName.isEmpty() || fileName.startsWith(".")) return false
    val extension = fileName.substringAfterLast('.', missingDelimiterValue = "")
        .lowercase(Locale.ROOT)
    return extension in folderImageExtensions
}

internal fun <T> sortByNameNaturally(
    items: List<T>,
    nameOf: (T) -> String?
): List<T> = items.sortedWith { first, second ->
    nameOf(first).orEmpty().trim().naturalCompare(nameOf(second).orEmpty().trim())
}

internal fun listImageFolderFiles(context: Context, directoryUri: Uri): List<DocumentFile> {
    return try {
        val directory = DocumentFile.fromTreeUri(context, directoryUri) ?: return emptyList()
        if (!directory.exists() || !directory.isDirectory) return emptyList()

        val images = directory.listFiles()
            .filter { it.isFile && isFolderImageName(it.name) }

        sortByNameNaturally(images) { it.name }
    } catch (e: Exception) {
        Log.w(TAG, "Could not list images in $directoryUri", e)
        emptyList()
    }
}

fun listImageFolderImageUris(context: Context, directoryUri: Uri): List<Uri> =
    listImageFolderFiles(context, directoryUri).map { it.uri }
