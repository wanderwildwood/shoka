# 書架 shoka — Shelf

A book catalog for the [Mudita Kompakt](https://mudita.com/products/kompakt/), made for
taking a whole house of books off the shelves and putting them back in order. Scan the
barcode on each book. Shelf finds the book's Dewey number and lists the whole collection in
the order it goes back on the shelf. It will install on any device with Android 11 or later,
Supernote's tablets among them; without a camera, books are added by number, by title search
or by hand.

| | |
|---|---|
| ![Scanning: the camera, the last book and its place, and other ways to add one](../screenshots/1-scan.png) | ![The collection in Dewey order](../screenshots/2-dewey.png) |
| ![The collection in Sections, fiction shelved by genre](../screenshots/3-sections.png) | ![A book's details, to correct](../screenshots/4-edit.png) |

## Cataloging

- **Scan** the barcode on the back cover. There are no modes: a new book goes into the
  catalog the moment it is read and is looked up in the background, so you can keep
  scanning without waiting. A book already cataloged is taken to be going back on the
  shelf, and Shelf shows where: its number in shelf order; press that line for the
  books either side, or **Add a copy** when it really is a second one. One soft note for a
  new book, two for one already here, at the media volume, so they are heard with the ringer
  off. A new book shows its place too, once it is looked up.
- The books scanned lately are listed, newest first, under the line at the bottom that
  counts today's.
- The round sign on the camera's picture is its light.
- **No barcode?** has the other ways to add a book:
- **Read the printed number**, for a worn barcode or none: hold the printed ISBN line (on the
  copyright page, or "ISBN 978-…" on the back) in the box. It is read on the phone, and taken
  only when its check digit is right. **Back to barcodes** ends it.
- **Type a number** takes an ISBN, or an LCCN from the copyright page of a book printed
  before ISBNs. It opens on the number keyboard; **Letter keyboard** changes it, for an
  LCCN's letters or an ISBN-10's closing X.
- **Say it instead**, with the letter keyboard's own voice typing (Gboard, FUTO): a title, or a
  number spoken as words ("nine seven eight oh one four…"), which Shelf turns back into digits.
- **Search by title** searches the Library of Congress by title and author, or adds the book by
  hand; so does the **+** in the top bar, for a book with nothing to look it up by.
- A barcode that isn't an ISBN (often a price code on a paperback) is turned away with a
  low tone.
- **Listen**, on a book's page, when [Audio Reader](https://github.com/wanderwildwood/mimidoku)
  has a recording of it (on the card or on its Audiobookshelf server): it opens the book
  there. Audio Reader answers Shelf alone, and only about the book asked for.

Without a connection, books are still scanned and kept. They are looked up as soon as the
connection comes back, and again each time the app is opened.

## Shelf order

Two orders, both [Dewey](https://en.wikipedia.org/wiki/Dewey_Decimal_Classification), the
scheme most libraries around the world use, switched at the top of the list.

**Dewey** is the full number, read as a decimal (813.52 before 813.54), with books that
share a number standing by author, as a library's do. Books with no Dewey number come
after the numbered ones, by author and then by title.

**Sections** is for a house rather than a library: no labels on the spines, and an order
you can keep by eye. Fiction comes first: general fiction, then Crime & mystery, Science
fiction, Fantasy, Horror, Romance, Historical fiction and Children's. Then come Dewey's ten
hundreds (100 Philosophy, 500 Science, 800 Literature and so on). Within each section, books
stand by author and then by title. A label on the edge of each shelf is enough. A book
counts as fiction when its Dewey number is a fiction number (813, 823, 891.73 and the like),
and its genre comes from the catalog's subject headings. **Fiction** and **Shelf** in a
book's details overrule either. In this order, a scanned book's place names its
section and the books either side of it within that section.

**To fix** narrows the list to the books still to be looked up or that no catalog knew,
and the books with no call number. Tap any book to correct it, change the number of copies,
look it up again, or delete it.

## Where the details come from

The [Library of Congress catalog](https://www.loc.gov/) first, then
[Open Library](https://openlibrary.org/) for anything it lacks. When neither has a Dewey
number for a book from Norway, Germany, Sweden, Finland, the Netherlands, France, Poland or
Portugal (an ISBN starting 978-82, 978-3, 978-91, 978-951 or 978-952, 978-90 or 978-94,
978-2 or 979-10, 978-83, or 978-972 or 978-989), Shelf asks that country's national catalog: the
[Nasjonalbiblioteket](https://www.nb.no/), the
[Deutsche Nationalbibliothek](https://www.dnb.de/), [LIBRIS](https://libris.kb.se/),
[Finna](https://www.finna.fi/), the [Koninklijke Bibliotheek](https://www.kb.nl/), the
[Bibliothèque nationale de France](https://catalogue.bnf.fr/), the
[Biblioteka Narodowa](https://www.bn.org.pl/) or [PORBASE](https://porbase.bnportugal.gov.pt/).
A book none of them knows is asked of [K10plus](https://kxp.k10plus.de/), the union catalog
of German libraries, which holds books from everywhere, and then of
[Google Books](https://books.google.com/) for its title and author; Google's free allowance is shared by everyone and is sometimes used
up for the day, and the book then waits in To fix. None of them needs an account.
When neither gives a Dewey number, or only Open Library knows the ISBN, Shelf looks for
another Library of Congress edition of the same title and author and takes its number
(Dewey numbers the work, not the printing) and its form of the author's name. Whether a
book is fiction comes from the catalog when it says so, and from the Dewey number when
it doesn't. A novel's genre comes from its subject headings ("Detective and mystery
stories", "Science fiction" and the like), and its audience code for children's books.

## Keeping the list

The catalog lives on the phone. **Settings (the cog) → Export** writes it out as a spreadsheet
(a CSV in shelf order, with each book's section, in the Sections order), as a Goodreads-style
CSV (LibraryThing and StoryGraph read that one too), as a LibraryThing tab-delimited file, or
as a JSON backup of every record.

**Import a library file** reads a list back in: an export from LibraryThing (JSON,
tab-delimited or CSV), Goodreads or StoryGraph, Shelf's own files, or any CSV with a header
row. Books already on the shelf are left as they are and counted, and rows that could not be
read are listed with the reason.

With a [Nextcloud](https://nextcloud.com/) account (the server's address has to be https://),
**Settings → Nextcloud** keeps the catalog in a folder there (`Books` unless you choose
another), as `catalogue.json` with
a `shelf-order.csv` beside it. Every phone signed in to the same folder keeps the same
list, so two people can scan different rooms at once: while Shelf is open it asks the
server every 15 seconds whether the catalog has changed (a few hundred bytes, not the
catalog), so a book scanned on one phone shows on the other within about twenty seconds.
Nothing is asked while the app is closed. Sign in through the server's own
page, or with an app password: make one in Nextcloud's security settings on a computer,
press **Show QR code for mobile apps**, and scan it with **Scan a QR code**. Pulling a book
list down from its top syncs too, and a line says "Syncing…" and then "Up to date"; with no
Nextcloud set up it does nothing.

When Home, the launcher, is signed in to a Nextcloud, **Use the phone's Nextcloud account**
in the same place takes that account instead, with nothing to type. Shelf asks Home for it
each time it opens, before each sync and whenever Home says it changed: if Home signs out,
Shelf is signed out too and the books stay on the phone; when Home signs back in to the same
account, Shelf picks it up again. **Stop using it** goes back to Shelf's own sign-in.

**Dark mode** is a switch in Settings: the same screens, white on black. It also follows the
phone's own dark setting.

## Building

```
./gradlew assembleDebug
```

A release build needs a keystore at `signing/signing.keystore` with a matching
`signing/signing.properties`. There is no fallback key in this repository: without one, a
release build comes out unsigned rather than wrongly signed.

`./gradlew testDebugUnitTest` runs the tests: ISBN and LCCN checking, call-number sort
order, the Sections order, merging two phones' catalogs, and reading Nextcloud's sign-in QR code.

## Getting it, and keeping it

Download <https://github.com/wanderwildwood/shoka/releases/latest/download/shoka.apk>
and sideload it. That address always points at the newest release, and every release
publishes a `.sha256` beside the APK if you would rather check than trust.

For updates without doing this by hand, add this repository to
[Obtainium](https://github.com/ImranR98/Obtainium):

    https://github.com/wanderwildwood/shoka

Questions, ideas, or just saying hello: the wander the dev Discord, <https://discord.gg/UMW8yJg7dQ>

## License

GPL-3.0-only. See [LICENSE](../LICENSE).

Copyright (C) 2026 wander wildwood

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, version 3.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See
the GNU General Public License for more details.

You should have received a copy of the GNU General Public License along with this program. If
not, see <https://www.gnu.org/licenses/>.

Barcodes are read with [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp), Apache 2.0.

Printed ISBNs are read with [Tesseract](https://github.com/tesseract-ocr/tesseract), Apache 2.0,
through [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android), Apache 2.0, which
carries [Leptonica](http://www.leptonica.org/) (BSD 2-clause), libjpeg (the IJG license) and
libpng (the libpng license). The model is the English one from
[tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast), Apache 2.0, with its word lists
taken out, since only the number is read.
