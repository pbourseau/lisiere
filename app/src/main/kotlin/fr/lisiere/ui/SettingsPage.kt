package fr.lisiere.ui

import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.IconPack
import fr.lisiere.apps.IconPackInfo
import fr.lisiere.config.Background
import fr.lisiere.config.IconStyle
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.LauncherFont
import fr.lisiere.config.TextSize
import fr.lisiere.system.LockService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val SettingsButton = Color(0xFF2B3038)

@Composable
fun SettingsPage(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig, isDefault: Boolean, onSetDefault: () -> Unit) {
    val context = LocalContext.current
    val lockActive by LockService.active.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().background(SettingsGround).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        Text(stringResource(R.string.settings), fontSize = 34.sp, fontWeight = FontWeight.Light)
        if (!isDefault) PillButton(stringResource(R.string.set_default), Panel, PanelInk, Modifier.fillMaxWidth(), onClick = onSetDefault)

        Choice(
            R.string.setting_icons,
            listOf(IconStyle.COLOR to R.string.icons_color, IconStyle.MONO to R.string.icons_mono, IconStyle.NONE to R.string.icons_none).named(),
            config.icons,
        ) { value -> viewModel.update { it.copy(icons = value) } }
        if (config.icons == IconStyle.COLOR) {
            val packs by produceState<List<IconPackInfo>?>(null, catalog) { value = withContext(Dispatchers.IO) { IconPack.installed(context) } }
            when (val found = packs) {
                null -> Unit

                emptyList<IconPackInfo>() -> Section(R.string.setting_icon_pack) { Text(stringResource(R.string.icon_pack_missing), fontSize = 15.sp, lineHeight = 21.sp) }

                else -> Choice(R.string.setting_icon_pack, listOf(null to stringResource(R.string.icon_pack_none)) + found.map { it.packageName to it.name }, config.iconPack) { value ->
                    viewModel.update { it.copy(iconPack = value) }
                }
            }
        }
        Choice(
            R.string.setting_font,
            listOf(LauncherFont.FIGTREE to "Figtree", LauncherFont.FRAUNCES to "Fraunces", LauncherFont.SPACE_MONO to "Space Mono", LauncherFont.SYSTEM to stringResource(R.string.font_system)),
            config.font,
            familyOf = ::familyOf,
        ) { value -> viewModel.update { it.copy(font = value) } }
        Choice(
            R.string.setting_text_size,
            listOf(TextSize.SMALL to R.string.size_small, TextSize.NORMAL to R.string.size_normal, TextSize.LARGE to R.string.size_large).named(),
            config.textSize,
        ) { value -> viewModel.update { it.copy(textSize = value) } }
        Choice(
            R.string.setting_background,
            listOf(
                Background.PHONE to R.string.background_phone,
                Background.DUSK to R.string.background_dusk,
                Background.LAGOON to R.string.background_lagoon,
                Background.NIGHT to R.string.background_night,
            ).named(),
            config.background,
        ) { value -> viewModel.update { it.copy(background = value) } }
        Choice(R.string.setting_rail, listOf(false to R.string.side_right, true to R.string.side_left).named(), config.railOnLeft) { value ->
            viewModel.update { it.copy(railOnLeft = value) }
        }
        Choice(R.string.setting_status_bar, listOf(false to R.string.visible, true to R.string.hidden).named(), config.statusBarHidden) { value ->
            viewModel.update { it.copy(statusBarHidden = value) }
        }

        HomeInfoSettings(viewModel, config)

        Section(R.string.setting_screen_time) {
            Toggle(stringResource(R.string.show_screen_time), config.screenTime) { on -> viewModel.update { it.copy(screenTime = on) } }
            if (config.screenTime || config.limits.isNotEmpty() || config.paused.isNotEmpty()) UsageAccess(viewModel, SettingsButton, Color.White)
        }

        Section(R.string.setting_widgets) {
            Text(stringResource(R.string.widgets_hint), fontSize = 15.sp, lineHeight = 21.sp)
            PillButton(stringResource(R.string.widget_add), SettingsButton, Color.White) { viewModel.show(Page.WidgetPicker) }
        }

        Section(R.string.setting_lock) {
            if (lockActive) {
                Text(stringResource(R.string.lock_on), fontSize = 16.sp)
            } else {
                Text(stringResource(R.string.lock_explanation), fontSize = 15.sp, lineHeight = 21.sp)
                PillButton(stringResource(R.string.lock_enable), SettingsButton, Color.White) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
        }

        BackupSettings(viewModel)

        Section(R.string.setting_hidden_apps) {
            if (catalog.hidden.isEmpty()) Text(stringResource(R.string.hidden_apps_none), fontSize = 15.sp)
            catalog.hidden.forEach { app ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(nameOf(app), Modifier.weight(1f), fontSize = 17.sp)
                    PillButton(stringResource(R.string.show_again), SettingsButton, Color.White) { viewModel.update { it.show(app.id) } }
                }
            }
        }
    }
}

@Composable
fun <T> List<Pair<T, Int>>.named(): List<Pair<T, String>> = map { (value, name) -> value to stringResource(name) }

@Composable
fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(title), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
fun <T> Choice(@StringRes title: Int, options: List<Pair<T, String>>, selected: T, familyOf: (T) -> FontFamily? = { null }, onSelect: (T) -> Unit) {
    Section(title) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, name) ->
                val on = value == selected
                val shape = RoundedCornerShape(24.dp)
                Box(
                    Modifier
                        .clip(shape)
                        .background(if (on) Panel else Color.Transparent)
                        .border(1.dp, if (on) Panel else Color(0xFF59616D), shape)
                        .selectable(on, role = Role.RadioButton) { onSelect(value) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(name, color = if (on) PanelInk else Color.White, fontSize = 16.sp, fontFamily = familyOf(value)) }
            }
        }
    }
}
