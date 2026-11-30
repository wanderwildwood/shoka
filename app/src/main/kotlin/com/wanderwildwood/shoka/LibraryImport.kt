package com.wanderwildwood.shoka

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Which kind of saved library a file turned out to be, found from what is in it. */
enum class LibraryFormat {
    /** This app's own spreadsheet (see [Csv]). */
    SHELF_CSV,
    /** This app's own backup: the full records. */
    SHELF_JSON,
    LIBRARYTHING_JSON,
    /** LibraryThing's tab-delimited or CSV export. */
    LIBRARYTHING_TABLE,
    GOODREADS,
    STORYGRAPH,
    /** Any delimited file with a header row that names a title or an ISBN. */
    GENERIC_TABLE,
    UNKNOWN,
}

enum class SkipReason {
    NO_TITLE,
    NOT_A_BOOK,
    /** The file ran out inside a quoted cell that began on this row, so the rows after it were not read. */
    CUT_SHORT,
}

/** A row left out of an import. [row] counts records from 1; in a table the header is row 1. */
data class Skipped(val row: Int, val reason: SkipReason)

/** What a file holds: its books (ids not yet given), and the rows that could not be read. */
data class ReadFile(val format: LibraryFormat, val books: List<Book>, val skipped: List<Skipped>)

/** What to add from a file, and how many of its books the catalog had already. */
data class ImportPlan(val adding: List<Book>, val already: Int)

/**
 * Library files from other places: LibraryThing (JSON, tab-delimited, CSV), Goodreads and StoryGraph
 * CSV, this app's own exports, and any CSV or TSV with a header row. Format, text encoding and
 * delimiter are found from the content, never from the file's name. Nothing here touches the
 * network or Android, so a file of thousands of rows is read in one pass off the main thread.
 */
object LibraryImport {

    // Header names, as [norm] writes them: lower case, letters and digits only. First match wins.
    private val TITLE = listOf("title", "booktitle", "name")
    private val AUTHOR = listOf("primaryauthor", "author", "authors", "creator")
    private val ISBN = listOf("isbn13", "isbn", "isbnuid", "isbns", "isbn10", "originalisbn", "ean")
    private val YEAR = listOf("yearpublished", "year", "publicationyear", "date", "publicationdate", "publication", "originalpublicationyear")
    private val DDC = listOf("deweydecimal", "dewey", "ddc", "deweynumber", "deweyclass")
    private val LCC = listOf("lcclassification", "lcc", "lccallnumber", "lcclass", "lc")
    private val LCCN = listOf("lccn")
    private val COPIES = listOf("copies", "ownedcopies")
    private val ADDED = listOf("entrydate", "dateadded", "added", "acquired")

    private val yearIn = Regex("""\b(1\d{3}|20\d{2})\b""")
    private val notIsbnChar = Regex("""[^0-9Xx-]+""")
    private val ddcSplit = Regex("""[\s;,\[\]]+""")
    private val lcSplit = Regex("""[;,\[\]]""")
    private val blanks = Regex("""\s+""")

    /** Header text as it is compared: no case, no spaces or marks, no stray byte-order mark. */
    internal fun norm(header: String): String = header.filter { it.isLetterOrDigit() }.lowercase()

    // ---- text ----

