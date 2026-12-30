package fr.lisiere.ui

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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
import fr.lisiere.apps.ShownApp
import fr.lisiere.config.Folder
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.QuickApp
import fr.lisiere.config.WidgetHeight
import fr.lisiere.info.CalendarInfo
import fr.lisiere.info.Destination
import fr.lisiere.info.LocalMessages
import fr.lisiere.system.LocalWidgets
import fr.lisiere.system.NotificationService
import kotlinx.coroutines.delay

private const val PAUSE_SECONDS = 5

@Composable
fun SheetContent(sheet: Sheet, viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Panel)
            // Un toucher sur le panneau ne doit pas atteindre le voile, qui le fermerait.
            .clickable(interactionSource = null, indication = null) {}
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(color = PanelInk)) {
            when (sheet) {
                is Sheet.AppMenu -> catalog.app(sheet.app)?.let { AppMenu(it, viewModel, catalog, config) }
                is Sheet.FolderChoice -> FolderChoice(sheet.app, viewModel, config)
                is Sheet.FolderMenu -> config.folder(sheet.folder)?.let { FolderMenu(it, viewModel, catalog) }
                is Sheet.FolderContent -> config.folder(sheet.folder)?.let { FolderContent(it, viewModel, catalog) }
                is Sheet.Messages -> catalog.app(sheet.app)?.let { MessageList(it, viewModel) }
                is Sheet.Pause -> catalog.app(sheet.app)?.let { Pause(it, sheet, viewModel) }
                is Sheet.Limit -> catalog.app(sheet.app)?.let { LimitSheet(it, viewModel, config) }
                Sheet.Calendars -> CalendarChoice(viewModel, config)
                is Sheet.QuickChoice -> QuickChoice(sheet, viewModel, catalog)
                is Sheet.Departure -> Departure(sheet.destinations, viewModel, config)
                Sheet.ScreenTime -> ScreenTimeSheet(viewModel, catalog)
                is Sheet.WidgetMenu -> WidgetMenu(sheet.widget, viewModel, config)
            }
        }
    }
}

@Composable
private fun AppMenu(app: ShownApp, viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    fun apply(change: (LauncherConfig) -> LauncherConfig) {
        viewModel.update(change)
        viewModel.closeSheet()
    }
    // `null` le temps de les lire.
    val shortcuts by produceState<List<AppShortcut>?>(null, app.id) { value = viewModel.repository.shortcuts(app.id) }
    var customize by remember(app.id) { mutableStateOf(false) }
    Title(nameOf(app))
    val actions = shortcuts ?: return
    if (actions.isNotEmpty() && !customize) {
        actions.forEach { shortcut ->
            ChoiceRow(shortcut.label, onClick = { viewModel.open(app.id, Goal.Shortcut(shortcut.id)) }) {
                // Sans icône, le nom reste aligné sur les autres.
                Box(Modifier.size(38.dp)) { shortcut.icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
            }
        }
        SheetButton(stringResource(R.string.customize)) { customize = true }
        AppManagement(app, viewModel)
        return
    }
    NameField(app.name, stringResource(R.string.rename)) { name -> apply { it.renameApp(app.id, name) } }
    val favorite = app.id in config.favorites.orEmpty()
    if (favorite) MoveButtons(app.id, viewModel, catalog)
    SheetButton(stringResource(if (favorite) R.string.favorite_remove else R.string.favorite_add)) { apply { it.toggleFavorite(app.id) } }
    if (config.folderOf(app.id) == null) {
        SheetButton(stringResource(R.string.folder_put)) { viewModel.show(Sheet.FolderChoice(app.id)) }
    } else {
        SheetButton(stringResource(R.string.folder_take_out)) { apply { it.takeOut(app.id) } }
    }
    SheetButton(stringResource(if (app.id in config.paused) R.string.pause_disable else R.string.pause_enable)) { apply { it.togglePause(app.id) } }
    // Android ne donne pas le temps passé dans le profil professionnel.
    if (!app.entry.work) {
        val limit = config.limits[app.id]
        SheetButton(if (limit == null) stringResource(R.string.limit_set) else stringResource(R.string.limit_change, durationOf(limit))) { viewModel.show(Sheet.Limit(app.id)) }
    }
    SheetButton(stringResource(R.string.hide)) { apply { it.hide(app.id) } }
    AppManagement(app, viewModel)
}

@Composable
private fun AppManagement(app: ShownApp, viewModel: LauncherViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetButton(stringResource(R.string.app_info), Modifier.weight(1f)) { viewModel.showInfo(app.id) }
        SheetButton(stringResource(R.string.uninstall), Modifier.weight(1f)) { viewModel.uninstall(app.id) }
    }
}

