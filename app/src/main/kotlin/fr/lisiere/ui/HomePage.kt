package fr.lisiere.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.Goal
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.HomeItem
import fr.lisiere.config.IconStyle
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.Side
import fr.lisiere.info.LocalMessages
import kotlin.math.abs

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
        Box(Modifier.homeSwipes(viewModel).verticalScroll(scroll, enabled = scroll.canScrollForward || scroll.canScrollBackward)) {
            val items = catalog.home.associateBy { it.id }
            FavoriteList(catalog.home.map { it.id }, onDragStart = viewModel::closeSheet, onReorder = { order -> viewModel.update { it.arrange(order) } }) { id ->
                when (val item = items[id]) {
                    null -> Unit
                    is HomeItem.App -> AppRow(item.app, config.icons, viewModel.repository, { viewModel.open(item.id) }, { viewModel.show(Sheet.AppMenu(item.id)) }, { viewModel.show(Sheet.Messages(item.id)) })
                    is HomeItem.Shortcut -> ItemRow(item.name, config.icons, { viewModel.open(item.app.id, Goal.Shortcut(item.shortcut.shortcut)) }, { viewModel.show(Sheet.ShortcutMenu(item.id)) }) {
                        ShortcutIcon(item, config.icons == IconStyle.MONO, viewModel.repository)
                    }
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
            onDoubleTap = { if (page == Page.Home) viewModel.doubleTap() },
            onLongPress = { if (page == Page.Home) viewModel.show(Page.Settings) },
        )
    }.homeSwipes(viewModel)
}

/** Balayer l'accueil : vers le haut la recherche, vers le bas les notifications, de côté l'appli choisie. */
@Composable
private fun Modifier.homeSwipes(viewModel: LauncherViewModel): Modifier {
    val page by rememberUpdatedState(viewModel.page)
    return pointerInput(Unit) {
        var travelled = Offset.Zero
        var done = false
        detectDragGestures(onDragStart = {
            travelled = Offset.Zero
            done = false
        }) { change, amount ->
            travelled += amount
            if (done || page != Page.Home) return@detectDragGestures
            val (x, y) = travelled
            val vertical = abs(y) > abs(x) * 1.5f && abs(y) > 48.dp.toPx()
            // Plus long de côté : un geste vertical part souvent de travers.
            val horizontal = abs(x) > abs(y) * 2 && abs(x) > 72.dp.toPx()
            if (!vertical && !horizontal) return@detectDragGestures
            done = true
            change.consume()
            when {
                horizontal -> viewModel.swipe(if (x < 0) Side.LEFT else Side.RIGHT)
                y < 0 -> viewModel.show(Page.Search)
                viewModel.config.value.swipeDown -> viewModel.openNotifications()
            }
        }
    }
}
