package com.enoch02.coverfile

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.enoch02.util.getFileFromUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "COVER_REPO"

class BookCoverRepository(private val context: Context) {
    private val coverFolder = File(context.filesDir.path, "covers/")
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _latestCoverPath = MutableStateFlow<Map<String, String?>>(emptyMap())
    val latestCoverPath: StateFlow<Map<String, String?>> = _latestCoverPath

    init {
        ensureCoverFolderExists()
        repositoryScope.launch { getCoverFolderSnapshot() }
    }

    private fun ensureCoverFolderExists() {
        if (!coverFolder.exists()) {
            coverFolder.mkdirs()
        }
    }

    private fun updateCoverSnapshot(file: File) {
        _latestCoverPath.update { it + (file.name to file.absolutePath) }
    }

    private fun removeCoverFromSnapshot(name: String) {
        _latestCoverPath.update { covers -> covers - name }
    }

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
            updateCoverSnapshot(destination)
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
                updateCoverSnapshot(coverFile)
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
                updateCoverSnapshot(file)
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

        val snapshot = latestPathMap.toMap()
        _latestCoverPath.value = snapshot
        return snapshot
    }

    fun writeCoverTo(name: String, output: OutputStream): Boolean {
        val file = File(coverFolder, name)
        if (!file.isFile || file.canonicalFile.parentFile != coverFolder.canonicalFile) return false
        file.inputStream().use { it.copyTo(output) }
        return true
    }

    suspend fun restoreCover(name: String, input: InputStream): String =
        withContext(Dispatchers.IO) {
            require(name.isNotBlank() && File(name).name == name) { "Invalid cover name" }
            ensureCoverFolderExists()
            val destination = File(coverFolder, name)
            val temporary = File.createTempFile("restore-cover-", ".tmp", coverFolder)

            try {
                input.use { source ->
                    temporary.outputStream().use { output -> source.copyTo(output) }
                }
                if (destination.exists() && !destination.delete()) {
                    throw IOException("Could not replace cover $name")
                }
                if (!temporary.renameTo(destination)) {
                    throw IOException("Could not save cover $name")
                }
                updateCoverSnapshot(destination)
                destination.name
            } finally {
                temporary.delete()
            }
        }

    suspend fun getUnusedCovers(
        referencedNames: Collection<String?>,
        nowMillis: Long = System.currentTimeMillis()
    ): CoverCleanupSummary = withContext(Dispatchers.IO) {
        val unusedFiles = findUnusedCoverFiles(
            coverFiles = coverFolder.listFiles()?.toList().orEmpty(),
            referencedNames = referencedNames,
            nowMillis = nowMillis
        )
        summarizeCoverFiles(unusedFiles)
    }

    suspend fun deleteUnusedCovers(
        referencedNames: Collection<String?>,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<CoverCleanupSummary> = withContext(Dispatchers.IO) {
        try {
            val unusedFiles = findUnusedCoverFiles(
                coverFiles = coverFolder.listFiles()?.toList().orEmpty(),
                referencedNames = referencedNames,
                nowMillis = nowMillis
            )
            var deletedCount = 0
            var freedBytes = 0L
            val failedNames = mutableListOf<String>()

            unusedFiles.forEach { file ->
                val fileSize = file.length()
                if (file.delete()) {
                    deletedCount++
                    freedBytes += fileSize
                    removeCoverFromSnapshot(file.name)
                } else {
                    failedNames += file.name
                    Log.e(TAG, "deleteUnusedCovers: could not delete ${file.absolutePath}")
                }
            }

            if (failedNames.isNotEmpty()) {
                Result.failure(
                    IOException("Could not delete unused covers: ${failedNames.joinToString()}")
                )
            } else {
                Result.success(
                    CoverCleanupSummary(
                        fileCount = deletedCount,
                        totalBytes = freedBytes
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCover(name: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (name.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Cover name cannot be blank")
            )
        }

        try {
            val file = File(coverFolder, name)
            if (!file.exists() || file.delete()) {
                removeCoverFromSnapshot(name)
                Result.success(Unit)
            } else {
                Result.failure(IOException("Could not delete ${file.absolutePath}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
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
                updateCoverSnapshot(destinationFile)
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
