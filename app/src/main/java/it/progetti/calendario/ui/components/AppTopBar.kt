package it.progetti.calendario.ui.components

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing

/**
 * BARRA IN ALTO, uguale in tutte le schermate (bibbia §8): alta [Sizes.TopBar]; a sinistra l'icona
 * ([TopBarIcon]: menu, indietro o chiudi), il cui disegno cade a 16 punti dal bordo; poi il contenuto.
 * A destra il contenuto finisce a 16 punti dal bordo VISIBILE: margine `L` per testi e pulsanti disegnati,
 * `XS` se in fondo ci sono icone ([endsWithIcons]), perché l'area di tocco di un'icona ha già 12 punti di aria.
 */
@Composable
fun AppTopBar(
    navigation: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    endsWithIcons: Boolean = false,
    content: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(Sizes.TopBar)
            .padding(start = Spacing.XS, end = if (endsWithIcons) Spacing.XS else Spacing.L),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigation()
        content()
    }
}

/** Icona toccabile della barra in alto (area 48, icona 24 nel colore del testo). */
@Composable
fun TopBarIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = description) }
}

/**
 * Titolo della barra in alto, a puntini e su una riga: comincia a 56 punti dal bordo (icona 4 + 48, più
 * [Spacing.XS]) in ogni schermata, come il nome del mese.
 */
@Composable
fun TopBarTitle(text: String, style: TextStyle, modifier: Modifier = Modifier) {
    Text(text, style = style, maxLines = 1, modifier = modifier.semantics { heading() }.padding(horizontal = Spacing.XS))
}
