package com.enoch02.resources.archive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ComicInfoMetadataTest {

    @Test
    fun parsesAllComicInfoFields() {
        val metadata = parseComicInfoMetadata(
            """
            <ComicInfo>
                <Title>Saga: Chapter One</Title>
                <Series>Saga</Series>
                <Number>1</Number>
                <Count>54</Count>
                <Volume>1</Volume>
                <AlternateSeries>Alt Saga</AlternateSeries>
                <AlternateNumber>2</AlternateNumber>
                <AlternateCount>3</AlternateCount>
                <Summary>A summary.</Summary>
                <Notes>Some notes.</Notes>
                <Year>2012</Year>
                <Month>3</Month>
                <Day>14</Day>
                <Writer>Brian K. Vaughan</Writer>
                <Penciller>Fiona Staples</Penciller>
                <Inker>Inker Name</Inker>
                <Colorist>Colorist Name</Colorist>
                <Letterer>Letterer Name</Letterer>
                <CoverArtist>Cover Artist</CoverArtist>
                <Editor>Editor Name</Editor>
                <Translator>Translator Name</Translator>
                <Publisher>Image Comics</Publisher>
                <Imprint>Imprint Name</Imprint>
                <Genre>Sci-Fi, Fantasy</Genre>
                <Tags>space, family</Tags>
                <Web>https://example.com</Web>
                <PageCount>24</PageCount>
                <LanguageISO>en</LanguageISO>
                <Format>Trade Paperback</Format>
                <BlackAndWhite>No</BlackAndWhite>
                <Manga>No</Manga>
                <Characters>Alana, Marko</Characters>
                <Teams>Team Name</Teams>
                <Locations>Cleave</Locations>
                <ScanInformation>Scan Info</ScanInformation>
                <StoryArc>Story Arc</StoryArc>
                <SeriesGroup>Group Name</SeriesGroup>
                <AgeRating>12+</AgeRating>
                <GTIN>1234567890</GTIN>
            </ComicInfo>
            """.trimIndent()
        )

        assertNotNull(metadata)
        with(metadata!!) {
            assertEquals("Saga: Chapter One", title)
            assertEquals("Saga", series)
            assertEquals("1", number)
            assertEquals("54", count)
            assertEquals("1", volume)
            assertEquals("Alt Saga", alternateSeries)
            assertEquals("2", alternateNumber)
            assertEquals("3", alternateCount)
            assertEquals("A summary.", summary)
            assertEquals("Some notes.", notes)
            assertEquals("2012", year)
            assertEquals("3", month)
            assertEquals("14", day)
            assertEquals("Brian K. Vaughan", writer)
            assertEquals("Fiona Staples", penciller)
            assertEquals("Inker Name", inker)
            assertEquals("Colorist Name", colorist)
            assertEquals("Letterer Name", letterer)
            assertEquals("Cover Artist", coverArtist)
            assertEquals("Editor Name", editor)
            assertEquals("Translator Name", translator)
            assertEquals("Image Comics", publisher)
            assertEquals("Imprint Name", imprint)
            assertEquals("Sci-Fi, Fantasy", genre)
            assertEquals("space, family", tags)
            assertEquals("https://example.com", web)
            assertEquals("24", pageCount)
            assertEquals("en", languageIso)
            assertEquals("Trade Paperback", format)
            assertEquals("No", blackAndWhite)
            assertEquals("No", manga)
            assertEquals("Alana, Marko", characters)
            assertEquals("Team Name", teams)
            assertEquals("Cleave", locations)
            assertEquals("Scan Info", scanInformation)
            assertEquals("Story Arc", storyArc)
            assertEquals("Group Name", seriesGroup)
            assertEquals("12+", ageRating)
            assertEquals("1234567890", gtin)
        }
    }

    @Test
    fun trimsBlankValuesAndIgnoresUnknownFields() {
        val metadata = parseComicInfoMetadata(
            """
            <ComicInfo>
                <Title>  Trimmed Title  </Title>
                <Writer>   </Writer>
                <Unknown>Ignored</Unknown>
                <Pages><Page Image="0"/></Pages>
            </ComicInfo>
            """.trimIndent()
        )

        assertEquals("Trimmed Title", metadata?.title)
        assertEquals("", metadata?.writer)
        assertEquals("", metadata?.pageCount)
    }

    @Test
    fun rejectsMalformedOrNonComicInfoXml() {
        assertNull(parseComicInfoMetadata(null))
        assertNull(parseComicInfoMetadata("not xml"))
        assertNull(parseComicInfoMetadata("<ComicInfo><Title>Broken</ComicInfo>"))
        assertNull(parseComicInfoMetadata("<Other><Title>Wrong root</Title></Other>"))
        assertNull(
            parseComicInfoMetadata(
                """
                <!DOCTYPE foo [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <ComicInfo><Title>&xxe;</Title></ComicInfo>
                """.trimIndent()
            )
        )
    }

    @Test
    fun parsesUtf16BytesWithBom() {
        val xml = "<ComicInfo><Title>UTF16 Title</Title><Writer>Writer</Writer></ComicInfo>"
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + xml.toByteArray(Charsets.UTF_16LE)

        val metadata = parseComicInfoMetadataBytes(bytes)

        assertEquals("UTF16 Title", metadata?.title)
        assertEquals("Writer", metadata?.writer)
    }

    @Test
    fun readsMetadataFromComicInfoEntryInZip() {
        val file = writeZip(
            linkedMapOf(
                "001.jpg" to "image",
                "ComicInfo.xml" to "<ComicInfo><Title>Zip Title</Title><Series>Zip Series</Series></ComicInfo>"
            )
        )

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                val metadata = readComicInfoMetadataFromZip(zip)
                assertEquals("Zip Title", metadata?.title)
                assertEquals("Zip Series", metadata?.series)
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun ignoresOversizedComicInfoEntry() {
        val huge = "<ComicInfo><Title>Too Big</Title><Notes>" +
            "x".repeat((MAX_COMIC_INFO_BYTES + 1).toInt()) +
            "</Notes></ComicInfo>"
        val file = writeZip(linkedMapOf("ComicInfo.xml" to huge))

        try {
            val channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            openZipFile(channel).use { zip ->
                assertNull(readComicInfoMetadataFromZip(zip))
            }
        } finally {
            file.delete()
        }
    }
}

private fun writeZip(entries: Map<String, String>): File {
    val file = File.createTempFile("comic-metadata", ".cbz")
    ZipOutputStream(file.outputStream()).use { zip ->
        entries.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return file
}
