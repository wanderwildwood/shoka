package com.wanderwildwood.shoka.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.shoka.Book
import com.wanderwildwood.shoka.CallNumber
import com.wanderwildwood.shoka.Library
import com.wanderwildwood.shoka.R
import com.wanderwildwood.shoka.pulledWords
import com.wanderwildwood.shoka.rememberPull
import java.time.Instant
import java.time.ZoneId

/** The last scan, kept through a turn of the screen and the app being set aside. */
internal val EventSaver = Saver<Event?, String>(
    save = { it?.let(::eventText) },
    restore = { eventFrom(it) },
)

internal fun eventText(event: Event): String = when (event) {
    is Event.Added -> "added:${event.id}"
    is Event.Place -> "place:${event.id}:${event.copyAdded}"
    Event.NotIsbn -> "notisbn"
}

internal fun eventFrom(text: String): Event? {
    val parts = text.split(':')
    val id = parts.getOrNull(1)?.toLongOrNull()
    return when (parts[0]) {
        "added" -> id?.let { Event.Added(it) }
        "place" -> id?.let { Event.Place(it, parts.getOrNull(2) == "true") }
        "notisbn" -> Event.NotIsbn
        else -> null
    }
}

/** How many of [added] (times in milliseconds) fall on the day [now] does, or later. */
internal fun countToday(added: List<Long>, now: Long, zone: ZoneId): Int {
    val start = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
    return added.count { it >= start }
}

/** A book's title, the one large thing on the Scan page. */
@Composable
internal fun BookName(b: Book, align: TextAlign = TextAlign.Start) {
    TextMMD(
        text = b.title.ifEmpty { b.isbn.ifEmpty { b.lccn } },
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = align,
        modifier = Modifier.semantics { heading() },
    )
}

/** "10 books today ›": the way to the list of what was scanned lately. */
@Composable
internal fun TodayLink(books: List<Book>, onClick: () -> Unit) {
    val count = countToday(books.map { it.added }, System.currentTimeMillis(), ZoneId.systemDefault())
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextMMD(
            text = if (count > 0) pluralStringResource(R.plurals.books_today, count, count)
            else stringResource(R.string.recent_books),
        )
        // The mark is for the eye; a screen reader has the words and that they can be pressed.
        TextMMD(text = " ›", modifier = Modifier.clearAndSetSemantics {})
    }
}

/** The books scanned or added lately, newest first: today's, then some from before. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun RecentPage(lib: Library, books: List<Book>, onBack: () -> Unit, open: (Long) -> Unit) {
    BackHandler(onBack = onBack)
    val system by lib.system.collectAsStateWithLifecycle()
    val pull = rememberPull(lib)
    val today = countToday(books.map { it.added }, System.currentTimeMillis(), ZoneId.systemDefault())
    val recent = remember(books, today) { books.sortedByDescending { it.added }.take(maxOf(60, today)) }
    // The newest scan goes on top; without this the list keeps hold of the old top book.
    val list = rememberLazyListState()
    LaunchedEffect(recent.firstOrNull()?.id) { list.scrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        TopAppBarMMD(
            title = { TextMMD(text = stringResource(R.string.recent)) },
            navigationIcon = { BarButton(Icons.Back, stringResource(R.string.back), onBack) },
        )
        pulledWords(pull.pulled)?.let { line ->
            Small(line, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp))
            DottedRule()
        }
        if (recent.isEmpty()) Small(stringResource(R.string.recent_empty), Modifier.padding(16.dp), maxLines = 3)
        PagedColumn(Modifier.weight(1f).fillMaxWidth(), state = list, onPullAtTop = if (pull.available) pull::pull else null, showCutRow = true) {
            items(recent.size, key = { recent[it].id }) { i ->
                val b = recent[i]
                if (today > 0 && i == today) {
                    HorizontalDividerMMD(thickness = 1.dp)
                    TextMMD(
                        text = stringResource(R.string.earlier), fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
                    )
                    HorizontalDividerMMD(thickness = 1.dp)
                }
                Column(Modifier.fillMaxWidth().clickable { open(b.id) }.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    TextMMD(text = b.title.ifEmpty { b.isbn.ifEmpty { b.lccn } }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (hasCall(b, system)) Row(verticalAlignment = Alignment.CenterVertically) {
                        Small(b.ddc, mono = true)
                        if (b.author.isNotEmpty()) Small("  ·  " + b.author, Modifier.weight(1f))
                    } else Small(statusLine(b, system))
                }
                DottedRule()
            }
        }
    }
}

/** Where a book stands: its number in shelf order and the books either side of it. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun NeighborsPage(lib: Library, id: Long, onBack: () -> Unit, open: (Long) -> Unit) {
    BackHandler(onBack = onBack)
    val system by lib.system.collectAsStateWithLifecycle()
    val shelf by lib.shelf.collectAsStateWithLifecycle()
    val i = shelf.indexOfFirst { it.book.id == id }
    // The book was deleted from here: there is no place to show any more.
    LaunchedEffect(i < 0 && shelf.isNotEmpty()) { if (i < 0 && shelf.isNotEmpty()) onBack() }

    Column(Modifier.fillMaxSize()) {
        TopAppBarMMD(
            title = { TextMMD(text = stringResource(R.string.neighbors)) },
            navigationIcon = { BarButton(Icons.Back, stringResource(R.string.back), onBack) },
        )
        if (i < 0) return@Column
        val p = shelf[i]
        val before: String
        val after: String
        val place: String
        if (system == CallNumber.System.SECTIONS) {
            // By author within a section, so the neighbours are named by author too.
            val section = sectionName(p.section)
            // The no-number heading reads badly inside a sentence, so it has its own lines.
            val first = if (p.section.isEmpty()) stringResource(R.string.first_unnumbered) else stringResource(R.string.first_in_section, section)
            val last = if (p.section.isEmpty()) stringResource(R.string.last_unnumbered) else stringResource(R.string.last_in_section, section)
            fun named(b: Book) = listOf(b.author.substringBefore(','), b.title).filter { it.isNotEmpty() }.joinToString(", ")
            fun near(j: Int) = shelf.getOrNull(j)?.takeIf { it.section == p.section }
            place = if (p.section.isEmpty()) "" else section
            after = near(i - 1)?.let { stringResource(R.string.after, named(it.book)) } ?: first
            before = near(i + 1)?.let { stringResource(R.string.before, named(it.book)) } ?: last
        } else {
            place = p.book.ddc.ifEmpty { stringResource(R.string.no_call_number) }
            after = shelf.getOrNull(i - 1)?.let { stringResource(R.string.after, it.book.title) } ?: stringResource(R.string.first_on_shelf)
            before = shelf.getOrNull(i + 1)?.let { stringResource(R.string.before, it.book.title) } ?: stringResource(R.string.last_on_shelf)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .clickable { open(p.book.id) }.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TextMMD(text = after)
            HorizontalDividerMMD(thickness = 1.dp)
            Column {
                BookName(p.book)
                TextMMD(text = stringResource(R.string.place_on_shelf, p.position, shelf.size))
                if (place.isNotEmpty()) {
                    TextMMD(
                        text = place,
                        fontFamily = if (system != CallNumber.System.SECTIONS && p.book.ddc.isNotEmpty()) FontFamily.Monospace else null,
                    )
                }
            }
            HorizontalDividerMMD(thickness = 1.dp)
            TextMMD(text = before)
        }
    }
}
