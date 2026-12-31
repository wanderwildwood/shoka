package com.wanderwildwood.shoka.ui

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.activity.compose.BackHandler
import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mudita.mmd.components.buttons.ButtonMMD
import com.mudita.mmd.components.buttons.OutlinedButtonMMD
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.text_field.TextFieldMMD
import com.wanderwildwood.shoka.Book
import com.wanderwildwood.shoka.CallNumber
import com.wanderwildwood.shoka.Isbn
import com.wanderwildwood.shoka.Library
import com.wanderwildwood.shoka.pulledWords
import com.wanderwildwood.shoka.rememberPull
import com.wanderwildwood.shoka.Placed
import com.wanderwildwood.shoka.R
import com.wanderwildwood.shoka.Shelf
import com.wanderwildwood.shoka.Status
import zxingcpp.BarcodeReader

/** What the last scan did, shown under the camera until the next one. */
sealed interface Event {
    data class Added(val id: Long) : Event
    /** A book already cataloged: most likely going back on the shelf, or a second copy. */
    data class Place(val id: Long, val copyAdded: Boolean = false) : Event
    data object NotIsbn : Event
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ShelfApp(lib: Library) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var event by rememberSaveable(stateSaver = EventSaver) { mutableStateOf<Event?>(null) }
    // The two pages a press away from Scan: one book's neighbors, and the books scanned lately.
    var neighbors by rememberSaveable { mutableStateOf<Long?>(null) }
    var recentOpen by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    var about by rememberSaveable { mutableStateOf(false) }
    var byHand by rememberSaveable { mutableStateOf(false) }
    // A book just typed in by hand opens on its fields, not only its page.
    var typedIn by rememberSaveable { mutableStateOf(false) }
    val books by lib.books.collectAsStateWithLifecycle()

    // Back from Shelf order goes to Scan; only Back from Scan leaves the app. On this panel the
    // launcher is under the next tap once the app has gone.
    BackHandler(enabled = !settings && tab != 0) { tab = 0 }

