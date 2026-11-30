package com.wanderwildwood.shoka.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.shoka.ExportFormat
import com.wanderwildwood.shoka.R
import com.wanderwildwood.shoka.SkipReason
import com.wanderwildwood.shoka.Skipped

/** Which file to save the library as: one press each, then the phone's own "save as" screen. */
@Composable
fun ExportDialog(dismiss: () -> Unit, pick: (ExportFormat) -> Unit) {
    EInkDialog(onDismiss = dismiss) {
        TextMMD(text = stringResource(R.string.export_heading), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(10.dp))
        // The choices turn a page when the window is short (the phone on its side); Cancel stays under them.
        val formats = ExportFormat.entries
        PagedColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            items(formats.size) { i ->
                val f = formats[i]
                val (label, note) = when (f) {
                    ExportFormat.SPREADSHEET -> R.string.export_fmt_sheet to R.string.export_fmt_sheet_note
                    ExportFormat.GOODREADS -> R.string.export_fmt_goodreads to R.string.export_fmt_goodreads_note
                    ExportFormat.LIBRARYTHING -> R.string.export_fmt_librarything to null
                    ExportFormat.JSON -> R.string.export_fmt_json to R.string.export_fmt_json_note
                }
                HouseButton(
                    stringResource(label), { pick(f) }, Modifier.fillMaxWidth(),
                    note = note?.let { stringResource(it) },
                )
                Spacer(Modifier.height(DIALOG_GAP))
            }
        }
        HouseButton(stringResource(R.string.cancel), dismiss, Modifier.fillMaxWidth())
    }
}

/** The rows an import left out, and why, a page at a time. */
@Composable
fun SkippedDialog(skipped: List<Skipped>, dismiss: () -> Unit) {
    EInkDialog(onDismiss = dismiss) {
        TextMMD(text = stringResource(R.string.skipped_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        PagedColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            items(skipped.size) { i ->
                val s = skipped[i]
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    TextMMD(text = stringResource(R.string.skipped_row, s.row), fontWeight = FontWeight.Medium)
                    TextMMD(
                        text = stringResource(
                            when (s.reason) {
                                SkipReason.NO_TITLE -> R.string.skipped_no_title
                                SkipReason.NOT_A_BOOK -> R.string.skipped_not_book
                                SkipReason.CUT_SHORT -> R.string.skipped_cut_short
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                DottedRule(start = 0.dp)
            }
        }
        Spacer(Modifier.height(10.dp))
        HouseButton(stringResource(R.string.close), dismiss, Modifier.fillMaxWidth())
    }
}
