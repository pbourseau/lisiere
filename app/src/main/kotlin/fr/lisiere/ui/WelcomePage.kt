package fr.lisiere.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.apps.Catalog
import fr.lisiere.config.LauncherConfig

/** Trois pages au premier lancement : les favoris, les gestes, les autorisations. */
@Composable
fun WelcomePage(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig, isDefault: Boolean, onSetDefault: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(step > 0) { step-- }
    LightPage {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Chaque page repart du haut.
            key(step) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (step) {
                        0 -> Favorites(viewModel, catalog, config)
                        1 -> Gestures()
                        else -> Access(viewModel, isDefault, onSetDefault)
                    }
                }
            }
            SheetButton(stringResource(if (step < 2) R.string.welcome_next else R.string.welcome_done), strong = true) { if (step < 2) step++ else viewModel.show(Page.Home) }
            if (step < 2) SheetButton(stringResource(R.string.welcome_skip)) { viewModel.show(Page.Home) }
        }
    }
}

@Composable
private fun Heading(title: Int, text: Int) {
    Text(stringResource(title), Modifier.padding(start = 4.dp, top = 12.dp).semantics { heading() }, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold)
    Text(stringResource(text), Modifier.padding(start = 4.dp, bottom = 4.dp), fontSize = 16.sp, lineHeight = 22.sp)
}

@Composable
private fun Favorites(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    Heading(R.string.welcome_favorites, R.string.welcome_favorites_text)
    SheetCard {
        catalog.apps.forEach { app ->
            val on = app.id in config.favorites.orEmpty()
            SheetRow(nameOf(app), { viewModel.update { it.toggleFavorite(app.id) } }, selected = on, mark = { AppIcon(app, mono = false, viewModel.repository) }) { if (on) Check() }
        }
    }
}

@Composable
private fun Gestures() {
    Heading(R.string.welcome_gestures, R.string.welcome_gestures_text)
    SheetCard {
        listOf(
            Triple(R.drawable.ic_touch, R.string.welcome_alphabet, R.string.welcome_alphabet_text),
            Triple(R.drawable.ic_search, R.string.welcome_up, R.string.welcome_up_text),
            Triple(R.drawable.ic_down, R.string.welcome_down, R.string.welcome_down_text),
            Triple(R.drawable.ic_star, R.string.welcome_hold_app, R.string.welcome_hold_app_text),
            Triple(R.drawable.ic_palette, R.string.welcome_hold_home, R.string.welcome_hold_home_text),
        ).forEach { (icon, name, detail) ->
            SheetRow(stringResource(name), detail = stringResource(detail), lines = 2, mark = { Icon(painterResource(icon), null, Modifier.size(26.dp), tint = PanelStrong) })
        }
    }
}

@Composable
private fun Access(viewModel: LauncherViewModel, isDefault: Boolean, onSetDefault: () -> Unit) {
    val context = LocalContext.current
    Heading(R.string.welcome_access, R.string.welcome_access_text)
    if (!isDefault) SheetButton(stringResource(R.string.set_default), strong = true, onClick = onSetDefault)
    if (!notificationsAllowed()) {
        Hint(stringResource(R.string.notification_access))
        SheetButton(stringResource(R.string.notification_access_open)) { openNotificationAccess(context) }
    }
    UsageAccess(viewModel, PanelSoft)
    ServiceAccess(PanelSoft)
}
