package fr.lisiere.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.Slot
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

@Composable
private fun timeOf(minutes: Int): String = hour(LocalContext.current, LocalDate.now().atTime(minutes / 60, minutes % 60))

@Composable
fun textOf(slot: Slot): String {
    val locale = LocalConfiguration.current.locales[0]
    val days = when (slot.days) {
        (1..7).toSet() -> stringResource(R.string.days_all)
        (1..5).toSet() -> stringResource(R.string.days_week)
        setOf(6, 7) -> stringResource(R.string.days_weekend)
        else -> slot.days.sorted().joinToString(" ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, locale) }
    }
    return stringResource(R.string.slot_text, days, timeOf(slot.from), timeOf(slot.to))
}

/** Les jours, puis le début et la fin. */
@Composable
private fun SlotEditor(slot: Slot, dark: Boolean, onChange: (Slot) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]

    fun pick(minutes: Int, onPick: (Int) -> Unit) = TimePickerDialog(
        context,
        if (dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert,
        { _, hour, minute -> onPick(hour * 60 + minute) },
        minutes / 60,
        minutes % 60,
        DateFormat.is24HourFormat(context),
    ).show()

    SheetCard {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            DayOfWeek.entries.forEach { day ->
                val on = day.value in slot.days
                val name = day.getDisplayName(TextStyle.FULL, locale)
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) PanelStrong else PanelButton)
                        .toggleable(on, role = Role.Checkbox) { onChange(slot.copy(days = if (it) slot.days + day.value else slot.days - day.value)) }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) { Text(day.getDisplayName(TextStyle.NARROW, locale), color = if (on) PanelOnStrong else PanelInk, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
            }
        }
        SheetRow(stringResource(R.string.slot_from), { pick(slot.from) { onChange(slot.copy(from = it)) } }) {
            Text(timeOf(slot.from), fontSize = 17.sp)
            Chevron()
        }
        SheetRow(stringResource(R.string.slot_to), { pick(slot.to) { onChange(slot.copy(to = it)) } }) {
            Text(timeOf(slot.to), fontSize = 17.sp)
            Chevron()
        }
    }
}

private val evening = Slot(18 * 60, 23 * 60)

@Composable
fun PauseSlotSheet(index: Int?, viewModel: LauncherViewModel, config: LauncherConfig) {
    var slot by remember { mutableStateOf(index?.let(config.pauseSlots::getOrNull) ?: evening) }
    Title(stringResource(R.string.pause_when))
    SlotEditor(slot, darkPanels(config)) { slot = it }
    SheetButton(stringResource(R.string.number_done), strong = slot.days.isNotEmpty(), enabled = slot.days.isNotEmpty()) {
        viewModel.update { it.copy(pauseSlots = if (index == null) it.pauseSlots + slot else it.pauseSlots.mapIndexed { i, old -> if (i == index) slot else old }) }
        viewModel.closeSheet()
    }
    if (index != null) {
        SheetButton(stringResource(R.string.slot_delete)) {
            viewModel.update { it.copy(pauseSlots = it.pauseSlots.filterIndexed { i, _ -> i != index }) }
            viewModel.closeSheet()
        }
    }
}

@Composable
fun ProfileSheet(id: String?, viewModel: LauncherViewModel, config: LauncherConfig) {
    val profile = config.profiles.firstOrNull { it.id == id }
    var name by remember { mutableStateOf(profile?.name.orEmpty()) }
    var slot by remember { mutableStateOf(profile?.slot ?: evening) }
    val ready = name.isNotBlank() && slot.days.isNotEmpty()
    Title(profile?.name ?: stringResource(R.string.profile_new))
    InputBox(name, { name = it }, stringResource(R.string.profile_name), ImeAction.Done) {}
    SlotEditor(slot, darkPanels(config)) { slot = it }
    if (id == null) Hint(stringResource(R.string.profile_copy))
    SheetButton(stringResource(R.string.number_done), strong = ready, enabled = ready) { viewModel.saveProfile(id, name, slot) }
    if (id != null) {
        SheetButton(stringResource(R.string.profile_edit)) { viewModel.editProfile(id) }
        SheetButton(stringResource(R.string.profile_delete)) { viewModel.deleteProfile(id) }
    }
}

/** Les moments où demander confirmation avant d'ouvrir une appli. */
@Composable
fun PauseSlots(viewModel: LauncherViewModel, config: LauncherConfig) {
    Subtitle(R.string.pause_when)
    SheetCard {
        if (config.pauseSlots.isEmpty()) SheetRow(stringResource(R.string.slot_always))
        config.pauseSlots.forEachIndexed { index, slot -> SheetRow(textOf(slot), { viewModel.show(Sheet.PauseSlot(index)) }) { Chevron() } }
        SheetRow(stringResource(R.string.slot_add), { viewModel.show(Sheet.PauseSlot(null)) }) { Chevron() }
    }
}

@Composable
fun Profiles(viewModel: LauncherViewModel, config: LauncherConfig) {
    Subtitle(R.string.profiles)
    SheetCard {
        config.profiles.forEach { profile -> SheetRow(profile.name, { viewModel.show(Sheet.ProfileMenu(profile.id)) }, textOf(profile.slot)) { Chevron() } }
        SheetRow(stringResource(R.string.profile_add), { viewModel.show(Sheet.ProfileMenu(null)) }) { Chevron() }
    }
    Hint(stringResource(R.string.profiles_hint))
}
