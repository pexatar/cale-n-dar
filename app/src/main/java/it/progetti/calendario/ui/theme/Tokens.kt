package it.progetti.calendario.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * "GETTONI" DI STILE di cale(N)dar: la bibbia grafica (docs/bibbia-grafica.md) tradotta in codice.
 * Ogni colore, spaziatura, raggio e misura dell'interfaccia e dei widget viene da qui:
 * niente numeri sparsi nelle schermate. Se cambia la bibbia, cambia questo file (e viceversa).
 */

/** §2 Palette. Monocromatica, con UN solo accento: il rosso. Unica fonte per app e widget. */
object Palette {
    /**
     * Rosso di Nothing OS (#D71920, il rosso dei widget di sistema): oggi, ora attuale, azione
     * principale "+", domenica, eliminazione. Mai decorativo.
     */
    val Red = Color(0xFFD71920)
    val OnRed = Color.White

    /** Tema scuro (quello dell'utente). */
    object Dark {
        val Background = Color.Black
        val CellOutside = Color(0xFF0B0B0B)        // giorni di un altro mese
        val Container = Color(0xFF141414)
        val Cell = Color(0xFF161616)               // celle del mese
        val ContainerHigh = Color(0xFF1E1E1E)      // pannelli (es. Calendari)
        val ContainerHighest = Color(0xFF262626)   // barra in basso, chip, selettori
        val Outline = Color(0xFF3A3A3A)
        val Divider = Color(0xFF2A2A2A)
        val TextPrimary = Color.White
        val TextSecondary = Color(0xFF9A9A9A)      // contrasto 7,4:1 sul nero
        val TextOnFill = TextSecondary             // orario e luogo nei riquadri della griglia oraria
    }

    /** Tema chiaro. */
    object Light {
        val Background = Color(0xFFF4F4F4)
        val CellOutside = Color(0xFFEDEDED)
        val Container = Color(0xFFFAFAFA)
        val Cell = Color.White
        val ContainerHigh = Color.White
        val ContainerHighest = Color.White
        val Outline = Color(0xFFCFCFCF)
        val Divider = Color(0xFFD2D2D2)            // si stacca dallo sfondo quasi quanto in scuro
        val TextPrimary = Color.Black
        val TextSecondary = Color(0xFF666666)      // contrasto 5,2:1 sul grigio chiaro
        val TextOnFill = Color(0xFF4A4A4A)         // più scuro: sotto c'è il colore dell'evento
    }
}

/**
 * §2 Trasparenze: poche, con un nome. (Il rosso si chiama sempre e solo [Palette.Red], anche nelle schermate.)
 */
object Alpha {
    /** Attenuato: giorni di un altro mese nella griglia. */
    const val Disabled = 0.4f
    /** Spento, nel gioco: buchi vuoti del tabellone e pedine che non fanno parte della fila vincente. */
    const val Dimmed = 0.35f
    /** Riempimento dei riquadri evento nella griglia oraria: il colore dell'evento, molto attenuato. */
    const val EventFill = 0.25f
}