    /**
     * The text of a file's [bytes]: UTF-16 (with or without its mark, as Excel and LibraryThing
     * write "Unicode text"), UTF-8 with or without a mark, else Windows-1252 for an older file. A
     * mark left at the front is dropped.
     */
    fun decode(bytes: ByteArray): String {
        fun starts(vararg b: Int) = bytes.size >= b.size && b.indices.all { (bytes[it].toInt() and 0xFF) == b[it] }
        val text = when {
            starts(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            starts(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            starts(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            else -> {
                val wide = utf16WithoutMark(bytes)
                if (wide != null) String(bytes, wide)
                else strictUtf8(bytes) ?: String(bytes, Charset.forName("windows-1252"))
            }
        }
        return text.trimStart('\uFEFF')
    }

    /** UTF-16 text with no mark has a zero in every other byte (Latin letters), on the high side. */
    private fun utf16WithoutMark(b: ByteArray): Charset? {
        val pairs = minOf(b.size, 400) / 2
        if (pairs < 2) return null
        var even = 0
        var odd = 0
        for (i in 0 until pairs) {
            if (b[2 * i].toInt() == 0) even++
            if (b[2 * i + 1].toInt() == 0) odd++
        }
        return when {
            odd * 3 > pairs && even * 10 < pairs -> Charsets.UTF_16LE
            even * 3 > pairs && odd * 10 < pairs -> Charsets.UTF_16BE
            else -> null
        }
    }

    private fun strictUtf8(b: ByteArray): String? = runCatching {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(b)).toString()
    }.getOrNull()

    // ---- reading ----

    /** The books in [text] and the rows left out. [now] stands in for a missing date added. */
    fun read(text: String, now: Long = System.currentTimeMillis()): ReadFile {
        if (text.isBlank()) return ReadFile(LibraryFormat.GENERIC_TABLE, emptyList(), emptyList())
        val head = text.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (head.startsWith("{") || head.startsWith("[")) {
            val v = try { JSONTokener(head).nextValue() } catch (e: JSONException) { null }
            if (v != null && (v is JSONObject || v is JSONArray)) return readJson(v, now)
        }
        return readTable(text.trimStart('\uFEFF'), now)
    }

    /** Which of tab, comma or semicolon separates the header row's cells (quoted ones not counted). */
    internal fun delimiterOf(text: String): Char {
        val line = text.lineSequence().firstOrNull { it.isNotBlank() } ?: return ','
        var tabs = 0
        var commas = 0
        var semis = 0
        var inQuotes = false
        for (c in line) {
            when {
                c == '"' -> inQuotes = !inQuotes
                inQuotes -> {}
                c == '\t' -> tabs++
                c == ',' -> commas++
                c == ';' -> semis++
            }
        }
        return when {
            tabs > 0 && tabs >= commas && tabs >= semis -> '\t'
            commas > 0 && commas >= semis -> ','
            semis > 0 -> ';'
            else -> ','
        }
    }

    /** The kind of table whose header row has these [names] (see [norm]). */
    internal fun tableFormat(names: Set<String>): LibraryFormat = when {
        // This app's columns, or a spreadsheet keeping some of them: what they say is kept as written.
        "dewey" in names && ("position" in names || "fiction" in names || "source" in names || "status" in names) ->
            LibraryFormat.SHELF_CSV
        "exclusiveshelf" in names || "additionalauthors" in names || ("isbn13" in names && "myrating" in names) -> LibraryFormat.GOODREADS
        "primaryauthor" in names ||
            ("bookid" in names && ("collections" in names || "deweydecimal" in names || "lcclassification" in names)) -> LibraryFormat.LIBRARYTHING_TABLE
        "isbnuid" in names || "readstatus" in names || "starrating" in names -> LibraryFormat.STORYGRAPH
        TITLE.any { it in names } || ISBN.any { it in names } -> LibraryFormat.GENERIC_TABLE
        else -> LibraryFormat.UNKNOWN
    }

    private fun readTable(text: String, now: Long): ReadFile {
        val delimiter = delimiterOf(text)
        var (rows, open) = Csv.parseChecked(text, delimiter)
        // A tab-delimited file may be written with no quoting, and then a cell that starts with a
        // quote would take the rows after it, up to the next quote, into itself. A cell left
        // open at the end, or one holding both a line break and a tab, is that: read every quote as text.
        if (delimiter == '\t' && (open || rows.any { r -> r.any { '\n' in it && '\t' in it } })) {
            rows = Csv.parse(text, delimiter, quotes = false)
            open = false
        }
        val start = rows.indexOfFirst { r -> r.any { it.isNotBlank() } }
        if (start < 0) return ReadFile(LibraryFormat.GENERIC_TABLE, emptyList(), emptyList())
        val header = rows[start].map { norm(it) }
        val format = tableFormat(header.toSet())
        if (format == LibraryFormat.UNKNOWN) return ReadFile(format, emptyList(), emptyList())
        val column = HashMap<String, Int>()
        header.forEachIndexed { i, h -> if (h.isNotEmpty() && !column.containsKey(h)) column[h] = i }
        val books = ArrayList<Book>()
        val skipped = ArrayList<Skipped>()
        for (i in start + 1 until rows.size) {
            val r = rows[i]
            if (r.all { it.isBlank() }) continue
            val cell = { name: String ->
                val v = column[name]?.let { r.getOrNull(it) }.orEmpty()
                // StoryGraph lists every author as "First Last, First Last": the first is the one shelved by.
                if (format == LibraryFormat.STORYGRAPH && name == "authors") v.substringBefore(',') else v
            }
            val b = fromCells(cell, own = format == LibraryFormat.SHELF_CSV, unquote = true, now = now)
            if (b == null) skipped.add(Skipped(i + 1, SkipReason.NO_TITLE)) else books.add(b)
        }
        if (open) skipped.add(Skipped(rows.size, SkipReason.CUT_SHORT))
        return ReadFile(format, books, skipped)
    }

    private fun readJson(v: Any, now: Long): ReadFile {
        val records: JSONArray? = when {
            v is JSONArray -> v
            v is JSONObject && v.opt("books") is JSONArray -> v.getJSONArray("books")
            else -> null
        }
        if (records != null) return readShelfJson(records)
        return readLibraryThingJson(v as JSONObject, now)
    }

    /** This app's backup: its records as they were saved. A book deleted when it was saved is not brought back. */
    private fun readShelfJson(a: JSONArray): ReadFile {
        val books = ArrayList<Book>()
        val skipped = ArrayList<Skipped>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i)
            if (o == null) { skipped.add(Skipped(i + 1, SkipReason.NOT_A_BOOK)); continue }
            if (o.optBoolean("deleted")) continue
            val b = runCatching {
                if (!o.has("id")) o.put("id", 0L)
                Book.fromJson(o)
            }.getOrNull()
            if (b == null) { skipped.add(Skipped(i + 1, SkipReason.NOT_A_BOOK)); continue }
            val isbn = Isbn.normalize(b.isbn) ?: ""
            if (b.title.isEmpty() && isbn.isEmpty() && b.lccn.isEmpty()) { skipped.add(Skipped(i + 1, SkipReason.NO_TITLE)); continue }
            val genre = if (b.genre in Shelf.genres || b.genre == Shelf.FICTION) b.genre else ""
            books.add(b.copy(id = 0, isbn = isbn, copies = maxOf(1, b.copies), deleted = false, genre = genre))
        }
        return ReadFile(LibraryFormat.SHELF_JSON, books, skipped)
    }

