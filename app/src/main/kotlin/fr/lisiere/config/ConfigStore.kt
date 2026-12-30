package fr.lisiere.config

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/** Les réglages, gardés sur le téléphone en JSON ; [config] suit chaque changement. */
class ConfigStore(context: Context) {
    private val preferences = context.getSharedPreferences("lisiere", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(decode(preferences.getString(KEY, null)))
    val config: StateFlow<LauncherConfig> = _config.asStateFlow()

    fun update(change: (LauncherConfig) -> LauncherConfig) {
        _config.value = change(_config.value)
        preferences.edit { putString(KEY, encode(_config.value)) }
    }

    companion object {
        private const val KEY = "config"

        // Un réglage inconnu de cette version est ignoré, une valeur inconnue reprend celle par défaut.
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        fun encode(config: LauncherConfig): String = json.encodeToString(LauncherConfig.serializer(), config)

        fun decode(saved: String?): LauncherConfig = saved?.let { runCatching { json.decodeFromString(LauncherConfig.serializer(), it) }.getOrNull() } ?: LauncherConfig()
    }
}
