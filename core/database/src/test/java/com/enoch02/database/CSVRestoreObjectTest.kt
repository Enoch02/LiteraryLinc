package com.enoch02.database

import com.enoch02.database.export_and_import.csv.CSVRestoreObject
import com.opencsv.bean.CsvToBeanBuilder
import com.opencsv.enums.CSVReaderNullFieldIndicator
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.StringReader

class CSVRestoreObjectTest {
    @Test
    fun oldBackupDefaultsVolumesToZero() {
        val csvData = "Title,Author,Pages Read,Page Count\nOld Backup,Author Name,100,200\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals(null, restoreObjects.first().volumesRead)
        assertEquals(null, restoreObjects.first().totalVolumes)
        assertEquals(null, restoreObjects.first().chaptersRead)
        assertEquals(null, restoreObjects.first().totalChapters)
    }

    @Test
    fun newBackupRestoresVolumeValues() {
        val csvData = "Title,Volumes Read,Total Volumes\nNew Backup,3,12\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals(3, restoreObjects.first().volumesRead)
        assertEquals(12, restoreObjects.first().totalVolumes)
    }

    @Test
    fun newBackupRestoresChapterValues() {
        val csvData = "Title,Chapters Read,Total Chapters\nNew Backup,7,24\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals(7, restoreObjects.first().chaptersRead)
        assertEquals(24, restoreObjects.first().totalChapters)
    }

    @Test
    fun oldBackupDefaultsSeriesFields() {
        val csvData = "Title,Author\nOld Backup,Author Name\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals("", restoreObjects.first().seriesName)
        assertEquals(null, restoreObjects.first().seriesVolume)
    }

    @Test
    fun newBackupRestoresSeriesValues() {
        val csvData = "Title,Series,Series Volume\nSaga Vol. 2,Saga,2\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals("Saga", restoreObjects.first().seriesName)
        assertEquals(2, restoreObjects.first().seriesVolume)
    }

    @Test
    fun oldBackupLeavesSeriesProvenanceAbsent() {
        val csvData = "Title,Series,Series Volume\nOld Backup,Saga,1\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals("", restoreObjects.first().seriesSource)
        assertEquals(null, restoreObjects.first().manualFields)
    }

    @Test
    fun newBackupRestoresSeriesProvenance() {
        val csvData = "Title,Series,Series Volume,Series Source,Manual Fields\n" +
                "New Backup,Saga,2,manual,12\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals("manual", restoreObjects.first().seriesSource)
        assertEquals(12, restoreObjects.first().manualFields)
    }

    @Test
    fun missingNumericFieldsRemainNull() {
        val csvData = "Title,Author\nMissing Numbers,Author Name\n"
        val restoreObjects = CsvToBeanBuilder<CSVRestoreObject>(StringReader(csvData))
            .withType(CSVRestoreObject::class.java)
            .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
            .withIgnoreLeadingWhiteSpace(true)
            .build()
            .parse()

        assertEquals(1, restoreObjects.size)
        assertEquals(null, restoreObjects.first().pagesRead)
        assertEquals(null, restoreObjects.first().pageCount)
        assertEquals(null, restoreObjects.first().timesReread)
        assertEquals(null, restoreObjects.first().personalRating)
        assertEquals(null, restoreObjects.first().chaptersRead)
        assertEquals(null, restoreObjects.first().totalChapters)
    }
}
