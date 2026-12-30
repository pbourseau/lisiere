package fr.lisiere.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.R

/** L'icône et le nom de ce qu'on modifie ; le crayon change le nom sur place. [name] est le nom sans mention du profil. */
@Composable
fun SheetHeader(title: String, name: String, onRename: (String) -> Unit, icon: @Composable () -> Unit, actions: @Composable () -> Unit = {}) {
    var edited by remember { mutableStateOf<String?>(null) }
    fun done() {
        edited?.let { if (it != name) onRename(it) }
        edited = null
    }
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        icon()
        Box(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            val text = edited
            if (text == null) {
                Text(title, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            } else {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                InputBox(text, { edited = it }, stringResource(R.string.name), ImeAction.Done, Modifier.focusRequester(focus), selectAll = true, onAction = ::done)
            }
        }
        if (edited == null) {
            IconButton(R.drawable.ic_edit, stringResource(R.string.rename)) { edited = name }
            actions()
        } else {
            IconButton(R.drawable.ic_check, stringResource(R.string.rename_done), onClick = ::done)
        }
    }
}

/** Un groupe de lignes. */
@Composable
fun SheetCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(vertical = 4.dp)) { content() }
}

@Composable
fun SheetRow(name: String, onClick: (() -> Unit)? = null, detail: String? = null, selected: Boolean? = null, mark: (@Composable () -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                when {
                    onClick == null -> Modifier
                    selected != null -> Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
                    else -> Modifier.clickable(role = Role.Button, onClick = onClick)
                },
            )
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mark != null) Box(Modifier.padding(end = 14.dp)) { mark() }
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, color = PanelSoft, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
fun Chevron() = Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(20.dp), tint = PanelSoft)

@Composable
fun Check() = Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = PanelStrong)

/** Une action en icône, son nom dessous ; foncée quand elle est active. */
@Composable
fun Tile(@DrawableRes icon: Int, name: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) {
    val ink = if (on) Color.White else PanelInk
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (on) PanelStrong else PanelButton)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { selected = on }
            .heightIn(min = 68.dp)
            .padding(horizontal = 2.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = ink)
        Text(name, color = ink, autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 13.sp), lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun IconButton(@DrawableRes icon: Int, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), description, Modifier.size(24.dp), tint = PanelInk.copy(alpha = if (enabled) 1f else 0.3f)) }
}