    /** LibraryThing's JSON export: an object of records, keyed by book id. */
    private fun readLibraryThingJson(o: JSONObject, now: Long): ReadFile {
        val keys = o.keys().asSequence().toList()
            .sortedWith(compareBy<String>({ it.toLongOrNull() ?: Long.MAX_VALUE }, { it }))
        val books = ArrayList<Book>()
        val skipped = ArrayList<Skipped>()
        var records = 0
        keys.forEachIndexed { n, k ->
            val rec = o.optJSONObject(k)
            if (rec == null) {
                skipped.add(Skipped(n + 1, SkipReason.NOT_A_BOOK))
            } else {
                records++
                val cells = cellsOf(rec)
                val b = fromCells({ name -> cells[name].orEmpty() }, own = false, unquote = false, now = now)
                if (b == null) skipped.add(Skipped(n + 1, SkipReason.NO_TITLE)) else books.add(b)
            }
        }
        if (keys.isNotEmpty() && records == 0) return ReadFile(LibraryFormat.UNKNOWN, emptyList(), emptyList())
        return ReadFile(LibraryFormat.LIBRARYTHING_JSON, books, skipped)
    }

    /** A JSON record as cells under [norm]ed names, so it is read by the same rules as a table row. */
    private fun cellsOf(o: JSONObject): Map<String, String> {
        val m = HashMap<String, String>()
        for (k in o.keys().asSequence().toList()) {
            val v = o.opt(k)
            val s = if (k.equals("authors", ignoreCase = true)) firstAuthor(v) else strings(v).joinToString(" ; ")
            if (!m.containsKey(norm(k))) m[norm(k)] = s
        }
        return m
    }

