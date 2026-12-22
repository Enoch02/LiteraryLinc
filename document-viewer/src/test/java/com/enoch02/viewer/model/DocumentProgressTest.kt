package com.enoch02.viewer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentProgressTest {
    @Test
    fun `empty document maps to pager zero and zero stored page`() {
        assertEquals(0, DocumentProgress.toPagerIndex(0, 0))
        assertEquals(0, DocumentProgress.toPagerIndex(5, 0))
        assertEquals(0, DocumentProgress.toStoredPage(0, 0))
        assertEquals(0, DocumentProgress.normalizeStoredPage(5, 0))
        assertFalse(DocumentProgress.isComplete(0, 0))
        assertFalse(DocumentProgress.nextIsRead(true, 0, 0))
    }

    @Test
    fun `single page document completes on pager zero`() {
        assertEquals(0, DocumentProgress.toPagerIndex(0, 1))
        assertEquals(0, DocumentProgress.toPagerIndex(1, 1))
        assertEquals(1, DocumentProgress.toStoredPage(0, 1))
        assertTrue(DocumentProgress.isComplete(0, 1))
        assertTrue(DocumentProgress.nextIsRead(false, 0, 1))
    }

    @Test
    fun `stored and pager conversions cover unread first middle and last page`() {
        assertEquals(0, DocumentProgress.toPagerIndex(0, 10))
        assertEquals(0, DocumentProgress.toPagerIndex(1, 10))
        assertEquals(4, DocumentProgress.toPagerIndex(5, 10))
        assertEquals(9, DocumentProgress.toPagerIndex(10, 10))

        assertEquals(1, DocumentProgress.toStoredPage(0, 10))
        assertEquals(5, DocumentProgress.toStoredPage(4, 10))
        assertEquals(10, DocumentProgress.toStoredPage(9, 10))
    }

    @Test
    fun `out of range pages are clamped`() {
        assertEquals(9, DocumentProgress.toPagerIndex(11, 10))
        assertEquals(0, DocumentProgress.toPagerIndex(-1, 10))
        assertEquals(10, DocumentProgress.toStoredPage(12, 10))
        assertEquals(1, DocumentProgress.toStoredPage(-3, 10))
        assertEquals(10, DocumentProgress.normalizeStoredPage(99, 10))
    }

    @Test
    fun `completion only happens on last page`() {
        assertFalse(DocumentProgress.isComplete(0, 10))
        assertFalse(DocumentProgress.isComplete(8, 10))
        assertTrue(DocumentProgress.isComplete(9, 10))
        assertFalse(DocumentProgress.nextIsRead(false, 8, 10))
        assertTrue(DocumentProgress.nextIsRead(false, 9, 10))
    }

    @Test
    fun `already read document stays read when reopened on an earlier page`() {
        assertTrue(DocumentProgress.nextIsRead(true, 0, 10))
        assertTrue(DocumentProgress.nextIsRead(true, 4, 10))
    }
}
