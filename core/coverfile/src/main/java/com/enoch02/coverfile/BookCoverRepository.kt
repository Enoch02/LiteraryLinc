package com.enoch02.coverfile

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.enoch02.util.getFileFromUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "COVER_REPO"

class BookCoverRepository(private val context: Context) {
    private val coverFolder = File(context.filesDir.path, "covers/")

    init {
        ensureCoverFolderExists()
    }

    private fun ensureCoverFolderExists() {
        if (!coverFolder.exists()) {
            coverFolder.mkdirs()
        }
    }

    val latestCoverPath: Flow<Map<String, String?>> = flow {
        while (true) {
            emit(getCoverFolderSnapshot())
            delay(5000)
        }
    }.flowOn(Dispatchers.IO)

    suspend fun copyCover(coverUri: Uri): String = withContext(Dispatchers.IO) {
        val sourceFile = getFileFromUri(context, coverUri)
            .onFailure { Log.e(TAG, "copyCover: ${it.message}") }
            .getOrThrow()

        ensureCoverFolderExists()
        val bitmap = decodeCoverBitmap(sourceFile)
            ?: throw IOException("Could not decode cover image")

        val destination = File(coverFolder, sourceFile.name)
        try {
            saveCoverBitmap(bitmap, destination)
        } finally {
            bitmap.recycle()
        }

        destination.name
    }

    suspend fun copyCoverFrom(bitmap: Bitmap, name: String): String {
        return withContext(Dispatchers.IO) {
            ensureCoverFolderExists()
            val coverFile = File(coverFolder, "$name.jpg")

            try {
                saveCoverBitmap(bitmap, coverFile)
                coverFile.name
            } catch (e: Exception) {
                coverFile.delete()
                Log.e(TAG, "copyCoverFrom: ${e.message}")
                ""
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun saveCoverFromBitmap(bitmap: Bitmap, name: String): Result<String> {
        return withContext(Dispatchers.IO) {
            ensureCoverFolderExists()
            val file = File(coverFolder, "$name.jpg")

            try {
                saveCoverBitmap(bitmap, file)
                Result.success(file.name)
            } catch (e: Exception) {
                file.delete()
                Result.failure(e)
            }
        }
    }

    suspend fun optimizeCachedCovers(): Int = withContext(Dispatchers.IO) {
        var optimized = 0
        coverFolder.listFiles()?.forEach { file ->
            if (optimizeCoverFile(file)) {
                optimized++
                Log.d(TAG, "optimizeCachedCovers: optimized ${file.name}")
            }
        }
        optimized
    }

    fun getCoverFolderSnapshot(): Map<String, String?> {
        val latestPathMap = mutableMapOf<String, String?>()
        coverFolder.listFiles()?.forEach {
            latestPathMap[it.name] = it.absolutePath
        }

        return latestPathMap.toMap()
    }

    suspend fun deleteCover(name: String): Result<Unit> {
        try {
            val fileToDelete = latestCoverPath.first()
                .filterKeys { it.contains(name) }
                .firstNotNullOf { it.value }
            val file = File(fileToDelete)

            return if (file.delete()) {
                Result.success(Unit)
            } else {
                Result.failure(IOException("Could not delete ${file.absolutePath}"))
            }
        } catch (e: Exception) {
            return Result.failure(e)
        }
    }

    suspend fun downloadCover(coverUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val fileName = coverUrl.substring(coverUrl.lastIndexOf('/') + 1)
        val destinationFile = File(coverFolder, fileName)
        val connection = URL(coverUrl).openConnection() as HttpURLConnection

        try {
            ensureCoverFolderExists()
            val temporaryFile = File.createTempFile("cover", ".tmp", context.cacheDir)
            try {
                connection.inputStream.use { input ->
                    temporaryFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }

                val bitmap = decodeCoverBitmap(temporaryFile)
                    ?: throw IOException("Could not decode downloaded cover image")
                try {
                    saveCoverBitmap(bitmap, destinationFile)
                } finally {
                    bitmap.recycle()
                }
            } finally {
                temporaryFile.delete()
            }

            Result.success(destinationFile.name)
        } catch (e: IOException) {
            Log.e(TAG, "downloadCover: ${e.message}")
            Result.failure(e)
        } finally {
            connection.disconnect()
        }
    }
}
