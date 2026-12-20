package com.novarise.offgridstudio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.novarise.offgridstudio.R
import com.novarise.offgridstudio.i18n.I18n
import com.novarise.offgridstudio.i18n.Lang

/**
 * The colours of the book people already keep: ruled register paper, the blue of a ballpoint,
 * the red cloth of a bahi-khata and its margin line, and the violet of a rubber stamp.
 */
object Ink {
    // the stitch palette: warm linen paper, white cards with hairlines, charcoal-slate ink,
    // vermilion for actions, lagoon mist for calm states, alert red only for errors and low stock
    val paper = Color(0xFFFAF7F2)      // warm linen
    val card = Color(0xFFFFFFFF)       // crisp white card
    val ink = Color(0xFF303841)        // charcoal slate: all body text
    val soft = Color(0xFF576069)
    val faint = Color(0xFF828A92)
    val line = Color(0xFFE2DDD5)       // hairline border
    val lineSoft = Color(0xFFF1ECE4)
    val brand = Color(0xFFB8330A)      // vermilion: things you can do
    val brandDeep = Color(0xFF7F2206)
    val brandSoft = Color(0xFFFFE8E0)
    val green = Color(0xFF2F6E71)      // lagoon: checked, done, matched
    val greenBright = Color(0xFF76ABAE)
    val greenSoft = Color(0xFFE0ECEC)
    val amber = Color(0xFF975700)
    val amberSoft = Color(0xFFFAEFD9)
    val red = Color(0xFFC53030)        // alert red: errors, low stock, anything that can't be undone
    val redSoft = Color(0xFFFEE2E2)
    val night = Color(0xFF303841)      // dark surfaces are slate, not black
    val register = Color(0xFFF7F2E1)   // an old page, for drawings of the book
    val margin = Color(0xFFC53030)     // the double margin rule
    val rule = Color(0xFFE8E1D6)       // the faint line you write on
}

@OptIn(ExperimentalTextApi::class)
private fun anek(file: Int, weight: Int, width: Float) = Font(
    file, FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)),
)

/** Anek comes in one design for each script, so Hindi and Kannada screens keep the same voice as English. */
private fun fileFor(lang: Lang) = when (lang) {
    Lang.EN -> R.font.anek_latin
    Lang.HI -> R.font.anek_devanagari
    Lang.KN -> R.font.anek_kannada
}

@OptIn(ExperimentalTextApi::class)
private fun jakarta(weight: Int) = Font(R.font.plus_jakarta, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
private val jakartaFamily = FontFamily(jakarta(400), jakarta(500), jakarta(600), jakarta(700), jakarta(800))
private val displays = Lang.entries.associateWith { l -> if (l == Lang.EN) jakartaFamily else { val f = fileFor(l); FontFamily(anek(f, 700, 78f), anek(f, 600, 80f)) } }
private val sanses = Lang.entries.associateWith { l -> if (l == Lang.EN) jakartaFamily else { val f = fileFor(l); FontFamily(anek(f, 400, 100f), anek(f, 500, 100f), anek(f, 600, 98f), anek(f, 700, 96f)) } }

/** Anek: the app's own voice. Narrow and heavy for headings, like the painted boards over Indian shops. */
val Display: FontFamily get() = displays.getValue(I18n.lang)
val Sans: FontFamily get() = sanses.getValue(I18n.lang)

/** Kalam, a ballpoint hand: only ever for the person's own words, spoken or read off their register. */
val Hand = FontFamily(Font(R.font.kalam_regular, FontWeight.Normal), Font(R.font.kalam_bold, FontWeight.Bold))

private fun typeFor(lang: Lang): Typography {
    val Display = displays.getValue(lang)
    val Sans = sanses.getValue(lang)
    // Devanagari and Kannada letters reach well above and below Latin ones: give the lines room.
    val room = when (lang) { Lang.EN -> 0f; Lang.HI -> 1.32f; Lang.KN -> 1.48f }
    fun TextStyle.roomy() = if (room == 0f || fontSize.value.isNaN()) this
        else copy(lineHeight = maxOf(if (lineHeight.value.isNaN()) 0f else lineHeight.value, fontSize.value * room).sp)
    val t = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 46.sp, lineHeight = 46.sp, letterSpacing = (-0.6).sp),
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 41.sp, letterSpacing = (-0.5).sp),
    displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 29.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = 0.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, letterSpacing = 0.sp),
    )
    return t.copy(
        displayLarge = t.displayLarge.roomy(), displayMedium = t.displayMedium.roomy(), displaySmall = t.displaySmall.roomy(),
        headlineSmall = t.headlineSmall.roomy(), titleLarge = t.titleLarge.roomy(), titleMedium = t.titleMedium.roomy(),
        titleSmall = t.titleSmall.roomy(), bodyLarge = t.bodyLarge.roomy(), bodyMedium = t.bodyMedium.roomy(), bodySmall = t.bodySmall.roomy(),
    )
}

private val types = Lang.entries.associateWith { typeFor(it) }
val AppType: Typography get() = types.getValue(I18n.lang)

/** Figures in columns line up (tabular numbers). */
val Numbers = TextStyle(fontFeatureSettings = "tnum")

/** The person's own words, as if written in their book. */
val Handwriting = TextStyle(fontFamily = Hand, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 30.sp)

@Composable
fun OffgridTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Ink.brand,
            onPrimary = Color.White,
            primaryContainer = Ink.brandSoft,
            onPrimaryContainer = Ink.brandDeep,
            secondary = Ink.ink,
            background = Ink.paper,
            onBackground = Ink.ink,
            surface = Ink.card,
            onSurface = Ink.ink,
            surfaceVariant = Ink.lineSoft,
            onSurfaceVariant = Ink.soft,
            outline = Ink.line,
            outlineVariant = Ink.lineSoft,
            error = Ink.red,
            surfaceContainerLowest = Ink.card,
            surfaceContainerLow = Ink.card,
            surfaceContainer = Ink.card,
            surfaceContainerHigh = Ink.card,
            surfaceContainerHighest = Ink.lineSoft,
            secondaryContainer = Ink.greenSoft,
            onSecondaryContainer = Ink.ink,
        ),
        typography = AppType,
        content = content,
    )
}