    /** LibraryThing's "authors" is a list of {lf, fl, role}; the first one's last-first name. */
    private fun firstAuthor(v: Any?): String {
        val first = if (v is JSONArray && v.length() > 0) v.opt(0) else v
        return when (first) {
            is JSONObject -> first.optString("lf").ifEmpty { first.optString("fl") }.ifEmpty { first.optString("name") }
            is String -> first
            else -> ""
        }
    }

    /** Every text in a JSON value: a string, a number, a list, or an object (its "code", else its values). */
    private fun strings(v: Any?): List<String> = when {
        v == null || v == JSONObject.NULL -> emptyList()
        v is String -> listOf(v)
        v is Number -> listOf(v.toString())
        v is JSONArray -> (0 until v.length()).flatMap { strings(v.opt(it)) }
        v is JSONObject ->
            if (v.has("code")) strings(v.opt("code"))
            else v.keys().asSequence().toList().sorted().flatMap { strings(v.opt(it)) }
        else -> emptyList()
    }

    // ---- one book ----

    /**
     * A book from the cells [cell] gives by [norm]ed header name, or null when it has no title,
     * ISBN or LCCN. [own]: this app's spreadsheet, whose status, source, fiction, genre and year are
     * kept as written. [unquote]: the cells come from a text file, where a leading quote was put in front of
     * a cell a spreadsheet would run as a formula ([Csv.safe]).
     */
    private fun fromCells(cell: (String) -> String, own: Boolean, unquote: Boolean, now: Long): Book? {
        fun text(name: String): String = cell(name).trim().let { if (unquote) Csv.unsafe(it) else it }
        fun first(names: List<String>): String = names.map { text(it) }.firstOrNull { it.isNotEmpty() } ?: ""

        val title = first(TITLE)
        val author = first(AUTHOR)
        val isbn = ISBN.asSequence().flatMap { isbnTokens(cell(it)).asSequence() }
            .mapNotNull { Isbn.normalize(it) }.firstOrNull() ?: ""
        val lccnText = first(LCCN)
        val lccn = Lccn.normalize(lccnText) ?: lccnText
        if (title.isEmpty() && isbn.isEmpty() && lccn.isEmpty()) return null

        val year = if (own) text("year") else YEAR.asSequence().mapNotNull { yearOf(cell(it)) }.firstOrNull() ?: ""
        // This app's own cells are whole call numbers ("813.54 W58"); another site's may list several.
        val ddc = if (own) CallNumber.cleanDdc(text("dewey")) else DDC.asSequence().flatMap { cell(it).split(ddcSplit).asSequence() }
            .map { CallNumber.cleanDdc(it) }.firstOrNull { it.isNotEmpty() } ?: ""
        val lc = if (own) CallNumber.cleanLc(text("lc")) else LCC.asSequence().flatMap { cell(it).split(lcSplit).asSequence() }
            .map { CallNumber.cleanLc(it) }.firstOrNull { it.isNotEmpty() } ?: ""
        val copies = first(COPIES).toIntOrNull()?.coerceAtLeast(1) ?: 1
        val added = addedOf(first(ADDED)) ?: now

        val status: Status
        val source: String
        val fiction: Boolean?
        val genre: String
        if (own) {
            status = Csv.status(cell("status")) ?: Status.FOUND
            source = text("source").ifEmpty { Source.IMPORTED }
            fiction = when (cell("fiction").trim().lowercase()) {
                "yes" -> true
                "no" -> false
                else -> null
            }
            val g = cell("genre").trim().lowercase()
            genre = if (g in Shelf.genres || g == Shelf.FICTION) g else ""
        } else {
            // A book with a number and no title is looked up; one with a title is as the file has it.
            status = if (title.isEmpty()) Status.LOOKING else Status.FOUND
            source = Source.IMPORTED
            fiction = null
            genre = ""
        }
        return Book(
            id = 0, isbn = isbn, lccn = lccn, title = title, author = author, year = year, lc = lc, ddc = ddc,
            source = source, status = status, copies = copies, added = added, fiction = fiction, genre = genre,
        )
    }