    if (settings) {
        // A screen of its own, so the Scan page and its camera are let go while it is up: the
        // Nextcloud sign-in behind it can read its QR code with the camera.
        SettingsScreen(lib, onBack = { settings = false }, onAbout = { about = true })
    } else Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding().imePadding()
    ) {
        // Scan and Shelf order are the app's two views; adding by hand and the settings
        // are the bar's.
        val tabs = listOf(stringResource(R.string.tab_scan), stringResource(R.string.tab_shelf))
        val buttons: @Composable () -> Unit = {
            BarButton(Icons.Add, stringResource(R.string.by_hand)) { byHand = true }
            BarButton(Icons.Settings, stringResource(R.string.settings)) { settings = true }
        }
        val sideways = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val tabRow: @Composable () -> Unit = {
            Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                tabs.forEachIndexed { i, label ->
                    val chosen = i == tab
                    // The stone is 40dp; what a finger can hit is 48.
                    Box(
                        Modifier.height(48.dp).selectable(selected = chosen, role = Role.Tab, onClick = { tab = i }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.heightIn(min = 40.dp)
                                .then(if (chosen) Modifier.background(Color.Black, RoundedCornerShape(4.dp)) else Modifier)
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            TextMMD(
                                text = label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (chosen) Color.White else Color.Black, maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        // A page opened from Scan has a bar of its own, with the way back.
        val onPage = tab == 0 && (neighbors != null || recentOpen)
        if (onPage) {
            // Nothing: the page draws it.
        } else if (sideways) {
            // One line holds the name, the tabs and the buttons: the height is scarce.
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextMMD(text = stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, maxLines = 1)
                Spacer(Modifier.weight(1f))
                tabRow()
                Spacer(Modifier.width(8.dp))
                buttons()
            }
            HorizontalDividerMMD()
        } else {
            TopAppBarMMD(
                title = { TextMMD(text = stringResource(R.string.app_name)) },
                actions = { buttons() },
            )
            Box(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) { tabRow() }
        }
        when (tab) {
            0 -> ScanScreen(
                lib, books, event, { event = it }, { editing = it }, { typedIn = true; editing = it },
                neighbors, { neighbors = it }, recentOpen, { recentOpen = it },
            )
            else -> ShelfScreen(lib) { editing = it }
        }
    }

    if (about) AboutDialog(onDismiss = { about = false })
    if (byHand) ByHandDialog(lib, { byHand = false }) { id ->
        event = Event.Added(id)
        typedIn = true
        editing = id
    }

    editing?.let { id ->
        val book = books.firstOrNull { it.id == id }
        if (book == null) { editing = null; typedIn = false }
        else BookPage(lib, book, typedIn) { editing = null; typedIn = false }
    }
}

/** An icon in a top bar, with a target a thumb can find. */
@Composable
fun BarButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(48.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** Two or more choices side by side: the chosen one filled, the rest outlined. */
@Composable
fun Choice(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val m = modifier.height(48.dp)
    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
    if (selected) {
        ButtonMMD(onClick = onClick, modifier = m, contentPadding = pad) { TextMMD(text = label, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
    } else {
        OutlinedButtonMMD(onClick = onClick, modifier = m, contentPadding = pad) { TextMMD(text = label, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
    }
}

/** A press that takes no more room than its words: bordered, 48dp tall, as every button here. */
@Composable
fun SmallButton(label: String, modifier: Modifier = Modifier, filled: Boolean = false, side: androidx.compose.ui.unit.Dp = 14.dp, onClick: () -> Unit) {
    HouseButton(label, onClick, modifier, on = filled, compact = side < 10.dp)
}

@Composable
internal fun Small(text: String, modifier: Modifier = Modifier, mono: Boolean = false, maxLines: Int = 1) {
    TextMMD(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontFamily = if (mono) FontFamily.Monospace else null,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

// ---------------------------------------------------------------- Scan

@Composable
private fun ScanScreen(
    lib: Library,
    books: List<Book>,
    event: Event?,
    setEvent: (Event?) -> Unit,
    open: (Long) -> Unit,
    typeIn: (Long) -> Unit,
    neighbors: Long?,
    setNeighbors: (Long?) -> Unit,
    recentOpen: Boolean,
    setRecentOpen: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    // Refused with "don't ask again": asking again answers at once, so the button has to lead to
    // the app's page in Android's settings instead.
    var refusedForGood by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        val activity = context as? android.app.Activity
        refusedForGood = !it && activity != null &&
            !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }
    // Back from Android's settings, with the camera allowed there.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var torch by rememberSaveable { mutableStateOf(false) }
    // Reading the ISBN printed as text, for a book with no barcode or a damaged one.
    var readText by rememberSaveable { mutableStateOf(false) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf(false) }
    var otherWays by rememberSaveable { mutableStateOf(false) }

    val feedback = remember { Feedback(context) }
    DisposableEffect(Unit) { onDispose { feedback.release() } }

    // No modes: a book the catalog has is going back on the shelf, any other is new.
    fun take(isbn: String) {
        val have = lib.findIsbn(isbn)
        if (have != null) { feedback.again(); setEvent(Event.Place(have.id)) }
        else { feedback.good(); setEvent(Event.Added(lib.addIsbn(isbn).id)) }
    }

    val configuration = LocalConfiguration.current
    val cameraHeight = ScanLayout.cameraHeightDp(configuration.screenHeightDp).dp
    // Turned sideways, the camera has the left half and what was scanned the right.
    val sideways = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    // A tablet with no camera (Supernote's) starts with the card and the ways to add by hand.
    val camera = remember { hasCamera(context) }

    val cameraView: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
            if (granted) {
                val boxHeightPx = with(LocalDensity.current) { TextBox.HEIGHT.roundToPx() }
                Scanner(
                    Modifier.fillMaxSize(), torch,
                    readText = readText, textBoxHeightPx = boxHeightPx,
                    // A number read off the page is taken just as a scanned one is.
                    onNumber = { take(it) },
                ) { code ->
                    val isbn = if (code.format == BarcodeReader.Format.EAN_13) Isbn.normalize(code.text) else null
                    if (isbn == null) { feedback.bad(); setEvent(Event.NotIsbn) } else take(isbn)
                }
                if (readText) {
                    // A box for one line of print; the words under the picture say what goes in it.
                    Box(
                        Modifier.align(Alignment.Center).fillMaxWidth(TextBox.WIDTH).height(TextBox.HEIGHT)
                            .border(1.dp, Color.White)
                    )
                } else {
                    // A guide line, so the barcode goes where the reader looks hardest.
                    Box(Modifier.align(Alignment.Center).fillMaxWidth(0.7f).height(1.dp).background(Color.White))
                }
                // The light, on the picture it is for; filled while it is on.
                CameraLight(torch, Modifier.align(Alignment.BottomEnd).padding(8.dp)) { torch = !torch }
            } else {
                Column(
                    // The camera box is short once a book is in: small words, no vertical padding,
                    // so the 48 dp button under them is not cut off.
                    Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TextMMD(
                        text = stringResource(if (refusedForGood) R.string.camera_refused else R.string.camera_needed), color = Color.White, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    // The button draws black on nothing, so on the black camera box it sits on white.
                    Box(Modifier.padding(top = 4.dp).background(Color.White, RoundedCornerShape(8.dp))) {
                        if (refusedForGood) {
                            HouseButton(stringResource(R.string.open_app_settings), { openAppSettings(context) })
                        } else {
                            HouseButton(stringResource(R.string.camera_allow), { ask.launch(Manifest.permission.CAMERA) })
                        }
                    }
                }
            }
        }
    }

    // One way in when the barcode won't do; what there is instead stands behind it. While the
    // printed number is being read, the same button goes back to barcodes. With no camera there
    // is nothing to do without, so the two that need none stand here themselves.
    val ways: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // A book already here that really is a second one.
            val again = (event as? Event.Place)?.takeIf { !it.copyAdded }
            if (again != null) HouseButton(
                stringResource(R.string.add_copy),
                { lib.addCopy(again.id); setEvent(Event.Place(again.id, copyAdded = true)) },
                Modifier.weight(1f).fillMaxHeight(),
            )
            if (!camera) {
                HouseButton(stringResource(R.string.type_number), { manual = true }, Modifier.weight(1f).fillMaxHeight())
                HouseButton(stringResource(R.string.search_title), { search = true }, Modifier.weight(1f).fillMaxHeight())
            } else if (readText) {
                HouseButton(stringResource(R.string.back_to_barcodes), { readText = false }, Modifier.weight(1f).fillMaxHeight())
            } else {
                HouseButton(stringResource(R.string.no_barcode), { otherWays = true }, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }

    val card: @Composable () -> Unit = {
        EventCard(lib, books, event, open, setNeighbors, readText && granted)
    }
    // The way to the books scanned lately; with none yet, what will be there.
    val today: @Composable () -> Unit = {
        if (books.isEmpty()) Small(stringResource(R.string.recent_empty), Modifier.padding(16.dp), maxLines = 3)
        else TodayLink(books) { setRecentOpen(true) }
    }
    val scroll = rememberScrollState()
    // A new scan is shown from its top.
    LaunchedEffect(event) { scroll.scrollTo(0) }

    // A page opened from here takes the camera's place, so nothing is scanned unseen behind it.
    if (recentOpen) RecentPage(lib, books, { setRecentOpen(false) }, open)
    else if (neighbors != null) NeighborsPage(lib, neighbors, { setNeighbors(null) }, open)
    else if (sideways && camera) Row(Modifier.fillMaxSize()) {
        cameraView(Modifier.weight(1f).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                card()
            }
            ways()
            today()
        }
    } else Column(Modifier.fillMaxSize()) {
        // Waiting, the camera has the page; with a book to show, the book has it.
        val waiting = camera && !ScanLayout.showsBook(event) && books.isNotEmpty()
        if (camera) cameraView(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .then(if (waiting) Modifier.weight(1f) else Modifier.height(cameraHeight))
        )
        Column((if (waiting) Modifier else Modifier.weight(1f)).fillMaxWidth().verticalScroll(scroll)) { card() }
        ways()
        today()
    }

    if (otherWays) OtherWaysDialog(
        readNumber = if (granted) ({ otherWays = false; readText = true }) else null,
        typeNumber = { otherWays = false; manual = true },
        searchTitle = { otherWays = false; search = true },
        dismiss = { otherWays = false },
    )

    if (manual) ManualDialog(lib, { manual = false }) { isbn, id ->
        if (isbn != null) take(isbn) else if (id != null) setEvent(Event.Added(id))
    }
    if (search) SearchDialog(lib, { search = false }) { id, byHand ->
        setEvent(Event.Added(id))
        if (byHand) typeIn(id)
    }
}

@Composable
internal fun statusLine(b: Book, system: CallNumber.System): String = when (b.status) {
    Status.LOOKING -> stringResource(R.string.looking_up)
    Status.OFFLINE -> stringResource(R.string.offline)
    Status.NOT_FOUND -> b.ddc.ifEmpty { stringResource(R.string.not_found) }
    Status.FOUND -> listOf(
        if (system == CallNumber.System.SECTIONS) sectionName(Shelf.section(b))
        else b.ddc.ifEmpty { stringResource(R.string.no_call_number) },
        b.author,
    ).filter { it.isNotEmpty() }.joinToString("  ·  ")
}

internal fun hasCall(b: Book, system: CallNumber.System) =
    b.status == Status.FOUND && system != CallNumber.System.SECTIONS && b.ddc.isNotEmpty()

/** The heading for a [Placed.section]; [Library.sectionName] is the same outside Compose. */
@Composable
internal fun sectionName(code: String): String = when (code) {
    Shelf.FICTION -> stringResource(R.string.section_fiction)
    in Shelf.genres -> stringArrayResource(R.array.genres)[Shelf.genres.indexOf(code)]
    "" -> stringResource(R.string.section_none)
    else -> stringArrayResource(R.array.dewey_classes)[Shelf.deweyClasses.indexOf(code)]
}

@Composable
private fun EventCard(
    lib: Library,
    books: List<Book>,
    event: Event?,
    open: (Long) -> Unit,
    showNeighbors: (Long) -> Unit,
    readingText: Boolean,
) {
    val system by lib.system.collectAsStateWithLifecycle()
    val pad = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)

    when (event) {
        // The whole explanation until a first book is in; after that a line is enough.
        null -> if (readingText) TextMMD(text = stringResource(R.string.read_number_hint), textAlign = TextAlign.Center, modifier = pad)
        else if (ScanLayout.fullHint(books.size)) Small(stringResource(R.string.hint_scan), pad, maxLines = 8)
        else TextMMD(text = stringResource(R.string.hint_scan_short), textAlign = TextAlign.Center, modifier = pad)

        Event.NotIsbn -> TextMMD(text = stringResource(R.string.not_isbn), textAlign = TextAlign.Center, modifier = pad)

        is Event.Added -> {
            val b = books.firstOrNull { it.id == event.id } ?: return
            // Once its number is known a new book has a place too, so it can go straight up.
            if (b.status == Status.FOUND) {
                PlaceCard(lib, b.id, open, showNeighbors, stringResource(R.string.just_added))
                return
            }
            Column(
                Modifier.fillMaxWidth().clickable { open(b.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BookName(b, TextAlign.Center)
                if (b.author.isNotEmpty()) Small(b.author)
                Spacer(Modifier.height(6.dp))
                TextMMD(
                    text = statusLine(b, system).substringBefore("  ·  "),
                    fontFamily = if (hasCall(b, system)) FontFamily.Monospace else null,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        is Event.Place -> {
            val b = books.firstOrNull { it.id == event.id } ?: return
            PlaceCard(
                lib, b.id, open, showNeighbors,
                note = if (event.copyAdded) stringResource(R.string.copy_added, b.copies) else null,
            )
        }
    }
}

/** A book and where it stands, large; its neighbors are one press away. */
@Composable
private fun PlaceCard(
    lib: Library,
    id: Long,
    open: (Long) -> Unit,
    showNeighbors: (Long) -> Unit,
    note: String?,
) {
    val shelf by lib.shelf.collectAsStateWithLifecycle()
    val i = shelf.indexOfFirst { it.book.id == id }
    if (i < 0) return
    val p = shelf[i]
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.fillMaxWidth().clickable { open(p.book.id) }.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BookName(p.book, TextAlign.Center)
            if (p.book.author.isNotEmpty()) Small(p.book.author)
            if (note != null) Small(note, maxLines = 2)
        }
        // Where it stands, and the way to the books either side of it. The mark is for the eye.
        val place = stringResource(R.string.place_on_shelf, p.position, shelf.size)
        Box(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(R.string.show_neighbors)) { showNeighbors(p.book.id) }
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center,
        ) {
            TextMMD(text = "$place\u00A0›", textAlign = TextAlign.Center, modifier = Modifier.clearAndSetSemantics { contentDescription = place })
        }
    }
}

// ---------------------------------------------------------------- Shelf order

@Composable
private fun ShelfScreen(lib: Library, open: (Long) -> Unit) {
    val shelf by lib.shelf.collectAsStateWithLifecycle()
    val system by lib.system.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var attention by rememberSaveable { mutableStateOf(false) }

    val looking = shelf.count { it.book.status == Status.LOOKING }
    val missing = shelf.count { it.book.status == Status.NOT_FOUND }
    val offline = shelf.count { it.book.status == Status.OFFLINE }

    val sizes = remember(shelf) { shelf.groupingBy { it.section }.eachCount() }
    // A new order starts at its beginning, not wherever the old top book now stands.
    val list = rememberLazyListState()
    LaunchedEffect(system) { list.scrollToItem(0) }
    val shown = remember(shelf, query, attention, system) {
        val q = query.trim().lowercase()
        shelf.filter { p ->
            val b = p.book
            (!attention || b.status != Status.FOUND || !p.classified) &&
                (q.isEmpty() || listOf(b.title, b.author, b.ddc, b.isbn).any { it.lowercase().contains(q) })
        }
    }

    val pull = rememberPull(lib)
    // Turned sideways, the orders and the count stand on the left and the books on the right,
    // so the list keeps the height for more than one of them.
    val sideways = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // The two orders and the books still to fix; the chosen one is filled.
    val choices: @Composable (Modifier) -> Unit = { each ->
        Choice(stringResource(R.string.system_dewey), system == CallNumber.System.DEWEY, each) {
            lib.setSystem(CallNumber.System.DEWEY)
        }
        Choice(stringResource(R.string.system_sections), system == CallNumber.System.SECTIONS, each) {
            lib.setSystem(CallNumber.System.SECTIONS)
        }
        Choice(stringResource(R.string.needs_attention), attention, each) { attention = !attention }
    }
    val field: @Composable () -> Unit = {
        TextFieldMMD(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { TextMMD(text = stringResource(R.string.filter), style = MaterialTheme.typography.labelSmall) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
    }
    val summaryLine: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Small(
                pulledWords(pull.pulled) ?: buildList {
                    add(stringResource(R.string.summary, shelf.size))
                    if (looking > 0) add(stringResource(R.string.summary_looking, looking))
                    if (missing > 0) add(stringResource(R.string.summary_missing, missing))
                    if (offline > 0) add(stringResource(R.string.summary_offline, offline))
                }.joinToString("  ·  "),
                modifier = Modifier.weight(1f), maxLines = 2,
            )
            if (missing + offline > 0) SmallButton(stringResource(R.string.retry)) { lib.retryAll() }
        }
    }
    val books: @Composable ColumnScope.() -> Unit = {
        when {
            shelf.isEmpty() -> TextMMD(text = stringResource(R.string.empty_shelf), modifier = Modifier.padding(16.dp))
            shown.isEmpty() && query.isNotBlank() -> TextMMD(text = stringResource(R.string.filter_none, query.trim()), modifier = Modifier.padding(16.dp))
            shown.isEmpty() -> TextMMD(text = stringResource(R.string.attention_none), modifier = Modifier.padding(16.dp))
        }

        PagedColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), state = list, onPullAtTop = if (pull.available) pull::pull else null, showCutRow = true) {
            items(shown.size, key = { shown[it].book.id }) { i ->
                val p = shown[i]
                if (system == CallNumber.System.SECTIONS) {
                    if (i == 0 || shown[i - 1].section != p.section) {
                        if (i > 0) HorizontalDividerMMD(thickness = 1.dp)
                        TextMMD(
                            text = stringResource(R.string.section_count, sectionName(p.section), sizes[p.section] ?: 0),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                        HorizontalDividerMMD(thickness = 1.dp)
                    }
                } else if (!p.classified && (i == 0 || shown[i - 1].classified)) {
                    HorizontalDividerMMD(thickness = 1.dp)
                    TextMMD(
                        text = stringResource(R.string.unclassified_dewey),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    HorizontalDividerMMD(thickness = 1.dp)
                }
                ShelfRow(p, system) { open(p.book.id) }
                DottedRule()
            }
        }
    }

    if (sideways) Row(Modifier.fillMaxSize()) {
        Column(Modifier.weight(0.38f).fillMaxHeight()) {
            summaryLine()
            Spacer(Modifier.height(4.dp))
            choices(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp))
        }
        Column(Modifier.weight(0.62f).fillMaxHeight().padding(top = 8.dp)) {
            field()
            books()
        }
    } else Column(Modifier.fillMaxSize()) {
        // The two orders and the books still to fix, side by side: the chosen one is filled.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices(Modifier.weight(1f))
        }
        field()
        summaryLine()
        books()
    }
}

@Composable
private fun ShelfRow(p: Placed, system: CallNumber.System, onClick: () -> Unit) {
    val b = p.book
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp)) {
        TextMMD(
            text = p.position.toString(), textAlign = TextAlign.End, fontWeight = FontWeight.Bold,
            modifier = Modifier.width(48.dp).padding(end = 10.dp),
        )
        Column(Modifier.weight(1f)) {
            // Two lines, as the Scan list has them, so the list shows more of the shelf: the
            // title, then the number and the rest. Sections shelves by author, so a call number
            // there would only mislead.
            val call = if (system == CallNumber.System.SECTIONS) "" else b.ddc
            TextMMD(text = b.title.ifEmpty { b.isbn.ifEmpty { b.lccn } }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = buildList {
                if (b.author.isNotEmpty()) add(b.author)
                if (b.year.isNotEmpty()) add(b.year)
                if (b.copies > 1) add("×${b.copies}")
                if (b.status != Status.FOUND) add(statusLine(b, system))
            }.joinToString("  ·  ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (call.isNotEmpty()) {
                    Small(call, mono = true)
                    if (sub.isNotEmpty()) Small("  ·  ")
                }
                if (sub.isNotEmpty()) Small(sub, Modifier.weight(1f))
            }
        }
    }
}

/** The Scan page's measures, apart from Compose so they can be tested. */
object ScanLayout {
    /** The camera's height beside a scanned book; waiting for one, it takes all that is spare. */
    fun cameraHeightDp(screenHeightDp: Int): Int = if (screenHeightDp > 700) 180 else 140

    /** Whether the page has a book to show, or is waiting for one. */
    internal fun showsBook(event: Event?): Boolean = event is Event.Added || event is Event.Place

    /** The long explanation is for a shelf with nothing on it; after that one line does. */
    fun fullHint(bookCount: Int): Boolean = bookCount == 0
}
