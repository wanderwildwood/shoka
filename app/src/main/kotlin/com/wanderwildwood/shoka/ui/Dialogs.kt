package com.wanderwildwood.shoka.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mudita.mmd.components.divider.HorizontalDividerMMD
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.text_field.TextFieldMMD
import com.wanderwildwood.shoka.cloud.Account
import com.wanderwildwood.shoka.Book
import com.wanderwildwood.shoka.CallNumber
import com.wanderwildwood.shoka.Found
import com.wanderwildwood.shoka.Isbn
import com.wanderwildwood.shoka.Lccn
import com.wanderwildwood.shoka.Library
import com.wanderwildwood.shoka.Listen
import com.wanderwildwood.shoka.Source
import com.wanderwildwood.shoka.cloud.CheckResult
import com.wanderwildwood.shoka.cloud.HomeAccount
import com.wanderwildwood.shoka.cloud.LoginFlow
import com.wanderwildwood.shoka.cloud.NextcloudCheck
import com.wanderwildwood.shoka.cloud.shownServer
import com.wanderwildwood.shoka.BuildConfig
import com.wanderwildwood.shoka.cloud.Problem
import com.wanderwildwood.shoka.Lookup
import com.wanderwildwood.shoka.R
import com.wanderwildwood.shoka.Shelf
import com.wanderwildwood.shoka.Spoken
import com.wanderwildwood.shoka.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import zxingcpp.BarcodeReader
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester

