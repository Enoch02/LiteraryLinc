package com.enoch02.resources.workers.file_scan.util.convert

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.FileSystemException
import java.util.concurrent.CancellationException
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class CbrToCbzConverterTest {
    @Test
    fun normalizesSeparatorsAndDotSegmentsAndRejectsUnsafeEntryPaths() {
        assertEquals("chapters/page 1.jpg", normalizeArchiveEntryPath("chapters\\page 1.jpg"))
        assertEquals("pages/001.jpg", normalizeArchiveEntryPath("./pages/./001.jpg"))
        assertEquals("pages/001.jpg", normalizeArchiveEntryPath("pages/./001.jpg"))
        assertNull(normalizeArchiveEntryPath("../page.jpg"))
        assertNull(normalizeArchiveEntryPath("chapters/../../page.jpg"))
        assertNull(normalizeArchiveEntryPath("/page.jpg"))
        assertNull(normalizeArchiveEntryPath("C:\\page.jpg"))
        assertNull(normalizeArchiveEntryPath("c:page.jpg"))
        assertNull(normalizeArchiveEntryPath("chapters//page.jpg"))
        assertNull(normalizeArchiveEntryPath("."))
        assertNull(normalizeArchiveEntryPath("./"))
    }

    @Test
    fun ignoredArchiveEntriesAreFilteredBeforeValidation() {
        assertTrue(isIncludedCbrEntry("pages/001.jpg"))
        assertTrue(isIncludedCbrEntry("./pages/001.jpg"))
        assertTrue(isIncludedCbrEntry("metadata/ComicInfo.xml"))
        assertFalse(isIncludedCbrEntry("./readme.txt"))
        assertFalse(isIncludedCbrEntry("__MACOSX/._001.jpg"))
    }

    @Test
    fun estimatesOutputWithMarginPerEntryOverheadAndOverflowChecks() {
        assertEquals(3_248_576L, estimatedCbzSize(2_000_000L))
        assertEquals(3_248_576L + 2 * 512L, estimatedCbzSize(2_000_000L, entryCount = 2))
        assertEquals(3_248_576L, estimatedCbzSize(2_000_000L, entryCount = 0))
        assertNull(estimatedCbzSize(-1))
        assertNull(estimatedCbzSize(0, entryCount = -1))
        assertNull(estimatedCbzSize(Long.MAX_VALUE))
    }

    @Test
    fun identifiesDiskFullAndQuotaFailuresInCauseChain() {
        assertTrue(isInsufficientStorageFailure(IOException("write failed", IOException("ENOSPC"))))
        assertTrue(isInsufficientStorageFailure(IOException("Disk quota exceeded")))
        assertTrue(
            isInsufficientStorageFailure(
                FileSystemException("/tmp/out", null, "No space left on device")
            )
        )
        assertTrue(isInsufficientStorageFailure(IOException(ErrnoException(28))))
        assertTrue(isInsufficientStorageFailure(IOException(ErrnoException(122))))
        assertFalse(isInsufficientStorageFailure(IOException("permission denied")))
        assertFalse(isInsufficientStorageFailure(IOException(ErrnoException(13))))
    }

    @Test
    fun corruptArchiveReturnsStructuredFailure() {
        val outcome = convertArchive("not a rar archive".toByteArray())
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.CORRUPT_ARCHIVE),
            outcome.result
        )
    }

    @Test
    fun corruptHeaderCrcReturnsCorruptFailure() {
        val archive = Rar5TestBuilder()
            .apply { corruptMainHeaderCrc = true }
            .add("page.jpg", "image".toByteArray())
            .build()

        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.CORRUPT_ARCHIVE),
            convertArchive(archive).result
        )
    }

    @Test
    fun convertsValidRar5ArchiveAndStoresReliableImages() {
        val imageBytes = ByteArray(1024) { index -> (index * 31 and 0xff).toByte() }
        val comicInfo = "<ComicInfo><Series>Test</Series></ComicInfo>".toByteArray()
        val archive = Rar5TestBuilder()
            .add("./pages/./001.jpg", imageBytes)
            .add("ComicInfo.xml", comicInfo)
            .build()

        val outcome = convertArchive(archive)
        assertEquals(
            CbrToCbzResult.Success(imageCount = 1, bytesWritten = imageBytes.size + comicInfo.size.toLong()),
            outcome.result
        )

        val entries = readZipEntries(outcome.bytes)
        assertEquals(setOf("pages/001.jpg", "ComicInfo.xml"), entries.keys)
        assertEquals(ZipEntry.STORED, entries.getValue("pages/001.jpg").method)
        assertEquals(ZipEntry.DEFLATED, entries.getValue("ComicInfo.xml").method)
        assertArrayEquals(imageBytes, entries.getValue("pages/001.jpg").bytes)
        assertArrayEquals(comicInfo, entries.getValue("ComicInfo.xml").bytes)
    }

    @Test
    fun deflatesImagesWhenSourceCrcIsUnavailable() {
        val imageBytes = "image-without-crc".toByteArray()
        val archive = Rar5TestBuilder()
            .add("page.jpg", imageBytes, crcPresent = false)
            .build()

        val outcome = convertArchive(archive)
        assertEquals(
            CbrToCbzResult.Success(imageCount = 1, bytesWritten = imageBytes.size.toLong()),
            outcome.result
        )

        val entries = readZipEntries(outcome.bytes)
        assertEquals(ZipEntry.DEFLATED, entries.getValue("page.jpg").method)
        assertArrayEquals(imageBytes, entries.getValue("page.jpg").bytes)
    }

    @Test
    fun acceptsUnknownUnpackedSizeAndDeflatesInsteadOfTreatingItAsOversized() {
        val imageBytes = "unknown-size-image".toByteArray()
        val archive = Rar5TestBuilder()
            .add("page.jpg", imageBytes, unknownSize = true)
            .build()

        val outcome = convertArchive(archive)
        assertEquals(
            CbrToCbzResult.Success(imageCount = 1, bytesWritten = imageBytes.size.toLong()),
            outcome.result
        )

        val entries = readZipEntries(outcome.bytes)
        assertEquals(ZipEntry.DEFLATED, entries.getValue("page.jpg").method)
        assertArrayEquals(imageBytes, entries.getValue("page.jpg").bytes)
    }

    @Test
    fun rejectsRar5ArchivesWithoutImages() {
        val archive = Rar5TestBuilder()
            .add("readme.txt", "not an image".toByteArray())
            .build()

        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.NO_IMAGES),
            convertArchive(archive).result
        )
    }

    @Test
    fun rejectsMultiVolumeArchives() {
        val volumeArchive = Rar5TestBuilder()
            .apply { volume = true }
            .add("page.jpg", "image".toByteArray())
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE),
            convertArchive(volumeArchive).result
        )

        val splitArchive = Rar5TestBuilder()
            .add("page.jpg", "image".toByteArray(), splitAfter = true)
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE),
            convertArchive(splitArchive).result
        )

        val splitBeforeArchive = Rar5TestBuilder()
            .add("page.jpg", "image".toByteArray(), splitBefore = true)
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE),
            convertArchive(splitBeforeArchive).result
        )
    }

    @Test
    fun rejectsEncryptedEntriesAndHeaderEncryptedArchives() {
        val encryptedEntryArchive = Rar5TestBuilder()
            .add("page.jpg", "secret".toByteArray(), encrypted = true)
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE),
            convertArchive(encryptedEntryArchive).result
        )

        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE),
            convertArchive(loadFixture("rar5-encrypted-file.rar")).result
        )
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE),
            convertArchive(loadFixture("rar5-encrypted-headers.rar")).result
        )
    }

    @Test
    fun opensRar4ArchivesAndReportsMissingImages() {
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.NO_IMAGES),
            convertArchive(loadFixture("rar4-text.rar")).result
        )
    }

    @Test
    fun convertsRar4ArchiveAndStoresImagesWithCrc() {
        val imageBytes = ByteArray(256) { index -> index.toByte() } +
            byteArrayOf(0xFF.toByte(), 0xD8.toByte()) +
            "fake-jpeg-data".repeat(20).toByteArray()
        val comicInfo = "<ComicInfo><Series>Rar4 Test</Series><Number>1</Number></ComicInfo>"
            .toByteArray()
        val outcome = convertArchive(loadFixture("rar4-images.rar"))

        assertEquals(
            CbrToCbzResult.Success(
                imageCount = 1,
                bytesWritten = imageBytes.size + comicInfo.size.toLong()
            ),
            outcome.result
        )

        val entries = readZipEntries(outcome.bytes)
        assertEquals(setOf("pages/001.jpg", "ComicInfo.xml"), entries.keys)
        assertEquals(ZipEntry.STORED, entries.getValue("pages/001.jpg").method)
        assertEquals(ZipEntry.DEFLATED, entries.getValue("ComicInfo.xml").method)
        assertArrayEquals(imageBytes, entries.getValue("pages/001.jpg").bytes)
        assertArrayEquals(comicInfo, entries.getValue("ComicInfo.xml").bytes)
    }

    @Test
    fun rejectsBrokenHeadersAndUnsupportedCompressionMethods() {
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.CORRUPT_ARCHIVE),
            convertArchive(loadFixture("rar5-broken-header.rar")).result
        )
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.ENCRYPTED_OR_UNSUPPORTED_ARCHIVE),
            convertArchive(loadFixture("rar5-unsupported-method.rar")).result
        )
    }

    @Test
    fun rejectsUnsafeAndDuplicateEntryPaths() {
        val traversalArchive = Rar5TestBuilder()
            .add("../page.jpg", "image".toByteArray())
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.INVALID_ENTRY_PATH),
            convertArchive(traversalArchive).result
        )

        val driveArchive = Rar5TestBuilder()
            .add("C:\\page.jpg", "image".toByteArray())
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.INVALID_ENTRY_PATH),
            convertArchive(driveArchive).result
        )

        val duplicateArchive = Rar5TestBuilder()
            .add("pages/001.jpg", "one".toByteArray())
            .add("./Pages/./001.JPG", "two".toByteArray())
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.DUPLICATE_ENTRY),
            convertArchive(duplicateArchive).result
        )
    }

    @Test
    fun verifiesEntryCrcAndReturnsCorruptFailureOnMismatch() {
        val archive = Rar5TestBuilder()
            .add("page.jpg", "image".toByteArray(), corruptCrc = true)
            .build()

        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.CORRUPT_ARCHIVE),
            convertArchive(archive).result
        )
    }

    @Test
    fun preflightsKnownAndUnknownSizeStorageEstimates() {
        val knownArchive = Rar5TestBuilder()
            .add("page.jpg", ByteArray(10_000))
            .build()
        val knownOutcome = convertArchive(knownArchive, availableBytes = 0L)
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.INSUFFICIENT_STORAGE),
            knownOutcome.result
        )
        assertEquals(0, knownOutcome.bytes.size)

        val unknownArchive = Rar5TestBuilder()
            .add("page.jpg", ByteArray(10_000), unknownSize = true)
            .build()
        assertEquals(
            CbrToCbzResult.Failure(CbrConversionFailureReason.INSUFFICIENT_STORAGE),
            convertArchive(unknownArchive, availableBytes = 100L).result
        )
    }

    @Test
    fun reportsFlushFailureAsIoFailureInsteadOfSuccess() {
        val archive = Rar5TestBuilder()
            .add("page.jpg", "image".toByteArray())
            .build()
        val source = writeTempFile(archive)
        try {
            val failingOutput = object : OutputStream() {
                override fun write(byte: Int) = Unit
                override fun write(bytes: ByteArray, offset: Int, length: Int) = Unit
                override fun flush() {
                    throw IOException("flush failed")
                }
            }
            assertEquals(
                CbrToCbzResult.Failure(CbrConversionFailureReason.IO_FAILURE),
                CbrToCbzConverter().convert(source, failingOutput)
            )
        } finally {
            assertTrue(source.delete())
        }
    }

    @Test
    fun leavesCallerOutputOpenAfterSuccessAndFailure() {
        val archive = Rar5TestBuilder()
            .add("page.jpg", "image".toByteArray())
            .build()
        val source = writeTempFile(archive)
        try {
            var closed = false
            val output = object : ByteArrayOutputStream() {
                override fun close() {
                    closed = true
                }
            }
            val success = CbrToCbzConverter().convert(source, output)
            assertTrue(success is CbrToCbzResult.Success)
            assertFalse(closed)

            val corruptArchive = Rar5TestBuilder()
                .add("page.jpg", "image".toByteArray(), corruptCrc = true)
                .build()
            val corruptSource = writeTempFile(corruptArchive)
            try {
                val corruptOutput = object : ByteArrayOutputStream() {
                    override fun close() {
                        closed = true
                    }
                }
                val failure = CbrToCbzConverter().convert(corruptSource, corruptOutput)
                assertEquals(
                    CbrToCbzResult.Failure(CbrConversionFailureReason.CORRUPT_ARCHIVE),
                    failure
                )
                assertFalse(closed)
                assertTrue(corruptOutput.size() > 0)
            } finally {
                assertTrue(corruptSource.delete())
            }
        } finally {
            assertTrue(source.delete())
        }
    }

    @Test
    fun rethrowsCancellationEvenWhenZipCloseFlushFails() {
        val archive = Rar5TestBuilder()
            .add("page.jpg", ByteArray(128 * 1024))
            .build()
        val source = writeTempFile(archive)
        try {
            var wrote = false
            val failingOutput = object : OutputStream() {
                override fun write(byte: Int) {
                    wrote = true
                }

                override fun write(bytes: ByteArray, offset: Int, length: Int) {
                    wrote = true
                }

                override fun flush() {
                    throw IOException("flush failed")
                }
            }
            val checkActive = {
                if (wrote) {
                    throw CancellationException("cancelled")
                }
            }

            try {
                CbrToCbzConverter().convert(
                    source = source,
                    output = failingOutput,
                    checkActive = checkActive
                )
                fail("Expected CancellationException")
            } catch (expected: CancellationException) {
                assertEquals("cancelled", expected.message)
            }
        } finally {
            assertTrue(source.delete())
        }
    }
}