/** Contrasto tra due colori pieni, da 1 (uguali) a 21 (nero e bianco), come lo misurano le linee guida WCAG. */
fun contrast(a: Color, b: Color): Float {
    val (x, y) = a.luminance() to b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/**
 * Testo sopra un colore di calendario: nero o bianco, quello che si legge meglio (piano 4.1). Così il contrasto non scende
 * mai sotto 4,5; prima era quasi sempre bianco, e sul giallo "Banana" non si leggeva (1,7).
 */
fun Color.readableTextColor(): Color =
    if (contrast(Color.Black, this) > contrast(Color.White, this)) Color.Black else Color.White

/** §4 Spaziature: griglia da 4 punti (più il 2 per gli accostamenti stretti). */
object Spacing {
    val Hairline = 1.dp
    val XXS = 2.dp
    val XS = 4.dp
    val S = 8.dp
    val M = 12.dp
    val L = 16.dp
    /** Margine laterale delle liste (riepilogo, agenda, ricerca). */
    val XL = 20.dp
    /** Margine laterale delle schede (dettaglio, modulo, pannelli). */
    val XXL = 24.dp
    val XXXL = 32.dp
}

/**
 * §4 Elenchi di eventi (riepilogo del giorno, Agenda, ricerca). Regola C scelta dall'utente il 20/12/2026 tra tre
 * anteprime: gli eventi dello stesso giorno stanno vicini, tra un giorno e il successivo c'è un respiro.
 */
object ListSpacing {
    /** Sopra e sotto ogni riga evento (e la colonna della data in Agenda): righe alte 56, sopra la soglia di 48. */
    val EventRow = Spacing.S
    /** Spazio in più tra un giorno e il successivo in Agenda e ricerca. */
    val BetweenDays = Spacing.S
}

/** §5 Raggi degli angoli. */
object Radius {
    /** Barrette colorate degli eventi. */
    val XS = 2.dp
    /** Chip degli eventi, riquadri nella griglia oraria, quadratino colore. */
    val S = 4.dp
    /** Celle del mese. */
    val M = 6.dp
    /** Nome del mese toccabile in alto, menu a tendina, pannello dei suggerimenti del luogo. */
    val L = 10.dp
    /** Pannelli, riquadro degli orari del modulo, tabellone del gioco. */
    val XL = 16.dp
    /** Widget sulla Home. */
    val XXL = 24.dp

    /**
     * Quadratino del giorno di OGGI: stessa proporzione ovunque (27% del lato),
     * dalla griglia del mese al pulsante in alto e al widget.
     */
    const val TODAY_PERCENT = 27
    val Today = RoundedCornerShape(percent = TODAY_PERCENT)
}

/** §6 Misure dei componenti. */
object Sizes {
    /** Area minima toccabile (linee guida Android). */
    val TouchTarget = 48.dp
    val TopBar = 64.dp
    /** Pulsante "oggi" in alto a destra, con il suo bordo. */
    val TodayButton = 38.dp
    val TodayButtonBorder = 1.5.dp
    /** Quadratino di oggi nella griglia del mese, nell'intestazione della settimana e nel widget Mese. */
    val TodayCell = 22.dp
    val TodayHeader = 30.dp
    val TodayWidget = 20.dp
    /** Barra flottante in basso (MESE / SETT. / GIORNO / AGENDA) e pulsante "+". */
    val Dock = 56.dp
    val DockInset = 6.dp
    /** Pulsante secondario della barra in basso (la lente): area di tocco minima, più piccolo del "+". */
    val DockSecondary = 48.dp
    val Icon = 24.dp
    /** Icona dentro un campo (es. la lente della ricerca). */
    val IconSmall = 20.dp
    /** Quadratino del colore dell'evento nel dettaglio e nel modulo. */
    val ColorMarker = 16.dp
    /** Finestra dei colori di un evento: quadratino, e bordo intorno a quello scelto. */
    val ColorChoice = 28.dp
    val ColorChoiceRing = 36.dp
    /** Pallino colore nell'elenco calendari. */
    val ColorDot = 10.dp
    /** Barretta colorata accanto agli eventi in elenco. */
    val EventBar = 4.dp
    /** Barretta nei chip e nei riquadri della griglia oraria. */
    val EventBarThin = 2.dp
    val EventBarMedium = 3.dp
    /** Colonna dell'orario nelle righe evento (riepilogo, agenda, ricerca). */
    val TimeColumn = 52.dp
    /** Vista Anno: casella di un giorno nei mesi in miniatura (anche il quadratino di oggi). */
    val MiniCell = 16.dp
    /** Faccina a puntini: 120 nella schermata di benvenuto, 88 nel giorno vuoto e nella ricerca senza risultati. */
    val SmileyLarge = 120.dp
    val SmileySmall = 88.dp
}

/** §6 Griglia del mese. */
object MonthSizes {
    /** Colonna del numero della settimana. */
    val WeekNumberWidth = 18.dp
    /** Riga con le iniziali dei giorni. */
    val WeekdayHeader = 24.dp
    /**
     * Riga della griglia compatta. 48 e non 46: bordo 3 + margini 4 e 2 + numero 22 + spazio 2 lasciano 15 punti
     * per 3 barrette che ne chiedono 13 (3×3 + 2×2). Con 46 alla terza restava 1 pixel (difetto visto nella 1.0.27).
     */
    val CollapsedRow = 48.dp
    /** Altezza minima della griglia espansa (schermi molto bassi). */
    val MinExpandedGrid = 200.dp
    /** Metà dello spazio tra due celle (3 in tutto). */
    val CellInset = 1.5.dp
    /** Chip di un evento dentro la cella (anche la riga "+N"). */
    val Chip = 15.dp
}

/** §6 Griglia oraria (settimana e giorno). */
object TimeGridSizes {
    /** Un'ora, finché non si cambia con lo zoom. */
    val Hour = 56.dp
    /** Limiti dello zoom con due dita (piano 3.6): quasi tutta la giornata a schermo, oppure poche ore molto alte. */
    val HourMin = 30.dp
    val HourMax = 150.dp
    /** Altezza minima di un riquadro, qualunque sia lo zoom: il titolo ci sta intero (22 minuti con l'ora da 56). */
    val MinEvent = 20.5.dp
    /** Colonna delle ore a sinistra. */
    val HourLabelWidth = 40.dp
    /** Sposta l'etichetta dell'ora a cavallo della sua riga. */
    val HourLabelOffset = (-7).dp
    /** Linea rossa dell'ora attuale: spessore e pallino all'inizio. */
    val NowLine = 2.dp
    val NowDot = 8.dp
}

/** §6 Orologio a puntini (piano 1.9): quadrante rotondo con numeri, lancetta e tacche a puntini. */
object ClockSizes {
    /** Riquadri delle ore e dei minuti in alto (le cifre sono [CalendarType.PickerTime]). */
    val FieldWidth = 96.dp
    val FieldHeight = 80.dp
    /** Colonna AM/PM accanto ai riquadri (solo a 12 ore). */
    val PeriodWidth = 52.dp
    /** Diametro del quadrante. */
    val Dial = 256.dp
    /** Distanza dal centro dei numeri dell'anello esterno e (a 24 ore) di quello interno. */
    val OuterRing = 101.dp
    val InnerRing = 69.dp
    /**
     * Cerchio della scelta in fondo alla lancetta, pieno (scelta dell'utente il 20/12/2026 tra pieno 48, pieno 36 e
     * solo contorno): 36 è il minimo perché due cifre ci stiano con margine. Non è l'area da toccare: si tocca e
     * si trascina su tutto il quadrante, e per TalkBack ogni numero ha comunque un'area di [Sizes.TouchTarget].
     */
    val Selector = 36.dp
    /** Distanza dal centro delle 60 tacche dei minuti. */
    val TickRing = 122.dp
    /** Tacche: piccole per i minuti, più grandi ogni 5. */
    val Tick = 2.dp
    val TickMajor = 3.dp
    /** Lancetta: puntini di questo diametro, uno ogni [HandStep], e il perno al centro. */
    val HandDot = 3.dp
    val HandStep = 6.dp
    val Pivot = 6.dp
}

/** §6 Widget sulla Home (le misure comuni con l'app, come [Sizes.TodayWidget], stanno in [Sizes]). */
object WidgetSizes {
    /** "+" rosso del widget Agenda: misurato su screenshot a grandezza reale (bibbia §12). */
    val Plus = 16.dp
    /** Spazio sopra il "+": così il suo centro cade a 10 dalla cima, come quello della data. */
    val PlusTop = 2.dp
    /** Area di tocco del "+", più ampia del cerchio. */
    val PlusTouchWidth = 44.dp
    val PlusTouchHeight = 32.dp
    /** Barretta accanto a ogni evento del widget Agenda: alta quanto titolo + orario. */
    val EventBarHeight = 28.dp
    /** Puntino sotto i giorni con impegni nel widget Mese. */
    val EventDot = 3.dp
}

/**
 * §3 Testi dei widget: più piccoli di quelli dell'app, perché un widget deve mostrare molto in poco spazio.
 * Font di sistema; i puntini (data, mese) sono immagini, vedi HeaderRenderer.
 */
object WidgetType {
    /** Titolo dell'evento e messaggi. */
    val Title = 13.sp
    /** Orario e luogo sotto il titolo. */
    val Detail = 11.sp
    /** OGGI / DOMANI / GIO 25, in grassetto. */
    val DayLabel = 11.sp
    /** Numeri dei giorni nel widget Mese. */
    val Number = 14.sp
    /** Iniziali dei giorni nel widget Mese. */
    val Weekday = 10.sp
    /** Il "+" dentro il cerchio rosso. */
    val Plus = 12.sp
}

/** §1 Piatto: niente ombre e niente velature (regola del marchio Nothing). */
object Elevation {
    val None = 0.dp
}

/** §3 Tipografia "fine" del calendario (testi piccoli nelle griglie), in font di sistema. */
object CalendarType {
    /** Numero del giorno nella cella del mese. */
    val CellNumber = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val CellNumberToday = CellNumber.copy(fontWeight = FontWeight.Bold)
    /** Titolo dell'evento dentro la cella del mese, "+N" compreso. */
    val Chip = TextStyle(fontSize = 10.sp)
    /** Numero della settimana a sinistra della griglia. */
    val WeekNumber = TextStyle(fontSize = 9.sp)
    /** Ore a sinistra della griglia oraria. */
    val HourLabel = TextStyle(fontSize = 11.sp)
    val HourLabelMin = 8.sp
    /** Etichetta "tutto il giorno" della griglia oraria. */
    val AllDayLabel = TextStyle(fontSize = 9.sp, lineHeight = 10.sp)
    /** Titolo e orario dentro i riquadri della griglia oraria. */
    val BlockTitle = TextStyle(fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium)
    /** Fin qui il titolo si rimpicciolisce per non spezzare una parola (vedi WholeWords). */
    val BlockTitleMin = 9.sp
    val BlockTime = TextStyle(fontSize = 9.sp, lineHeight = 11.sp)
    /** Numero dentro il pulsante "oggi" in alto: a puntini, senza spaziatura (due cifre in 38 punti). */
    val TodayButtonNumber = TextStyle(fontFamily = DotFont, fontSize = 18.sp, fontSynthesis = FontSynthesis.None)
    /** Voci della barra in basso sugli schermi molto stretti (di norma `labelLarge`, 14). */
    val DockSmall = 12.sp
    /** Nome del mese in alto quando lo spazio non basta (di norma `headlineMedium`, 28). */
    val MonthTitleMin = 16.sp
    /** Titolo dell'evento nel dettaglio e nel modulo. */
    val EventTitle = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold)
    /**
     * Orari grandi del modulo (a puntini, `headlineLarge` 34): se non ci stanno (es. "10:30 PM" su uno
     * schermo stretto) si rimpiccioliscono da soli, ma mai sotto questa misura.
     */
    val ClockMinSize = 22.sp
    /** Ore e minuti grandi a puntini nell'orologio che si apre dal modulo (al posto del font di sistema). */
    val PickerTime = TextStyle(fontFamily = DotFont, fontSize = 48.sp, fontSynthesis = FontSynthesis.None)
    /** Numeri del quadrante dell'orologio, a puntini. */
    val DialNumber = TextStyle(fontFamily = DotFont, fontSize = 20.sp, fontSynthesis = FontSynthesis.None)
    /** Vista Anno: nome del mese a puntini e numeri dei giorni in miniatura. */
    val MiniMonthTitle = TextStyle(fontFamily = DotFont, fontSize = 14.sp, letterSpacing = 1.sp)
    val MiniNumber = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium)
    val MiniNumberBusy = MiniNumber.copy(fontWeight = FontWeight.Bold)
}
