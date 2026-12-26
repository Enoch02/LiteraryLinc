package com.enoch02.database

import com.enoch02.database.model.SeriesSource
import com.enoch02.database.model.SharedMetadataField
import com.enoch02.database.model.hasManualField
import com.enoch02.database.model.withManualField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesSourceTest {

    @Test
    fun parsesSeriesSourceNames() {
        assertEquals(SeriesSource.MANUAL, SeriesSource.fromName("manual"))
        assertEquals(SeriesSource.METADATA, SeriesSource.fromName("METADATA"))
        assertEquals(SeriesSource.NONE, SeriesSource.fromName("unknown"))
        assertEquals(SeriesSource.NONE, SeriesSource.fromName(null))
    }

    @Test
    fun setsAndChecksManualMetadataFields() {
        val mask = 0
            .withManualField(SharedMetadataField.TITLE)
            .withManualField(SharedMetadataField.SERIES_NAME)

        assertTrue(mask.hasManualField(SharedMetadataField.TITLE))
        assertTrue(mask.hasManualField(SharedMetadataField.SERIES_NAME))
        assertFalse(mask.hasManualField(SharedMetadataField.AUTHOR))

        val cleared = mask.withManualField(SharedMetadataField.TITLE, manual = false)
        assertFalse(cleared.hasManualField(SharedMetadataField.TITLE))
        assertTrue(cleared.hasManualField(SharedMetadataField.SERIES_NAME))
    }
}
