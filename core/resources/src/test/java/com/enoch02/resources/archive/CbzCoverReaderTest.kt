package com.enoch02.resources.archive

import com.enoch02.resources.workers.file_scan.util.isImageEntry
import com.enoch02.resources.workers.file_scan.util.openZipFile
import com.enoch02.resources.workers.file_scan.util.resolveFileExtension
import com.enoch02.resources.workers.file_scan.util.selectCoverEntry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CbzCoverReaderTest {

    @Test
    fun readsFirstImageFromStoredEntriesWithDataDescriptors() {
        val entries = linkedMapOf(
            "ComicInfo.xml" to "<ComicInfo/>".toByteArray(),
            "002.jpg" to "second".toByteArray(),
            "001.jpg" to "first".toByteArray()
        )
        val file = writeStoredZipWithDataDescriptors(entries)

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                val entry = selectCoverEntry(zip)
                assertNotNull(entry)
                assertEquals("001.jpg", entry!!.name)
                val bytes = zip.getInputStream(entry).use { it.readBytes() }
                assertArrayEquals("first".toByteArray(), bytes)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun sortsPageNamesNaturally() {
        val file = writeZip(
            linkedMapOf(
                "10.jpg" to "ten".toByteArray(),
                "2.jpg" to "two".toByteArray(),
                "1.jpg" to "one".toByteArray()
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                assertEquals("1.jpg", selectCoverEntry(zip)?.name)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun skipsNonImagesDirectoriesAndMetadata() {
        val file = writeZip(
            linkedMapOf(
                "ComicInfo.xml" to "<ComicInfo/>".toByteArray(),
                "__MACOSX/._001.jpg" to "junk".toByteArray(),
                "folder/" to ByteArray(0),
                "folder/002.JPG" to "two".toByteArray(),
                "folder/001.webp" to "one".toByteArray()
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                assertEquals("folder/001.webp", selectCoverEntry(zip)?.name)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun imageNameFilterAcceptsKnownExtensions() {
        assertTrue(isImageEntry("001.JPG"))
        assertTrue(isImageEntry("folder/page.jpeg"))
        assertTrue(isImageEntry("page.avif"))
        assertFalse(isImageEntry("ComicInfo.xml"))
        assertFalse(isImageEntry("__MACOSX/001.jpg"))
        assertFalse(isImageEntry("folder/._001.jpg"))
        assertFalse(isImageEntry(".hidden.png"))
        assertFalse(isImageEntry("folder/"))
    }

    @Test
    fun resolvesExtensionWithSharedFormatDetectionRules() {
        assertEquals("cbz", resolveFileExtension("Chapter 153.CBZ", null))
        assertEquals("cbz", resolveFileExtension(null, "application/vnd.comicbook+zip"))
        assertEquals("cbz", resolveFileExtension("download", "application/x-cbz"))
        assertEquals("cbz", resolveFileExtension("download", " Application/Vnd.ComicBook+Zip ; name=x"))
        assertEquals("epub", resolveFileExtension(null, "application/epub+zip"))
        assertEquals("pdf", resolveFileExtension("scan", "application/pdf"))
        assertEquals("pdf", resolveFileExtension("book.PDF", "application/zip"))
        assertEquals("pdf", resolveFileExtension("comic.cbz", "application/pdf"))
        assertEquals("", resolveFileExtension("book.pdf", "text/plain"))
        assertEquals("", resolveFileExtension(null, "text/plain"))
        assertEquals("", resolveFileExtension("archive.zip", "application/zip"))
        assertEquals("", resolveFileExtension("no-extension", "application/octet-stream"))
    }
}

private fun writeZip(entries: Map<String, ByteArray>): File {
    val file = File.createTempFile("cbz-cover", ".cbz")
    ZipOutputStream(file.outputStream()).use { zip ->
        entries.forEach { (name, bytes) ->
            zip.putNextEntry(ZipEntry(name))
            if (bytes.isNotEmpty()) zip.write(bytes)
            zip.closeEntry()
        }
    }
    return file
}

private fun writeStoredZipWithDataDescriptors(entries: Map<String, ByteArray>): File {
    val file = File.createTempFile("cbz-stored-descriptor", ".cbz")
    val localOffsets = mutableListOf<Long>()
    val out = ByteArrayOutputStream()

    entries.forEach { (name, bytes) ->
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val crc = CRC32().apply { update(bytes) }.value

        localOffsets += out.size().toLong()

        out.writeLeInt(0x04034b50)
        out.writeLeShort(20)
        out.writeLeShort(0x0008)
        out.writeLeShort(0)
        out.writeLeShort(0)
        out.writeLeShort(0)
        out.writeLeInt(0)
        out.writeLeInt(0)
        out.writeLeInt(0)
        out.writeLeShort(nameBytes.size)
        out.writeLeShort(0)
        out.write(nameBytes)
        out.write(bytes)

        out.writeLeInt(0x08074b50)
        out.writeLeInt(crc.toInt())
        out.writeLeInt(bytes.size)
        out.writeLeInt(bytes.size)
    }

    val centralDirectoryOffset = out.size().toLong()

    entries.entries.forEachIndexed { index, (name, bytes) ->
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val crc = CRC32().apply { update(bytes) }.value

        out.writeLeInt(0x02014b50)
        out.writeLeShort(20)
        out.writeLeShort(20)
        out.writeLeShort(0x0008)
        out.writeLeShort(0)
        out.writeLeShort(0)
        out.writeLeShort(0)
        out.writeLeInt(crc.toInt())
        out.writeLeInt(bytes.size)
        out.writeLeInt(bytes.size)
        out.writeLeShort(nameBytes.size)
        out.writeLeShort(0)
        out.writeLeShort(0)
        out.writeLeShort(0)
        out.writeLeShort(0)
        out.writeLeInt(0)
        out.writeLeInt(localOffsets[index].toInt())
        out.write(nameBytes)
    }

    val centralDirectorySize = out.size().toLong() - centralDirectoryOffset

    out.writeLeInt(0x06054b50)
    out.writeLeShort(0)
    out.writeLeShort(0)
    out.writeLeShort(entries.size)
    out.writeLeShort(entries.size)
    out.writeLeInt(centralDirectorySize.toInt())
    out.writeLeInt(centralDirectoryOffset.toInt())
    out.writeLeShort(0)

    file.writeBytes(out.toByteArray())
    return file
}

private fun ByteArrayOutputStream.writeLeShort(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
}

private fun ByteArrayOutputStream.writeLeInt(value: Int) {
    write(value and 0xFF)
    write((value ushr 8) and 0xFF)
    write((value ushr 16) and 0xFF)
    write((value ushr 24) and 0xFF)
}
