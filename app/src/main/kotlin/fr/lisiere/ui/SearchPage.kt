package fr.lisiere.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.lisiere.LauncherViewModel
import fr.lisiere.R
import fr.lisiere.Sheet
import fr.lisiere.apps.Catalog
import fr.lisiere.apps.ShownApp
import fr.lisiere.config.LauncherConfig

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
    val results = remember(query, catalog) { catalog.search(query) }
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

    Column(Modifier.fillMaxSize().imePadding()) {
        BasicTextField(
            value = query,
            onValueChange = { typed ->
                val longer = typed.length > query.length
                query = typed
                // Plus qu'une appli possible : inutile de la toucher. Pas dès la première lettre, trop surprenant.
                if (longer && typed.trim().length >= 2) catalog.search(typed).singleOrNull()?.let(::open)
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp, end = 8.dp).focusRequester(focus),
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(color = PanelInk, fontSize = 17.sp),
            cursorBrush = SolidColor(PanelInk),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { results.firstOrNull()?.let(::open) }),
            decorationBox = { field ->
                Box(Modifier.background(Panel, RoundedCornerShape(27.dp)).heightIn(min = 54.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(stringResource(R.string.search), color = PanelInk.copy(alpha = 0.65f), fontSize = 17.sp)
                    field()
                }
            },
        )
        if (results.isEmpty()) Text(stringResource(R.string.no_result), Modifier.padding(top = 12.dp), fontSize = 16.sp) else AppList(results, viewModel, config, ::open)
    }
}

@Composable
private fun AppList(apps: List<ShownApp>, viewModel: LauncherViewModel, config: LauncherConfig, onOpen: (ShownApp) -> Unit = { viewModel.open(it.id) }) {
    val state = rememberLazyListState()
    LaunchedEffect(apps) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state) {
        items(apps, key = { it.id }) { app ->
            AppRow(app, config.icons, viewModel.repository, { onOpen(app) }, { viewModel.show(Sheet.AppMenu(app.id)) }, { viewModel.show(Sheet.Messages(app.id)) })
        }
    }
}
