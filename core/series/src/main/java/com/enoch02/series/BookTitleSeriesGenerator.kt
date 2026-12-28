package com.enoch02.series

import com.enoch02.database.model.Book
import java.util.Locale

data class SeriesGenerationAnchor(
    val bookId: Int,
    val title: String,
    val author: String = "",
    val seriesName: String = "",
    val seriesEntry: Int? = null,
    val bookType: String = ""
)

data class GeneratedSeriesItem(
    val bookId: Int,
    val title: String,
    val author: String,
    val entry: Int?,
    val bookType: String,
    val isCurrentBook: Boolean
)

data class SeriesGenerationProposal(
    val seriesName: String,
    val items: List<GeneratedSeriesItem>
)

/**
 * Proposes a series for the current book using unlinked booklist titles.
 *
 * Title matching reuses the filename logic and entry rules, while unlinked
 * candidates are limited to books without an existing readers document row.
 */
object BookTitleSeriesGenerator {
    fun generateForBook(
        anchor: SeriesGenerationAnchor,
        allBooks: List<Book>,
        linkedDocumentIds: Set<String>
    ): SeriesGenerationProposal? {
        val anchorTokens = FilenameSeriesGrouper.tokenize(anchor.title)
        val hintedBase = FilenameSeriesGrouper.tokenize(anchor.seriesName)
            .let(FilenameSeriesGrouper::trimTrailingEntryMarkers)
        val candidates = unlinkedCandidates(anchor.bookId, allBooks, linkedDocumentIds)

        val selection = if (hintedBase.isNotEmpty()) {
            hintedSelection(anchor, anchorTokens, hintedBase, candidates)
        } else {
            inferredSelection(anchor, anchorTokens, candidates)
        } ?: return null

        val items = buildList {
            add(
                GeneratedSeriesItem(
                    bookId = anchor.bookId,
                    title = anchor.title,
                    author = anchor.author,
                    entry = selection.anchorEntry,
                    bookType = anchor.bookType,
                    isCurrentBook = true
                )
            )
            selection.matches.forEach { match ->
                add(
                    GeneratedSeriesItem(
                        bookId = match.book.id!!,
                        title = match.book.title,
                        author = match.book.author,
                        entry = match.entry,
                        bookType = match.book.type,
                        isCurrentBook = false
                    )
                )
            }
        }.sortedWith(
            compareBy<GeneratedSeriesItem> { it.entry ?: Int.MAX_VALUE }
                .thenBy { it.title.lowercase(Locale.ROOT) }
                .thenBy { it.bookId }
        )

        return SeriesGenerationProposal(
            seriesName = selection.seriesName,
            items = items
        )
    }

    private data class CandidateMatch(
        val book: Book,
        val entry: Int
    )

    private data class Selection(
        val seriesName: String,
        val anchorEntry: Int?,
        val matches: List<CandidateMatch>
    )

    private data class InferredMatch(
        val book: Book,
        val entry: Int,
        val baseKey: String,
        val baseSize: Int,
        val baseDisplays: List<String>
    )

    private fun unlinkedCandidates(
        anchorBookId: Int,
        allBooks: List<Book>,
        linkedDocumentIds: Set<String>
    ): List<Book> = allBooks.filter { book ->
        val id = book.id ?: return@filter false
        id != anchorBookId &&
                (book.documentMd5.isNullOrBlank() || book.documentMd5 !in linkedDocumentIds)
    }

    private fun hintedSelection(
        anchor: SeriesGenerationAnchor,
        anchorTokens: List<NameToken>,
        base: List<NameToken>,
        candidates: List<Book>
    ): Selection? {
        val matches = candidates.mapNotNull { book ->
            val tokens = FilenameSeriesGrouper.tokenize(book.title)
            if (!tokens.startsWithTokens(base)) return@mapNotNull null
            val entry = FilenameSeriesGrouper.parseEntryFromTokens(tokens.drop(base.size))
                ?: return@mapNotNull null
            CandidateMatch(book = book, entry = entry)
        }
        if (matches.isEmpty()) return null

        val anchorEntry = anchor.seriesEntry ?: if (anchorTokens.startsWithTokens(base)) {
            FilenameSeriesGrouper.parseEntryFromTokens(anchorTokens.drop(base.size))
        } else {
            null
        }
        return Selection(
            seriesName = anchor.seriesName.trim(),
            anchorEntry = anchorEntry,
            matches = matches
        )
    }

    private fun inferredSelection(
        anchor: SeriesGenerationAnchor,
        anchorTokens: List<NameToken>,
        candidates: List<Book>
    ): Selection? {
        val inferredMatches = candidates.mapNotNull { book ->
            val tokens = FilenameSeriesGrouper.tokenize(book.title)
            val base = FilenameSeriesGrouper.commonBaseTokens(anchorTokens, tokens)
                ?: return@mapNotNull null
            val entry = FilenameSeriesGrouper.parseEntryFromTokens(tokens.drop(base.size))
                ?: return@mapNotNull null
            val anchorSuffix = anchorTokens.drop(base.size)
            val parsedAnchorEntry = FilenameSeriesGrouper.parseEntryFromTokens(anchorSuffix)

            if (
                parsedAnchorEntry == null &&
                anchor.seriesEntry == null &&
                anchorSuffix.isNotEmpty()
            ) {
                return@mapNotNull null
            }

            InferredMatch(
                book = book,
                entry = entry,
                baseKey = base.joinToString(" ") { it.normalized },
                baseSize = base.size,
                baseDisplays = listOf(
                    anchorTokens.take(base.size).joinToString(" ") { it.original },
                    tokens.take(base.size).joinToString(" ") { it.original }
                )
            )
        }
        if (inferredMatches.isEmpty()) return null

        val matchesByBase = inferredMatches.groupBy { it.baseKey }
        val selectedBaseKey = matchesByBase.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<InferredMatch>>> { it.value.first().baseSize }
                    .thenBy { it.key }
            )
            .first()
            .key
        val selectedMatches = matchesByBase.getValue(selectedBaseKey)
        val baseSize = selectedMatches.first().baseSize
        val anchorEntry = FilenameSeriesGrouper.parseEntryFromTokens(
            anchorTokens.drop(baseSize)
        ) ?: anchor.seriesEntry

        return Selection(
            seriesName = chooseDeterministicName(selectedMatches.flatMap { it.baseDisplays }),
            anchorEntry = anchorEntry,
            matches = selectedMatches.map { CandidateMatch(it.book, it.entry) }
        )
    }

    private fun List<NameToken>.startsWithTokens(prefix: List<NameToken>): Boolean {
        return prefix.size <= size && prefix.indices.all { index -> this[index].normalized == prefix[index].normalized }
    }
}
