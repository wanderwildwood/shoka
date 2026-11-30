package com.wanderwildwood.shoka

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Plain RFC 4180 CSV: enough for a spreadsheet to open, and for this app to read back. */
object Csv {
    val header = listOf(
        "position", "section", "lc", "dewey", "title", "author", "year", "isbn", "lccn", "copies", "source", "fiction", "genre",
        // Added later, at the end, so files from older versions still read: a missing column
        // means what it always did (found, added today).
        "status", "added",
    )

    /** [sectionName] turns a [Placed.section] into the heading the shelf list shows. */
    fun write(rows: List<Placed>, system: CallNumber.System, sectionName: (String) -> String = { it }): String = buildString {
        appendLine(header.joinToString(","))
        for (p in rows) {
            val b = p.book
            appendLine(
                listOf(
                    p.position.toString(), safe(if (system == CallNumber.System.SECTIONS) sectionName(p.section) else ""),
                    safe(b.lc), safe(b.ddc), safe(b.title), safe(b.author), safe(b.year), b.isbn, safe(b.lccn), b.copies.toString(), safe(b.source),
                    when (b.fiction) { true -> "yes"; false -> "no"; null -> "" },
                    safe(b.genre),
                    b.status.name.lowercase(), if (b.added > 0) Instant.ofEpochMilli(b.added).toString() else "",
                ).joinToString(",", transform = ::quote)
            )
        }
    }

    /**
     * A spreadsheet runs a cell that starts with = + - @ (or a tab or return) as a formula, and a
     * title (or a call number, a source, a section's name) is whatever a catalog or a person typed. A single quote in front makes it text; the
     * reader below takes it off again, so a round trip returns the title as it was.
     */
    internal fun safe(s: String): String =
        if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s

    internal fun unsafe(s: String): String =
        if (s.length > 1 && s[0] == '\'' && s[1] in "=+-@\t\r") s.substring(1) else s

    /** "found", "not found", "NOT_FOUND" ...; null for a blank or unknown word. */
    internal fun status(s: String): Status? {
        val k = s.trim().uppercase().replace(' ', '_').replace('-', '_')
        return Status.entries.firstOrNull { it.name == k }
    }

    /** An instant as written above, or a plain date typed in a spreadsheet (midnight UTC); null otherwise. */
    internal fun added(s: String): Long? {
        val t = s.trim()
        if (t.isEmpty()) return null
        return runCatching { Instant.parse(t).toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDate.parse(t).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    }

    private fun quote(s: String) =
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else {
            s
        }

    /**
     * Quotes for a delimited file whose cells are separated by [delimiter]: a cell with the
     * delimiter, a quote or a line break in it is wrapped in quotes and its quotes doubled.
     */
    internal fun quoted(s: String, delimiter: Char = ','): String =
        if (s.any { it == delimiter || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else {
            s
        }

    /**
     * Rows of cells. A quote opens a quoted cell only at the start of a cell (a quote in the middle of
     * an unquoted cell is text, as in `5" tall`); inside one, a doubled quote is a quote and a
     * line break stays in the cell. [delimiter] is a comma, a tab or a semicolon. With [quotes] off
     * a quote is always text, for a tab-delimited file written with no quoting at all.
     */
    fun parse(text: String, delimiter: Char = ',', quotes: Boolean = true): List<List<String>> =
        parseChecked(text, delimiter, quotes).first

    /** [parse], and whether the text ran out inside a quoted cell: a quote that never closed. */
    internal fun parseChecked(text: String, delimiter: Char = ',', quotes: Boolean = true): Pair<List<List<String>>, Boolean> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var fieldStart = true
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                if (c == '"' && i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ }
                else if (c == '"') quoted = false
                else cell.append(c)
            } else when {
                c == '"' && fieldStart && quotes -> { quoted = true; fieldStart = false }
                c == delimiter -> { row.add(cell.toString()); cell.clear(); fieldStart = true }
                c == '\r' -> {}
                c == '\n' -> { row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf(); fieldStart = true }
                else -> { cell.append(c); fieldStart = false }
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
        return rows to quoted
    }

    /** Books from a file this app (or a spreadsheet keeping its columns) wrote. */
    fun read(text: String, nextId: () -> Long): List<Book> {
        val rows = parse(text).filter { r -> r.any { it.isNotBlank() } }
        if (rows.isEmpty()) return emptyList()
        val names = rows.first().map { it.trim().lowercase() }
        fun col(r: List<String>, name: String) = names.indexOf(name).let { if (it in r.indices) r[it].trim() else "" }
        return rows.drop(1).map { r ->
            Book(
                id = nextId(),
                isbn = Isbn.normalize(col(r, "isbn")) ?: "",
                lccn = unsafe(col(r, "lccn")),
                title = unsafe(col(r, "title")),
                author = unsafe(col(r, "author")),
                year = unsafe(col(r, "year")),
                lc = CallNumber.cleanLc(unsafe(col(r, "lc"))),
                ddc = CallNumber.cleanDdc(unsafe(col(r, "dewey"))),
                source = unsafe(col(r, "source")).ifEmpty { Source.IMPORTED },
                status = status(col(r, "status")) ?: Status.FOUND,
                copies = col(r, "copies").toIntOrNull()?.coerceAtLeast(1) ?: 1,
                added = added(col(r, "added")) ?: System.currentTimeMillis(),
                fiction = when (col(r, "fiction").lowercase()) { "yes" -> true; "no" -> false; else -> null },
                genre = col(r, "genre").lowercase().takeIf { it in Shelf.genres || it == Shelf.FICTION } ?: "",
            )
        }.filter { it.title.isNotEmpty() || it.isbn.isNotEmpty() || it.lccn.isNotEmpty() }
    }

    /**
     * Whether a book read from a file, [row], is [have], already in the catalog: by ISBN when
     * it has one, else by LCCN, else by title and author. Two books still waiting for their
     * lookup have no title, so they are never the same by that alone.
     */
    fun alreadyHere(have: Book, row: Book): Boolean = when {
        row.isbn.isNotEmpty() -> have.isbn == row.isbn
        row.lccn.isNotEmpty() -> have.lccn == row.lccn
        else -> row.title.isNotEmpty() && have.title == row.title && have.author == row.author
    }
}
