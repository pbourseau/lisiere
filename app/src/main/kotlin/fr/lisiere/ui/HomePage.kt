package fr.lisiere.ui

import android.text.format.DateFormat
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.HomeItem
import fr.lisiere.config.LauncherConfig
import fr.lisiere.system.LockService
import kotlinx.coroutines.delay

@Composable
fun HomePage(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig, isDefault: Boolean, onSetDefault: () -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        Clock()
        if (!isDefault) {
            Spacer(Modifier.height(20.dp))
            PillButton(stringResource(R.string.set_default), Panel, PanelInk, onClick = onSetDefault)
            Text(stringResource(R.string.settings_hint), Modifier.padding(top = 10.dp), fontSize = 14.sp, style = onWallpaper())
        }
        Spacer(Modifier.weight(1f).height(24.dp))
        // Le défilement n'est actif que s'il sert : sinon le balayage vers le haut ouvre la recherche.
        Column(Modifier.verticalScroll(scroll, enabled = scroll.canScrollForward || scroll.canScrollBackward)) {
            catalog.home.forEach { item ->
                when (item) {
                    is HomeItem.App -> AppRow(item.app, config.icons, viewModel.repository, { viewModel.open(item.id) }, { viewModel.show(Sheet.AppMenu(item.id)) })
                    is HomeItem.Group -> ItemRow(item.folder.name, config.icons, { viewModel.show(Sheet.FolderContent(item.id)) }, { viewModel.show(Sheet.FolderMenu(item.id)) }) { FolderIcon() }
                }
            }
        }
    }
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
    }.pointerInput(Unit) {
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

@Composable
private fun Clock() {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val lifecycle = LocalLifecycleOwner.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(60_000 - now % 60_000)
            }
        }
    }
    val date = remember(now / 60_000, locale) {
        DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), now).toString().replaceFirstChar { it.titlecase(locale) }
    }
    val shadow = onWallpaper()
    // Sans AM ni PM : la grande horloge n'en a pas la place.
    val time = DateFormat.format(if (DateFormat.is24HourFormat(context)) "H:mm" else "h:mm", now).toString()
    Text(time, color = Color.White, fontSize = 72.sp, lineHeight = 76.sp, letterSpacing = (-0.03).em, fontWeight = FontWeight.Light, maxLines = 1, style = shadow)
    Text(date, fontSize = 16.sp, style = shadow)
}
