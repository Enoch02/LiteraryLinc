package com.enoch02.viewer.model

import com.enoch02.settings.ReaderFormatDefaults
import com.enoch02.settings.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComicReadingDirectionTest {

    @Test
    fun `yes and yes and right to left map to right to left`() {
        assertEquals(
            ReadingDirection.RIGHT_TO_LEFT,
            readingDirectionFromComicInfoManga("YesAndRightToLeft"),
        )
        assertEquals(
            ReadingDirection.RIGHT_TO_LEFT,
            readingDirectionFromComicInfoManga("Yes"),
        )
        assertEquals(
            ReadingDirection.RIGHT_TO_LEFT,
            readingDirectionFromComicInfoManga(" yesandrighttoleft "),
        )
    }

    @Test
    fun `no maps to left to right`() {
        assertEquals(
            ReadingDirection.LEFT_TO_RIGHT,
            readingDirectionFromComicInfoManga("No"),
        )
        assertEquals(
            ReadingDirection.LEFT_TO_RIGHT,
            readingDirectionFromComicInfoManga(" NO "),
        )
    }

    @Test
    fun `missing blank and unknown values return no override`() {
        assertNull(readingDirectionFromComicInfoManga(null))
        assertNull(readingDirectionFromComicInfoManga(""))
        assertNull(readingDirectionFromComicInfoManga("   "))
        assertNull(readingDirectionFromComicInfoManga("Unknown"))
        assertNull(readingDirectionFromComicInfoManga("Sometimes"))
    }

    @Test
    fun `comic info manga value resolves to format defaults`() {
        assertEquals(
            ReaderFormatDefaults(readingDirection = ReadingDirection.RIGHT_TO_LEFT),
            readerFormatDefaultsFromComicInfo("YesAndRightToLeft"),
        )
        assertEquals(
            ReaderFormatDefaults(readingDirection = ReadingDirection.LEFT_TO_RIGHT),
            readerFormatDefaultsFromComicInfo("No"),
        )
        assertEquals(
            ReaderFormatDefaults(),
            readerFormatDefaultsFromComicInfo(null),
        )
    }

    @Test
    fun `mapping ignores case and separators`() {
        assertEquals(
            ReadingDirection.RIGHT_TO_LEFT,
            readingDirectionFromComicInfoManga("right-to-left"),
        )
        assertEquals(
            ReadingDirection.LEFT_TO_RIGHT,
            readingDirectionFromComicInfoManga("left_to_right"),
        )
    }
}
