package fr.lisiere

import fr.lisiere.apps.IconPack
import fr.lisiere.config.ConfigStore
import fr.lisiere.config.Folder
import fr.lisiere.config.IconStyle
import fr.lisiere.config.LauncherConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LauncherConfigTest {
    @Test
    fun `déplacer un favori saute les applis absentes`() {
        val config = LauncherConfig(favorites = listOf("a", "absente", "b"))
        assertEquals(listOf("b", "absente", "a"), config.move("a", 1, shown = listOf("a", "b")).favorites)
        assertEquals(config, config.move("b", 1, shown = listOf("a", "b")))
    }

    @Test
    fun `un nouveau dossier prend la place de l'appli`() {
        val config = LauncherConfig(favorites = listOf("a", "b")).createFolder("d", " Voyages ", "a")
        assertEquals(listOf("d", "b"), config.favorites)
        assertEquals(listOf(Folder("d", "Voyages", listOf("a"))), config.folders)
    }

    @Test
    fun `une appli n'est que dans un dossier à la fois`() {
        val config = LauncherConfig(favorites = listOf("a", "x", "y"), folders = listOf(Folder("x", "X", listOf("a")), Folder("y", "Y"))).putInFolder("y", "a")
        assertEquals(listOf(emptyList(), listOf("a")), config.folders.map { it.apps })
        assertEquals(listOf("x", "y"), config.favorites)
    }

    @Test
    fun `les réglages se relisent, même incomplets ou abîmés`() {
        val config = LauncherConfig(favorites = listOf("a"), icons = IconStyle.MONO, railOnLeft = true)
        assertEquals(config, ConfigStore.decode(ConfigStore.encode(config)))
        assertEquals(LauncherConfig(railOnLeft = true), ConfigStore.decode("""{"icons":"INCONNU","railOnLeft":true,"futur":1}"""))
        assertEquals(LauncherConfig(), ConfigStore.decode("pas du json"))
    }

    @Test
    fun `une sauvegarde se restaure, sans toucher aux widgets ni aux calendriers du téléphone`() {
        val saved = ConfigStore.export(LauncherConfig(favorites = listOf("a"), limits = mapOf("a" to 30), widgets = listOf(7), calendars = setOf(7)))
        val restored = ConfigStore.import(saved, current = LauncherConfig(widgets = listOf(3), calendars = setOf(3)))
        assertEquals(LauncherConfig(favorites = listOf("a"), limits = mapOf("a" to 30), widgets = listOf(3), calendars = setOf(3)), restored)
    }

    @Test
    fun `un autre fichier n'est pas pris pour une sauvegarde`() {
        listOf("", "{}", "[1]", """{"nom":"x"}""", "texte").forEach { assertNull(ConfigStore.import(it, LauncherConfig())) }
    }

    @Test
    fun `déplacer un widget s'arrête aux bords de la pile`() {
        val config = LauncherConfig(widgets = listOf(1, 2, 3))
        assertEquals(listOf(2, 1, 3), config.moveWidget(1, 1).widgets)
        assertEquals(config, config.moveWidget(3, 1))
    }

    @Test
    fun `les packs d'icônes nomment les écrans en entier ou en abrégé`() {
        assertEquals("a.b/a.b.Main", IconPack.componentOf("ComponentInfo{a.b/.Main}"))
        assertEquals("a.b/c.Main", IconPack.componentOf("ComponentInfo{a.b/c.Main}"))
        assertNull(IconPack.componentOf(":CALENDAR"))
        assertNull(IconPack.componentOf(null))
    }

    @Test
    fun `réordonner les favoris laisse en place ceux qu'on ne voit pas`() {
        val config = LauncherConfig(favorites = listOf("a", "masquée", "b", "c"))
        assertEquals(listOf("c", "masquée", "a", "b"), config.arrange(listOf("c", "a", "b")).favorites)
    }
}
