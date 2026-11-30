package com.wanderwildwood.shoka

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Every file below is invented: the people are Ada Whitlock and Tomas Reyes, the books are made up or old. */
class LibraryImportTest {
    private val now = 1_761_955_200_000L

    private fun utc(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun read(text: String) = LibraryImport.read(text, now)

    private val libraryThingTsv = listOf(
        "Book Id\tTitle\tPrimary Author\tPublication\tDate\tReview\tRating\tLCCN\tTags\tLC Classification\tISBN\tISBNs\tDewey Decimal\tCopies\tEntry Date",
        "101\tThe Quiet Orchard\tWhitlock, Ada\tHarbor Press, 1998\t1998\t\"A \"\"fine\"\" book\nsecond line\"\t4\t\tgarden\tPR6073 .H5 Q54\t[0140449132]\t[0140449132], [9780140449136]\t823.914\t2\t2013-04-19",
        "102\tNotes on Rivers\tReyes, Tomas\t\t2019-03-01\t\t\t2019012345\t\t\t[0553210106]\t\t551.48\t\t2014-1-5",
        "103\t\t\t\t\t\t\t\t\t\t\t\t\t\t",
        "",
        "104\tField Lanterns\tAda Whitlock",
    ).joinToString("\n")

    private val libraryThingJson = """
        {"1002":{"title":"Notes on Rivers","authors":[{"lf":"Reyes, Tomas","fl":"Tomas Reyes"}],"isbn":["0553210106"],"date":"2019-03-01"},
         "1001":{"title":"The Quiet Orchard","primaryauthor":"Whitlock, Ada","authors":[{"lf":"Whitlock, Ada","fl":"Ada Whitlock","role":""}],
           "isbn":{"0":"0140449132","2":"9780140449136"},"originalisbn":"0140449132","publication":"Harbor Press, 1998","date":"1998",
           "lcc":{"code":"PR6073 .H5 Q54"},"ddc":{"code":["823.914"]},"tags":["garden"],"rating":4,"entrydate":"2013-04-19","copies":"2"},
         "1003":"junk",
         "1004":{"tags":["x"]}}
    """.trimIndent()

    private val goodreads = listOf(
        "Book Id,Title,Author,Author l-f,Additional Authors,ISBN,ISBN13,My Rating,Average Rating,Publisher,Binding,Number of Pages,Year Published,Original Publication Year,Date Read,Date Added,Bookshelves,Bookshelves with positions,Exclusive Shelf,My Review",
        "11,The Quiet Orchard,Ada Whitlock,\"Whitlock, Ada\",Tomas Reyes,=\"0140449132\",=\"9780140449136\",4,3.9,Harbor Press,Paperback,320,1998,1990,2020/05/01,2020/03/15,fiction,fiction (#1),read,\"Loved it.",
        "Twice.\"",
        "12,\"Rivers, Notes\",Tomas Reyes,\"Reyes, Tomas\",,=\"\",=\"\",0,3.1,,,,,2019,,2021/01/02,,,to-read,",
    ).joinToString("\n")

    private val storyGraph = listOf(
        "Title,Authors,ISBN/UID,Format,Read Status,Date Added,Last Date Read,Star Rating,Review,Tags",
        "The Quiet Orchard,Ada Whitlock,9780140449136,paperback,read,2021/04/12,2021/05/01,4.5,,garden",
        "Notes on Rivers,Tomas Reyes,B00ABCDEFG,digital,to-read,2021/04/13,,,,",
        "Field Lanterns,\"Ada Whitlock, Tomas Reyes\",,paperback,read,2021/04/14,,,,",
    ).joinToString("\n")

    // ---- text ----

    @Test fun `utf-8 with a mark, utf-16 with either mark, utf-16 with none, and an older single-byte file all decode`() {
        val text = "Title\tAuthor\nCafé Society\tAda Whitlock\n"
        assertEquals(text, LibraryImport.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray(Charsets.UTF_8)))
        assertEquals(text, LibraryImport.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, LibraryImport.decode(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)))
        assertEquals(text, LibraryImport.decode(text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, LibraryImport.decode(text.toByteArray(Charsets.UTF_16BE)))
        assertEquals(text, LibraryImport.decode(text.toByteArray(Charsets.UTF_8)))
        // 0xE9 alone is not UTF-8: Windows-1252, as an older spreadsheet saves it.
        assertEquals(text, LibraryImport.decode(text.toByteArray(Charsets.ISO_8859_1)))
    }

