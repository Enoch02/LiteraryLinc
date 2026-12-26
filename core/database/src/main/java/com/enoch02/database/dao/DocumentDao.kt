package com.enoch02.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.enoch02.database.model.LLDocument
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocuments(book: List<LLDocument>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDocument(book: LLDocument)

    @Query(value = "SELECT * FROM documents WHERE id = :id")
    suspend fun getDocument(id: String): LLDocument?

    @Query(value = "SELECT * FROM documents")
    fun getDocuments(): Flow<List<LLDocument>>

    @Query(value = "SELECT * FROM documents")
    suspend fun getDocumentsNonFlow(): List<LLDocument>

    @Query(value = "SELECT id FROM documents")
    suspend fun getDocumentIds(): List<String>

    @Query(value = "SELECT cover FROM documents")
    suspend fun getCoverNames(): List<String>

    @Query(value = "SELECT EXISTS (SELECT 1 FROM documents WHERE cover = :name LIMIT 1)")
    suspend fun isCoverReferenced(name: String): Boolean

    @Update
    suspend fun updateDocument(document: LLDocument)

    @Query(
        value = "UPDATE documents SET scanRootUri = :scanRootUri WHERE contentUri = :uriString"
    )
    suspend fun updateScanRootUri(uriString: String, scanRootUri: String)

    @Query(value = "DELETE FROM documents WHERE contentUri = :uriString")
    suspend fun deleteDocument(uriString: String)

    @Query(value = "SELECT COUNT(*) FROM documents")
    fun getDocumentCount(): Flow<Int>

    @Query(value = "DELETE FROM documents")
    suspend fun deleteAll()
}