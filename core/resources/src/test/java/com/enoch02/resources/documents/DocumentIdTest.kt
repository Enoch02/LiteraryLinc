package com.enoch02.resources.documents

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.MessageDigest

class DocumentIdTest {

    @Test
    fun hashesEmptyAndSmallStreams() {
        assertEquals(
            "d41d8cd98f00b204e9800998ecf8427e",
            md5Hex(ByteArrayInputStream(ByteArray(0)))
        )
        assertEquals(
            "900150983cd24fb0d6963f7d28e17f72",
            md5Hex(ByteArrayInputStream("abc".toByteArray()))
        )
    }

    @Test
    fun hashesStreamsLargerThanTheReadBuffer() {
        val bytes = ByteArray(300_000) { index -> (index % 251).toByte() }
        val expected = MessageDigest.getInstance("MD5")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

        assertEquals(expected, md5Hex(ByteArrayInputStream(bytes)))
    }
}