    @Test fun `stray marks in front of the header do not hide it`() {
        val csv = "Title,Author\nThe Odyssey,Homer\n"
        assertEquals("The Odyssey", read("\uFEFF\uFEFF$csv").books.single().title)
        assertEquals(LibraryFormat.GENERIC_TABLE, read("\uFEFF" + csv).format)
        assertEquals("The Odyssey", LibraryImport.read(LibraryImport.decode(("\uFEFF" + csv).toByteArray(Charsets.UTF_8))).books.single().title)
    }

    // ---- the cell reader ----

    @Test fun `quoted cells keep their line breaks and doubled quotes, and a quote inside a cell is text`() {
        val rows = Csv.parse("a,\"b \"\"q\"\"\nline\",c\r\nx,5\" tall,y\n")
        assertEquals(listOf(listOf("a", "b \"q\"\nline", "c"), listOf("x", "5\" tall", "y")), rows)
        assertEquals(listOf(listOf("a", "x\ty"), listOf("1", "2")), Csv.parse("a\t\"x\ty\"\n1\t2\n", '\t'))
        // A quote that never closes is not fatal, and is said so.
        assertEquals(1, Csv.parse("a,\"b\nc").size)
        assertTrue(Csv.parseChecked("a,\"b\nc").second)
        assertFalse(Csv.parseChecked("a,\"b\"\nc").second)
        assertEquals(listOf(listOf("a", "\"b"), listOf("c")), Csv.parse("a,\"b\nc", quotes = false))
    }

    @Test fun `a tab-delimited file written with no quoting loses no rows to a cell that starts with a quote`() {
        val head = "Title\tPrimary Author\tReview\n"
        // The quote is closed by one further down: the rows between would be taken into the review.
        val closed = head + "Field Lanterns\tWhitlock, Ada\t\"Slow start, but worth it\n" +
            "Notes on Rivers\tReyes, Tomas\t\n" +
            "The Quiet Orchard\tWhitlock, Ada\tsaid \"fine\"\n"
        assertEquals(listOf("Field Lanterns", "Notes on Rivers", "The Quiet Orchard"), read(closed).books.map { it.title })
        // Never closed at all.
        val open = head + "\"Hello\tReyes, Tomas\t\nNotes on Rivers\tReyes, Tomas\t\n"
        val f = read(open)
        assertEquals(listOf("\"Hello", "Notes on Rivers"), f.books.map { it.title })
        assertTrue(f.skipped.isEmpty())
    }

    @Test fun `a comma file that stops inside a quoted cell says the rows after it were not read`() {
        val f = read("Title,Author,Review\nField Lanterns,Ada Whitlock,\"Slow start\nNotes on Rivers,Tomas Reyes,\n")
        assertEquals(listOf("Field Lanterns"), f.books.map { it.title })
        assertEquals(listOf(Skipped(2, SkipReason.CUT_SHORT)), f.skipped)
    }

    @Test fun `the delimiter comes from the header row, not the file's name`() {
        assertEquals('\t', LibraryImport.delimiterOf("Book Id\tTitle\tAuthor (Last, First)\n"))
        assertEquals(',', LibraryImport.delimiterOf("\"Title\",\"Author\"\n"))
        assertEquals(',', LibraryImport.delimiterOf("\"Title; one\",\"Author\"\n"))
        assertEquals(';', LibraryImport.delimiterOf("Title;Author;ISBN\n"))
        assertEquals(',', LibraryImport.delimiterOf("\n\nTitle,Author\n"))
    }

    // ---- ISBN and dates ----

