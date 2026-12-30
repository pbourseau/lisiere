package fr.lisiere.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import fr.lisiere.R
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.LauncherFont
import fr.lisiere.config.PanelLook

val Accent = Color(0xFFFFB09E)

/** Les couleurs des panneaux et des réglages. */
@Immutable
class Palette(
    val panel: Color,
    val card: Color,
    val ink: Color,
    val soft: Color,
    val alert: Color,
    val button: Color,
    val strong: Color,
    val onStrong: Color,
    val bar: Color,
    val line: Color,
)

private val light = Palette(
    panel = Color(0xFFF6F1EE),
    card = Color.White,
    ink = Color(0xFF1D2429),
    soft = Color(0xFF59605F),
    alert = Color(0xFFA33A22),
    button = Color(0xFFE6DCD7),
    strong = Color(0xFF16323F),
    onStrong = Color.White,
    bar = Color(0xFF7F98A3),
    line = Color(0xFFB9B1AC),
)

private val night = Palette(
    panel = Color(0xFF181D21),
    card = Color(0xFF232A2F),
    ink = Color(0xFFEFEAE6),
    soft = Color(0xFFA9B2B4),
    alert = Color(0xFFFFA48D),
    button = Color(0xFF343D43),
    strong = Color(0xFFA6CBDA),
    onStrong = Color(0xFF0E2530),
    bar = Color(0xFF64808C),
    line = Color(0xFF56636A),
)

/** Les teintes qu'Android tire du fond d'écran. */
private fun paletteOf(scheme: ColorScheme, dark: Boolean) = Palette(
    panel = scheme.surfaceContainer,
    card = if (dark) scheme.surfaceContainerHighest else scheme.surfaceContainerLowest,
    ink = scheme.onSurface,
    soft = scheme.onSurfaceVariant,
    alert = scheme.error,
    button = scheme.secondaryContainer,
    strong = scheme.primary,
    onStrong = scheme.onPrimary,
    bar = scheme.outline,
    line = scheme.outline,
)

private val LocalPalette = staticCompositionLocalOf { light }

@Composable
fun darkPanels(config: LauncherConfig): Boolean = when (config.panels) {
    PanelLook.LIGHT -> false
    PanelLook.DARK -> true
    PanelLook.SYSTEM -> isSystemInDarkTheme()
}

@Composable
private fun paletteFor(config: LauncherConfig): Palette {
    val dark = darkPanels(config)
    if (!config.wallpaperColors || Build.VERSION.SDK_INT < 31) return if (dark) night else light
    val context = LocalContext.current
    return paletteOf(if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context), dark)
}

val Panel: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.panel
val PanelCard: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.card
val PanelInk: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.ink

/** Pour les détails et les explications. */
val PanelSoft: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.soft
val PanelAlert: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.alert
val PanelButton: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.button
val PanelStrong: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.strong
val PanelOnStrong: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.onStrong

/** Les barres d'un graphique, sauf celle qu'on regarde. */
val PanelBar: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.bar
val PanelLine: Color
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current.line
val SettingsGround = Color(0xFF15181D)

@OptIn(ExperimentalTextApi::class)
private fun variable(font: Int) = FontFamily(
    listOf(300, 400, 500, 600).map {
        Font(font, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

private val figtree = variable(R.font.figtree)
private val fraunces = variable(R.font.fraunces)
private val spaceMono = FontFamily(Font(R.font.space_mono))

fun familyOf(font: LauncherFont): FontFamily = when (font) {
    LauncherFont.FIGTREE -> figtree
    LauncherFont.FRAUNCES -> fraunces
    LauncherFont.SPACE_MONO -> spaceMono
    LauncherFont.SYSTEM -> FontFamily.Default
}

@Composable
fun LauncherTheme(config: LauncherConfig, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scaled = remember(density, config.textSize) { Density(density.density, density.fontScale * config.textSize.scale) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, surface = SettingsGround)) {
        CompositionLocalProvider(
            LocalDensity provides scaled,
            LocalPalette provides paletteFor(config),
            LocalTextStyle provides TextStyle(fontFamily = familyOf(config.font), color = Color.White),
            content = content,
        )
    }
}