    /** The numbers in a cell: ="0140449132", [0140449132], "[a], [b]", 978-0-14-044913-6. */
    internal fun isbnTokens(cell: String): List<String> = cell.split(notIsbnChar).filter { it.isNotEmpty() }

    /** The first year (1000 to 2099) written in [s]: "2003", "2003-05-01", "Penguin, 2003 (1999)". */
    internal fun yearOf(s: String): String? = yearIn.find(s)?.groupValues?.get(1)

    /** A date added as this app writes it, or as a person or another site does: 2013-04-19, 2013/4/19. */
    internal fun addedOf(s: String): Long? {
        val t = s.trim()
        if (t.isEmpty()) return null
        Csv.added(t)?.let { return it }
        val day = t.substringBefore(' ').substringBefore('T').replace('/', '-')
        return runCatching {
            LocalDate.parse(day, DateTimeFormatter.ofPattern("yyyy-M-d")).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }.getOrNull()
    }

    // ---- what is already here ----

    /** A title and author as a person would call them the same: no case, marks or "Last, First" order. */
    internal fun keyOf(b: Book): String {
        // A title of marks alone ("!!!") is still a title.
        val title = words(b.title).ifEmpty { b.title.trim().lowercase() }
        if (title.isEmpty()) return ""
        val a = b.author.trim()
        val comma = a.indexOf(',')
        val firstLast = if (comma > 0) a.substring(comma + 1) + " " + a.substring(0, comma) else a
        return title + "\u0000" + words(firstLast)
    }

    private fun words(s: String): String =
        s.lowercase().map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(blanks, " ")

    /**
     * Which of [rows] to add to a catalog that has [have]. A book is here already when it has the same
     * ISBN (a 10 and a 13 are the same, both being kept as the 13); else, when either side has no ISBN,
     * the same LCCN, or the same title and author. Two editions with different ISBNs are two books.
     * A book that comes twice in the file is added once. Nothing in [have] is changed.
     */
    fun plan(have: List<Book>, rows: List<Book>): ImportPlan {
        val isbns = HashSet<String>()
        val lccns = HashSet<String>()
        val lccnsNoIsbn = HashSet<String>()
        val keys = HashSet<String>()
        val keysNoIsbn = HashSet<String>()
        fun learn(b: Book) {
            if (b.isbn.isNotEmpty()) isbns.add(b.isbn)
            if (b.lccn.isNotEmpty()) { lccns.add(b.lccn); if (b.isbn.isEmpty()) lccnsNoIsbn.add(b.lccn) }
            val k = keyOf(b)
            if (k.isNotEmpty()) { keys.add(k); if (b.isbn.isEmpty()) keysNoIsbn.add(k) }
        }
        have.filterNot { it.deleted }.forEach { learn(it) }
        val adding = ArrayList<Book>()
        var already = 0
        for (r in rows) {
            val k = keyOf(r)
            val here = if (r.isbn.isNotEmpty()) {
                r.isbn in isbns || (r.lccn.isNotEmpty() && r.lccn in lccnsNoIsbn) || (k.isNotEmpty() && k in keysNoIsbn)
            } else {
                (r.lccn.isNotEmpty() && r.lccn in lccns) || (k.isNotEmpty() && k in keys)
            }
            if (here) {
                already++
            } else {
                adding.add(r)
                learn(r)
            }
        }
        return ImportPlan(adding, already)
    }
}