    @Test fun `isbns written as formulas or in brackets are found, and a 10 and a 13 are the same book`() {
        assertEquals(listOf("0140449132"), LibraryImport.isbnTokens("=\"0140449132\""))
        assertEquals(listOf("0140449132", "9780140449136"), LibraryImport.isbnTokens("[0140449132], [9780140449136]"))
        assertEquals(emptyList<String>(), LibraryImport.isbnTokens("=\"\""))
        assertEquals("9780140449136", Isbn.normalize("0140449132"))
        assertEquals("9780140449136", Isbn.normalize("978-0-14-044913-6"))
        assertNull(Isbn.normalize("0140449133"))
    }

    @Test fun `dates and years from the different sites`() {
        assertEquals(utc(2013, 4, 19), LibraryImport.addedOf("2013-04-19"))
        assertEquals(utc(2020, 3, 15), LibraryImport.addedOf("2020/03/15"))
        assertEquals(utc(2014, 1, 5), LibraryImport.addedOf("2014-1-5"))
        assertEquals(utc(2013, 4, 19), LibraryImport.addedOf("2013-04-19 10:22:00"))
        assertEquals(now, LibraryImport.addedOf("2025-11-01T00:00:00Z"))
        assertNull(LibraryImport.addedOf("last spring"))
        assertEquals("1998", LibraryImport.yearOf("Harbor Press, 1998 (1990)"))
        assertEquals("2003", LibraryImport.yearOf("05/01/2003"))
        assertNull(LibraryImport.yearOf("no year"))
    }

    // ---- the formats ----

    @Test fun `LibraryThing tab-delimited`() {
        val f = read(libraryThingTsv)
        assertEquals(LibraryFormat.LIBRARYTHING_TABLE, f.format)
        assertEquals(3, f.books.size)
        val a = f.books[0]
        assertEquals("The Quiet Orchard", a.title)
        assertEquals("Whitlock, Ada", a.author)
        assertEquals("9780140449136", a.isbn)
        assertEquals("1998", a.year)
        assertEquals("PR6073 .H5 Q54", a.lc)
        assertEquals("823.914", a.ddc)
        assertEquals(2, a.copies)
        assertEquals(utc(2013, 4, 19), a.added)
        assertEquals(Source.IMPORTED, a.source)
        assertEquals(Status.FOUND, a.status)
        val b = f.books[1]
        assertEquals("9780553210101", b.isbn)
        assertEquals("2019012345", b.lccn)
        assertEquals("2019", b.year)
        assertEquals(utc(2014, 1, 5), b.added)
        // A short row is read as far as it goes; an empty record is left out and said so, a blank line is not.
        assertEquals("Field Lanterns", f.books[2].title)
        assertEquals(listOf(Skipped(4, SkipReason.NO_TITLE)), f.skipped)
    }

    @Test fun `the same LibraryThing file as UTF-16 reads the same`() {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + libraryThingTsv.toByteArray(Charsets.UTF_16LE)
        assertEquals(read(libraryThingTsv), LibraryImport.read(LibraryImport.decode(bytes), now))
    }

    @Test fun `LibraryThing csv is read by the same header names`() {
        val csv = "\"Book Id\",\"Title\",\"Primary Author\",\"Date\",\"ISBN\",\"Dewey Decimal\"\n" +
            "\"1\",\"The Quiet Orchard, revised\",\"Whitlock, Ada\",\"1998\",\"[0140449132]\",\"[823.914]\"\n"
        val f = read(csv)
        assertEquals(LibraryFormat.LIBRARYTHING_TABLE, f.format)
        assertEquals("The Quiet Orchard, revised", f.books.single().title)
        assertEquals("823.914", f.books.single().ddc)
    }

