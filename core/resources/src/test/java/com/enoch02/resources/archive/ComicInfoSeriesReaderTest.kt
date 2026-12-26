package com.enoch02.resources.archive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ComicInfoSeriesReaderTest {

    @Test
    fun parsesSeriesAndVolume() {
        val metadata = parseComicInfoSeries(
            """
            <ComicInfo>
                <Title>Volume Title</Title>
                <Series>  Saga  </Series>
                <Volume> 03 </Volume>
                <Number>1</Number>
            </ComicInfo>
            """.trimIndent()
        )

        assertNotNull(metadata)
        assertEquals("Saga", metadata!!.seriesName)
        assertEquals(3, metadata.seriesVolume)
    }

    @Test
    fun fallsBackToNumberWhenVolumeIsMissing() {
        val metadata = parseComicInfoSeries(
            "<ComicInfo><Series>Saga</Series><Number>4</Number></ComicInfo>"
        )

        assertEquals("Saga", metadata?.seriesName)
        assertEquals(4, metadata?.seriesVolume)
    }

    @Test
    fun prefersVolumeOverNumber() {
        val metadata = parseComicInfoSeries(
            "<ComicInfo><Series>Saga</Series><Volume>2</Volume><Number>9</Number></ComicInfo>"
        )

        assertEquals(2, metadata?.seriesVolume)
    }

    @Test
    fun ignoresNonNumericOrNegativeVolume() {
        val nonNumeric = parseComicInfoSeries(
            "<ComicInfo><Series>Saga</Series><Volume>two</Volume><Number>5</Number></ComicInfo>"
        )
        val negative = parseComicInfoSeries(
            "<ComicInfo><Series>Saga</Series><Volume>-1</Volume></ComicInfo>"
        )

        assertEquals(5, nonNumeric?.seriesVolume)
        assertNull(negative?.seriesVolume)
    }

    @Test
    fun returnsNullWhenSeriesIsMissingOrXmlIsMalformed() {
        assertNull(parseComicInfoSeries("<ComicInfo><Volume>1</Volume></ComicInfo>"))
        assertNull(parseComicInfoSeries("<ComicInfo><Series>   </Series></ComicInfo>"))
        assertNull(parseComicInfoSeries("<ComicInfo><Series>Saga</Series>"))
        assertNull(parseComicInfoSeries("not xml"))
        assertNull(parseComicInfoSeries(null))
    }

    @Test
    fun parsesUtf16ComicInfoBytesWithBom() {
        val xml = "<ComicInfo><Series>UTF16 Series</Series><Number>6</Number></ComicInfo>"
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + xml.toByteArray(Charsets.UTF_16LE)

        val metadata = parseComicInfoSeriesBytes(bytes)

        assertEquals("UTF16 Series", metadata?.seriesName)
        assertEquals(6, metadata?.seriesVolume)
    }

    @Test
    fun rejectsDoctypeDeclarations() {
        val xml = """
            <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <ComicInfo><Series>&xxe;</Series></ComicInfo>
        """.trimIndent()

        assertNull(parseComicInfoSeries(xml))
    }

    @Test
    fun recognizesComicInfoEntriesAndIgnoresJunk() {
        assertTrue(isComicInfoEntry("ComicInfo.xml"))
        assertTrue(isComicInfoEntry("folder/comicinfo.XML"))
        assertFalse(isComicInfoEntry("__MACOSX/ComicInfo.xml"))
        assertFalse(isComicInfoEntry("folder/._ComicInfo.xml"))
        assertFalse(isComicInfoEntry("ComicInfo.xml.bak"))
    }

    @Test
    fun selectsRootComicInfoOverNestedEntry() {
        val file = writeZip(
            linkedMapOf(
                "nested/ComicInfo.xml" to "<ComicInfo><Series>Nested</Series></ComicInfo>",
                "ComicInfo.xml" to "<ComicInfo><Series>Root</Series></ComicInfo>"
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                val entry = selectComicInfoEntry(zip)
                assertEquals("ComicInfo.xml", entry?.name)
                assertEquals("Root", readComicSeriesMetadata(zip)?.seriesName)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun readsComicInfoFromNestedEntry() {
        val file = writeZip(
            linkedMapOf(
                "folder/ComicInfo.xml" to
                    "<ComicInfo><Series>Nested Series</Series><Volume>7</Volume></ComicInfo>"
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                val metadata = readComicSeriesMetadata(zip)
                assertEquals("Nested Series", metadata?.seriesName)
                assertEquals(7, metadata?.seriesVolume)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun returnsNullWhenComicInfoIsMissing() {
        val file = writeZip(linkedMapOf("001.jpg" to "image"))

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                assertNull(readComicSeriesMetadata(zip))
            }
        } finally {
            file.delete()
        }
    }
}

private fun writeZip(entries: Map<String, String>): File {
    val file = File.createTempFile("comic-info", ".cbz")
    ZipOutputStream(file.outputStream()).use { zip ->
        entries.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return file
}
