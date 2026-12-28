package com.enoch02.resources.archive

import android.content.Context
import android.net.Uri
import com.enoch02.resources.xml.SecureXml
import com.enoch02.resources.xml.XmlNode
import org.apache.commons.compress.archivers.zip.ZipFile
import java.util.Locale

data class ComicInfoMetadata(
    val title: String = "",
    val series: String = "",
    val number: String = "",
    val count: String = "",
    val volume: String = "",
    val alternateSeries: String = "",
    val alternateNumber: String = "",
    val alternateCount: String = "",
    val summary: String = "",
    val notes: String = "",
    val year: String = "",
    val month: String = "",
    val day: String = "",
    val writer: String = "",
    val penciller: String = "",
    val inker: String = "",
    val colorist: String = "",
    val letterer: String = "",
    val coverArtist: String = "",
    val editor: String = "",
    val translator: String = "",
    val publisher: String = "",
    val imprint: String = "",
    val genre: String = "",
    val tags: String = "",
    val web: String = "",
    val pageCount: String = "",
    val languageIso: String = "",
    val format: String = "",
    val blackAndWhite: String = "",
    val manga: String = "",
    val characters: String = "",
    val teams: String = "",
    val locations: String = "",
    val scanInformation: String = "",
    val storyArc: String = "",
    val seriesGroup: String = "",
    val ageRating: String = "",
    val gtin: String = "",
)

internal fun parseComicInfoMetadata(xml: String?): ComicInfoMetadata? =
    SecureXml.parse(xml)?.let(::parseComicInfoMetadataDocument)

internal fun parseComicInfoMetadataBytes(bytes: ByteArray?): ComicInfoMetadata? =
    SecureXml.parse(bytes)?.let(::parseComicInfoMetadataDocument)

private fun parseComicInfoMetadataDocument(root: XmlNode): ComicInfoMetadata? {
    if (root.localName != "comicinfo") return null

    val values = mutableMapOf<String, String>()
    root.children.forEach { child ->
        val name = child.localName.trim().lowercase(Locale.ROOT)
        val value = child.text.trim()
        if (name.isNotEmpty() && value.isNotEmpty()) {
            values.putIfAbsent(name, value)
        }
    }

    fun value(key: String): String = values[key].orEmpty()

    return ComicInfoMetadata(
        title = value("title"),
        series = value("series"),
        number = value("number"),
        count = value("count"),
        volume = value("volume"),
        alternateSeries = value("alternateseries"),
        alternateNumber = value("alternatenumber"),
        alternateCount = value("alternatecount"),
        summary = value("summary"),
        notes = value("notes"),
        year = value("year"),
        month = value("month"),
        day = value("day"),
        writer = value("writer"),
        penciller = value("penciller"),
        inker = value("inker"),
        colorist = value("colorist"),
        letterer = value("letterer"),
        coverArtist = value("coverartist"),
        editor = value("editor"),
        translator = value("translator"),
        publisher = value("publisher"),
        imprint = value("imprint"),
        genre = value("genre"),
        tags = value("tags"),
        web = value("web"),
        pageCount = value("pagecount"),
        languageIso = value("languageiso"),
        format = value("format"),
        blackAndWhite = value("blackandwhite"),
        manga = value("manga"),
        characters = value("characters"),
        teams = value("teams"),
        locations = value("locations"),
        scanInformation = value("scaninformation"),
        storyArc = value("storyarc"),
        seriesGroup = value("seriesgroup"),
        ageRating = value("agerating"),
        gtin = value("gtin"),
    )
}

private fun readComicInfoBytes(zip: ZipFile): ByteArray? {
    val entry = selectComicInfoEntry(zip) ?: return null
    if (entry.size > MAX_COMIC_INFO_BYTES) return null

    return try {
        zip.getInputStream(entry).use { stream ->
            readStreamBytesWithLimit(stream, MAX_COMIC_INFO_BYTES)
        }
    } catch (_: Exception) {
        null
    }
}

internal fun readComicInfoMetadataFromZip(zip: ZipFile): ComicInfoMetadata? =
    parseComicInfoMetadataBytes(readComicInfoBytes(zip))

fun readComicInfoMetadata(context: Context, uri: Uri): ComicInfoMetadata? =
    readWithZipFromUri(context, uri) { zip -> readComicInfoMetadataFromZip(zip) }
