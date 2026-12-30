package fr.lisiere.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.HomeItem
import fr.lisiere.config.LauncherConfig
import fr.lisiere.info.LocalMessages
import fr.lisiere.system.LockService

@Composable
fun HomePage(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig, isDefault: Boolean, onSetDefault: () -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        HomeInfo(viewModel, config)
        if (config.widgets.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            WidgetStack(viewModel, config)
        }
        if (!isDefault) {
            Spacer(Modifier.height(20.dp))
            PillButton(stringResource(R.string.set_default), Panel, PanelInk, onClick = onSetDefault)
            Text(stringResource(R.string.settings_hint), Modifier.padding(top = 10.dp), fontSize = 14.sp, style = onWallpaper())
        }
        Spacer(Modifier.weight(1f).height(24.dp))
        // Le défilement n'est actif que s'il sert : sinon le balayage vers le haut ouvre la recherche.
        Column(Modifier.swipeUpToSearch(viewModel).verticalScroll(scroll, enabled = scroll.canScrollForward || scroll.canScrollBackward)) {
            catalog.home.forEach { item ->
                when (item) {
                    is HomeItem.App -> AppRow(item.app, config.icons, viewModel.repository, { viewModel.open(item.id) }, { viewModel.show(Sheet.AppMenu(item.id)) }, { viewModel.show(Sheet.Messages(item.id)) })
                    is HomeItem.Group -> ItemRow(item.folder.name, config.icons, { viewModel.show(Sheet.FolderContent(item.id)) }, { viewModel.show(Sheet.FolderMenu(item.id)) }, detail = folderMessage(item, catalog)) { FolderIcon() }
                }
            }
        }
    }
}

/** Le dernier message reçu par une appli du dossier, qu'on ne verrait pas sinon. */
@Composable
private fun folderMessage(group: HomeItem.Group, catalog: Catalog): String? {
    val messages = LocalMessages.current
    return catalog.inFolder(group.folder).mapNotNull { messages.of(it.entry).firstOrNull() }.maxByOrNull { it.time }?.line
}

/** Les gestes sur le fond : balayer vers le haut, double tap, appui long. */
@Composable
fun Modifier.homeGestures(viewModel: LauncherViewModel): Modifier {
    val page by rememberUpdatedState(viewModel.page)
    return pointerInput(Unit) {
        detectTapGestures(
            onTap = { if (page != Page.Home) viewModel.show(Page.Home) },
            onDoubleTap = { if (page == Page.Home) LockService.lock() },
            onLongPress = { if (page == Page.Home) viewModel.show(Page.Settings) },
        )
    }.swipeUpToSearch(viewModel)
}

@Composable
private fun Modifier.swipeUpToSearch(viewModel: LauncherViewModel): Modifier {
    val page by rememberUpdatedState(viewModel.page)
    return pointerInput(Unit) {
        var travelled = 0f
        detectVerticalDragGestures(onDragStart = { travelled = 0f }) { change, amount ->
            travelled += amount
            if (page == Page.Home && travelled < -48.dp.toPx()) {
                change.consume()
                viewModel.show(Page.Search)
            }
        }
    }
}