@Composable
private fun Title(text: String) {
    TextMMD(text = text, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Note(text: String) {
    TextMMD(text = text, style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun Field(
    value: String,
    set: (String) -> Unit,
    label: Int,
    type: KeyboardType = KeyboardType.Text,
    caps: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    secret: Boolean = false,
    autoCorrect: Boolean? = null,
    onDone: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    TextFieldMMD(
        value = value, onValueChange = set, singleLine = true,
        label = { TextMMD(text = stringResource(label), style = MaterialTheme.typography.labelSmall) },
        keyboardOptions = KeyboardOptions(
            keyboardType = type, capitalization = caps, autoCorrectEnabled = autoCorrect,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onDone = onDone?.let { done -> { done() } }),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp).then(modifier),
    )
}

/**
 * An ISBN typed in (a barcode too worn to read, or a book with the ISBN only inside), or
 * an LCCN from the copyright page of an older book. [done] gets the ISBN-13 to treat as a
 * scan, or the id of a book added by LCCN.
 *
 * The field opens on the number keyboard, since an ISBN is digits. One press changes it to the
 * letter keyboard: for an LCCN's letters, an ISBN-10's closing X, and for the microphone,
 * since a number pad has none: Gboard's and FUTO's voice typing are how a number gets said
 * instead of typed. What they write ("nine seven eight oh one four…", "978 0 14…") goes through
 * [Spoken.number] before it is checked, and the number that will be looked up is shown under
 * the field whenever it differs from what is there.
 */
@Composable
fun ManualDialog(lib: Library, dismiss: () -> Unit, done: (String?, Long?) -> Unit) {
    var text by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    var letters by remember { mutableStateOf(false) }
    val cleaned = Spoken.number(text)
    // Only when words became digits, not when the typing was already the number.
    val typed = text.uppercase().filter { it.isDigit() || it == 'X' }
    val converted = cleaned.isNotEmpty() && cleaned.filter { it != '-' } != typed
    fun add() {
        // As typed first, so an LCCN's letter prefix ("sn 78-1234") is kept; then as said.
        val isbn = Isbn.normalize(text) ?: Isbn.normalize(cleaned)
        val lccn = if (isbn == null) Lccn.normalize(text) ?: Lccn.normalize(cleaned) else null
        when {
            isbn != null -> { done(isbn, null); dismiss() }
            lccn != null -> {
                done(null, (lib.findLccn(lccn) ?: lib.addLccn(lccn)).id); dismiss()
            }
            else -> bad = true
        }
    }
    val field = remember { FocusRequester() }
    EInkDialog(onDismiss = dismiss) {
        Title(stringResource(R.string.manual_title))
        // The field is what the dialog is for: it takes the focus as it opens and the keyboard
        // comes up. Asked from inside the dialog, a frame after it is drawn: the field lives in
        // the dialog's own window, which a request from the screen beneath does not reach.
        val keyboardNow = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { field.requestFocus() }
            keyboardNow?.show()
        }
        Field(
            text, { text = it; bad = false }, R.string.manual_label,
            if (letters) KeyboardType.Text else KeyboardType.Number, KeyboardCapitalization.None,
            autoCorrect = false, onDone = ::add, modifier = Modifier.focusRequester(field),
        )
        when {
            bad && text.isBlank() -> Note(stringResource(R.string.manual_empty))
            bad -> Note(stringResource(R.string.manual_bad))
            converted -> Note(stringResource(R.string.manual_looked_up, cleaned))
            text.isEmpty() && letters -> Note(stringResource(R.string.manual_say))
        }
        Spacer(Modifier.height(8.dp))
        DialogButton(stringResource(R.string.add), filled = true, onClick = ::add)
        DialogButton(stringResource(if (letters) R.string.manual_numbers else R.string.manual_letters)) { letters = !letters }
        DialogButton(stringResource(R.string.cancel), onClick = dismiss)
    }
}

/** For books with no ISBN: search the LoC by title and author, or add the book by hand. */
@Composable
fun SearchDialog(lib: Library, dismiss: () -> Unit, added: (Long, Boolean) -> Unit) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Found>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var offline by remember { mutableStateOf(false) }
    var empty by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val field = remember { FocusRequester() }

    EInkDialog(onDismiss = dismiss) {
        Title(stringResource(R.string.search_heading))
        // The field is what the dialog is for: it takes the focus as it opens and the keyboard
        // comes up. Asked from inside the dialog, a frame after it is drawn: the field lives in
        // the dialog's own window, which a request from the screen beneath does not reach.
        val keyboardNow = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { field.requestFocus() }
            keyboardNow?.show()
        }
        Field(title, { title = it; empty = false }, R.string.field_title, caps = KeyboardCapitalization.Words, modifier = Modifier.focusRequester(field))
        Field(author, { author = it; empty = false }, R.string.field_author, caps = KeyboardCapitalization.Words)
        Spacer(Modifier.height(6.dp))
        when {
            empty -> Note(stringResource(R.string.search_empty))
            busy -> Note(stringResource(R.string.searching))
            offline -> Note(stringResource(R.string.search_offline))
            results?.isEmpty() == true -> Note(stringResource(R.string.search_none))
        }
        results?.takeIf { it.isNotEmpty() }?.let { list ->
            PagedColumn(Modifier.heightIn(max = 220.dp)) {
                items(list.size) { i ->
                    val f = list[i]
                    Column(
                        Modifier.fillMaxWidth().clickable { added(lib.addFound(f).id, false); dismiss() }
                            .padding(vertical = 6.dp)
                    ) {
                        TextMMD(text = f.title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Note(listOf(f.author, f.year, f.ddc).filter { it.isNotEmpty() }.joinToString("  ·  "))
                    }
                    DottedRule(start = 0.dp)
                }
            }
        }
        // Offered as soon as there is a title, not only after a search comes back empty: offline,
        // or for a book no library has, a search is a step that can only fail.
        if (title.isNotBlank()) {
            DialogButton(stringResource(R.string.add_by_hand)) {
                added(lib.addByHand(title, author).id, true); dismiss()
            }
        }
        Spacer(Modifier.height(6.dp))
        DialogButton(stringResource(R.string.search), filled = true) {
            if (title.isBlank() && author.isBlank()) { empty = true; return@DialogButton }
            if (busy) return@DialogButton
            busy = true; offline = false
            scope.launch {
                results = try {
                    Lookup.search(title, author)
                } catch (e: IOException) {
                    offline = true; emptyList()
                } catch (e: Exception) {
                    emptyList()
                }
                busy = false
            }
        }
        DialogButton(stringResource(R.string.close), onClick = dismiss)
    }
}

/** Everything about one book, editable; corrections here are what the shelf order uses. */
@Composable
fun EditDialog(lib: Library, book: Book, dismiss: () -> Unit) {
    var title by remember(book.id) { mutableStateOf(book.title) }
    var author by remember(book.id) { mutableStateOf(book.author) }
    var year by remember(book.id) { mutableStateOf(book.year) }
    var ddc by remember(book.id) { mutableStateOf(book.ddc) }
    var copies by remember(book.id) { mutableStateOf(book.copies) }
    var fiction by remember(book.id) { mutableStateOf(book.fiction) }
    var genre by remember(book.id) { mutableStateOf(book.genre) }
    var picking by remember(book.id) { mutableStateOf(false) }
    // A year is up to four digits ("180" for Marcus Aurelius); a Dewey number starts with three.
    val yearOk = year.isBlank() || year.trim().matches(Regex("""\d{1,4}"""))
    val ddcOk = ddc.isBlank() || CallNumber.cleanDdc(ddc).isNotEmpty()
    val titled = title.isNotBlank() || book.isbn.isNotEmpty() || book.lccn.isNotEmpty()

    // Fill in whatever a lookup brings back while the dialog is open, if not yet typed over.
    LaunchedEffect(book) {
        if (title.isEmpty()) title = book.title
        if (author.isEmpty()) author = book.author
        if (year.isEmpty()) year = book.year
        if (ddc.isEmpty()) ddc = book.ddc
        if (genre.isEmpty()) genre = book.genre
    }
    fun edited() = book.copy(
        title = title.trim(), author = author.trim(), year = year.trim(),
        ddc = if (ddc.isBlank()) "" else CallNumber.cleanDdc(ddc), copies = copies, fiction = fiction, genre = genre,
        status = if (book.status == Status.NOT_FOUND && ddc.isNotBlank()) Status.FOUND else book.status,
        source = if (ddc != book.ddc) Source.EDITED else book.source,
    )

    val context = LocalContext.current
    val recording by produceState<String?>(null, book.title, book.author) {
        value = withContext(Dispatchers.IO) { Listen.find(context, book) }
    }
    // Follows the numbers as they are typed, until set here against them.
    val guess = Book(id = 0, lc = book.lc, ddc = ddc).fictionGuess
    val isFiction = fiction ?: guess
    // General fiction is chosen as FICTION, not "", so a later lookup leaves it be.
    val codes = listOf(Shelf.FICTION) + Shelf.genres
    val names = listOf(stringResource(R.string.section_fiction)) + stringArrayResource(R.array.genres)
    val current = codes.indexOf(genre.takeIf { it in Shelf.genres } ?: Shelf.FICTION)

    EInkDialog(onDismiss = dismiss) {
        // Its own ArmedScope: the dialog is a window of its own, so a tap elsewhere in it
        // reaches only a scope inside it. Delete stays armed until that tap, Back or leaving.
        ArmedScope(Modifier.fillMaxWidth()) {
            Column {
                var armed by rememberArmedFlag()
                // The book's page turns like any list here when it is taller than the screen; Save and
                // Cancel stay under it.
                PagedColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    item(key = "title") {
                        Field(title, { title = it }, R.string.field_title)
                        Field(author, { author = it }, R.string.field_author)
                        if (!titled) Note(stringResource(R.string.edit_needs_title))
                    }
                    item(key = "numbers") {
                        Field(year, { year = it }, R.string.field_year, KeyboardType.Number)
                        if (!yearOk) Note(stringResource(R.string.edit_bad_year))
                        Field(ddc, { ddc = it }, R.string.field_dewey, KeyboardType.Decimal)
                        if (!ddcOk) Note(stringResource(R.string.edit_bad_dewey))
                    }
                    item(key = "copies") {
                        LabelRow(stringResource(R.string.field_copies)) {
                            SmallButton("−") { if (copies > 1) copies-- }
                            TextMMD(
                                text = copies.toString(), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(min = 40.dp),
                            )
                            SmallButton("+") { copies++ }
                        }
                    }
                    item(key = "fiction") {
                        LabelRow(stringResource(R.string.field_fiction)) {
                            SmallButton(stringResource(if (isFiction) R.string.yes else R.string.no)) {
                                fiction = (!isFiction).takeIf { it != guess }
                            }
                        }
                    }
                    if (isFiction) {
                        item(key = "genre") {
                            LabelRow(stringResource(R.string.field_genre)) {
                                SmallButton(names[current], filled = picking) { picking = !picking }
                            }
                        }
                        if (picking) {
                            items(codes.size, key = { "genre-" + codes[it] }) { i ->
                                if (i != current) {
                                    DialogButton(names[i]) { genre = codes[i]; picking = false }
                                }
                            }
                        }
                    }
                    item(key = "ids") {
                        val ids = listOfNotNull(
                            book.isbn.takeIf { it.isNotEmpty() }?.let { "ISBN $it" },
                            book.lccn.takeIf { it.isNotEmpty() }?.let { "LCCN $it" },
                        ).joinToString("  ·  ")
                        Column(Modifier.padding(vertical = 6.dp)) {
                            if (ids.isNotEmpty()) Note(ids)
                            if (book.source.isNotEmpty()) {
                                val words = mapOf(
                                    Source.BY_HAND to stringResource(R.string.source_by_hand),
                                    Source.EDITED to stringResource(R.string.source_edited),
                                    Source.IMPORTED to stringResource(R.string.source_imported),
                                    Source.OTHER_EDITION to stringResource(R.string.source_other_edition),
                                )
                                Note(stringResource(R.string.source, Source.shown(book.source) { words[it] }))
                            }
                        }
                    }
                    // Listen only when Audio Reader has this book to play.
                    recording?.let { key ->
                        item(key = "listen") { DialogButton(stringResource(R.string.listen)) { Listen.open(context, key); dismiss() } }
                    }
                    if (book.isbn.isNotEmpty() || book.lccn.isNotEmpty()) {
                        item(key = "again") {
                            DialogButton(stringResource(R.string.look_again)) {
                                if (!(yearOk && ddcOk && titled)) return@DialogButton
                                lib.update(edited()); lib.retry(book.id); dismiss()
                            }
                        }
                    }
                    // Last, after everything that only adjusts.
                    item(key = "delete") {
                        DialogButton(stringResource(if (armed) R.string.delete_armed else R.string.delete), filled = armed) {
                            if (armed) { lib.delete(book.id); dismiss() } else armed = true
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    Pair(stringResource(R.string.save), Modifier.weight(1f), filled = true) {
                        if (yearOk && ddcOk && titled) { lib.update(edited()); dismiss() }
                    }
                    Pair(stringResource(R.string.cancel), Modifier.weight(1f), onClick = dismiss)
                }
            }
        }
    }
}

/** A label on the left and its control on the right, a row high enough to press. */
@Composable
private fun LabelRow(label: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        TextMMD(text = label, modifier = Modifier.weight(1f))
        control()
    }
}

/**
 * Nextcloud: sign in by typing the server address, the login name and an app password (the
 * first choice, with a Test button), by scanning the QR code Nextcloud shows beside a new app
 * password, or through the server's own page in the browser (the last choice). Where Home holds
 * the phone's Nextcloud account, one row uses that one instead (cloud/HomeAccount.kt).
 */
@Composable
fun CloudDialog(lib: Library, dismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by lib.account.collectAsStateWithLifecycle()
    val folder by lib.folder.collectAsStateWithLifecycle()
    val state by lib.syncState.collectAsStateWithLifecycle()
    val last by lib.lastSync.collectAsStateWithLifecycle()
    val homeWho by lib.homeWho.collectAsStateWithLifecycle()
    val homeNotices by lib.homeNotices.collectAsStateWithLifecycle()
    // Whether Home has an account for this app: asked off the main thread when the dialog opens,
    // and again on each change notice from Home.
    var homeAvailable by remember { mutableStateOf(false) }
    LaunchedEffect(homeNotices, account, homeWho) {
        homeAvailable = homeWho == null && withContext(Dispatchers.IO) { HomeAccount.available(context) }
    }
    var browserWait by remember { mutableStateOf<Job?>(null) }
    // https always; a debug build also takes plain http to a test server on the desk (10.0.2.2).
    val plainOk = { base: String -> LoginFlow.allowed(base, BuildConfig.DEBUG) }

    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var waiting by remember { mutableStateOf(false) }
    var checkingNow by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var newFolder by remember(folder) { mutableStateOf(folder) }
    val noBrowser = stringResource(R.string.cloud_no_browser)
    val unreachable = stringResource(R.string.cloud_unreachable)
    val notLogin = stringResource(R.string.cloud_qr_not_login)
    val noServer = stringResource(R.string.cloud_no_server)
    val missing = stringResource(R.string.cloud_missing)
    val testGood = stringResource(R.string.cloud_test_good)
    val problemText = mapOf(
        Problem.BAD_ADDRESS to stringResource(R.string.cloud_bad_address),
        Problem.PLAIN_HTTP to stringResource(R.string.cloud_plain_http),
        Problem.NOT_FOUND to stringResource(R.string.cloud_not_found),
        Problem.UNREACHABLE to stringResource(R.string.cloud_unreachable),
        Problem.CERTIFICATE to stringResource(R.string.cloud_certificate),
        Problem.NOT_NEXTCLOUD to stringResource(R.string.cloud_not_nextcloud),
        Problem.WRONG_PASSWORD to stringResource(R.string.cloud_refused),
        Problem.OTHER to stringResource(R.string.cloud_other),
    )
    val plainServer = stringResource(R.string.cloud_plain_http)
    val checking = stringResource(R.string.cloud_checking)
    val refused = stringResource(R.string.cloud_refused)
    var qr by remember { mutableStateOf(false) }
    var cameraRefusedForGood by remember { mutableStateOf(false) }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        qr = it
        val activity = context as? android.app.Activity
        cameraRefusedForGood = !it && activity != null &&
            !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
    }

    EInkDialog(onDismiss = dismiss) {
        // One tall item: a screen that cannot hold it all reads it a screen at a time.
        PagedColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) { item {
            Title(stringResource(R.string.cloud_heading))
            val a = account
            val fromHome = homeWho != null
            // Pressed: Home is asked once more, and its account takes the place of this app's own.
            fun useHome() {
                browserWait?.cancel()
                waiting = false
                scope.launch {
                    val held = withContext(Dispatchers.IO) { HomeAccount.read(context) }
                    if (held == null) homeAvailable = false else { problem = null; qr = false; lib.useHome(held) }
                }
            }
            if (a == null && fromHome) {
                // Home signed out, or is gone: so is this app, quietly, until the same account is back there.
                Note(stringResource(R.string.home_account_signed_out, stringResource(R.string.home_account_books)))
                Spacer(Modifier.height(6.dp))
                DialogButton(stringResource(R.string.home_account_stop)) { lib.stopHome() }
            } else if (a != null) {
                val shown = shownServer(a.server)
                Note(
                    if (fromHome) stringResource(R.string.home_account_in_use, a.user, shown)
                    else stringResource(R.string.cloud_signed_in, a.user, shown)
                )
                Note(
                    when (state) {
                        Library.SyncState.SYNCING -> stringResource(R.string.cloud_syncing)
                        Library.SyncState.FAILED -> stringResource(R.string.cloud_failed)
                        else -> if (last == 0L) "" else stringResource(
                            R.string.cloud_last, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last))
                        )
                    }
                )
                Spacer(Modifier.height(6.dp))
                Field(newFolder, { newFolder = it }, R.string.cloud_folder, caps = KeyboardCapitalization.None)
                Note(stringResource(R.string.cloud_folder_note))
                Spacer(Modifier.height(6.dp))
                if (newFolder.trim().trim('/') != folder) {
                    DialogButton(stringResource(R.string.cloud_use_folder), filled = true) { lib.setFolder(newFolder) }
                }
                DialogButton(stringResource(R.string.cloud_sync_now), filled = true) { lib.syncNow() }
                if (fromHome) {
                    DialogButton(stringResource(R.string.home_account_stop)) { lib.stopHome() }
                } else {
                    if (homeAvailable) DialogButton(stringResource(R.string.home_account_use)) { useHome() }
                    DialogButton(stringResource(R.string.cloud_sign_out)) { lib.signOut() }
                }
            } else {
                Note(stringResource(R.string.cloud_explain))
                Spacer(Modifier.height(6.dp))
                if (homeAvailable) DialogButton(stringResource(R.string.home_account_use), filled = true) { useHome() }
                if (qr) {
                    Note(stringResource(R.string.cloud_qr_note))
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.fillMaxWidth().height(180.dp).clipToBounds().background(Color.Black)) {
                        Scanner(Modifier.fillMaxSize(), torch = false, formats = setOf(BarcodeReader.Format.QR_CODE)) { code ->
                            val got = LoginFlow.fromQr(code.text)
                            if (got == null) {
                                problem = notLogin
                            } else if (!checkingNow) {
                                // Asked once, as a typed sign-in is, before it is kept and the
                                // catalog goes up to it.
                                qr = false
                                checkingNow = true
                                problem = checking
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) { NextcloudCheck.run(got.server, got.user, got.password, plainOk) }
                                    checkingNow = false
                                    when (result) {
                                        is CheckResult.Good -> { problem = null; lib.signIn(result.account) }
                                        is CheckResult.Bad -> problem = problemText[result.problem]
                                    }
                                }
                            }
                        }
                    }
                    problem?.let { Note(it) }
                    Spacer(Modifier.height(6.dp))
                    DialogButton(stringResource(R.string.cancel)) { qr = false; problem = null }
                    return@item
                }
                Field(server, { server = it; problem = null }, R.string.cloud_server, KeyboardType.Uri, KeyboardCapitalization.None)
                Field(user, { user = it; problem = null }, R.string.cloud_user, caps = KeyboardCapitalization.None)
                Field(password, { password = it; problem = null }, R.string.cloud_app_password, KeyboardType.Password, KeyboardCapitalization.None, secret = true)
                Note(stringResource(R.string.cloud_app_password_note))
                problem?.let { Note(it) }
                if (waiting) Note(stringResource(R.string.cloud_waiting))
                Spacer(Modifier.height(6.dp))
                // The typed sign-in: the server is asked once. Test stops there; Sign in keeps a good one.
                fun typedCheck(keep: Boolean) {
                    if (server.isBlank() || user.isBlank() || password.isEmpty()) { problem = missing; return }
                    if (checkingNow) return
                    checkingNow = true
                    problem = checking
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { NextcloudCheck.run(server, user, password, plainOk) }
                        checkingNow = false
                        when (result) {
                            is CheckResult.Good -> if (keep) { problem = null; lib.signIn(result.account) } else problem = testGood
                            is CheckResult.Bad -> problem = problemText[result.problem]
                        }
                    }
                }
                DialogButton(stringResource(R.string.cloud_sign_in), filled = true) { typedCheck(keep = true) }
                DialogButton(stringResource(R.string.cloud_test)) { typedCheck(keep = false) }
                if (hasCamera(context)) DialogButton(stringResource(R.string.cloud_scan_qr)) {
                    problem = null
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) qr = true
                    else if (cameraRefusedForGood) openAppSettings(context)
                    else askCamera.launch(Manifest.permission.CAMERA)
                }
                if (cameraRefusedForGood) Note(stringResource(R.string.camera_refused))
                // The second choice: only the address is typed, and the server's own page does the rest.
                DialogButton(stringResource(R.string.cloud_browser)) {
                    if (server.isBlank()) { problem = noServer; return@DialogButton }
                    if (!plainOk(LoginFlow.normalize(server))) { problem = plainServer; return@DialogButton }
                    if (waiting) return@DialogButton
                    browserWait = scope.launch {
                        val started = runCatching { withContext(Dispatchers.IO) { LoginFlow.start(server) } }.getOrNull()
                        if (started == null) { problem = unreachable; return@launch }
                        // Only a real browser: the system's WebView shell answers a web address on some
                        // phones and then crashes. With none, the typed way above is the one to use.
                        val opened = hasRealBrowser(context, started.loginUrl) && runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(started.loginUrl)))
                        }.isSuccess
                        if (!opened) { problem = noBrowser; return@launch }
                        waiting = true
                        // The server gives twenty minutes to finish signing in.
                        repeat(600) {
                            delay(2000)
                            val got = runCatching { withContext(Dispatchers.IO) { LoginFlow.poll(started)?.let(LoginFlow::withUid) } }.getOrNull()
                            if (got != null) { waiting = false; lib.signIn(got); return@launch }
                        }
                        waiting = false
                    }
                }
            }
            }
        }
        DialogButton(stringResource(R.string.close), onClick = dismiss)
    }
}

