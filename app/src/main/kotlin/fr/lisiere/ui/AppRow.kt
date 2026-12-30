package fr.lisiere.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.lisiere.R
import fr.lisiere.apps.AppRepository
import fr.lisiere.apps.HomeItem
import fr.lisiere.apps.ShownApp
import fr.lisiere.config.IconStyle
import fr.lisiere.info.LocalMessages

/** Une ombre légère, qui garde le texte lisible sur n'importe quel fond d'écran. */
@Composable
fun onWallpaper(): TextStyle = LocalTextStyle.current.copy(shadow = Shadow(Color(0x66000000), Offset(0f, 1f), 8f))

@Composable
fun nameOf(app: ShownApp): String = if (app.entry.work) stringResource(R.string.work_app, app.name) else app.name

@Composable
fun AppRow(app: ShownApp, style: IconStyle, repository: AppRepository, onClick: () -> Unit, onLongClick: () -> Unit, onMessages: () -> Unit) {
    val message = LocalMessages.current.of(app.entry).firstOrNull()
    val name = nameOf(app)
    val button = @Composable {
        RoundButton(stringResource(R.string.messages_of, name), onMessages) {
            // Une bulle de dialogue.
            val left = center.x - 9.dp.toPx()
            val top = center.y - 8.dp.toPx()
            drawRoundRect(Color.White, Offset(left, top), Size(18.dp.toPx(), 13.dp.toPx()), CornerRadius(4.dp.toPx()))
            drawPath(
                Path().apply {
                    moveTo(left + 4.dp.toPx(), top + 12.dp.toPx())
                    lineTo(left + 4.dp.toPx(), top + 17.dp.toPx())
                    lineTo(left + 10.dp.toPx(), top + 12.dp.toPx())
                    close()
                },
                Color.White,
            )
        }
    }
    ItemRow(name, style, onClick, onLongClick, detail = message?.line, trailing = button.takeIf { message != null }) { AppIcon(app, style == IconStyle.MONO, repository) }
}

@Composable
fun ItemRow(
    name: String,
    style: IconStyle,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    detail: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    icon: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClickLabel = stringResource(R.string.menu), onLongClick = onLongClick)
            .heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (style != IconStyle.NONE) icon()
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = if (style == IconStyle.NONE) 23.sp else 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onWallpaper())
            if (detail != null) Text(detail, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onWallpaper())
        }
        trailing?.invoke()
    }
}

@Composable
fun AppIcon(app: ShownApp, mono: Boolean, repository: AppRepository) {
    val pack by repository.pack.collectAsStateWithLifecycle()
    val icon by produceState(repository.cachedIcon(app.entry, mono), app.entry, mono, pack) { if (pack != null) value = repository.icon(app.entry, mono) }
    // Une icône en couleur a déjà sa forme, celle du téléphone ou celle du pack.
    Box(Modifier.size(44.dp).then(if (mono) Modifier.background(Color(0x33FFFFFF), CircleShape).clip(CircleShape) else Modifier)) {
        icon?.let { Image(it, contentDescription = null, Modifier.fillMaxSize()) }
    }
}

/** L'icône du raccourci ; à défaut, celle de l'appli. */
@Composable
fun ShortcutIcon(item: HomeItem.Shortcut, mono: Boolean, repository: AppRepository) {
    val icon by produceState<ImageBitmap?>(null, item.id) { value = repository.shortcutIcon(item.app.id, item.shortcut.shortcut) }
    val found = icon ?: return AppIcon(item.app, mono, repository)
    val grey = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    Image(found, contentDescription = null, Modifier.size(44.dp), colorFilter = grey.takeIf { mono })
}

/** Quatre pastilles, comme les applis rangées à l'intérieur. */
@Composable
fun FolderIcon(ground: Color = Color(0x33FFFFFF), ink: Color = Color.White) {
    Canvas(Modifier.size(44.dp).background(ground, CircleShape)) {
        val tile = 9.dp.toPx()
        val gap = 3.dp.toPx()
        val start = (size.width - 2 * tile - gap) / 2
        for (x in 0..1) {
            for (y in 0..1) {
                drawRoundRect(ink, Offset(start + x * (tile + gap), start + y * (tile + gap)), Size(tile, tile), CornerRadius(tile / 3))
            }
        }
    }
}
