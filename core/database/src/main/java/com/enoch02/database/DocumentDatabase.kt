package com.enoch02.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.enoch02.database.converters.DateTypeConverter
import com.enoch02.database.converters.UriTypeConverter
import com.enoch02.database.dao.DocumentDao
import com.enoch02.database.model.LLDocument

@Database(
    entities = [LLDocument::class],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = ComicAutoTrackingMigrationSpec::class),
        AutoMigration(from = 4, to = 5, spec = DocumentSeriesMigrationSpec::class)
    ],
    exportSchema = true
)
@TypeConverters(UriTypeConverter::class, DateTypeConverter::class)
abstract class DocumentDatabase : RoomDatabase() {
    abstract fun getDocumentDao(): DocumentDao
}

class ComicAutoTrackingMigrationSpec : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL("UPDATE documents SET autoTrackable = 1 WHERE UPPER(type) = 'CBZ'")
    }
}

class DocumentSeriesMigrationSpec : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            UPDATE documents
            SET seriesSource = 'metadata'
            WHERE seriesName IS NOT NULL AND TRIM(seriesName) <> ''
            """.trimIndent()
        )
    }
}