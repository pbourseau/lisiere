package fr.lisiere.ui

import android.app.role.RoleManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.lisiere.LauncherViewModel
import fr.lisiere.Page
import fr.lisiere.R
import fr.lisiere.apps.Catalog
import fr.lisiere.config.Background
import fr.lisiere.config.LauncherConfig
import fr.lisiere.info.LocalMessages
import fr.lisiere.info.Messages
import fr.lisiere.system.NotificationService

@Composable
fun LauncherScreen(viewModel: LauncherViewModel) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()

    val roles = LocalContext.current.getSystemService(RoleManager::class.java)
    var isDefault by remember { mutableStateOf(roles.isRoleHeld(RoleManager.ROLE_HOME)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isDefault = roles.isRoleHeld(RoleManager.ROLE_HOME) }
    val roleRequest = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    val setDefault = { roleRequest.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }

    val page = viewModel.page
    StatusBar(hidden = config.statusBarHidden, onLight = !darkPanels(config) && (page == Page.Settings || page is Page.Topic || page == Page.WidgetPicker || page == Page.Welcome))
    // Toujours actif : le geste retour ne doit jamais fermer l'accueil.
    BackHandler { viewModel.back() }

    val received by NotificationService.messages.collectAsStateWithLifecycle()
    val messages = remember(received, config.messages) { Messages(if (config.messages) received else emptyList()) }

    LauncherTheme(config) {
        CompositionLocalProvider(LocalMessages provides messages) { Layers(viewModel, catalog, config, isDefault, setDefault) }
    }
}

@Composable
private fun Layers(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig, isDefault: Boolean, setDefault: () -> Unit) {
    val page = viewModel.page
    Box(Modifier.fillMaxSize()) {
        // Derrière un panneau, rien ne doit rester à portée de TalkBack.
        Box(if (viewModel.sheet == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().clearAndSetSemantics {}) {
            Landscape(config.background, Modifier.fillMaxSize())
            // Le fond s'assombrit derrière une liste, et un peu tout le temps s'il vient du téléphone.
            val resting = if (config.background == Background.PHONE) 0.2f else 0f
            val veil by animateFloatAsState(if (page == Page.Home) resting else 0.6f, label = "voile")
            Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = veil) }.homeGestures(viewModel))

            if (page == Page.Settings || page is Page.Topic) {
                SettingsPage((page as? Page.Topic)?.topic, viewModel, catalog, config, isDefault, setDefault)
            } else if (page == Page.Welcome) {
                WelcomePage(viewModel, catalog, config, isDefault, setDefault)
            } else if (page == Page.WidgetPicker) {
                WidgetPickerPage(viewModel::back)
            } else {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                    val sides = if (config.railOnLeft) Modifier.padding(start = 52.dp, end = 24.dp) else Modifier.padding(start = 24.dp, end = 52.dp)
                    Box(sides.padding(top = 20.dp, bottom = 12.dp)) {
                        when (page) {
                            is Page.Letter -> LetterPage(page.letter, viewModel, catalog, config)
                            Page.Search -> SearchPage(viewModel, catalog, config)
                            else -> HomePage(viewModel, catalog, config, isDefault, setDefault)
                        }
                    }
                    if (page == Page.Home) {
                        DepartureButton(viewModel, Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 12.dp))
                    }
                    if (page != Page.Search) {
                        val selected = if (page is Page.Letter) catalog.letters.indexOf(page.letter) + 1 else 0
                        LetterRail(
                            letters = catalog.letters,
                            selected = selected,
                            onLeft = config.railOnLeft,
                            onSelect = { viewModel.show(if (it == 0) Page.Home else Page.Letter(catalog.letters[it - 1])) },
                            modifier = Modifier
                                .align(if (config.railOnLeft) Alignment.CenterStart else Alignment.CenterEnd)
                                .padding(top = 130.dp, bottom = 20.dp)
                                .width(44.dp)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
        SheetLayer(viewModel, catalog, config)
    }
}

@Composable
private fun SheetLayer(viewModel: LauncherViewModel, catalog: Catalog, config: LauncherConfig) {
    val sheet = viewModel.sheet
    // Garde le dernier panneau affiché pendant qu'il se referme.
    var shown by remember { mutableStateOf(sheet) }
    val focus = LocalFocusManager.current
    val close = stringResource(R.string.close)
    LaunchedEffect(sheet) {
        if (sheet == null) return@LaunchedEffect
        shown = sheet
        // Ferme le clavier de la recherche, qui prendrait la moitié de l'écran.
        focus.clearFocus()
    }

    AnimatedVisibility(sheet != null, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color(0x66000000)).clickable(interactionSource = null, indication = null, onClickLabel = close) { viewModel.closeSheet() }.semantics { contentDescription = close })
    }
    AnimatedVisibility(sheet != null, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), contentAlignment = Alignment.BottomCenter) {
            (sheet ?: shown)?.let { SheetContent(it, viewModel, catalog, config) }
        }
    }
}

@Composable
private fun StatusBar(hidden: Boolean, onLight: Boolean) {
    val window = LocalActivity.current?.window ?: return
    LaunchedEffect(hidden) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) controller.hide(WindowInsetsCompat.Type.statusBars()) else controller.show(WindowInsetsCompat.Type.statusBars())
    }
    LaunchedEffect(onLight) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = onLight
        controller.isAppearanceLightNavigationBars = onLight
    }
}