private class ErrnoException(private val value: Int) : Exception() {
    @Suppress("unused")
    fun getErrno(): Int = value
}

private data class ConversionOutcome(
    val result: CbrToCbzResult,
    val bytes: ByteArray
)

private data class ZipEntryData(
    val method: Int,
    val bytes: ByteArray
)

private fun convertArchive(
    archiveBytes: ByteArray,
    availableBytes: Long? = null,
    checkActive: () -> Unit = {}
): ConversionOutcome {
    val source = writeTempFile(archiveBytes)
    try {
        val output = ByteArrayOutputStream()
        val result = CbrToCbzConverter().convert(
            source = source,
            output = output,
            availableBytes = availableBytes,
            checkActive = checkActive
        )
        return ConversionOutcome(result, output.toByteArray())
    } finally {
        assertTrue(source.delete())
    }
}

private fun writeTempFile(bytes: ByteArray): File {
    val file = File.createTempFile("cbr-convert", ".cbr")
    file.writeBytes(bytes)
    return file
}

private fun readZipEntries(bytes: ByteArray): Map<String, ZipEntryData> {
    val file = File.createTempFile("cbr-output", ".cbz")
    try {
        file.writeBytes(bytes)
        ZipFile(file).use { zip ->
            return zip.entries().asSequence().associate { entry ->
                val data = zip.getInputStream(entry).use { it.readBytes() }
                entry.name to ZipEntryData(method = entry.method, bytes = data)
            }
        }
    } finally {
        assertTrue(file.delete())
    }
}

