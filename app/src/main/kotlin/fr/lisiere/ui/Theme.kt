package fr.lisiere.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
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

val Accent = Color(0xFFFFB09E)
val Panel = Color(0xFFF6F1EE)
val PanelInk = Color(0xFF1D2429)

/** Pour les détails et les explications. */
val PanelSoft = Color(0xFF59605F)
val PanelAlert = Color(0xFFA33A22)
val PanelButton = Color(0xFFE6DCD7)
val PanelStrong = Color(0xFF16323F)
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
            LocalTextStyle provides TextStyle(fontFamily = familyOf(config.font), color = Color.White),
            content = content,
        )
    }
}
