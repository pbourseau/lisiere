package fr.lisiere

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import fr.lisiere.ui.LauncherScreen

class MainActivity : ComponentActivity() {
    private val viewModel: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparent = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = transparent, navigationBarStyle = transparent)
        setContent { LauncherScreen(viewModel) }
    }

    /** Le geste « accueil » alors que Lisière est déjà devant. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        viewModel.show(Page.Home)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) viewModel.onLeft()
    }
}