private fun loadFixture(name: String): ByteArray {
    val resource = "/com/enoch02/resources/workers/file_scan/util/convert/$name"
    val stream = checkNotNull(CbrToCbzConverterTest::class.java.getResourceAsStream(resource)) {
        "Missing fixture $name"
    }
    return stream.use { it.readBytes() }
}

private class Rar5TestBuilder {
    var volume = false
    var corruptMainHeaderCrc = false
    private val entries = mutableListOf<Rar5TestEntry>()

    fun add(
        name: String,
        data: ByteArray,
        crcPresent: Boolean = true,
        unknownSize: Boolean = false,
        splitBefore: Boolean = false,
        splitAfter: Boolean = false,
        encrypted: Boolean = false,
        corruptCrc: Boolean = false
    ): Rar5TestBuilder {
        entries += Rar5TestEntry(
            name = name,
            data = data,
            crcPresent = crcPresent,
            unknownSize = unknownSize,
            splitBefore = splitBefore,
            splitAfter = splitAfter,
            encrypted = encrypted,
            corruptCrc = corruptCrc
        )
        return this
    }

    fun build(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(RAR5_SIGNATURE)
        out.write(
            buildBlock(
                type = 1L,
                blockFlags = 0L,
                dataSize = null,
                fields = vint(if (volume) 1L else 0L),
                extraSize = null,
                corruptHeaderCrc = corruptMainHeaderCrc
            )
        )

        for (entry in entries) {
            val nameBytes = entry.name.toByteArray(Charsets.UTF_8)
            var fileFlags = 0L
            if (entry.crcPresent) fileFlags = fileFlags or 0x04L
            if (entry.unknownSize) fileFlags = fileFlags or 0x08L

            var blockFlags = 0x02L
            if (entry.splitBefore) blockFlags = blockFlags or 0x08L
            if (entry.splitAfter) blockFlags = blockFlags or 0x10L

            val extra = if (entry.encrypted) buildCryptExtra() else null
            if (extra != null) blockFlags = blockFlags or 0x01L

            val fields = ByteArrayOutputStream()
            fields.write(vint(fileFlags))
            fields.write(vint(entry.data.size.toLong()))
            fields.write(vint(0L))
            if (entry.crcPresent) {
                var crc = CRC32().apply { update(entry.data) }.value.toInt()
                if (entry.corruptCrc) crc = crc xor 1
                fields.write(le32(crc))
            }
            fields.write(vint(0L))
            fields.write(vint(0L))
            fields.write(vint(nameBytes.size.toLong()))
            fields.write(nameBytes)
            if (extra != null) fields.write(extra)

            out.write(
                buildBlock(
                    type = 2L,
                    blockFlags = blockFlags,
                    dataSize = entry.data.size.toLong(),
                    fields = fields.toByteArray(),
                    extraSize = extra?.size,
                    corruptHeaderCrc = false
                )
            )
            out.write(entry.data)
        }

        out.write(
            buildBlock(
                type = 5L,
                blockFlags = 0L,
                dataSize = null,
                fields = vint(0L),
                extraSize = null,
                corruptHeaderCrc = false
            )
        )
        return out.toByteArray()
    }

