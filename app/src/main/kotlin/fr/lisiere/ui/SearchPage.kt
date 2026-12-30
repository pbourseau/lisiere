package fr.lisiere.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.Goal
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.ShownApp
import fr.lisiere.config.HomeShortcut
import fr.lisiere.config.IconStyle
import fr.lisiere.config.LauncherConfig
import fr.lisiere.info.Contact
import fr.lisiere.info.calculate
import fr.lisiere.info.roundedForDisplay
import fr.lisiere.info.timerIn
import java.math.BigDecimal
import java.text.NumberFormat

@Composable
fun LetterPage(letter: Char, viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    Column(Modifier.fillMaxSize()) {
        Text(letter.toString(), Modifier.padding(top = 20.dp, bottom = 12.dp), fontSize = 92.sp, lineHeight = 96.sp, fontWeight = FontWeight.Light)
        AppList(catalog.startingWith(letter), viewModel, config)
    }
}

@Composable
fun SearchPage(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    var query by remember { mutableStateOf("") }
    // La saisie vient de s'allonger : effacer une lettre ne doit rien ouvrir.
    var longer by remember { mutableStateOf(false) }
    val results = remember(query, catalog) { catalog.search(query) }
    var contacts by remember { mutableStateOf<List<Contact>>(emptyList()) }
    val sum = remember(query) { calculate(query) }
    val timer = remember(query) { timerIn(query) }
    val shortcuts by produceState(emptyList<HomeShortcut>()) { value = viewModel.repository.allShortcuts() }
    val actions = remember(query, catalog, shortcuts) { catalog.searchShortcuts(query, shortcuts) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    fun open(app: ShownApp) {
        focusManager.clearFocus()
        viewModel.open(app.id)
    }

    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(query) {
        contacts = if (config.searchContacts) viewModel.contacts.search(query) else emptyList()
        // Plus qu'une appli possible : inutile de la toucher. Pas dès la première lettre, trop surprenant.
        if (config.openOnlyMatch && longer && query.trim().length >= 2 && contacts.isEmpty() && timer == null && catalog.searchShortcuts(query, shortcuts).isEmpty()) catalog.search(query).singleOrNull()?.let(::open)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        BasicTextField(
            value = query,
            onValueChange = { typed ->
                longer = typed.length > query.length
                query = typed
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp, end = 8.dp).focusRequester(focus),
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(color = PanelInk, fontSize = 17.sp),
            cursorBrush = SolidColor(PanelInk),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = {
                when {
                    query.isBlank() || sum != null -> Unit
                    timer != null -> viewModel.startTimer(timer)
                    results.isNotEmpty() -> open(results.first())
                    actions.isNotEmpty() -> actions.first().let { viewModel.open(it.app.id, Goal.Shortcut(it.shortcut.shortcut)) }
                    contacts.isNotEmpty() -> viewModel.open(contacts.first())
                    else -> viewModel.searchWeb(query.trim())
                }
            }),
            decorationBox = { field ->
                Box(Modifier.background(Panel, RoundedCornerShape(27.dp)).heightIn(min = 54.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(stringResource(R.string.search), color = PanelInk.copy(alpha = 0.65f), fontSize = 17.sp)
                    field()
                }
            },
        )
        AppList(results, viewModel, config, ::open, before = {
            if (sum != null) item(key = "calcul") { SumRow(sum) }
            if (timer != null) item(key = "minuteur") { FoundRow(R.drawable.ic_time, stringResource(R.string.timer_start), query.trim()) { viewModel.startTimer(timer) } }
        }) {
            items(actions, key = { it.id }) { action ->
                ItemRow(action.name, config.icons, { viewModel.open(action.app.id, Goal.Shortcut(action.shortcut.shortcut)) }, onLongClick = null, detail = nameOf(action.app)) {
                    ShortcutIcon(action, config.icons == IconStyle.MONO, viewModel.repository)
                }
            }
            items(contacts, key = { it.uri.toString() }) { contact -> FoundRow(R.drawable.ic_person, contact.name) { viewModel.open(contact) } }
            if (query.isNotBlank() && sum == null && timer == null) item(key = "web") { FoundRow(R.drawable.ic_search, stringResource(R.string.search_web, query.trim())) { viewModel.searchWeb(query.trim()) } }
        }
    }
}

/** Le résultat d'un calcul ; le toucher le copie. */
@Composable
private fun SumRow(sum: Double) {
    val context = LocalContext.current
    val text = remember(sum) {
        val value = roundedForDisplay(sum)
        // Au-delà, une suite de zéros ne se lit plus.
        if (value.abs() >= BigDecimal("1e15")) value.toString() else NumberFormat.getInstance().apply { maximumFractionDigits = 10 }.format(value)
    }
    FoundRow(R.drawable.ic_equals, text, stringResource(R.string.sum_copy)) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(text, text))
        // Android 13 et suivants l'annoncent eux-mêmes.
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.sum_copied, Toast.LENGTH_SHORT).show()
    }
}

/** Ce que la recherche trouve en dehors des applis. */
@Composable
private fun FoundRow(@DrawableRes icon: Int, name: String, detail: String? = null, onClick: () -> Unit) {
    ItemRow(name, IconStyle.MONO, onClick, onLongClick = null, detail = detail) {
        Box(Modifier.size(44.dp).background(Color(0x33FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(24.dp), tint = Color.White)
        }
    }
}

@Composable
private fun AppList(apps: List<ShownApp>, viewModel: LauncherViewModel, config: LauncherConfig, onOpen: (ShownApp) -> Unit = { viewModel.open(it.id) }, before: LazyListScope.() -> Unit = {}, after: LazyListScope.() -> Unit = {}) {
    val state = rememberLazyListState()
    LaunchedEffect(apps) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state) {
        before()
        items(apps, key = { it.id }) { app ->
            AppRow(app, config.icons, viewModel.repository, { onOpen(app) }, { viewModel.show(Sheet.AppMenu(app.id)) }, { viewModel.show(Sheet.Messages(app.id)) })
        }
        after()
    }
}
