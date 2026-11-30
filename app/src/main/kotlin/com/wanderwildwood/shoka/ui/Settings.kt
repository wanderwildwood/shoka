package com.wanderwildwood.shoka.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mudita.mmd.components.switcher.SwitchMMD
import com.mudita.mmd.components.text.TextMMD
import com.mudita.mmd.components.top_app_bar.TopAppBarMMD
import com.wanderwildwood.shoka.ExportFormat
import com.wanderwildwood.shoka.Library
import com.wanderwildwood.shoka.LibraryFormat
import com.wanderwildwood.shoka.Skipped
import com.wanderwildwood.shoka.R
import com.wanderwildwood.shoka.cloud.shownServer
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState

/**
 * Behind the cog: the Nextcloud the catalog syncs with, and the library out to a file and back (LibraryThing, Goodreads, StoryGraph, CSV, JSON). What a save or a read did stays under its row until the next one.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(lib: Library, onBack: () -> Unit, onAbout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account by lib.account.collectAsStateWithLifecycle()
    val folder by lib.folder.collectAsStateWithLifecycle()
    val homeWho by lib.homeWho.collectAsStateWithLifecycle()
    val books by lib.books.collectAsStateWithLifecycle()
    var cloud by rememberSaveable { mutableStateOf(false) }
    var exported by rememberSaveable { mutableStateOf<String?>(null) }
    var imported by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var formatIndex by rememberSaveable { mutableStateOf(0) }
    var skipped by remember { mutableStateOf<List<Skipped>>(emptyList()) }
    var showSkipped by rememberSaveable { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    val saved: (Uri?) -> Unit = { uri ->
        if (uri != null) scope.launch {
            val n = lib.export(uri, ExportFormat.entries[formatIndex])
            exported = if (n == null) context.getString(R.string.export_failed)
            else context.resources.getQuantityString(R.plurals.exported, n, n)
        }
    }
    // The file's type is fixed when the screen for naming it is asked for, so one for each.
    val saveCsv = rememberLauncherForActivityResult(FilesCreateDocument(ExportFormat.SPREADSHEET.mime), saved)
    val saveTsv = rememberLauncherForActivityResult(FilesCreateDocument(ExportFormat.LIBRARYTHING.mime), saved)
    val saveJson = rememberLauncherForActivityResult(FilesCreateDocument(ExportFormat.JSON.mime), saved)
    val load = rememberLauncherForActivityResult(FilesOpenDocument(writable = false)) { uri ->
        if (uri != null) scope.launch {
            val r = lib.import(uri)
            skipped = r?.skipped.orEmpty()
            imported = resultLine(context, r)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).systemBarsPadding()) {
        TopAppBarMMD(
            title = { TextMMD(text = stringResource(R.string.settings)) },
            navigationIcon = { BarButton(Icons.Back, stringResource(R.string.back), onBack) },
            actions = { BarButton(Icons.Info, stringResource(R.string.about), onAbout) },
        )
        PagedColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp)) {
            item(key = "cloud") {
                val a = account
                val fromHome = homeWho != null
                SettingRow(
                    stringResource(R.string.cloud_heading),
                    when {
                        a == null && fromHome ->
                            stringResource(R.string.home_account_signed_out, stringResource(R.string.home_account_books))
                        a == null -> stringResource(R.string.cloud_off)
                        fromHome -> stringResource(R.string.home_account_in_use, a.user, shownServer(a.server))
                        else -> stringResource(R.string.cloud_signed_in_folder, a.user, shownServer(a.server), folder)
                    },
                ) { cloud = true }
            }
            item(key = "export") {
                SettingRow(
                    stringResource(R.string.export_title),
                    exported ?: pluralStringResource(R.plurals.book_count, books.size, books.size),
                ) { choosing = true }
            }
            item(key = "import") {
                SettingRow(stringResource(R.string.import_title), imported ?: stringResource(R.string.import_note)) {
                    load.launch(arrayOf("text/*", "application/json", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
                }
            }
            if (skipped.isNotEmpty()) {
                item(key = "skipped") {
                    SettingRow(stringResource(R.string.skipped_title), stringResource(R.string.import_skipped, skipped.size)) { showSkipped = true }
                }
            }
            item(key = "turn") {
                val turn by lib.turnWithPhone.collectAsStateWithLifecycle()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { role = Role.Switch; toggleableState = ToggleableState(turn) }.clickable { lib.setTurnWithPhone(!turn) }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextMMD(
                        text = stringResource(R.string.turn_with_phone), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(16.dp))
                    // The whole row takes the press.
                    SwitchMMD(checked = turn, onCheckedChange = null)
                }
            }
            item(key = "dark") {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { role = Role.Switch; toggleableState = ToggleableState(DarkMode.on) }.clickable { DarkMode.set(context, !DarkMode.on) }
                        .padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        TextMMD(
                            text = stringResource(R.string.settings_dark), style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    SwitchMMD(checked = DarkMode.on, onCheckedChange = null)
                }
            }
        }
    }

    if (cloud) CloudDialog(lib) { cloud = false }
    if (choosing) {
        ExportDialog(dismiss = { choosing = false }) { f ->
            choosing = false
            formatIndex = f.ordinal
            when (f) {
                ExportFormat.SPREADSHEET, ExportFormat.GOODREADS -> saveCsv.launch(f.fileName)
                ExportFormat.LIBRARYTHING -> saveTsv.launch(f.fileName)
                ExportFormat.JSON -> saveJson.launch(f.fileName)
            }
        }
    }
    if (showSkipped && skipped.isNotEmpty()) SkippedDialog(skipped) { showSkipped = false }
}

/** The line under the import row: "712 books added, 9 already here, 3 skipped", or what went wrong. */
private fun resultLine(context: Context, r: Library.Imported?): String {
    val res = context.resources
    return when {
        r == null -> res.getString(R.string.import_failed)
        r.format == LibraryFormat.UNKNOWN -> res.getString(R.string.import_unknown)
        r.read == 0 -> res.getString(R.string.import_none)
        else -> {
            val parts = mutableListOf(res.getQuantityString(R.plurals.import_added, r.added, r.added))
            if (r.already > 0) parts.add(res.getString(R.string.import_already, r.already))
            if (r.skipped.isNotEmpty()) parts.add(res.getString(R.string.import_skipped, r.skipped.size))
            parts.joinToString(", ")
        }
    }
}

/** A row that says what it is and, under it, what it is set to or what it last did. */
@Composable
private fun SettingRow(title: String, value: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp)) {
        TextMMD(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        if (value != null) TextMMD(text = value, style = MaterialTheme.typography.labelSmall)
    }
}
