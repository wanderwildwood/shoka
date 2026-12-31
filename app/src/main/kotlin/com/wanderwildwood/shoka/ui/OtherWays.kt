package com.wanderwildwood.shoka.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mudita.mmd.components.text.TextMMD
import com.wanderwildwood.shoka.R

/** What to do for a book with no barcode. [readNumber] is null while there is no camera to read with. */
@Composable
internal fun OtherWaysDialog(readNumber: (() -> Unit)?, typeNumber: () -> Unit, searchTitle: () -> Unit, dismiss: () -> Unit) {
    EInkDialog(onDismiss = dismiss) {
        TextMMD(text = stringResource(R.string.no_barcode), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(10.dp))
        val ways = listOfNotNull(
            readNumber?.let { R.string.read_number to it },
            R.string.type_number to typeNumber,
            R.string.search_title to searchTitle,
        )
        // As tall as its few buttons; on the phone's side, where they don't fit, they scroll.
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            ways.forEach { (label, go) ->
                HouseButton(stringResource(label), go, Modifier.fillMaxWidth())
                Spacer(Modifier.height(DIALOG_GAP))
            }
        }
        HouseButton(stringResource(R.string.cancel), dismiss, Modifier.fillMaxWidth())
    }
}

/** The camera's light: a round sign on the picture, black on white, the other way about while on. */
@Composable
internal fun CameraLight(on: Boolean, modifier: Modifier, toggle: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surface
    Box(
        modifier.size(48.dp).clip(CircleShape).background(if (on) ink else paper)
            .border(2.dp, if (on) paper else ink, CircleShape)
            .toggleable(value = on, role = Role.Switch) { toggle() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Light, stringResource(R.string.light), Modifier.size(24.dp), tint = if (on) paper else ink)
    }
}
