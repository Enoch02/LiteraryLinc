package com.enoch02.viewer.model

import com.enoch02.resources.archive.ComicInfoMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentInfoMappingsTest {

    @Test
    fun mapsAllComicInfoFieldsInOrderWithLabels() {
        val metadata = ComicInfoMetadata(
            title = "Title",
            series = "Series",
            number = "1",
            count = "2",
            volume = "3",
            alternateSeries = "Alt Series",
            alternateNumber = "4",
            alternateCount = "5",
            summary = "Summary",
            notes = "Notes",
            year = "2020",
            month = "6",
            day = "7",
            writer = "Writer",
            penciller = "Penciller",
            inker = "Inker",
            colorist = "Colorist",
            letterer = "Letterer",
            coverArtist = "Cover Artist",
            editor = "Editor",
            translator = "Translator",
            publisher = "Publisher",
            imprint = "Imprint",
            genre = "Genre",
            tags = "Tags",
            web = "https://example.com",
            pageCount = "24",
            languageIso = "en",
            format = "Format",
            blackAndWhite = "No",
            manga = "Yes",
            characters = "Characters",
            teams = "Teams",
            locations = "Locations",
            scanInformation = "Scan Information",
            storyArc = "Story Arc",
            seriesGroup = "Series Group",
            ageRating = "12+",
            gtin = "1234567890",
        )

        val fields = comicInfoDocumentInfo(metadata).fields

        assertEquals(37, fields.size)
        assertEquals("Title", fields.first().label)
        assertEquals("Title", fields.first().value)
        assertEquals("Publication Date", fields[10].label)
        assertEquals("2020-6-7", fields[10].value)
        assertEquals("Writer", fields[11].label)
        assertEquals("Writer", fields[11].value)
        assertEquals("GTIN", fields.last().label)
        assertEquals("1234567890", fields.last().value)
        assertTrue(fields.all { it.kind == DocumentInfoValueKind.TEXT })
    }

    @Test
    fun visibleFieldsHideBlankValues() {
        val info = comicInfoDocumentInfo(
            ComicInfoMetadata(title = "Title", writer = " ", publisher = "Publisher")
        )

        val visible = info.visibleFields()

        assertEquals(listOf("Title", "Publisher"), visible.map { it.label })
    }

    @Test
    fun formatsComicInfoDateFromAvailableParts() {
        assertEquals("2020-6-7", formatComicInfoDate(" 2020 ", " 6 ", " 7 "))
        assertEquals("2020-6", formatComicInfoDate("2020", "6", ""))
        assertEquals("2020", formatComicInfoDate("2020", "", ""))
        assertEquals("", formatComicInfoDate("", "", ""))
    }

    @Test
    fun pdfFieldsMarkDatesAsPdfDates() {
        val fields = pdfDocumentInfo(
            title = "Title",
            creationDate = "D:20200101000000Z",
        ).fields

        assertEquals(DocumentInfoValueKind.PDF_DATE, fields.first { it.label == "Creation Date" }.kind)
        assertEquals(DocumentInfoValueKind.TEXT, fields.first { it.label == "Title" }.kind)
    }
}