@Composable
private fun FolderChoice(app: String, viewModel: LauncherViewModel, config: LauncherConfig) {
    Title(stringResource(R.string.folder_put))
    config.folders.forEach { folder ->
        SheetButton(folder.name) {
            viewModel.update { it.putInFolder(folder.id, app) }
            viewModel.show(Page.Home)
        }
    }
    Text(stringResource(R.string.folder_new), Modifier.padding(top = 6.dp), fontSize = 14.sp)
    NameField("", stringResource(R.string.folder_create)) { viewModel.createFolder(it, app) }
}

@Composable
private fun FolderMenu(folder: Folder, viewModel: LauncherViewModel, catalog: Catalog) {
    Title(folder.name)
    NameField(folder.name, stringResource(R.string.rename)) { name ->
        viewModel.update { it.renameFolder(folder.id, name) }
        viewModel.closeSheet()
    }
    MoveButtons(folder.id, viewModel, catalog)
    SheetButton(stringResource(R.string.folder_delete)) {
        viewModel.update { it.deleteFolder(folder.id) }
        viewModel.closeSheet()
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
private fun Pause(app: ShownApp, sheet: Sheet.Pause, viewModel: LauncherViewModel) {
    var left by remember(app.id) { mutableIntStateOf(PAUSE_SECONDS) }
    LaunchedEffect(app.id) {
        while (left > 0) {
            delay(1_000)
            left--
        }
    }
    Title(stringResource(R.string.pause_title, app.name))
    val used = sheet.usage?.let { stringResource(R.string.pause_used, durationOf(it.minutes), pluralStringResource(R.plurals.opens, it.opens, it.opens)) }
    val passed = sheet.limit?.let { stringResource(R.string.pause_limit, durationOf(it)) }
    Text(listOfNotNull(used, passed ?: stringResource(R.string.pause_text)).joinToString(" "), Modifier.padding(bottom = 6.dp), fontSize = 15.sp, lineHeight = 21.sp)
    SheetButton(stringResource(R.string.pause_leave), strong = true) { viewModel.show(Page.Home) }
    SheetButton(if (left > 0) stringResource(R.string.pause_wait, left) else stringResource(R.string.pause_open), enabled = left == 0) { viewModel.launch(app.id, sheet.goal) }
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
    (if (all) catalog.apps else suited).forEach { app ->
        ChoiceRow(
            nameOf(app),
            onClick = {
                viewModel.update { it.copy(quickApps = it.quickApps + (sheet.use to app.id)) }
                viewModel.closeSheet()
                sheet.goal?.let { viewModel.open(app.id, it) }
            },
        ) { AppIcon(app, mono = false, viewModel.repository) }
    }
    if (!all) SheetButton(stringResource(R.string.quick_other)) { all = true }
}

@Composable
private fun Departure(destinations: List<Destination>, viewModel: LauncherViewModel, config: LauncherConfig) {
    val context = LocalContext.current
    fun go(address: String) = viewModel.open(QuickApp.NAVIGATION, Goal.Directions(address))
    Title(stringResource(R.string.departure_title))
    destinations.forEach { (event, address) ->
        ChoiceRow(event.title.ifBlank { stringResource(R.string.event_untitled) }, "${hour(context, event.begin)}, $address", { go(address) })
    }
    listOf(R.string.place_home to config.homeAddress, R.string.place_work to config.workAddress).forEach { (name, address) ->
        if (address.isNotBlank()) ChoiceRow(stringResource(name), address, { go(address) })
    }
    SheetButton(stringResource(R.string.departure_elsewhere)) { viewModel.open(QuickApp.NAVIGATION) }
}

@Composable
private fun ChoiceRow(name: String, detail: String? = null, onClick: () -> Unit, mark: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        mark()
        Column {
            Text(name, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail != null) Text(detail, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CalendarChoice(viewModel: LauncherViewModel, config: LauncherConfig) {
    val calendars by produceState(emptyList<CalendarInfo>()) { value = viewModel.agenda.calendars() }
    val shown = config.calendars ?: calendars.filter { it.visible }.map { it.id }.toSet()
    Title(stringResource(R.string.calendars))
    calendars.forEach { calendar ->
        Toggle(calendar.name, calendar.id in shown, onPanel = true) { on ->
            viewModel.update { it.copy(calendars = if (on) shown + calendar.id else shown - calendar.id) }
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
    Text(stringResource(R.string.widget_height), fontSize = 14.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(WidgetHeight.SMALL to R.string.height_small, WidgetHeight.MEDIUM to R.string.height_medium, WidgetHeight.LARGE to R.string.height_large).forEach { (height, name) ->
            SheetButton(stringResource(name), Modifier.weight(1f), strong = config.widgetHeight == height) { viewModel.update { it.copy(widgetHeight = height) } }
        }
    }
    if (widgets.configurable(id)) {
        SheetButton(stringResource(R.string.widget_configure)) {
            viewModel.closeSheet()
            widgets.configure(id)
        }
    }
    SheetButton(stringResource(R.string.widget_add)) { viewModel.show(Page.WidgetPicker) }
    SheetButton(stringResource(R.string.widget_remove)) {
        viewModel.closeSheet()
        viewModel.update { it.copy(widgets = it.widgets - id) }
        widgets.remove(id)
    }
}

@Composable
private fun MoveButtons(id: String, viewModel: LauncherViewModel, catalog: Catalog) {
    val shown = catalog.home.map { it.id }
    val index = shown.indexOf(id)
    // Le panneau reste ouvert, pour déplacer de plusieurs places d'affilée.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetButton(stringResource(R.string.move_up), Modifier.weight(1f), enabled = index > 0) { viewModel.update { it.move(id, -1, shown) } }
        SheetButton(stringResource(R.string.move_down), Modifier.weight(1f), enabled = index in 0 until shown.lastIndex) { viewModel.update { it.move(id, 1, shown) } }
    }
}

@Composable
fun Title(text: String) {
    Text(text, Modifier.padding(bottom = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun NameField(initial: String, action: String, onDone: (String) -> Unit) {
    var name by remember(initial) { mutableStateOf(initial) }
    InputBox(name, { name = it }, stringResource(R.string.name), ImeAction.Done) { onDone(name) }
    // Rien à valider tant que le nom n'a pas changé.
    if (name != initial) SheetButton(action, strong = true) { onDone(name) }
}

@Composable
fun InputBox(value: String, onChange: (String) -> Unit, hint: String, action: ImeAction, onAction: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(color = PanelInk, fontSize = 16.sp),
        cursorBrush = SolidColor(PanelInk),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = action),
        keyboardActions = KeyboardActions { onAction() },
        decorationBox = { field ->
            Box(Modifier.background(Color.White, shape).border(1.dp, Color(0xFFB9B1AC), shape).heightIn(min = 48.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, color = PanelInk.copy(alpha = 0.65f), fontSize = 16.sp)
                field()
            }
        },
    )
}

@Composable
fun SheetButton(text: String, modifier: Modifier = Modifier, strong: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    PillButton(text, if (strong) PanelStrong else PanelButton, if (strong) Color.White else PanelInk, modifier.fillMaxWidth(), enabled, side = 8.dp, onClick)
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
