package fr.lisiere.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.Goal
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.AppShortcut
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.HomeItem
import fr.lisiere.apps.ShownApp
import fr.lisiere.config.DoubleTap
import fr.lisiere.config.Folder
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.QuickApp
import fr.lisiere.config.Side
import fr.lisiere.config.WidgetHeight
import fr.lisiere.info.CalendarInfo
import fr.lisiere.info.Destination
import fr.lisiere.info.LocalMessages
import fr.lisiere.system.LocalWidgets
import fr.lisiere.system.NotificationService
import kotlinx.coroutines.delay

@Composable
fun SheetContent(sheet: Sheet, viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Panel)
            // Un toucher sur le panneau ne doit pas atteindre le voile, qui le fermerait.
            .clickable(interactionSource = null, indication = null) {}
            .verticalScroll(remember(sheet) { ScrollState(0) })
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(color = PanelInk)) {
            when (sheet) {
                is Sheet.AppMenu -> catalog.app(sheet.app)?.let { AppMenu(it, viewModel, catalog, config) }
                is Sheet.FolderChoice -> FolderChoice(sheet.app, viewModel, config)
                is Sheet.FolderMenu -> config.folder(sheet.folder)?.let { FolderMenu(it, viewModel, catalog) }
                is Sheet.FolderContent -> config.folder(sheet.folder)?.let { FolderContent(it, viewModel, catalog) }
                is Sheet.Messages -> catalog.app(sheet.app)?.let { MessageList(it, viewModel) }
                is Sheet.Pause -> catalog.app(sheet.app)?.let { Pause(it, sheet, viewModel, config) }
                is Sheet.Limit -> catalog.app(sheet.app)?.let { LimitSheet(it, viewModel, config) }
                is Sheet.Session -> catalog.app(sheet.app)?.let { SessionSheet(it, viewModel, config) }
                is Sheet.FolderLimit -> config.folder(sheet.folder)?.let { FolderLimitSheet(it, viewModel) }
                is Sheet.ShortcutMenu -> catalog.shortcut(sheet.shortcut)?.let { ShortcutMenu(it, viewModel, catalog) }
                is Sheet.PauseSlot -> PauseSlotSheet(sheet.index, viewModel, config)
                is Sheet.ProfileMenu -> ProfileSheet(sheet.profile, viewModel, config)
                Sheet.Focus -> FocusSheet(viewModel, catalog, config)
                Sheet.FocusApps -> FocusAppsSheet(viewModel, catalog, config)
                Sheet.Notes -> NotesSheet(viewModel, config)
                Sheet.DoubleTapChoice -> DoubleTapChoice(viewModel, catalog, config)
                Sheet.PauseSeconds -> PauseSecondsSheet(viewModel, config)
                Sheet.Calendars -> CalendarChoice(viewModel, config)
                is Sheet.QuickChoice -> QuickChoice(sheet, viewModel, catalog)
                is Sheet.SwipeChoice -> SwipeChoice(sheet.side, viewModel, catalog, config)
                is Sheet.Departure -> Departure(sheet.destinations, viewModel, config)
                Sheet.ScreenTime -> ScreenTimeSheet(viewModel, catalog, config.lockHidden)
                is Sheet.WidgetMenu -> WidgetMenu(sheet.widget, viewModel, config)
            }
        }
    }
}

