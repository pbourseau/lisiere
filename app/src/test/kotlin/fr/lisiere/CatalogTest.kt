package fr.lisiere

import fr.lisiere.apps.AppEntry
import fr.lisiere.apps.Catalog
import fr.lisiere.config.Folder
import fr.lisiere.config.LauncherConfig
import kotlin.test.Test
import kotlin.test.assertEquals

class CatalogTest {
    private fun app(name: String) = AppEntry(id = name, label = name, packageName = "test.$name")
    private fun catalog(vararg names: String, config: LauncherConfig = LauncherConfig()) = Catalog(names.map(::app), config)

    @Test
    fun `les accents ne changent pas la lettre, le reste va sous dièse à la fin`() {
        assertEquals(listOf('A', 'E', '#'), catalog("2048", "Écouter", "Agenda", "Eau").letters)
    }

    @Test
    fun `une appli renommée change de lettre mais se cherche aussi sous son nom d'origine`() {
        val catalog = catalog("Signal", "Agenda", config = LauncherConfig().renameApp("Signal", "Messages"))
        assertEquals(listOf('A', 'M'), catalog.letters)
        assertEquals(listOf("Messages"), catalog.search("sig").map { it.name })
    }

    @Test
    fun `la recherche ignore les accents et place les débuts de nom en premier`() {
        assertEquals(listOf("Téléphone", "Mon Télé", "Hôtel"), catalog("Hôtel", "Mon Télé", "Téléphone").search("tel").map { it.name })
    }

    @Test
    fun `une appli masquée disparaît partout sauf de la liste des masquées`() {
        val config = LauncherConfig(favorites = listOf("A", "d"), folders = listOf(Folder("d", "Dossier", listOf("A", "B")))).hide("A")
        val catalog = catalog("A", "B", config = config)
        assertEquals(listOf("d"), catalog.home.map { it.id })
        assertEquals(listOf("B"), catalog.inFolder(config.folders.single()).map { it.id })
        assertEquals(emptyList(), catalog.search("a"))
        assertEquals(listOf("A"), catalog.hidden.map { it.id })
    }
}
