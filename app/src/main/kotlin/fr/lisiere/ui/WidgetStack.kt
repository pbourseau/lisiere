package fr.lisiere.ui

import android.appwidget.AppWidgetProviderInfo
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.config.LauncherConfig
import fr.lisiere.system.LocalWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** Les widgets, l'un derrière l'autre : on glisse de côté pour passer au suivant. */
@Composable
fun WidgetStack(viewModel: LauncherViewModel, config: LauncherConfig) {
    val widgets = LocalWidgets.current
    val ids = config.widgets
    val pager = rememberPagerState(initialPage = widgets.current.coerceIn(ids.indices)) { ids.size }
    // Un widget ajouté ou déplacé reste sous les yeux. À faire avant de noter la page, que l'effet suivant remplace.
    LaunchedEffect(ids) { pager.scrollToPage(widgets.current.coerceIn(ids.indices)) }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.drop(1).collect { widgets.current = it } }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalPager(pager, Modifier.fillMaxWidth().height(config.widgetHeight.dp.dp), beyondViewportPageCount = ids.size, pageSpacing = 12.dp, key = { ids[it] }) { index ->
            WidgetFrame(ids[index]) { viewModel.show(Sheet.WidgetMenu(ids[index])) }
        }
        if (ids.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ids.indices.forEach { Box(Modifier.size(6.dp).background(if (it == pager.currentPage) Color.White else Color(0x66FFFFFF), CircleShape)) }
            }
        }
    }
}

@Composable
private fun WidgetFrame(id: Int, onLongPress: () -> Unit) {
    val widgets = LocalWidgets.current
    val density = LocalDensity.current.density
    Box(Modifier.fillMaxSize().onLongPressAnywhere(onLongPress), contentAlignment = Alignment.Center) {
        key(id) {
            val name = widgets.nameOf(id)
            if (name == null) {
                Text(stringResource(R.string.widget_missing), fontSize = 15.sp, style = onWallpaper())
            } else {
                AndroidView(
                    factory = { context -> widgets.view(id) ?: View(context) },
                    modifier = Modifier.fillMaxSize().onSizeChanged { widgets.resize(id, it.width / density, it.height / density) },
                )
            }
        }
    }
}

/** L'appui long passe avant le widget, qui réagit lui-même aux touchers. */
@Composable
private fun Modifier.onLongPressAnywhere(action: () -> Unit): Modifier {
    val current by rememberUpdatedState(action)
    val view = LocalView.current
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed || (change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                }
            } catch (_: PointerEventTimeoutCancellationException) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                current()
                // Le reste du geste est retiré au widget, qui y verrait un toucher.
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }
}

private class Offer(val info: AppWidgetProviderInfo, val name: String)

/** Tous les widgets du téléphone, rangés par appli. */
@Composable
fun WidgetPickerPage() {
    val context = LocalContext.current
    val widgets = LocalWidgets.current
    val offers by produceState<List<Pair<String, List<Offer>>>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            val packages = context.packageManager
            fun appName(name: String) = runCatching { packages.getApplicationLabel(packages.getApplicationInfo(name, 0)).toString() }.getOrDefault(name)
            widgets.available().groupBy { appName(it.provider.packageName) }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
                .map { (app, infos) -> app to infos.map { Offer(it, it.loadLabel(packages).orEmpty()) }.sortedBy { it.name } }
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(SettingsGround).safeDrawingPadding().padding(horizontal = 24.dp)) {
        item { Text(stringResource(R.string.widget_add), Modifier.padding(vertical = 24.dp), fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Light) }
        offers.forEach { (app, list) ->
            item { Text(app, Modifier.padding(top = 18.dp, bottom = 4.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            items(list) { OfferRow(it) { widgets.add(it.info) } }
        }
    }
}

@Composable
private fun OfferRow(offer: Offer, onClick: () -> Unit) {
    val context = LocalContext.current
    val preview by produceState<ImageBitmap?>(null, offer) {
        value = withContext(Dispatchers.IO) { runCatching { (offer.info.loadPreviewImage(context, 0) ?: offer.info.loadIcon(context, 0))?.toPreview() }.getOrNull() }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).heightIn(min = 84.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.size(96.dp, 68.dp), contentAlignment = Alignment.Center) { preview?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) } }
        Column {
            Text(offer.name, fontSize = 17.sp, lineHeight = 22.sp)
            val (columns, rows) = cellsOf(offer.info, LocalDensity.current.density)
            Text(stringResource(R.string.widget_cells, columns, rows), fontSize = 14.sp, color = Color(0xFFB9C0CA))
        }
    }
}

private fun Drawable.toPreview(): ImageBitmap {
    val scale = minOf(1f, 400f / maxOf(intrinsicWidth, intrinsicHeight, 1))
    return toBitmap((intrinsicWidth * scale).toInt().coerceAtLeast(1), (intrinsicHeight * scale).toInt().coerceAtLeast(1)).asImageBitmap()
}

/** La taille conseillée, en cases de l'accueil habituel d'Android. */
private fun cellsOf(info: AppWidgetProviderInfo, density: Float): Pair<Int, Int> {
    if (Build.VERSION.SDK_INT >= 31 && info.targetCellWidth > 0 && info.targetCellHeight > 0) return info.targetCellWidth to info.targetCellHeight
    fun cells(pixels: Int) = ceil((pixels / density + 30) / 70).toInt().coerceAtLeast(1)
    return cells(info.minWidth) to cells(info.minHeight)
}