@Composable
private fun AppMenu(app: ShownApp, viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    // `null` le temps de les lire.
    val shortcuts by produceState<List<AppShortcut>?>(null, app.id) { value = viewModel.repository.shortcuts(app.id) }
    SheetHeader(nameOf(app), app.name, { name -> viewModel.update { it.renameApp(app.id, name) } }, { AppIcon(app, mono = false, viewModel.repository) }) {
        IconButton(R.drawable.ic_info, stringResource(R.string.app_info)) { viewModel.showInfo(app.id) }
    }
    val actions = shortcuts ?: return
    if (actions.isNotEmpty()) {
        SheetCard {
            actions.forEach { shortcut ->
                SheetRow(shortcut.label, onClick = { viewModel.open(app.id, Goal.Shortcut(shortcut.id)) }, mark = {
                    // Sans icône, le nom reste aligné sur les autres.
                    Box(Modifier.size(28.dp)) { shortcut.icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
                }) {
                    val placed = config.favorites.orEmpty().any { id -> config.shortcut(id)?.let { it.app == app.id && it.shortcut == shortcut.id } == true }
                    IconButton(if (placed) R.drawable.ic_star else R.drawable.ic_star_outline, stringResource(if (placed) R.string.shortcut_remove else R.string.shortcut_place)) { viewModel.toggleShortcut(app.id, shortcut) }
                }
            }
        }
    }
    val favorite = app.id in config.favorites.orEmpty()
    SheetCard {
        if (favorite) MoveRow(app.id, viewModel, catalog)
        Toggle(stringResource(R.string.pause_enable), app.id in config.paused) { viewModel.update { it.togglePause(app.id) } }
        // Android ne donne pas le temps passé dans le profil professionnel.
        if (!app.entry.work) {
            SheetRow(stringResource(R.string.limit), onClick = { viewModel.show(Sheet.Limit(app.id)) }) {
                Text(config.limits[app.id]?.let { durationOf(it) } ?: stringResource(R.string.limit_off), fontSize = 15.sp, color = PanelSoft)
                Chevron()
            }
            SheetRow(stringResource(R.string.session), onClick = { viewModel.show(Sheet.Session(app.id)) }) {
                Text(config.sessions[app.id]?.let { durationOf(it.minutes) } ?: stringResource(R.string.limit_off), fontSize = 15.sp, color = PanelSoft)
                Chevron()
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Tile(if (favorite) R.drawable.ic_star else R.drawable.ic_star_outline, stringResource(R.string.favorite), Modifier.weight(1f), on = favorite) {
            viewModel.update { it.toggleFavorite(app.id) }
        }
        val folder = config.folderOf(app.id)
        Tile(R.drawable.ic_folder, stringResource(if (folder == null) R.string.folder else R.string.folder_take_out), Modifier.weight(1f), on = folder != null) {
            if (folder == null) viewModel.show(Sheet.FolderChoice(app.id)) else viewModel.update { it.takeOut(app.id) }
        }
        Tile(R.drawable.ic_hide, stringResource(R.string.hide), Modifier.weight(1f)) { viewModel.hide(app.id) }
        if (!app.entry.system) Tile(R.drawable.ic_delete, stringResource(R.string.uninstall), Modifier.weight(1f)) { viewModel.uninstall(app.id) }
    }
}

@Composable
private fun FolderChoice(app: String, viewModel: LauncherViewModel, config: LauncherConfig) {
    Title(stringResource(R.string.folder_put))
    if (config.folders.isNotEmpty()) {
        SheetCard {
            config.folders.forEach { folder ->
                SheetRow(folder.name, onClick = {
                    viewModel.update { it.putInFolder(folder.id, app) }
                    viewModel.show(Page.Home)
                }, mark = { Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(24.dp), tint = PanelInk) })
            }
        }
    }
    var name by remember { mutableStateOf("") }
    InputBox(name, { name = it }, stringResource(R.string.folder_new), ImeAction.Done) { viewModel.createFolder(name, app) }
    SheetButton(stringResource(R.string.folder_create), strong = name.isNotBlank(), enabled = name.isNotBlank()) { viewModel.createFolder(name, app) }
}

@Composable
private fun FolderMenu(folder: Folder, viewModel: LauncherViewModel, catalog: Catalog) {
    SheetHeader(folder.name, folder.name, { name -> viewModel.update { it.renameFolder(folder.id, name) } }, { FolderIcon(PanelStrong, PanelOnStrong) })
    SheetCard {
        MoveRow(folder.id, viewModel, catalog)
        SheetRow(stringResource(R.string.limit), onClick = { viewModel.show(Sheet.FolderLimit(folder.id)) }) {
            Text(folder.limit?.let { durationOf(it) } ?: stringResource(R.string.limit_off), fontSize = 15.sp, color = PanelSoft)
            Chevron()
        }
        SheetRow(stringResource(R.string.folder_delete), onClick = {
            viewModel.update { it.deleteFolder(folder.id) }
            viewModel.closeSheet()
        }) { Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(22.dp), tint = PanelInk) }
    }
}

@Composable
private fun ShortcutMenu(item: HomeItem.Shortcut, viewModel: LauncherViewModel, catalog: Catalog) {
    SheetHeader(item.name, item.name, { name -> viewModel.update { it.renameApp(item.id, name) } }, { ShortcutIcon(item, mono = false, viewModel.repository) })
    SheetCard {
        MoveRow(item.id, viewModel, catalog)
        SheetRow(stringResource(R.string.shortcut_remove), onClick = {
            viewModel.update { it.toggleFavorite(item.id) }
            viewModel.closeSheet()
        }) { Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(22.dp), tint = PanelInk) }
    }
}

