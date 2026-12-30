package fr.lisiere.ui

import android.os.Build
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.IconPack
import fr.lisiere.apps.IconPackInfo
import fr.lisiere.config.Background
import fr.lisiere.config.IconStyle
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.LauncherFont
import fr.lisiere.config.PanelLook
import fr.lisiere.config.TextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@StringRes
fun nameOf(background: Background) = when (background) {
    Background.PHONE -> R.string.background_phone
    Background.DUSK -> R.string.background_dusk
    Background.LAGOON -> R.string.background_lagoon
    Background.NIGHT -> R.string.background_night
}

@Composable
fun nameOf(font: LauncherFont): String = when (font) {
    LauncherFont.FIGTREE -> "Figtree"
    LauncherFont.FRAUNCES -> "Fraunces"
    LauncherFont.SPACE_MONO -> "Space Mono"
    LauncherFont.SYSTEM -> stringResource(R.string.font_system)
}

@Composable
fun LookSettings(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    val context = LocalContext.current
    Preview(viewModel, catalog, config)

    Subtitle(R.string.setting_background)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Background.entries.forEach { background ->
            Sample(stringResource(nameOf(background)), background == config.background, { viewModel.update { it.copy(background = background) } }) {
                Ground(background, Modifier.fillMaxSize())
            }
        }
    }
    Subtitle(R.string.setting_font)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LauncherFont.entries.forEach { font ->
            Sample(nameOf(font), font == config.font, { viewModel.update { it.copy(font = font) } }) {
                Box(Modifier.fillMaxSize().background(PanelCard), contentAlignment = Alignment.Center) { Text("Aa", fontSize = 26.sp, fontFamily = familyOf(font)) }
            }
        }
    }
    SheetCard {
        Choice(
            R.string.setting_text_size,
            listOf(TextSize.SMALL to R.string.size_small, TextSize.NORMAL to R.string.size_normal, TextSize.LARGE to R.string.size_large).named(),
            config.textSize,
        ) { value -> viewModel.update { it.copy(textSize = value) } }
        Choice(
            R.string.setting_icons,
            listOf(IconStyle.COLOR to R.string.icons_color, IconStyle.MONO to R.string.icons_mono, IconStyle.NONE to R.string.icons_none).named(),
            config.icons,
        ) { value -> viewModel.update { it.copy(icons = value) } }
    }
    Subtitle(R.string.panels)
    SheetCard {
        Choice(null, listOf(PanelLook.LIGHT to R.string.panels_light, PanelLook.DARK to R.string.panels_dark, PanelLook.SYSTEM to R.string.panels_system).named(), config.panels) { value -> viewModel.update { it.copy(panels = value) } }
        if (Build.VERSION.SDK_INT >= 31) Toggle(stringResource(R.string.wallpaper_colors), config.wallpaperColors) { on -> viewModel.update { it.copy(wallpaperColors = on) } }
    }
    SheetCard {
        Choice(R.string.setting_rail, listOf(true to R.string.side_left, false to R.string.side_right).named(), config.railOnLeft) { value -> viewModel.update { it.copy(railOnLeft = value) } }
        Toggle(stringResource(R.string.setting_status_bar), !config.statusBarHidden) { on -> viewModel.update { it.copy(statusBarHidden = !on) } }
    }
    if (config.icons != IconStyle.COLOR) return
    val packs by produceState<List<IconPackInfo>?>(null, catalog) { value = withContext(Dispatchers.IO) { IconPack.installed(context) } }
    val found = packs ?: return
    Subtitle(R.string.setting_icon_pack)
    if (found.isEmpty()) return Hint(stringResource(R.string.icon_pack_missing))
    SheetCard {
        (listOf(null to stringResource(R.string.icon_pack_none)) + found.map { it.packageName to it.name }).forEach { (pack, name) ->
            SheetRow(name, { viewModel.update { it.copy(iconPack = pack) } }, selected = pack == config.iconPack) { if (pack == config.iconPack) Check() }
        }
    }
}

/** L'accueil en petit, pour juger d'un choix sans quitter la page. */
@Composable
private fun Preview(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    val context = LocalContext.current
    val time = remember { DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", System.currentTimeMillis()).toString() }
    val apps = config.favorites.orEmpty().mapNotNull(catalog::app).ifEmpty { catalog.apps }.take(2)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))) {
        Ground(config.background, Modifier.matchParentSize())
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(time, color = Color.White, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-0.03).em, fontWeight = FontWeight.Light, style = onWallpaper())
            apps.forEach { app ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (config.icons != IconStyle.NONE) AppIcon(app, mono = config.icons == IconStyle.MONO, viewModel.repository)
                    Text(nameOf(app), color = Color.White, fontSize = if (config.icons == IconStyle.NONE) 23.sp else 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onWallpaper())
                }
            }
        }
    }
}

/** Un fond d'accueil. Celui du téléphone est derrière la fenêtre : on la perce pour le montrer. */
@Composable
private fun Ground(background: Background, modifier: Modifier) {
    if (background == Background.PHONE) {
        Box(
            modifier.drawBehind {
                drawRect(Color.Black, blendMode = BlendMode.Clear)
                drawRect(Color.Black, alpha = 0.2f)
            },
        )
    } else {
        Landscape(background, modifier)
    }
}

/** Un choix qui se montre, son nom dessous. */
@Composable
private fun RowScope.Sample(name: String, on: Boolean, onSelect: () -> Unit, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.weight(1f).clip(shape).selectable(on, role = Role.RadioButton, onClick = onSelect),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(76.dp).clip(shape).border(if (on) 3.dp else 1.dp, if (on) PanelStrong else PanelButton, shape)) {
            Box(Modifier.fillMaxSize().padding(if (on) 5.dp else 0.dp).clip(RoundedCornerShape(if (on) 13.dp else 18.dp))) { content() }
        }
        Text(
            name,
            Modifier.padding(bottom = 4.dp),
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp),
            lineHeight = 16.sp,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            softWrap = false,
            maxLines = 1,
        )
    }
}

/** Un choix entre deux ou trois mots, côte à côte. */
@Composable
fun <T> Choice(@StringRes title: Int?, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) Text(stringResource(title), fontSize = 17.sp)
        Row(Modifier.fillMaxWidth().background(PanelButton, RoundedCornerShape(16.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (value, name) ->
                val on = value == selected
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) PanelStrong else Color.Transparent)
                        .selectable(on, role = Role.RadioButton) { onSelect(value) }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(name, color = if (on) PanelOnStrong else PanelInk, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp), fontWeight = FontWeight.Medium, softWrap = false, maxLines = 1)
                }
            }
        }
    }
}
