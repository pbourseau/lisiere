package fr.lisiere.config

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** Les réglages, gardés sur le téléphone en JSON ; [config] suit chaque changement. */
class ConfigStore private constructor(context: Context) {
    private val preferences = context.getSharedPreferences("lisiere", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(decode(preferences.getString(KEY, null)))
    val config: StateFlow<LauncherConfig> = _config.asStateFlow()

    fun update(change: (LauncherConfig) -> LauncherConfig) {
        _config.value = change(_config.value)
        preferences.edit { putString(KEY, encode(_config.value)) }
    }

    companion object {
        private const val KEY = "config"

        @Volatile
        private var shared: ConfigStore? = null

        /** Le même pour l'accueil et pour le service, qui voient ainsi les mêmes réglages. */
        fun of(context: Context): ConfigStore = shared ?: synchronized(this) { shared ?: ConfigStore(context.applicationContext).also { shared = it } }

        // Un réglage inconnu de cette version est ignoré, une valeur inconnue reprend celle par défaut.
        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        fun encode(config: LauncherConfig): String = json.encodeToString(LauncherConfig.serializer(), config)

        /** Le contenu d'un fichier de sauvegarde : tout, sauf ce qui n'a de sens que sur ce téléphone. */
        fun export(config: LauncherConfig): String = Json(json) {
            prettyPrint = true
            encodeDefaults = true
        }.encodeToString(LauncherConfig.serializer(), config.copy(widgets = emptyList(), calendars = null, focusUntil = 0, backupFolder = null, backupAt = 0))

        /** Relit une sauvegarde ; `null` si le fichier n'en est pas une. */
        fun import(file: String, current: LauncherConfig): LauncherConfig? = runCatching {
            val saved = json.parseToJsonElement(file).jsonObject
            // Tous les champs ont une valeur par défaut : n'importe quel objet JSON passerait pour une sauvegarde.
            require("favorites" in saved && "folders" in saved)
            json.decodeFromJsonElement(LauncherConfig.serializer(), saved).let {
                it.copy(
                    widgets = current.widgets,
                    calendars = current.calendars,
                    focusUntil = current.focusUntil,
                    backupFolder = current.backupFolder,
                    backupAt = current.backupAt,
                    // Une vieille sauvegarde ne doit pas dévoiler les applis masquées.
                    lockHidden = it.lockHidden || current.lockHidden,
                )
            }
        }.getOrNull()

        fun decode(saved: String?): LauncherConfig = saved?.let { runCatching { json.decodeFromString(LauncherConfig.serializer(), it) }.getOrNull() } ?: LauncherConfig()
    }
}
