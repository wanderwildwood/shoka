package com.wanderwildwood.shoka.ui

import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.shoka.Book
import com.wanderwildwood.shoka.Library
import com.wanderwildwood.shoka.Listen
import com.wanderwildwood.shoka.R
import com.wanderwildwood.shoka.Shelf
import com.wanderwildwood.shoka.Source
import com.wanderwildwood.shoka.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Whether opening [book] goes on to its fields at once: one no
 * catalog knows and nobody has named, which has nothing yet to show.
 */
internal fun opensOnFields(book: Book): Boolean =
    book.status == Status.NOT_FOUND && book.title.isBlank()

/**
 * One book: its title, author and number large, the rest quiet under them. Edit, in the bar,
 * puts the fields ([EditDialog]) over it, and closing those comes back here.
 *
 * A window of its own over the whole screen, so the page it was opened from keeps its place.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BookPage(lib: Library, book: Book, typedIn: Boolean, dismiss: () -> Unit) {
    // Typed in by hand a moment ago: only the fields, and closing them goes back to where it began.
    if (typedIn) {
        EditDialog(lib, book, dismiss)
        return
    }
    var fields by rememberSaveable(book.id) { mutableStateOf(opensOnFields(book)) }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val view = LocalView.current
        DarkWindow()
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                window.setDimAmount(0f)
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxSize(),
        ) {
            CompositionLocalProvider(LocalListBleed provides 0.dp) {
                Column(Modifier.fillMaxSize()) {
                    TopAppBarMMD(
                        title = { TextMMD(text = stringResource(R.string.edit_heading)) },
                        navigationIcon = { BarButton(Icons.Back, stringResource(R.string.back), dismiss) },
                        actions = {
                            Box(
                                Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                                    .clickable(role = Role.Button) { fields = true }
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextMMD(text = stringResource(R.string.edit), style = MaterialTheme.typography.bodyLarge)
                            }
                        },
                    )
                    BookFacts(lib, book, dismiss, Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
    // After the page, so its window is the one on top.
    if (fields) EditDialog(lib, book) { fields = false }
}

@Composable
private fun BookFacts(lib: Library, book: Book, dismiss: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val recording by produceState<String?>(null, book.title, book.author) {
        value = withContext(Dispatchers.IO) { Listen.find(context, book) }
    }
    val genres = stringArrayResource(R.array.genres)
    val shelf = if (book.isFiction) {
        val name = genres.getOrNull(Shelf.genres.indexOf(book.genre)) ?: stringResource(R.string.section_fiction)
        stringResource(R.string.on_shelf, name)
    } else null
    val copies = pluralStringResource(R.plurals.copy_count, book.copies, book.copies)
    val status = when (book.status) {
        Status.LOOKING -> stringResource(R.string.looking_up)
        Status.OFFLINE -> stringResource(R.string.offline)
        // One typed in by hand was never looked for, so no catalog has failed to know it.
        Status.NOT_FOUND -> when {
            book.ddc.isNotEmpty() -> null
            book.source == Source.BY_HAND -> stringResource(R.string.no_call_number)
            else -> stringResource(R.string.not_found_page)
        }
        Status.FOUND -> if (book.ddc.isEmpty()) stringResource(R.string.no_call_number) else null
    }
    val dewey = stringResource(R.string.field_dewey)

    PagedColumn(modifier, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        item(key = "title") {
            TextMMD(
                text = book.title.ifEmpty { book.isbn.ifEmpty { book.lccn } },
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
        }
        if (book.author.isNotEmpty()) {
            item(key = "author") {
                TextMMD(text = book.author, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (book.year.isNotEmpty()) {
            item(key = "year") { TextMMD(text = book.year, style = MaterialTheme.typography.bodyMedium) }
        }
        if (book.ddc.isNotEmpty()) {
            item(key = "dewey") {
                TextMMD(
                    text = book.ddc, style = MaterialTheme.typography.displayMedium,
                    modifier = Modifier.padding(top = 16.dp).semantics { contentDescription = "$dewey ${book.ddc}" },
                )
            }
        }
        item(key = "shelf") {
            TextMMD(
                text = listOfNotNull(shelf, copies).joinToString("  ·  "),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = if (book.ddc.isEmpty()) 16.dp else 0.dp),
            )
        }
        if (status != null) {
            item(key = "status") {
                TextMMD(text = status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (book.isbn.isNotEmpty() || book.lccn.isNotEmpty() || book.source.isNotEmpty()) {
            item(key = "ids") {
                Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    DottedRule(start = 0.dp)
                    Column(Modifier.padding(top = 12.dp)) {
                        if (book.isbn.isNotEmpty()) TextMMD(text = "ISBN ${book.isbn}", style = MaterialTheme.typography.labelSmall)
                        if (book.lccn.isNotEmpty()) TextMMD(text = "LCCN ${book.lccn}", style = MaterialTheme.typography.labelSmall)
                        if (book.source.isNotEmpty()) TextMMD(text = sourceLine(book.source), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        // Listen only when Audio Reader has this book to play.
        recording?.let { key ->
            item(key = "listen") {
                Box(Modifier.padding(top = 16.dp)) {
                    DialogButton(stringResource(R.string.listen)) { Listen.open(context, key); dismiss() }
                }
            }
        }
        // A lookup that came to nothing can be asked for again from here; any other, under Edit.
        if ((book.status == Status.NOT_FOUND || book.status == Status.OFFLINE) && (book.isbn.isNotEmpty() || book.lccn.isNotEmpty())) {
            item(key = "again") {
                Box(Modifier.padding(top = 16.dp)) {
                    DialogButton(stringResource(R.string.look_again)) { lib.retry(book.id) }
                }
            }
        }
    }
}

/** "From: …", where a book's details came from. */
@Composable
internal fun sourceLine(source: String): String {
    val words = mapOf(
        Source.BY_HAND to stringResource(R.string.source_by_hand),
        Source.EDITED to stringResource(R.string.source_edited),
        Source.IMPORTED to stringResource(R.string.source_imported),
        Source.OTHER_EDITION to stringResource(R.string.source_other_edition),
    )
    return stringResource(R.string.source, Source.shown(source) { words[it] })
}
