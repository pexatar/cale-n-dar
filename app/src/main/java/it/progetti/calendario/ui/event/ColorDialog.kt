package it.progetti.calendario.ui.event

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import it.progetti.calendario.R
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.ui.components.DialogAction
import it.progetti.calendario.ui.components.NothingDialog
import it.progetti.calendario.ui.components.PillKind
import it.progetti.calendario.ui.eventColorName
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.theme.readableTextColor

private const val COLORS_PER_ROW = 4

/**
 * Finestra dei colori di un evento (bibbia §8, piano 3.4): il nome del colore scelto e i quadratini, il primo è quello del
 * calendario ([onPick] riceve null). La scelta vale solo con OK.
 */
@Composable
internal fun ColorDialog(current: EventColor?, calendar: CalendarInfo, onDismiss: () -> Unit, onPick: (EventColor?) -> Unit) {
    val res = LocalResources.current
    var picked by rememberSaveable { mutableStateOf(current) }
    NothingDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.color_title),
        text = eventColorName(res, picked, calendar),
        actions = listOf(
            DialogAction(stringResource(R.string.common_cancel), PillKind.Neutral, onClick = onDismiss),
            DialogAction(stringResource(R.string.common_ok), PillKind.Primary) { onPick(picked) },
        ),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.S)) {
            (listOf<EventColor?>(null) + calendar.eventColors).chunked(COLORS_PER_ROW).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.S)) {
                    row.forEach { option ->
                        ColorOption(Color(option?.color ?: calendar.color), eventColorName(res, option, calendar), selected = option?.key == picked?.key && (option == null) == (picked == null)) {
                            picked = option
                        }
                    }
                }
            }
        }
    }
}

/** Un colore: area di tocco 48, quadratino 28; quello scelto ha il segno e un bordo intorno. */
@Composable
private fun ColorOption(color: Color, name: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(Sizes.TouchTarget)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(Sizes.ColorChoiceRing).border(Spacing.XXS, MaterialTheme.colorScheme.onBackground, RoundedCornerShape(Radius.L)))
        Box(Modifier.size(Sizes.ColorChoice).background(color, RoundedCornerShape(Radius.M)), contentAlignment = Alignment.Center) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = color.readableTextColor(), modifier = Modifier.size(Sizes.IconSmall))
        }
    }
}
