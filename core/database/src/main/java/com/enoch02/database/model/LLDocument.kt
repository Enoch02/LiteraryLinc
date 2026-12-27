package com.enoch02.database.model

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Date

@Entity(tableName = "documents")
data class LLDocument(
    @PrimaryKey
    val id: String,
    val contentUri: Uri?,
    val name: String,
    val cover: String = "",
    val author: String = "",
    @ColumnInfo(defaultValue = "''")
    val seriesName: String = "",
    @ColumnInfo(name = "seriesVolume")
    val seriesEntry: Int? = null,
    @ColumnInfo(defaultValue = "'none'")
    val seriesSource: String = SeriesSource.NONE.strName,
    @ColumnInfo(defaultValue = "0")
    val manualFields: Int = 0,
    @ColumnInfo(defaultValue = "''")
    val scanRootUri: String = "",
    @ColumnInfo(defaultValue = "''")
    val sourceFolder: String = "",
    val pages: Int = 0,
    val currentPage: Int = 0,
    val sizeInMb: Double = 0.0,
    val lastRead: Date?,
    val type: String,
    @ColumnInfo(defaultValue = "0") // Setting default value to 0 for false
    val isRead: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isFavorite: Boolean = false,
    @ColumnInfo(defaultValue = "1")
    val autoTrackable: Boolean = true,
)

const val DOCUMENT_TYPE_IMAGE_FOLDER = "IMAGE_FOLDER"

fun LLDocument.isImageFolderDocument(): Boolean =
    type.equals(DOCUMENT_TYPE_IMAGE_FOLDER, ignoreCase = true)

private fun LLDocument.toDocumentFile(context: Context): DocumentFile? {
    val uri = contentUri ?: return null
    return if (isImageFolderDocument()) {
        DocumentFile.fromTreeUri(context, uri)
    } else {
        DocumentFile.fromSingleUri(context, uri)
    }
}

fun LLDocument.existsAsFile(context: Context): Boolean {
    try {
        val documentFile = toDocumentFile(context) ?: return false

        return documentFile.exists() && if (isImageFolderDocument()) {
            documentFile.isDirectory
        } else {
            documentFile.isFile
        }
    } catch (_: Exception) {
        return false
    }
}

fun LLDocument.deleteDocument(context: Context): Boolean {
    return toDocumentFile(context)?.delete() == true
}