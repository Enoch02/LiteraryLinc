package com.enoch02.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @get:Rule
    val booksHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        LiteraryLincDatabase::class.java,
        listOf(BookSeriesMigrationSpec())
    )

    @get:Rule
    val documentsHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        DocumentDatabase::class.java,
        listOf(ComicAutoTrackingMigrationSpec(), DocumentSeriesMigrationSpec())
    )

    @Test
    fun booksMigration4To5BackfillsSeriesProvenance() {
        val database = booksHelper.createDatabase(BOOKS_DATABASE, 4)
        database.execSQL(
            """
            INSERT INTO books (
                title, author, seriesName, seriesVolume, pagesRead, pageCount,
                timesReread, personalRating, isbn, genre, type, notes, status,
                volumesRead, totalVolumes
            ) VALUES
                ('Series Book', 'Author', 'Saga', 2, 0, 0, 0, 0, '', '', 'Comic', '', 'Planning', 0, 0),
                ('Plain Book', 'Author', '', NULL, 0, 0, 0, 0, '', '', 'Comic', '', 'Planning', 0, 0),
                ('Whitespace Book', 'Author', '   ', NULL, 0, 0, 0, 0, '', '', 'Comic', '', 'Planning', 0, 0)
            """.trimIndent()
        )
        database.close()

        val migrated = booksHelper.runMigrationsAndValidate(BOOKS_DATABASE, 5, true)
        val rows = migrated.query(
            "SELECT title, seriesName, seriesVolume, seriesSource, manualFields " +
                    "FROM books ORDER BY id"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        BookRow(
                            title = cursor.getString(0),
                            seriesName = cursor.getString(1),
                            seriesVolume = if (cursor.isNull(2)) null else cursor.getInt(2),
                            seriesSource = cursor.getString(3),
                            manualFields = cursor.getInt(4)
                        )
                    )
                }
            }
        }
        migrated.close()

        assertEquals(
            listOf(
                BookRow("Series Book", "Saga", 2, "manual", 12),
                BookRow("Plain Book", "", null, "none", 0),
                BookRow("Whitespace Book", "   ", null, "none", 0)
            ),
            rows
        )
    }

    @Test
    fun documentsMigration4To5BackfillsSeriesProvenance() {
        val database = documentsHelper.createDatabase(DOCUMENTS_DATABASE, 4)
        database.execSQL(
            """
            INSERT INTO documents (
                id, name, cover, author, seriesName, seriesVolume,
                pages, currentPage, sizeInMb, type
            ) VALUES
                ('doc-1', 'Series Document', '', '', 'Saga', 2, 0, 0, 0.0, 'EPUB'),
                ('doc-2', 'Plain Document', '', '', '', NULL, 0, 0, 0.0, 'PDF'),
                ('doc-3', 'Whitespace Document', '', '', '   ', NULL, 0, 0, 0.0, 'CBZ')
            """.trimIndent()
        )
        database.close()

        val migrated = documentsHelper.runMigrationsAndValidate(DOCUMENTS_DATABASE, 5, true)
        val rows = migrated.query(
            "SELECT id, name, seriesName, seriesVolume, seriesSource, autoTrackable " +
                    "FROM documents ORDER BY id"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        DocumentRow(
                            id = cursor.getString(0),
                            name = cursor.getString(1),
                            seriesName = cursor.getString(2),
                            seriesVolume = if (cursor.isNull(3)) null else cursor.getInt(3),
                            seriesSource = cursor.getString(4),
                            autoTrackable = cursor.getInt(5) != 0
                        )
                    )
                }
            }
        }
        migrated.close()

        assertEquals(
            listOf(
                DocumentRow("doc-1", "Series Document", "Saga", 2, "metadata", true),
                DocumentRow("doc-2", "Plain Document", "", null, "none", true),
                DocumentRow("doc-3", "Whitespace Document", "   ", null, "none", true)
            ),
            rows
        )
    }

    private data class BookRow(
        val title: String,
        val seriesName: String,
        val seriesVolume: Int?,
        val seriesSource: String,
        val manualFields: Int
    )

    private data class DocumentRow(
        val id: String,
        val name: String,
        val seriesName: String,
        val seriesVolume: Int?,
        val seriesSource: String,
        val autoTrackable: Boolean
    )

    private companion object {
        const val BOOKS_DATABASE = "migration-books-test.db"
        const val DOCUMENTS_DATABASE = "migration-documents-test.db"
    }
}
