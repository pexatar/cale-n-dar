package it.progetti.calendario.ui.components

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing

/**
 * Tipo di pulsante (bibbia §8): il rosso è solo per l'azione principale.
 * - [Primary]: rosso pieno (OK, Elimina, l'azione per cui si è aperta la finestra);
 * - [Neutral]: grigio con bordo sottile (Annulla, alternative);
 * - [NeutralDestructive]: grigio con la scritta rossa, per una seconda azione che cancella (es. "Tutte le ripetizioni").
 */
enum class PillKind { Primary, Neutral, NeutralDestructive }

/** Pulsante a pillola della bibbia: alto 48, scritta MAIUSCOLA `labelLarge` come le voci della barra in basso. */
@Composable
fun PillButton(label: String, kind: PillKind, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val extra = LocalExtraColors.current
    val background = if (kind == PillKind.Primary) Palette.Red else MaterialTheme.colorScheme.surfaceContainerHighest
    val content = when (kind) {
        PillKind.Primary -> Palette.OnRed
        PillKind.Neutral -> MaterialTheme.colorScheme.onBackground
        PillKind.NeutralDestructive -> Palette.Red
    }
    Box(
        modifier
            .height(Sizes.TouchTarget)
            .clip(CircleShape)
            .background(background)
            .then(if (kind == PillKind.Primary) Modifier else Modifier.border(Spacing.Hairline, extra.outline, CircleShape))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.L),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Un'azione della finestra. [note]: avviso piccolo e grigio sotto il suo pulsante (solo con i pulsanti uno sotto l'altro). */
class DialogAction(val label: String, val kind: PillKind, val note: String? = null, val onClick: () -> Unit)

/**
 * FINESTRA DI CONFERMA, uguale per tutta l'app (bibbia §8, piano 1.2): pannello piatto `ContainerHigh` con raggio
 * `XL` e bordo sottile, niente ombra; titolo a puntini MAIUSCOLO (breve); testo nel font di sistema; [content]
 * facoltativo (es. l'orologio); pulsanti a pillola. Con due azioni stanno affiancate (l'azione principale a destra,
 * sotto il pollice); con tre o più una sotto l'altra, la neutra in fondo.
 * [wide]: per un contenuto largo (il calendarietto vuole circa 360 punti) la finestra occupa lo schermo meno
 * un margine `L` per lato, invece della larghezza standard di Android (circa due terzi dello schermo).
 */
@Composable
fun NothingDialog(
    onDismiss: () -> Unit,
    actions: List<DialogAction>,
    title: String? = null,
    text: String? = null,
    wide: Boolean = false,
    content: (@Composable () -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = !wide)) {
        Box(if (wide) Modifier.padding(horizontal = Spacing.L) else Modifier) { NothingDialogPanel(actions, title, text, content) }
    }
}

/** Il pannello della finestra, separato da [Dialog] per poterlo disegnare anche nei test. */
@Composable
internal fun NothingDialogPanel(
    actions: List<DialogAction>,
    title: String? = null,
    text: String? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(Radius.XL)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(Spacing.Hairline, extra.outline, shape)
            .padding(Spacing.XXL),
        verticalArrangement = Arrangement.spacedBy(Spacing.L),
    ) {
        if (title != null) Text(title.uppercase(), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        if (text != null) Text(text, style = MaterialTheme.typography.bodyLarge)
        // Il contenuto (es. l'orologio) sta al centro del pannello
        if (content != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
        Box(Modifier.padding(top = Spacing.XS)) {
            if (actions.size <= 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.S)) {
                    actions.forEach { PillButton(it.label, it.kind, it.onClick, Modifier.weight(1f)) }
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.S)) {
                    actions.forEach { action ->
                        PillButton(action.label, action.kind, action.onClick, Modifier.fillMaxWidth())
                        action.note?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = extra.secondaryText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.S),
                            )
                        }
                    }
                }
            }
        }
    }
}
