<img src="screenshots/icon-512.png" width="96" alt="">

# Shelf

A book catalog for putting a whole house of books in order: scan each barcode and get the list in the order it goes back on the shelf. For the [Mudita Kompakt](https://mudita.com/products/kompakt/) and other E Ink devices with Android 11 or later.

| | | | |
|---|---|---|---|
| ![Scanning books](screenshots/1-scan.png) | ![The collection in Dewey order](screenshots/2-dewey.png) | ![The collection in sections](screenshots/3-sections.png) | ![A book's details](screenshots/4-edit.png) |

## Features

- **Scan:** keep scanning while each book is looked up in the background.
- **Other ways to add:** read or type the ISBN, say it, search by title, or enter it by hand.
- **Find its place:** scan a cataloged book to see which books it goes between.
- **Two orders:** full Dewey numbers, or simple sections with fiction by genre.
- **Export and import:** spreadsheets and files for Goodreads, LibraryThing and StoryGraph.
- **Share a list:** two phones can keep one catalog through your Nextcloud.
- **Listen:** open a book in Audio Reader when it has a recording.

Everything it does, in detail: [the guide](docs/GUIDE.md).

## Good to know

- Looking books up needs a connection. Without one, scans are kept and looked up later.
- Without a camera, add books by number, title search or by hand.

## Install

Download [shoka.apk](https://github.com/wanderwildwood/shoka/releases/latest/download/shoka.apk) and open it on the phone. For updates, use [InkWell](https://github.com/kongeskog/inkwell) or [Obtainium](https://github.com/ImranR98/Obtainium).

## Privacy

Shelf has no account or server of its own. Looking a book up sends its number, or the title and author, to library catalogs and sometimes Google Books; requests to the Library of Congress are not encrypted. If you sign in to Nextcloud, the catalog is also saved to your server. The full list is in the [privacy policy](PRIVACY.md).

## Building

```
./gradlew assembleRelease
```

Without a signing key of your own in `signing/`, the APK comes out unsigned.

## Credits and license

Book details come from the [Library of Congress](https://www.loc.gov/), [Open Library](https://openlibrary.org/), the national libraries of Norway, Germany, Sweden, Finland, the Netherlands, France, Poland and Portugal, K10plus and Google Books ([the list](docs/GUIDE.md#where-the-details-come-from)). Barcodes are read with [zxing-cpp](https://github.com/zxing-cpp/zxing-cpp) (Apache 2.0). Printed numbers are read with [Tesseract](https://github.com/tesseract-ocr/tesseract) and its [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) English model, through [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) (all Apache 2.0), which carries [Leptonica](http://www.leptonica.org/) (BSD 2-clause), libjpeg (IJG license) and libpng (libpng license).

[GPL-3.0-only](LICENSE). Questions and ideas: [Discord](https://discord.gg/UMW8yJg7dQ).
