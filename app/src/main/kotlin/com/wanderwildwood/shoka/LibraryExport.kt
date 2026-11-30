package com.wanderwildwood.shoka

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset

/** The files the library can be saved as. */
enum class ExportFormat(val fileName: String, val mime: String) {
    /** The shelf order with every column this app keeps ([Csv]). */
    SPREADSHEET("shelf-order.csv", "text/csv"),
    /** Goodreads' own column names, which LibraryThing and StoryGraph also read. */
    GOODREADS("shelf-goodreads.csv", "text/csv"),
    /** LibraryThing's tab-delimited column names. */
    LIBRARYTHING("shelf-librarything.tsv", "text/tab-separated-values"),
    /** Every record as this app keeps it, to restore from. */
    JSON("shelf-backup.json", "application/json"),
}

/**
 * Writes the shelf as a file in one of the [ExportFormat]s. Every text cell goes through
 * [Csv.safe], so a title that starts with = + - or @ does not run as a formula in a spreadsheet;
 * [LibraryImport] takes the leading quote off again. The one cell written as a formula is
 * Goodreads' own ISBN form (="0140449132"), and only ever from digits that passed the ISBN check.
 */
object LibraryExport {

    private val goodreadsHeader = listOf(
        "Book Id", "Title", "Author", "Author l-f", "Additional Authors", "ISBN", "ISBN13", "My Rating",
        "Average Rating", "Publisher", "Binding", "Number of Pages", "Year Published", "Original Publication Year",
        "Date Read", "Date Added", "Bookshelves", "Bookshelves with positions", "Exclusive Shelf", "My Review",
        "Spoiler", "Private Notes", "Read Count", "Owned Copies",
    )

    private val libraryThingHeader = listOf(
        "Book Id", "Title", "Primary Author", "Publication", "Date", "Review", "Rating", "Page Count", "LCCN",
        "Tags", "Collections", "Languages", "LC Classification", "ISBN", "ISBNs", "Dewey Decimal", "Copies", "Entry Date",
    )

    fun write(
        format: ExportFormat,
        rows: List<Placed>,
        system: CallNumber.System,
        sectionName: (String) -> String = { it },
        now: Long = System.currentTimeMillis(),
    ): String = when (format) {
        ExportFormat.SPREADSHEET -> Csv.write(rows, system, sectionName)
        ExportFormat.GOODREADS -> table(goodreadsHeader, rows.map { goodreads(it.book) }, ',')
        ExportFormat.LIBRARYTHING -> table(libraryThingHeader, rows.map { libraryThing(it.book) }, '\t')
        ExportFormat.JSON -> json(rows.map { it.book }, now)
    }

    private fun table(header: List<String>, rows: List<List<String>>, delimiter: Char): String = buildString {
        val d = delimiter.toString()
        appendLine(header.joinToString(d) { Csv.quoted(it, delimiter) })
        for (r in rows) appendLine(r.joinToString(d) { Csv.quoted(it, delimiter) })
    }

    /** Goodreads writes an ISBN as ="..." so a spreadsheet keeps it as text, and ="" for none. */
    private fun asText(digits: String) = "=\"$digits\""

    private fun goodreads(b: Book): List<String> {
        val isbn13 = Isbn.normalize(b.isbn) ?: ""
        val isbn10 = Isbn.to10(isbn13).orEmpty()
        return listOf(
            "", Csv.safe(b.title), Csv.safe(b.author), "", "", asText(isbn10), asText(isbn13), "0",
            "", "", "", "", Csv.safe(b.year), "",
            "", slashDate(b.added), if (b.isFiction) Csv.safe(b.genre.ifEmpty { Shelf.FICTION }) else "", "", "", "",
            "", "", "", b.copies.toString(),
        )
    }

    private fun libraryThing(b: Book): List<String> {
        val isbn13 = Isbn.normalize(b.isbn) ?: ""
        val isbn10 = Isbn.to10(isbn13).orEmpty()
        val shortIsbn = if (isbn10.isNotEmpty()) isbn10 else isbn13
        return listOf(
            "", Csv.safe(b.title), Csv.safe(b.author), "", Csv.safe(b.year), "", "", "", Csv.safe(b.lccn),
            "", "", "", Csv.safe(b.lc),
            if (shortIsbn.isEmpty()) "" else "[$shortIsbn]",
            listOf(isbn10, isbn13).filter { it.isNotEmpty() }.joinToString(", ") { "[$it]" },
            Csv.safe(b.ddc), b.copies.toString(), dashDate(b.added),
        )
    }

    private fun json(books: List<Book>, now: Long): String =
        JSONObject()
            .put("app", "shelf")
            .put("format", 1)
            .put("exported", Instant.ofEpochMilli(now).toString())
            .put("books", Book.listToJson(books))
            .toString(1)

    private fun dashDate(ms: Long): String =
        if (ms > 0) Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString() else ""

    private fun slashDate(ms: Long): String = dashDate(ms).replace('-', '/')
}
