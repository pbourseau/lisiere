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
import fr.lisiere.system.LocalWidgets
import fr.lisiere.system.Widgets
import fr.lisiere.ui.LauncherScreen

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
        val transparent = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparent, navigationBarStyle = transparent)
        setContent {
            CompositionLocalProvider(LocalWidgets provides widgets) { LauncherScreen(viewModel) }
        }
    }

    /** Le geste « accueil » alors que Lisière est déjà devant. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.show(Page.Home)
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
