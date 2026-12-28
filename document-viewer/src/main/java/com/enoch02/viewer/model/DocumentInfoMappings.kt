package com.enoch02.viewer.model

import com.enoch02.resources.archive.ComicInfoMetadata

fun pdfDocumentInfo(
    title: String = "",
    author: String = "",
    subject: String = "",
    creationDate: String = "",
    modDate: String = "",
    creator: String = "",
    producer: String = "",
    keywords: String = "",
    encryption: String = "",
): DocumentInfo = DocumentInfo(
    listOf(
        DocumentInfoField("Title", title),
        DocumentInfoField("Author", author),
        DocumentInfoField("Subject", subject),
        DocumentInfoField("Creation Date", creationDate, DocumentInfoValueKind.PDF_DATE),
        DocumentInfoField("Modification Date", modDate, DocumentInfoValueKind.PDF_DATE),
        DocumentInfoField("Creator", creator),
        DocumentInfoField("Producer", producer),
        DocumentInfoField("Keywords", keywords),
        DocumentInfoField("Encryption", encryption),
    )
)

fun comicInfoDocumentInfo(metadata: ComicInfoMetadata): DocumentInfo = DocumentInfo(
    listOf(
        DocumentInfoField("Title", metadata.title),
        DocumentInfoField("Series", metadata.series),
        DocumentInfoField("Number", metadata.number),
        DocumentInfoField("Count", metadata.count),
        DocumentInfoField("Volume", metadata.volume),
        DocumentInfoField("Alternate Series", metadata.alternateSeries),
        DocumentInfoField("Alternate Number", metadata.alternateNumber),
        DocumentInfoField("Alternate Count", metadata.alternateCount),
        DocumentInfoField("Summary", metadata.summary),
        DocumentInfoField("Notes", metadata.notes),
        DocumentInfoField("Publication Date", formatComicInfoDate(metadata.year, metadata.month, metadata.day)),
        DocumentInfoField("Writer", metadata.writer),
        DocumentInfoField("Penciller", metadata.penciller),
        DocumentInfoField("Inker", metadata.inker),
        DocumentInfoField("Colorist", metadata.colorist),
        DocumentInfoField("Letterer", metadata.letterer),
        DocumentInfoField("Cover Artist", metadata.coverArtist),
        DocumentInfoField("Editor", metadata.editor),
        DocumentInfoField("Translator", metadata.translator),
        DocumentInfoField("Publisher", metadata.publisher),
        DocumentInfoField("Imprint", metadata.imprint),
        DocumentInfoField("Genre", metadata.genre),
        DocumentInfoField("Tags", metadata.tags),
        DocumentInfoField("Web", metadata.web),
        DocumentInfoField("Page Count", metadata.pageCount),
        DocumentInfoField("Language", metadata.languageIso),
        DocumentInfoField("Format", metadata.format),
        DocumentInfoField("Black and White", metadata.blackAndWhite),
        DocumentInfoField("Manga", metadata.manga),
        DocumentInfoField("Characters", metadata.characters),
        DocumentInfoField("Teams", metadata.teams),
        DocumentInfoField("Locations", metadata.locations),
        DocumentInfoField("Scan Information", metadata.scanInformation),
        DocumentInfoField("Story Arc", metadata.storyArc),
        DocumentInfoField("Series Group", metadata.seriesGroup),
        DocumentInfoField("Age Rating", metadata.ageRating),
        DocumentInfoField("GTIN", metadata.gtin),
    )
)

fun formatComicInfoDate(year: String, month: String, day: String): String {
    return listOf(year, month, day)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("-")
}