/** A full-width button inside a dialog. */
@Composable
fun DialogButton(text: String, filled: Boolean = false, onClick: () -> Unit) {
    Choice(text, filled, Modifier.fillMaxWidth().padding(vertical = 3.dp), onClick)
}

/** A [DialogButton] that shares its row with one other. */
@Composable
private fun Pair(text: String, modifier: Modifier, filled: Boolean = false, onClick: () -> Unit) {
    Choice(text, filled, modifier.padding(3.dp), onClick)
}


/** A book with nothing to look it up by: a title and an author, and the rest on its own page. */
@Composable
fun ByHandDialog(lib: Library, dismiss: () -> Unit, added: (Long) -> Unit) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var untitled by remember { mutableStateOf(false) }
    val field = remember { FocusRequester() }

    EInkDialog(onDismiss = dismiss) {
        Title(stringResource(R.string.by_hand_heading))
        // The field is what the dialog is for: it takes the focus as it opens and the keyboard
        // comes up. Asked from inside the dialog, a frame after it is drawn: the field lives in
        // the dialog's own window, which a request from the screen beneath does not reach.
        val keyboardNow = LocalSoftwareKeyboardController.current
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { field.requestFocus() }
            keyboardNow?.show()
        }
        Note(stringResource(R.string.by_hand_note))
        Spacer(Modifier.height(6.dp))
        Field(title, { title = it; untitled = false }, R.string.field_title, caps = KeyboardCapitalization.Words, modifier = Modifier.focusRequester(field))
        if (untitled) Note(stringResource(R.string.edit_needs_title))
        Field(author, { author = it }, R.string.field_author, caps = KeyboardCapitalization.Words)
        Spacer(Modifier.height(6.dp))
        DialogButton(stringResource(R.string.add), filled = true) {
            if (title.isNotBlank()) { added(lib.addByHand(title, author).id); dismiss() } else untitled = true
        }
        DialogButton(stringResource(R.string.close), onClick = dismiss)
    }
}