    @Test fun `LibraryThing json, with its isbn as an object and its numbers in code lists`() {
        val f = read(libraryThingJson)
        assertEquals(LibraryFormat.LIBRARYTHING_JSON, f.format)
        // In book id order, whatever order the file has them.
        assertEquals(listOf("The Quiet Orchard", "Notes on Rivers"), f.books.map { it.title })
        val a = f.books[0]
        assertEquals("Whitlock, Ada", a.author)
        assertEquals("9780140449136", a.isbn)
        assertEquals("1998", a.year)
        assertEquals("PR6073 .H5 Q54", a.lc)
        assertEquals("823.914", a.ddc)
        assertEquals(2, a.copies)
        assertEquals(utc(2013, 4, 19), a.added)
        val b = f.books[1]
        assertEquals("Reyes, Tomas", b.author)
        assertEquals("9780553210101", b.isbn)
        assertEquals("2019", b.year)
        assertEquals(now, b.added)
        assertEquals(listOf(Skipped(3, SkipReason.NOT_A_BOOK), Skipped(4, SkipReason.NO_TITLE)), f.skipped)
    }

    @Test fun `Goodreads csv, with isbns written as formulas and a review that runs over two lines`() {
        val f = read(goodreads)
        assertEquals(LibraryFormat.GOODREADS, f.format)
        assertEquals(2, f.books.size)
        assertTrue(f.skipped.isEmpty())
        val a = f.books[0]
        assertEquals("The Quiet Orchard", a.title)
        assertEquals("Ada Whitlock", a.author)
        assertEquals("9780140449136", a.isbn)
        assertEquals("1998", a.year)
        assertEquals(utc(2020, 3, 15), a.added)
        val b = f.books[1]
        assertEquals("Rivers, Notes", b.title)
        assertEquals("", b.isbn)
        // No edition year: the year the book first came out.
        assertEquals("2019", b.year)
        assertEquals(utc(2021, 1, 2), b.added)
    }

    @Test fun `StoryGraph csv, where a number that is not an isbn is not taken for one`() {
        val f = read(storyGraph)
        assertEquals(LibraryFormat.STORYGRAPH, f.format)
        assertEquals(listOf("9780140449136", "", ""), f.books.map { it.isbn })
        // Two authors in the cell: the first one, so the book is not shelved as "Last, First".
        assertEquals(listOf("Ada Whitlock", "Tomas Reyes", "Ada Whitlock"), f.books.map { it.author })
        val mine = Book(id = 1, title = "Field Lanterns", author = "Ada Whitlock")
        assertEquals(2, LibraryImport.plan(listOf(mine), f.books).adding.size)
        assertEquals(utc(2021, 4, 12), f.books[0].added)
    }

    @Test fun `a generic file is matched by forgiving header names, whatever its delimiter`() {
        val csv = "Book Title;Authors;ISBN-13;Publisher;Year;DDC;LCC;LCCN;Tags;Notes\n" +
            "The Quiet Orchard;Ada Whitlock;978-0-14-044913-6;Harbor Press;1998;813/.54;PR6073 .H5;;garden;kept\n" +
            "Notes on Rivers;Tomas Reyes;;;;;;2019012345;;\n" +
            ";;;Harbor Press;;;;;;\n"
        val f = read(csv)
        assertEquals(LibraryFormat.GENERIC_TABLE, f.format)
        assertEquals(2, f.books.size)
        assertEquals("813.54", f.books[0].ddc)
        assertEquals("PR6073 .H5", f.books[0].lc)
        assertEquals("9780140449136", f.books[0].isbn)
        assertEquals("2019012345", f.books[1].lccn)
        assertEquals(listOf(Skipped(4, SkipReason.NO_TITLE)), f.skipped)
    }

    @Test fun `a file that is not a library is said so, and an empty one is not an error`() {
        assertEquals(LibraryFormat.UNKNOWN, read("hello world\nfoo bar\n").format)
        assertEquals(LibraryFormat.UNKNOWN, read("{\"a\": 1}").format)
        assertEquals(LibraryFormat.UNKNOWN, read("{not json").format)
        assertTrue(read("").books.isEmpty())
        assertTrue(read("Title,Author\n").books.isEmpty())
    }

    @Test fun `a title with no number still gets a place, and a number with no title waits for its lookup`() {
        val f = read("Title,ISBN\nField Lanterns,\n,9780140449136\n")
        assertEquals(listOf(Status.FOUND, Status.LOOKING), f.books.map { it.status })
    }

