package fr.lisiere.apps

import androidx.compose.ui.graphics.ImageBitmap

/** Une appli installée. [id] la désigne aussi dans les réglages : il ne doit pas changer de forme. */
data class AppEntry(
    val id: String,
    val label: String,
    val packageName: String,
    val work: Boolean = false,
    /** Date de mise à jour de l'appli : son icône a pu changer. */
    val updatedAt: Long = 0,
)

/** Une action proposée par une appli : « Nouveau message », « Itinéraire domicile »… */
data class AppShortcut(val id: String, val label: String, val icon: ImageBitmap?)
