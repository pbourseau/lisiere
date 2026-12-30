package fr.lisiere

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import fr.lisiere.system.LocalWidgets
import fr.lisiere.system.Widgets
import fr.lisiere.ui.LauncherScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()

    private lateinit var widgets: Widgets

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.repository.onLanguage(resources.configuration.locales)
        widgets = Widgets(this, viewModel.pendingWidget, shown = { viewModel.config.value.widgets }) { id ->
            viewModel.update { it.copy(widgets = it.widgets + id) }
            viewModel.show(Page.Home)
        }
        if (savedInstanceState == null) viewModel.onHome(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    viewModel.refreshProfile()
                    viewModel.backUpIfDue()
                    delay(60_000 - System.currentTimeMillis() % 60_000)
                }
            }
        }
        val transparent = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparent, navigationBarStyle = transparent)
        setContent {
            CompositionLocalProvider(LocalWidgets provides widgets) { LauncherScreen(viewModel) }
        }
    }

    /** Le geste « accueil » alors que Lisière est déjà devant. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.onHome(this)
    }

    @Deprecated("Seule voie pour l'écran de réglage d'un widget")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        widgets.onResult(requestCode, resultCode)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.onLeft()
    }
}