    @Test fun `seven hundred rows read in one pass`() {
        val csv = buildString {
            appendLine("Title,Author,Year")
            for (i in 1..700) appendLine("\"Book $i, vol. $i\",Ada Whitlock,${1900 + i % 100}")
        }
        val f = read(csv)
        assertEquals(700, f.books.size)
        assertTrue(f.skipped.isEmpty())
        val p = LibraryImport.plan(f.books.take(100), f.books)
        assertEquals(600, p.adding.size)
        assertEquals(100, p.already)
    }

    // ---- what is already here ----

    private fun have(vararg b: Book) = b.toList()

    @Test fun `an isbn-10 and an isbn-13 are the same book, and an existing book is never changed`() {
        val mine = Book(id = 1, isbn = "9780140449136", title = "My copy, annotated", author = "Ada Whitlock", ddc = "800", copies = 3)
        val before = mine.copy()
        val p = LibraryImport.plan(have(mine), read("Title,ISBN\nThe Quiet Orchard,0140449132\n").books)
        assertTrue(p.adding.isEmpty())
        assertEquals(1, p.already)
        assertEquals(before, mine)
    }

    @Test fun `two editions with different isbns are two books`() {
        val mine = Book(id = 1, isbn = "9780140449136", title = "The Quiet Orchard", author = "Ada Whitlock")
        val p = LibraryImport.plan(have(mine), read("Title,Author,ISBN\nThe Quiet Orchard,Ada Whitlock,9780553210101\n").books)
        assertEquals(1, p.adding.size)
    }

    @Test fun `a book is matched by its lccn, and by title and author however the author is written`() {
        val a = Book(id = 1, lccn = "2019012345", status = Status.LOOKING)
        val b = Book(id = 2, title = "Notes on Rivers", author = "Tomas Reyes")
        val deleted = Book(id = 3, title = "Field Lanterns", author = "Ada Whitlock", deleted = true)
        val rows = read(
            "Title,Author,LCCN\n" +
                ",,2019012345\n" +
                "notes on rivers!,\"Reyes, Tomas\",\n" +
                "Field Lanterns,Ada Whitlock,\n" +
                "Another Book,Ada Whitlock,\n",
        ).books
        val p = LibraryImport.plan(have(a, b, deleted), rows)
        assertEquals(2, p.already)
        // A book deleted here is not "here": the file may bring it back.
        assertEquals(listOf("Field Lanterns", "Another Book"), p.adding.map { it.title })
    }

    @Test fun `a book twice in the file is added once, and a missing author does not match another author's book`() {
        val rows = read("Title,Author\nField Lanterns,Ada Whitlock\nField Lanterns,Ada Whitlock\nField Lanterns,Tomas Reyes\n").books
        val p = LibraryImport.plan(emptyList(), rows)
        assertEquals(2, p.adding.size)
        assertEquals(1, p.already)
    }

    @Test fun `books with no title are never the same by that alone`() {
        val p = LibraryImport.plan(have(Book(id = 1, lccn = "2019012345")), read("Title,LCCN\n,2020054321\n").books)
        assertEquals(1, p.adding.size)
    }

    // ---- this app's own files ----

    private val day = 1_761_955_200_000L

    private val shelf = listOf(
        Book(id = 1, isbn = "9780140449136", title = "The Quiet Orchard", author = "Whitlock, Ada", year = "1998", lc = "PR6073 .H5 Q54",
            ddc = "823.914", source = "Library of Congress", status = Status.FOUND, copies = 2, added = day, modified = day,
            fiction = true, genre = "crime"),
        Book(id = 2, isbn = "9780553210101", title = "Notes on Rivers", author = "Reyes, Tomas", ddc = "551.48", status = Status.FOUND, added = day + 1000),
        Book(id = 3, title = "Field Lanterns", author = "Ada Whitlock", ddc = "813.54 W58", source = "by hand", status = Status.FOUND, added = day),
        Book(id = 4, lccn = "2019012345", status = Status.LOOKING, added = day),
        Book(id = 5, isbn = "9780486273457", status = Status.LOOKING, added = day),
        Book(id = 6, isbn = "9780192833938", title = "=SUM(A1)", author = "+Tomas \"T\" Reyes", added = day, status = Status.FOUND),
        Book(id = 7, title = "Line one\nline two, with comma", author = "Ada Whitlock", added = day, status = Status.FOUND),
        Book(id = 8, title = "Gone", author = "Nobody", deleted = true),
        Book(id = 9, title = "!!!", author = "Tomas Reyes", added = day, status = Status.FOUND),
    )

