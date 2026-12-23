package it.progetti.calendario.ui.event

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerColors
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import it.progetti.calendario.ui.components.PillKind
import it.progetti.calendario.ui.components.NothingDialog
import it.progetti.calendario.ui.components.DialogAction
import it.progetti.calendario.ui.theme.Elevation
import it.progetti.calendario.R
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.mediumLabel
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/*
 * Controlli del modulo nei colori di Nothing (bibbia §8): piatti, monocromi, con una regola sola
 * per i colori — la SCELTA attiva è in negativo (come la voce attiva della barra in basso),
 * OGGI e l'azione principale ("OK") sono rossi.
 */


/** Interruttore: acceso rosso, spento grigio con bordo sottile. [onCheckedChange] null: lo comanda la riga che lo contiene. */
@Composable
internal fun NothingSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?) {
    val extra = LocalExtraColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Palette.OnRed,
            checkedTrackColor = Palette.Red,
            checkedBorderColor = Palette.Red,
            uncheckedThumbColor = extra.secondaryText,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = extra.outline,
        ),
    )
}

/** Menu a tendina piatto: pannello grigio con bordo sottile, senza ombra. */
@Composable
internal fun NothingMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Radius.L),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = Elevation.None,
        shadowElevation = Elevation.None,
        border = BorderStroke(Spacing.Hairline, LocalExtraColors.current.outline),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun nothingDatePickerColors(): DatePickerColors {
    val extra = LocalExtraColors.current
    val fg = MaterialTheme.colorScheme.onBackground
    val bg = MaterialTheme.colorScheme.background
    return DatePickerDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        titleContentColor = extra.secondaryText,
        headlineContentColor = fg,
        weekdayContentColor = extra.secondaryText,
        navigationContentColor = fg,
        yearContentColor = fg,
        currentYearContentColor = Palette.Red,
        selectedYearContentColor = bg,
        selectedYearContainerColor = fg,
        dayContentColor = fg,
        selectedDayContentColor = bg,
        selectedDayContainerColor = fg,
        todayContentColor = Palette.Red,
        todayDateBorderColor = Palette.Red,
        dividerColor = extra.divider,
    )
}

/** Calendarietto: giorno scelto in negativo, oggi in rosso, data in alto a puntini. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NothingDatePicker(state: DatePickerState) {
    val colors = nothingDatePickerColors()
    DatePicker(
        state = state,
        colors = colors,
        // Niente "Seleziona data" in alto e niente matita per scrivere la data a mano (piano 1.4)
        title = null,
        showModeToggle = false,
        headline = {
            val date = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate() }
            Text(
                date?.mediumLabel()?.uppercase().orEmpty(),
                style = MaterialTheme.typography.headlineSmall,
                color = colors.headlineContentColor,
                maxLines = 1,
                modifier = Modifier.padding(start = Spacing.XXL, end = Spacing.M, bottom = Spacing.M),
            )
        },
    )
}

/**
 * Stato del calendarietto sul giorno [initial], con la lingua che fa partire la settimana dal giorno
 * giusto per il telefono (vedi [AppClock.pickerLocale]). Il calendarietto lavora in millisecondi UTC a mezzanotte.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberNothingDatePickerState(initial: LocalDate): DatePickerState = remember(initial) {
    DatePickerState(locale = AppClock.pickerLocale, initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
}

/** Finestra con il calendarietto (finestra unica dell'app, larga); [onPick] riceve il giorno scelto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NothingDatePickerDialog(initial: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberNothingDatePickerState(initial)
    NothingDialog(
        onDismiss = onDismiss,
        wide = true,
        actions = listOf(
            DialogAction(stringResource(R.string.common_cancel), PillKind.Neutral, onClick = onDismiss),
            DialogAction(stringResource(R.string.common_ok), PillKind.Primary) {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss()
            },
        ),
        content = { NothingDatePicker(state) },
    )
}

/**
 * Finestra con l'orologio a puntini ([DotTimePicker], piano 1.9); [onPick] riceve l'ora scelta.
 * Orologio a 12 o 24 ore come il telefono.
 */
@Composable
internal fun NothingTimePickerDialog(initial: LocalTime, onDismiss: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberDotTimeState(initial)
    NothingDialog(
        onDismiss = onDismiss,
        actions = listOf(
            DialogAction(stringResource(R.string.common_cancel), PillKind.Neutral, onClick = onDismiss),
            DialogAction(stringResource(R.string.common_ok), PillKind.Primary) { onPick(state.time) },
        ),
        content = { DotTimePicker(state) },
    )
}