@Composable
private fun FolderContent(folder: Folder, viewModel: LauncherViewModel, catalog: Catalog) {
    val apps = catalog.inFolder(folder)
    Title(folder.name)
    if (apps.isEmpty()) Text(stringResource(R.string.folder_empty), fontSize = 15.sp)
    apps.chunked(3).forEach { line ->
        Row {
            line.forEach { app ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .combinedClickable(onClick = { viewModel.open(app.id) }, onLongClick = { viewModel.show(Sheet.AppMenu(app.id)) })
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AppIcon(app, mono = false, viewModel.repository)
                    Text(nameOf(app), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            repeat(3 - line.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Pause(app: ShownApp, sheet: Sheet.Pause, viewModel: LauncherViewModel, config: LauncherConfig) {
    var left by remember(sheet) { mutableIntStateOf(config.pauseSeconds) }
    LaunchedEffect(sheet) {
        while (left > 0) {
            delay(1_000)
            left--
        }
    }
    val session = sheet.session?.let { durationOf(it) }
    Title(if (session == null) stringResource(R.string.pause_title, app.name) else stringResource(R.string.session_over, session, app.name))
    val used = sheet.usage?.let { stringResource(R.string.pause_used, durationOf(it.minutes), pluralStringResource(R.plurals.opens, it.opens, it.opens)) }
    val passed = sheet.limit?.let { if (it.folder == null) stringResource(R.string.pause_limit, durationOf(it.minutes)) else stringResource(R.string.pause_folder_limit, durationOf(it.minutes), it.folder) }
    val focus = sheet.focusUntil?.let { stringResource(R.string.pause_focus, clockTime(it)) }
    Text(listOfNotNull(used, passed, focus).let { if (passed == null && focus == null) it + stringResource(R.string.pause_text) else it }.joinToString(" "), Modifier.padding(bottom = 6.dp), fontSize = 15.sp, lineHeight = 21.sp)
    SheetButton(stringResource(R.string.pause_leave), strong = true) { viewModel.show(Page.Home) }
    val go = when {
        left > 0 -> stringResource(if (session == null) R.string.pause_wait else R.string.session_wait, left)
        session == null -> stringResource(R.string.pause_open)
        else -> stringResource(R.string.session_more, session)
    }
    SheetButton(go, enabled = left == 0) { viewModel.confirm(sheet) }
}

@Composable
private fun MessageList(app: ShownApp, viewModel: LauncherViewModel) {
    val messages = LocalMessages.current.of(app.entry)
    // Le dernier message a été effacé, ici ou dans le volet des notifications.
    LaunchedEffect(messages.isEmpty()) { if (messages.isEmpty()) viewModel.closeSheet() }
    Title(nameOf(app))
    messages.forEach { message ->
        key(message.key) {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Column {
                    if (message.title.isNotBlank()) Text(message.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    if (message.text.isNotBlank()) Text(message.text, fontSize = 16.sp, lineHeight = 22.sp, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
                if (message.canReply) {
                    var answer by remember { mutableStateOf("") }
                    InputBox(answer, { answer = it }, stringResource(R.string.reply_hint), ImeAction.Send) { viewModel.reply(message.key, answer) }
                    if (answer.isNotBlank()) SheetButton(stringResource(R.string.reply), strong = true) { viewModel.reply(message.key, answer) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetButton(stringResource(R.string.open), Modifier.weight(1f)) { viewModel.openMessage(message.key) }
                    SheetButton(stringResource(R.string.dismiss), Modifier.weight(1f)) { NotificationService.dismiss(message.key) }
                }
            }
        }
    }
}

/** Choisit l'appli de l'horloge, de l'agenda, de la météo ou du bouton « Départ » ; elle sera retenue. */
@Composable
private fun QuickChoice(sheet: Sheet.QuickChoice, viewModel: LauncherViewModel, catalog: Catalog) {
    val suited = remember(sheet.use, catalog) { viewModel.repository.candidatesFor(sheet.use, viewModel.repository.apps.value.orEmpty()).mapNotNull(catalog::app) }
    var all by remember(sheet) { mutableStateOf(suited.isEmpty()) }
    Title(
        stringResource(
            when (sheet.use) {
                QuickApp.CLOCK -> R.string.quick_clock
                QuickApp.CALENDAR -> R.string.quick_calendar
                QuickApp.WEATHER -> R.string.quick_weather
                QuickApp.NAVIGATION -> R.string.quick_navigation
            },
        ),
    )
    Text(stringResource(R.string.quick_text), fontSize = 15.sp, lineHeight = 21.sp)
    SheetCard {
        (if (all) catalog.apps else suited).forEach { app ->
            SheetRow(nameOf(app), onClick = {
                viewModel.update { it.copy(quickApps = it.quickApps + (sheet.use to app.id)) }
                viewModel.closeSheet()
                sheet.goal?.let { viewModel.open(app.id, it) }
            }, mark = { AppIcon(app, mono = false, viewModel.repository) })
        }
    }
    if (!all) SheetButton(stringResource(R.string.quick_other)) { all = true }
}

@Composable
private fun SwipeChoice(side: Side, viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    fun choose(app: String?) {
        viewModel.update { it.withSwipe(side, app) }
        viewModel.closeSheet()
    }
    Title(stringResource(if (side == Side.LEFT) R.string.swipe_left else R.string.swipe_right))
    SheetCard {
        SheetRow(stringResource(R.string.swipe_nothing), { choose(null) }, selected = config.swipe(side) == null) { if (config.swipe(side) == null) Check() }
        catalog.apps.forEach { app ->
            val on = config.swipe(side) == app.id
            SheetRow(nameOf(app), { choose(app.id) }, selected = on, mark = { AppIcon(app, mono = false, viewModel.repository) }) { if (on) Check() }
        }
    }
}

@Composable
private fun DoubleTapChoice(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    fun choose(action: DoubleTap, app: String? = null) {
        viewModel.update { it.copy(doubleTap = action, doubleTapApp = app) }
        viewModel.closeSheet()
    }
    Title(stringResource(R.string.double_tap))
    SheetCard {
        listOf(DoubleTap.LOCK to R.string.double_tap_lock, DoubleTap.SEARCH to R.string.double_tap_search, DoubleTap.FOCUS to R.string.focus, DoubleTap.NOTHING to R.string.swipe_nothing).forEach { (action, name) ->
            val on = config.doubleTap == action
            SheetRow(stringResource(name), { choose(action) }, selected = on) { if (on) Check() }
        }
        catalog.apps.forEach { app ->
            val on = config.doubleTap == DoubleTap.APP && config.doubleTapApp == app.id
            SheetRow(nameOf(app), { choose(DoubleTap.APP, app.id) }, selected = on, mark = { AppIcon(app, mono = false, viewModel.repository) }) { if (on) Check() }
        }
    }
}

@Composable
private fun Departure(destinations: List<Destination>, viewModel: LauncherViewModel, config: LauncherConfig) {
    val context = LocalContext.current
    fun go(address: String) = viewModel.open(QuickApp.NAVIGATION, Goal.Directions(address))
    Title(stringResource(R.string.departure_title))
    SheetCard {
        destinations.forEach { (event, address) ->
            SheetRow(event.title.ifBlank { stringResource(R.string.event_untitled) }, { go(address) }, "${hour(context, event.begin)}, $address")
        }
        listOf(R.string.place_home to config.homeAddress, R.string.place_work to config.workAddress).forEach { (name, address) ->
            if (address.isNotBlank()) SheetRow(stringResource(name), { go(address) }, address)
        }
    }
    SheetButton(stringResource(R.string.departure_elsewhere)) { viewModel.open(QuickApp.NAVIGATION) }
}

@Composable
private fun CalendarChoice(viewModel: LauncherViewModel, config: LauncherConfig) {
    val calendars by produceState(emptyList<CalendarInfo>()) { value = viewModel.agenda.calendars() }
    val shown = config.calendars ?: calendars.filter { it.visible }.map { it.id }.toSet()
    Title(stringResource(R.string.calendars))
    SheetCard {
        calendars.forEach { calendar ->
            Toggle(calendar.name, calendar.id in shown) { on ->
                viewModel.update { it.copy(calendars = if (on) shown + calendar.id else shown - calendar.id) }
            }
        }
    }
}

@Composable
private fun WidgetMenu(id: Int, viewModel: LauncherViewModel, config: LauncherConfig) {
    val widgets = LocalWidgets.current
    Title(widgets.nameOf(id) ?: stringResource(R.string.widget_missing))
    val index = config.widgets.indexOf(id)
    if (config.widgets.size > 1) {
        fun move(step: Int) {
            widgets.current = index + step
            viewModel.update { it.moveWidget(id, step) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(stringResource(R.string.widget_before), Modifier.weight(1f), enabled = index > 0) { move(-1) }
            SheetButton(stringResource(R.string.widget_after), Modifier.weight(1f), enabled = index in 0 until config.widgets.lastIndex) { move(1) }
        }
    }
    SheetCard {
        Choice(
            R.string.widget_height,
            listOf(WidgetHeight.SMALL to R.string.height_small, WidgetHeight.MEDIUM to R.string.height_medium, WidgetHeight.LARGE to R.string.height_large).named(),
            config.widgetHeight,
        ) { height -> viewModel.update { it.copy(widgetHeight = height) } }
        if (widgets.configurable(id)) {
            SheetRow(stringResource(R.string.widget_configure), {
                viewModel.closeSheet()
                widgets.configure(id)
            }) { Chevron() }
        }
        SheetRow(stringResource(R.string.widget_add), { viewModel.show(Page.WidgetPicker) }) { Chevron() }
    }
    SheetButton(stringResource(R.string.widget_remove)) {
        viewModel.closeSheet()
        viewModel.update { it.copy(widgets = it.widgets - id) }
        widgets.remove(id)
    }
}

@Composable
private fun MoveRow(id: String, viewModel: LauncherViewModel, catalog: Catalog) {
    val shown = catalog.home.map { it.id }
    val index = shown.indexOf(id)
    SheetRow(stringResource(R.string.place)) {
        // Le panneau cache les favoris : sans ce rang, on déplacerait à l'aveugle.
        Text(stringResource(R.string.place_rank, index + 1, shown.size), fontSize = 15.sp, color = PanelSoft)
        IconButton(R.drawable.ic_up, stringResource(R.string.move_up), enabled = index > 0) { viewModel.update { it.move(id, -1, shown) } }
        IconButton(R.drawable.ic_down, stringResource(R.string.move_down), enabled = index in 0 until shown.lastIndex) { viewModel.update { it.move(id, 1, shown) } }
    }
}

@Composable
fun Title(text: String) {
    Text(text, Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp).semantics { heading() }, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun InputBox(value: String, onChange: (String) -> Unit, hint: String, action: ImeAction, modifier: Modifier = Modifier, selectAll: Boolean = false, keyboard: KeyboardType = KeyboardType.Text, onAction: () -> Unit) {
    var field by remember { mutableStateOf(TextFieldValue(value, if (selectAll) TextRange(0, value.length) else TextRange(value.length))) }
    // Le texte peut aussi changer de l'extérieur.
    val current = if (field.text == value) field else TextFieldValue(value, TextRange(value.length))
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = current,
        onValueChange = {
            field = it
            if (it.text != value) onChange(it.text)
        },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(color = PanelInk, fontSize = 16.sp),
        cursorBrush = SolidColor(PanelInk),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, keyboardType = keyboard, imeAction = action),
        keyboardActions = KeyboardActions { onAction() },
        decorationBox = { text ->
            Box(Modifier.background(PanelCard, shape).border(1.dp, PanelLine, shape).heightIn(min = 48.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, color = PanelInk.copy(alpha = 0.65f), fontSize = 16.sp)
                text()
            }
        },
    )
}

@Composable
fun SheetButton(text: String, modifier: Modifier = Modifier, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    PillButton(text, if (strong) PanelStrong else PanelButton, if (strong) PanelOnStrong else PanelInk, modifier.fillMaxWidth(), enabled, side = 8.dp, onClick)
}

@Composable
fun PillButton(text: String, ground: Color, ink: Color, modifier: Modifier = Modifier, enabled: Boolean = true, side: Dp = 18.dp, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(24.dp))
            .background(ground)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = side, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) ink else ink.copy(alpha = 0.5f), fontSize = 16.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}