    private fun placed() = Shelf.order(shelf, CallNumber.System.DEWEY)

    private fun exported(f: ExportFormat) = LibraryExport.write(f, placed(), CallNumber.System.DEWEY, now = now)

    private fun readBack(f: ExportFormat) = LibraryImport.read(LibraryImport.decode(exported(f).toByteArray(Charsets.UTF_8)), now)

    @Test fun `an export read back adds nothing and changes nothing, in every format`() {
        val before = shelf.map { it.copy() }
        for (f in ExportFormat.entries) {
            val file = readBack(f)
            val p = LibraryImport.plan(shelf, file.books)
            assertTrue("$f added ${p.adding.map { it.title }}", p.adding.isEmpty())
            assertEquals("$f", file.books.size, p.already)
            // Goodreads has no column for an LCCN: a book known by that alone cannot be written there.
            val lost = if (f == ExportFormat.GOODREADS) 1 else 0
            assertEquals("$f", 8 - lost, file.books.size)
            assertEquals("$f", lost, file.skipped.size)
        }
        assertEquals(before, shelf)
    }

    @Test fun `each export is read as the format it was written in`() {
        assertEquals(LibraryFormat.SHELF_CSV, readBack(ExportFormat.SPREADSHEET).format)
        assertEquals(LibraryFormat.GOODREADS, readBack(ExportFormat.GOODREADS).format)
        assertEquals(LibraryFormat.LIBRARYTHING_TABLE, readBack(ExportFormat.LIBRARYTHING).format)
        assertEquals(LibraryFormat.SHELF_JSON, readBack(ExportFormat.JSON).format)
    }

    @Test fun `a backup brought into an empty library keeps every field`() {
        val file = readBack(ExportFormat.JSON)
        val order = compareBy<Book>({ it.isbn }, { it.lccn }, { it.title })
        val got = LibraryImport.plan(emptyList(), file.books).adding.sortedWith(order)
        val want = shelf.filterNot { it.deleted }.map { it.copy(id = 0) }.sortedWith(order)
        assertEquals(want, got)
    }

    @Test fun `a spreadsheet brought into an empty library keeps status, source, fiction and genre`() {
        val got = LibraryImport.plan(emptyList(), readBack(ExportFormat.SPREADSHEET).books).adding
        val a = got.first { it.isbn == "9780140449136" }
        assertEquals(Status.FOUND, a.status)
        assertEquals("Library of Congress", a.source)
        assertEquals(true, a.fiction)
        assertEquals("crime", a.genre)
        assertEquals(day, a.added)
        assertEquals(Status.LOOKING, got.first { it.lccn == "2019012345" }.status)
        assertEquals("=SUM(A1)", got.first { it.isbn == "9780192833938" }.title)
        // A call number typed by hand comes back whole, work mark and all.
        assertEquals("813.54 W58", got.first { it.title == "Field Lanterns" }.ddc)
    }

    @Test fun `a spreadsheet keeping only some of this app's columns still has its fiction and genre read`() {
        val f = read("title,author,dewey,fiction,genre\nField Lanterns,Ada Whitlock,,yes,crime\n")
        assertEquals(LibraryFormat.SHELF_CSV, f.format)
        assertEquals(true, f.books.single().fiction)
        assertEquals("crime", f.books.single().genre)
    }

