package com.enoch02.resources.library

import android.util.Log
import com.enoch02.coverfile.BookCoverRepository
import com.enoch02.coverfile.CoverCleanupSummary
import com.enoch02.database.dao.BookDao
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.LLDocument
import com.enoch02.settings.ReaderPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LibraryDeletionRepository"

@Singleton
class LibraryDeletionRepository @Inject constructor(
    private val bookDao: BookDao,
    private val documentDao: DocumentDao,
    private val bookCoverRepository: BookCoverRepository,
    private val readerPreferencesRepository: ReaderPreferencesRepository
) {
    suspend fun deleteBook(id: Int) = withContext(Dispatchers.IO) {
        val coverName = bookDao.getBookCoverName(id)
        bookDao.deleteBook(id)
        deleteCoversIfUnused(listOf(coverName))
    }

    suspend fun deleteBooks(ids: Collection<Int>) = withContext(Dispatchers.IO) {
        val bookIds = ids.toList()
        if (bookIds.isEmpty()) return@withContext

        val coverNames = bookDao.getBookCoverNames(bookIds)
        bookDao.deleteBooks(bookIds)
        deleteCoversIfUnused(coverNames)
    }

    suspend fun deleteBookByDocumentMd5(documentId: String) = withContext(Dispatchers.IO) {
        val coverNames = bookDao.getBookCoverNamesByDocumentMd5(documentId)
        bookDao.deleteBookWith(documentId)
        deleteCoversIfUnused(coverNames)
    }

    suspend fun deleteDocument(document: LLDocument) = withContext(Dispatchers.IO) {
        documentDao.deleteDocument(document.contentUri.toString())
        deleteCoversIfUnused(listOf(document.cover))
        runCatching {
            readerPreferencesRepository.clearDocumentOverrides(
                documentId = document.id,
                uri = document.contentUri?.toString(),
            )
        }.onFailure { e ->
            Log.e(TAG, "deleteDocument: could not clear reader preferences: ${e.message}")
        }
    }

    suspend fun deleteAllBooks() = withContext(Dispatchers.IO) {
        bookDao.deleteAll()
        deleteUnusedCovers().onFailure { e ->
            Log.e(TAG, "deleteAllBooks: could not clean up covers: ${e.message}")
        }
    }

    suspend fun deleteAllDocuments() = withContext(Dispatchers.IO) {
        documentDao.deleteAll()
        deleteUnusedCovers().onFailure { e ->
            Log.e(TAG, "deleteAllDocuments: could not clean up covers: ${e.message}")
        }
        runCatching {
            readerPreferencesRepository.clearAllDocumentOverrides()
        }.onFailure { e ->
            Log.e(TAG, "deleteAllDocuments: could not clear reader preferences: ${e.message}")
        }
    }

    suspend fun getUnusedCovers(): CoverCleanupSummary = withContext(Dispatchers.IO) {
        bookCoverRepository.getUnusedCovers(getReferencedCoverNames())
    }

    suspend fun deleteUnusedCovers(): Result<CoverCleanupSummary> = withContext(Dispatchers.IO) {
        bookCoverRepository.deleteUnusedCovers(getReferencedCoverNames())
            .onFailure { e ->
                Log.e(TAG, "deleteUnusedCovers: ${e.message}")
            }
    }

    suspend fun deleteCoverIfUnused(name: String?): Result<Unit> = withContext(Dispatchers.IO) {
        val coverName = name?.takeIf { it.isNotBlank() } ?: return@withContext Result.success(Unit)
        if (isCoverReferenced(coverName)) {
            return@withContext Result.success(Unit)
        }

        bookCoverRepository.deleteCover(coverName)
            .onFailure { e ->
                Log.e(TAG, "deleteCoverIfUnused: could not delete $coverName: ${e.message}")
            }
    }

    private suspend fun deleteCoversIfUnused(names: Collection<String?>) {
        names
            .mapNotNull { it?.takeIf { name -> name.isNotBlank() } }
            .toSet()
            .forEach { deleteCoverIfUnused(it) }
    }

    private suspend fun isCoverReferenced(name: String): Boolean {
        return bookDao.isCoverReferenced(name) || documentDao.isCoverReferenced(name)
    }

    private suspend fun getReferencedCoverNames(): Set<String> {
        val referenced = mutableSetOf<String>()
        bookDao.getCoverImageNames().forEach { name ->
            if (name.isNotBlank()) referenced += name
        }
        documentDao.getCoverNames().forEach { name ->
            if (name.isNotBlank()) referenced += name
        }
        return referenced
    }
}
