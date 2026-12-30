package fr.lisiere.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.R
import fr.lisiere.apps.AppRepository
import fr.lisiere.apps.ShownApp
import fr.lisiere.config.IconStyle

/** Une ombre légère, qui garde le texte lisible sur n'importe quel fond d'écran. */
@Composable
fun onWallpaper(): TextStyle = LocalTextStyle.current.copy(shadow = Shadow(Color(0x66000000), Offset(0f, 1f), 8f))

@Composable
fun nameOf(app: ShownApp): String = if (app.entry.work) stringResource(R.string.work_app, app.name) else app.name

@Composable
fun AppRow(app: ShownApp, style: IconStyle, repository: AppRepository, onClick: () -> Unit, onLongClick: () -> Unit) {
    ItemRow(nameOf(app), style, onClick, onLongClick) { AppIcon(app, style == IconStyle.MONO, repository) }
}

@Composable
fun ItemRow(name: String, style: IconStyle, onClick: () -> Unit, onLongClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (style != IconStyle.NONE) icon()
        Text(name, fontSize = if (style == IconStyle.NONE) 23.sp else 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onWallpaper())
    }
}

@Composable
fun AppIcon(app: ShownApp, mono: Boolean, repository: AppRepository) {
    val icon by produceState(repository.cachedIcon(app.entry, mono), app.entry, mono) { value = repository.icon(app.entry, mono) }
    Box(Modifier.size(44.dp).then(if (mono) Modifier.background(Color(0x33FFFFFF), CircleShape) else Modifier).clip(CircleShape)) {
        icon?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) }
    }
}

/** Quatre pastilles, comme les applis rangées à l'intérieur. */
@Composable
fun FolderIcon() {
    Canvas(Modifier.size(44.dp).background(Color(0x33FFFFFF), CircleShape)) {
        val tile = 9.dp.toPx()
        val gap = 3.dp.toPx()
        val start = (size.width - 2 * tile - gap) / 2
        for (x in 0..1) {
            for (y in 0..1) {
                drawRoundRect(Color.White, Offset(start + x * (tile + gap), start + y * (tile + gap)), Size(tile, tile), CornerRadius(tile / 3))
            }
        }
    }
}
