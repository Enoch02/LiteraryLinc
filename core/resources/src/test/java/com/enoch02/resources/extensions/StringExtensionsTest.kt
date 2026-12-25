package com.enoch02.resources.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StringExtensionsTest {

    @Test
    fun comparesNumbersNaturally() {
        assertTrue("Item 2".naturalCompare("Item 12") < 0)
        assertTrue("Chapter 9".naturalCompare("Chapter 10") < 0)
        assertTrue("Chapter 10".naturalCompare("Chapter 9") > 0)
        assertTrue("page2.jpg".naturalCompare("page10.jpg") < 0)
    }

    @Test
    fun comparesLongDigitRunsWithoutOverflow() {
        val short = "page-99999999999"
        val long = "page-100000000000"
        assertTrue(short.naturalCompare(long) < 0)
        assertTrue(long.naturalCompare(short) > 0)
        assertEquals(-short.naturalCompare(long), long.naturalCompare(short))
    }

    @Test
    fun comparesCaseInsensitively() {
        assertTrue("chapter 2".naturalCompare("CHAPTER 10") < 0)
        assertEquals(0, "Chapter 153.CBZ".naturalCompare("chapter 153.cbz"))
    }

    @Test
    fun handlesEmptyStrings() {
        assertTrue("".naturalCompare("a") < 0)
        assertTrue("a".naturalCompare("") > 0)
        assertEquals(0, "".naturalCompare(""))
    }

    @Test
    fun ordersLeadingZerosDeterministically() {
        assertTrue("1.jpg".naturalCompare("01.jpg") < 0)
        assertTrue("01.jpg".naturalCompare("1.jpg") > 0)
    }

    @Test
    fun sortsComicPagesAndIsSymmetric() {
        val pages = listOf("10.jpg", "2.jpg", "01.jpg", "1.jpg")
        val sorted = pages.sortedWith { first, second -> first.naturalCompare(second) }
        assertEquals(listOf("1.jpg", "01.jpg", "2.jpg", "10.jpg"), sorted)

        for (first in pages) {
            for (second in pages) {
                assertEquals(
                    -first.naturalCompare(second),
                    second.naturalCompare(first)
                )
            }
        }
    }
}