    @Test fun `a backup with a genre this app does not have loses it, and no genre is written as a formula`() {
        val backup = "{\"books\":[{\"title\":\"Field Lanterns\",\"author\":\"Ada Whitlock\",\"fiction\":true,\"genre\":\"=HYPERLINK(1)\"}]}"
        assertEquals("", read(backup).books.single().genre)
        val odd = Book(id = 1, title = "Field Lanterns", author = "Ada Whitlock", fiction = true, genre = "=HYPERLINK(1)")
        val text = LibraryExport.write(ExportFormat.GOODREADS, Shelf.order(listOf(odd), CallNumber.System.DEWEY), CallNumber.System.DEWEY, now = now)
        assertTrue(Csv.parse(text).flatten().contains("'=HYPERLINK(1)"))
    }

    @Test fun `a title that would run as a formula is written as text in every table, and comes back as it was`() {
        for (f in listOf(ExportFormat.SPREADSHEET, ExportFormat.GOODREADS, ExportFormat.LIBRARYTHING)) {
            val text = exported(f)
            val d = LibraryImport.delimiterOf(text)
            val cells = Csv.parse(text, d).flatten()
            assertTrue("$f", cells.none { it.isNotEmpty() && it[0] in "+-@\t\r" })
            // The only cell that starts with = is Goodreads' own ISBN form, and it holds digits only.
            assertTrue("$f", cells.filter { it.startsWith("=") }.all { Regex("""="[0-9X]*"""").matches(it) })
            assertTrue("$f", cells.contains("'=SUM(A1)"))
            assertEquals("$f", "=SUM(A1)", readBack(f).books.first { it.isbn == "9780192833938" }.title)
            assertEquals("$f", "+Tomas \"T\" Reyes", readBack(f).books.first { it.isbn == "9780192833938" }.author)
        }
    }

    @Test fun `every row of each table has as many cells as its header, even with a line break in a title`() {
        for (f in listOf(ExportFormat.SPREADSHEET, ExportFormat.GOODREADS, ExportFormat.LIBRARYTHING)) {
            val text = exported(f)
            val rows = Csv.parse(text, LibraryImport.delimiterOf(text))
            assertEquals("$f", 9, rows.size)
            assertTrue("$f", rows.all { it.size == rows[0].size })
        }
    }

    @Test fun `the Goodreads file uses Goodreads names and the LibraryThing file uses LibraryThing names`() {
        val g = Csv.parse(exported(ExportFormat.GOODREADS))
        val head = g[0]
        val row = g.first { it[head.indexOf("Title")] == "The Quiet Orchard" }
        assertEquals("=\"0140449132\"", row[head.indexOf("ISBN")])
        assertEquals("=\"9780140449136\"", row[head.indexOf("ISBN13")])
        assertEquals("1998", row[head.indexOf("Year Published")])
        assertEquals("2025/11/01", row[head.indexOf("Date Added")])
        val t = Csv.parse(exported(ExportFormat.LIBRARYTHING), '\t')
        val th = t[0]
        val tr = t.first { it[th.indexOf("Title")] == "The Quiet Orchard" }
        assertEquals("[0140449132]", tr[th.indexOf("ISBN")])
        assertEquals("[0140449132], [9780140449136]", tr[th.indexOf("ISBNs")])
        assertEquals("823.914", tr[th.indexOf("Dewey Decimal")])
        assertEquals("PR6073 .H5 Q54", tr[th.indexOf("LC Classification")])
        assertEquals("2025-11-01", tr[th.indexOf("Entry Date")])
    }

    @Test fun `the backup is plain json with the books under one key`() {
        val o = org.json.JSONObject(exported(ExportFormat.JSON))
        assertEquals("shelf", o.getString("app"))
        assertEquals(8, o.getJSONArray("books").length())
        assertFalse(exported(ExportFormat.JSON).contains("Gone"))
    }

    @Test fun `a file from an older version of the spreadsheet still reads`() {
        val old = "position,section,lc,dewey,title,author,year,isbn,lccn,copies,source,fiction,genre\n" +
            "1,,,823.914,The Quiet Orchard,Ada Whitlock,1998,9780140449136,,1,by hand,,\n"
        val f = read(old)
        assertEquals(LibraryFormat.SHELF_CSV, f.format)
        assertEquals("by hand", f.books.single().source)
        assertEquals(Status.FOUND, f.books.single().status)
    }
}
