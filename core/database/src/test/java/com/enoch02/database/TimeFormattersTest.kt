package com.enoch02.database

import com.enoch02.database.util.currentDateEpochMillis
import com.enoch02.database.util.formatEpochAsString
import com.enoch02.database.util.getEpochFromString
import com.enoch02.database.util.normalizeDateToUtcStartOfDay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class TimeFormattersTest {
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalTimeZone = TimeZone.getDefault()
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun dateOnlyValuesAreFormattedInUtcRegardlessOfSystemZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        assertEquals("01 Jan 1970", formatEpochAsString(0L))

        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"))
        assertEquals("01 Jan 1970", formatEpochAsString(0L))
    }

    @Test
    fun parsingDateStringReturnsUtcStartOfDayRegardlessOfSystemZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"))
        assertEquals(0L, getEpochFromString("01 Jan 1970"))

        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        assertEquals(0L, getEpochFromString("01 Jan 1970"))
    }

    @Test
    fun normalizationStripsTimeInUtc() {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.DECEMBER, 21, 23, 59, 59)
        }
        val normalized = normalizeDateToUtcStartOfDay(calendar.timeInMillis)

        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)

        assertEquals(calendar.timeInMillis, normalized)
        assertEquals("21 Dec 2026", formatEpochAsString(normalized))
        assertEquals(normalized, getEpochFromString("21 Dec 2026"))
    }

    @Test
    fun currentDateIsNormalizedToUtcStartOfDay() {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(2026, Calendar.DECEMBER, 21, 15, 30, 0)
        }
        val expected = calendar.timeInMillis
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)

        assertEquals(calendar.timeInMillis, currentDateEpochMillis(now = expected))
    }

    @Test
    fun invalidOrBlankDateStringsReturnNull() {
        assertNull(getEpochFromString(""))
        assertNull(getEpochFromString("not a date"))
        assertNull(getEpochFromString("31 Feb 2026"))
    }

    @Test
    fun nullDateFormatsAsEmptyString() {
        assertEquals("", formatEpochAsString(null))
    }
}
