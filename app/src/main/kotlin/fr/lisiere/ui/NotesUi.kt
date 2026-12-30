package fr.lisiere.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.Note

/** Au-delà, les notes pousseraient les favoris hors de l'écran. */
private const val NOTES_SHOWN = 3

/** Les notes à faire, sous l'horloge : le rond coche, le texte ouvre la liste. */
@Composable
fun NoteLines(viewModel: LauncherViewModel, config: LauncherConfig) {
    val waiting = config.notes.withIndex().filter { !it.value.done }
    Column {
        waiting.take(NOTES_SHOWN).forEach { (index, note) ->
            val done = stringResource(R.string.note_done, note.text)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Checkbox) { check(viewModel, index, true) }.semantics { contentDescription = done },
                    contentAlignment = Alignment.CenterStart,
                ) { Box(Modifier.size(20.dp).border(2.dp, Color.White, CircleShape)) }
                NoteText(note.text, viewModel, Modifier.weight(1f))
            }
        }
        val more = waiting.size - NOTES_SHOWN
        if (waiting.isEmpty()) NoteText(stringResource(R.string.note_add), viewModel)
        if (more > 0) NoteText(stringResource(R.string.notes_more, more), viewModel)
    }
}

@Composable
private fun NoteText(text: String, viewModel: LauncherViewModel, modifier: Modifier = Modifier) = Text(
    text,
    modifier.clip(RoundedCornerShape(12.dp)).clickable { viewModel.show(Sheet.Notes) }.heightIn(min = 40.dp).wrapContentHeight(),
    fontSize = 16.sp,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    style = onWallpaper(),
)

private fun check(viewModel: LauncherViewModel, index: Int, done: Boolean) =
    viewModel.update { config -> config.copy(notes = config.notes.mapIndexed { i, note -> if (i == index) note.copy(done = done) else note }) }

@Composable
fun NotesSheet(viewModel: LauncherViewModel, config: LauncherConfig) {
    var text by remember { mutableStateOf("") }
    fun add() {
        if (text.isNotBlank()) viewModel.update { it.copy(notes = it.notes + Note(text.trim())) }
        text = ""
    }
    Title(stringResource(R.string.notes))
    if (config.notes.isNotEmpty()) {
        SheetCard { config.notes.forEachIndexed { index, note -> SheetRow(note.text, { check(viewModel, index, !note.done) }, selected = note.done, lines = 4) { if (note.done) Check() } } }
    }
    InputBox(text, { text = it }, stringResource(R.string.note_new), ImeAction.Done, Modifier.fillMaxWidth(), onAction = ::add)
    SheetButton(stringResource(R.string.note_add), strong = text.isNotBlank(), enabled = text.isNotBlank(), onClick = ::add)
    if (config.notes.any { it.done }) SheetButton(stringResource(R.string.notes_clear)) { viewModel.update { config -> config.copy(notes = config.notes.filter { !it.done }) } }
}
