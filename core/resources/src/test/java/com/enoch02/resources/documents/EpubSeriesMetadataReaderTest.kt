package com.enoch02.resources.documents

import com.enoch02.resources.archive.openZipFile
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpubSeriesMetadataReaderTest {

    @Test
    fun readsEpub3CollectionSeriesAndVolume() {
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                <meta property="belongs-to-collection" id="c01">Saga</meta>
                <meta refines="#c01" property="collection-type">series</meta>
                <meta refines="#c01" property="group-position">2</meta>
              </metadata>
            </package>
        """.trimIndent()

        val metadata = parseEpubSeriesMetadata(opf)

        assertEquals("Saga", metadata?.seriesName)
        assertEquals(2, metadata?.seriesVolume)
    }

    @Test
    fun ignoresNonSeriesCollectionAndFallsBackToCalibre() {
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata>
                <meta property="belongs-to-collection" id="set01">Complete Works</meta>
                <meta refines="#set01" property="collection-type">set</meta>
                <meta name="calibre:series" content="Saga"/>
                <meta name="calibre:series_index" content="3"/>
              </metadata>
            </package>
        """.trimIndent()

        val metadata = parseEpubSeriesMetadata(opf)

        assertEquals("Saga", metadata?.seriesName)
        assertEquals(3, metadata?.seriesVolume)
    }

    @Test
    fun readsSeriesFromEpubZipContainer() {
        val opfPath = "OEBPS/content.opf"
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata>
                <meta name="calibre:series" content="Nested Series"/>
                <meta name="calibre:series_index" content="4"/>
              </metadata>
            </package>
        """.trimIndent()
        val container = """
            <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
              <rootfiles>
                <rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>
              </rootfiles>
            </container>
        """.trimIndent()
        val file = writeZip(
            mapOf(
                "META-INF/container.xml" to container,
                opfPath to opf
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                val metadata = readEpubSeriesMetadata(zip)
                assertEquals("Nested Series", metadata?.seriesName)
                assertEquals(4, metadata?.seriesVolume)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun returnsNullWhenMetadataIsMissing() {
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata><dc:title xmlns:dc="http://purl.org/dc/elements/1.1/">Book</dc:title></metadata>
            </package>
        """.trimIndent()

        assertNull(parseEpubSeriesMetadata(opf))
        assertNull(parseEpubSeriesMetadata("not xml"))
        assertNull(parseEpubSeriesMetadata(null))
    }

    @Test
    fun rejectsDoctypeDeclarations() {
        val opf = """
            <!DOCTYPE package [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <package xmlns="http://www.idpf.org/2007/opf">
              <metadata><meta property="belongs-to-collection">&xxe;</meta></metadata>
            </package>
        """.trimIndent()

        assertNull(parseEpubSeriesMetadata(opf))
    }

    @Test
    fun allowsDoctypeTextInsideOpfDescriptionCdata() {
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata>
                <meta name="calibre:series" content="CDATA Series"/>
                <dc:description xmlns:dc="http://purl.org/dc/elements/1.1/"><![CDATA[<!DOCTYPE html><p>Description</p>]]></dc:description>
              </metadata>
            </package>
        """.trimIndent()

        assertEquals("CDATA Series", parseEpubSeriesMetadata(opf)?.seriesName)
    }

    @Test
    fun parsesUtf16OpfBytesWithBom() {
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata>
                <meta name="calibre:series" content="UTF16 Series"/>
                <meta name="calibre:series_index" content="8"/>
              </metadata>
            </package>
        """.trimIndent()
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + opf.toByteArray(Charsets.UTF_16LE)

        val metadata = parseEpubSeriesMetadataBytes(bytes)

        assertEquals("UTF16 Series", metadata?.seriesName)
        assertEquals(8, metadata?.seriesVolume)
    }

    @Test
    fun prefersOpfRootfileByMediaType() {
        val opfPath = "OEBPS/content.opf"
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata><meta name="calibre:series" content="Selected OPF"/></metadata>
            </package>
        """.trimIndent()
        val container = """
            <container xmlns="urn:oasis:names:tc:opendocument:xmlns:container" version="1.0">
              <rootfiles>
                <rootfile full-path="META-INF/other.xml" media-type="text/plain"/>
                <rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>
              </rootfiles>
            </container>
        """.trimIndent()
        val file = writeZip(
            mapOf(
                "META-INF/container.xml" to container,
                "META-INF/other.xml" to "<broken",
                opfPath to opf
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                assertEquals("Selected OPF", readEpubSeriesMetadata(zip)?.seriesName)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun fallsBackToOpfWhenContainerIsMissingAndSkipsAppleDouble() {
        val opf = """
            <package xmlns="http://www.idpf.org/2007/opf" version="3.0">
              <metadata><meta name="calibre:series" content="Fallback OPF"/></metadata>
            </package>
        """.trimIndent()
        val file = writeZip(
            mapOf(
                "._OEBPS/content.opf" to "<broken",
                "OEBPS/content.opf" to opf
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                assertEquals("Fallback OPF", readEpubSeriesMetadata(zip)?.seriesName)
            }
        } finally {
            file.delete()
        }
    }
}

private fun writeZip(entries: Map<String, String>): File {
    val file = File.createTempFile("epub-metadata", ".epub")
    ZipOutputStream(file.outputStream()).use { zip ->
        entries.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return file
}