    private data class Rar5TestEntry(
        val name: String,
        val data: ByteArray,
        val crcPresent: Boolean,
        val unknownSize: Boolean,
        val splitBefore: Boolean,
        val splitAfter: Boolean,
        val encrypted: Boolean,
        val corruptCrc: Boolean
    )
}

private fun buildBlock(
    type: Long,
    blockFlags: Long,
    dataSize: Long?,
    fields: ByteArray,
    extraSize: Int?,
    corruptHeaderCrc: Boolean
): ByteArray {
    val payload = ByteArrayOutputStream()
    payload.write(vint(type))
    payload.write(vint(blockFlags))
    if (extraSize != null) payload.write(vint(extraSize.toLong()))
    if (dataSize != null) payload.write(vint(dataSize))
    payload.write(fields)

    val payloadBytes = payload.toByteArray()
    val headerWithoutCrc = vint(payloadBytes.size.toLong()) + payloadBytes
    var crc = CRC32().apply { update(headerWithoutCrc) }.value.toInt()
    if (corruptHeaderCrc) crc = crc xor 1
    return le32(crc) + headerWithoutCrc
}

private fun buildCryptExtra(): ByteArray {
    val payload = ByteArrayOutputStream()
    payload.write(vint(0L))
    payload.write(vint(0L))
    payload.write(0)
    payload.write(ByteArray(16))
    payload.write(ByteArray(16))
    val payloadBytes = payload.toByteArray()

    val extra = ByteArrayOutputStream()
    extra.write(vint((1 + payloadBytes.size).toLong()))
    extra.write(vint(1L))
    extra.write(payloadBytes)
    return extra.toByteArray()
}

private fun vint(value: Long): ByteArray {
    var remaining = value
    val out = ByteArrayOutputStream()
    while (true) {
        val next = (remaining and 0x7fL).toInt()
        remaining = remaining ushr 7
        if (remaining == 0L) {
            out.write(next)
            return out.toByteArray()
        }
        out.write(next or 0x80)
    }
}

private fun le32(value: Int): ByteArray = byteArrayOf(
    value.toByte(),
    (value ushr 8).toByte(),
    (value ushr 16).toByte(),
    (value ushr 24).toByte()
)

private val RAR5_SIGNATURE = byteArrayOf(
    0x52, 0x61, 0x72, 0x21, 0x1a, 0x07, 0x01, 0x00
)
