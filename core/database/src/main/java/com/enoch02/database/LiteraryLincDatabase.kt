package com.enoch02.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import com.enoch02.database.dao.BookDao
import com.enoch02.database.model.Book

@Database(
    entities = [Book::class],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5, spec = BookSeriesMigrationSpec::class)
    ],
    exportSchema = true
)
abstract class LiteraryLincDatabase : RoomDatabase() {
    abstract fun getBookDao(): BookDao
}

class BookSeriesMigrationSpec : AutoMigrationSpec {
    override fun onPostMigrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            UPDATE books
            SET seriesSource = 'manual',
                manualFields = manualFields | 12
            WHERE seriesName IS NOT NULL AND TRIM(seriesName) <> ''
            """.trimIndent()
        )
    }
}