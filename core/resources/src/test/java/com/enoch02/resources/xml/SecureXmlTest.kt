package com.enoch02.resources.xml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SecureXmlTest {

    @Test
    fun rejectsDoctypeDeclarations() {
        val xml = """
            <!DOCTYPE root [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <root>&xxe;</root>
        """.trimIndent()

        assertNull(SecureXml.parse(xml))
    }

    @Test
    fun allowsDoctypeTextInsideCdataAndComments() {
        val xml = """
            <!-- <!DOCTYPE ignored> -->
            <root>
              <description><![CDATA[<!DOCTYPE html><html></html>]]></description>
              <series>Saga</series>
            </root>
        """.trimIndent()

        val root = SecureXml.parse(xml)

        assertNotNull(root)
        val series = root!!.descendants().firstOrNull { it.localName == "series" }
        assertEquals("Saga", series?.text?.trim())
    }

    @Test
    fun rejectsMalformedUnclosedXml() {
        assertNull(SecureXml.parse("<root><series>Saga</series>"))
        assertNull(SecureXml.parse("<root><series>Saga</root>"))
        assertNull(SecureXml.parse("<root>Saga</root><extra/>"))
    }

    @Test
    fun rejectsExcessiveNestingDepth() {
        val depth = 150
        val xml = buildString {
            repeat(depth) { append("<a>") }
            append("value")
            repeat(depth) { append("</a>") }
        }

        assertNull(SecureXml.parse(xml))
    }

    @Test
    fun decodesUtf16BytesAndTrailingNulPadding() {
        val xml = "<root><series>UTF16</series></root>"
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
                xml.toByteArray(Charsets.UTF_16LE) +
                byteArrayOf(0, 0)

        val root = SecureXml.parse(bytes)

        assertNotNull(root)
        assertEquals("UTF16", root!!.descendants().first { it.localName == "series" }.text)
    }
}
