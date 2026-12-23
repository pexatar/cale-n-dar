package it.progetti.calendario.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.DotSmiley
import it.progetti.calendario.ui.components.PillButton
import it.progetti.calendario.ui.components.PillKind
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing

/** Schermata mostrata finché l'utente non concede l'accesso ai calendari. */
@Composable
fun PermissionScreen(onResult: () -> Unit) {
    val context = LocalContext.current
    var attempts by rememberSaveable { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        attempts++
        onResult()
    }
    PermissionContent(
        // Dopo due rifiuti Android non mostra più la richiesta: serve passare dalle impostazioni
        showSettings = attempts >= 2,
        onAllow = { launcher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) },
        onSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null)),
            )
        },
    )
}

/**
 * Disegno del benvenuto (bibbia §8): faccina, "CIAO" a puntini, spiegazione, pulsante a pillola principale a tutta
 * larghezza; dopo due rifiuti, sotto, il pulsante neutro per le impostazioni. Solo disegno.
 */
@Composable
internal fun PermissionContent(showSettings: Boolean, onAllow: () -> Unit, onSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding().padding(Spacing.XXXL),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DotSmiley(size = Sizes.SmileyLarge)
        Spacer(Modifier.height(Spacing.XXXL))
        Text(stringResource(R.string.permission_hello).uppercase(), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(Spacing.L))
        Text(
            stringResource(R.string.permission_text),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.height(Spacing.XXXL))
        PillButton(stringResource(R.string.permission_allow), PillKind.Primary, onAllow, Modifier.fillMaxWidth())
        if (showSettings) {
            Spacer(Modifier.height(Spacing.S))
            PillButton(stringResource(R.string.permission_settings), PillKind.Neutral, onSettings, Modifier.fillMaxWidth())
        }
    }
}
