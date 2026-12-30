package fr.lisiere

import fr.lisiere.config.ConfigStore
import fr.lisiere.config.FOCUS
import fr.lisiere.config.Folder
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.Profile
import fr.lisiere.config.Slot
import fr.lisiere.info.AppUsage
import fr.lisiere.info.DayLimit
import fr.lisiere.info.DayUsage
import fr.lisiere.info.SAME_OPENING
import fr.lisiere.info.SessionClock
import fr.lisiere.info.averageOf
import fr.lisiere.info.dayLimitOf
import fr.lisiere.info.timerIn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayPlanTest {
    // Un vendredi.
    private val friday = LocalDate.of(2027, 1, 1)
    private val evening = Profile("p", "Soir", Slot(18 * 60, 23 * 60), listOf("a"))

    private fun at(day: Int, hour: Int, minute: Int = 0): LocalDateTime = friday.plusDays(day.toLong()).atTime(hour, minute)

    @Test
    fun `une plage exclut sa fin et ne vaut que ses jours`() {
        val slot = Slot(9 * 60, 18 * 60, setOf(5))
        assertTrue(at(0, 9) in slot)
        assertFalse(at(0, 18) in slot)
        assertFalse(at(1, 10) in slot)
    }

    @Test
    fun `une plage qui passe minuit appartient au jour où elle commence`() {
        val slot = Slot(22 * 60, 2 * 60, setOf(5))
        assertTrue(at(0, 23) in slot)
        assertTrue(at(1, 1) in slot)
        assertFalse(at(0, 1) in slot)
        assertFalse(at(1, 23) in slot)
    }

    @Test
    fun `la confirmation suit ses plages, et vaut toujours sans plage`() {
        val config = LauncherConfig(paused = setOf("a"))
        assertTrue(config.asksToOpen("a", at(0, 3)))
        assertFalse(config.asksToOpen("b", at(0, 3)))
        assertFalse(config.copy(pauseSlots = listOf(Slot(540, 600))).asksToOpen("a", at(0, 3)))
    }

    @Test
    fun `pendant un profil, on ne change que ses favoris`() {
        val config = LauncherConfig(favorites = listOf("x"), profiles = listOf(evening))
        assertEquals("p", config.profileAt(at(0, 19)))
        assertEquals(listOf("a"), config.during("p").favorites)
        val changed = config.changeDuring("p") { it.toggleFavorite("b").hide("z") }
        assertEquals(listOf("x"), changed.favorites)
        assertEquals(listOf("a", "b"), changed.profiles.single().favorites)
        assertEquals(setOf("z"), changed.hidden)
        assertEquals(listOf("x", "b"), config.changeDuring(null) { it.toggleFavorite("b") }.favorites)
    }

    @Test
    fun `se concentrer remplace les favoris et demande confirmation pour le reste`() {
        val end = at(0, 20).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val config = LauncherConfig(favorites = listOf("x"), profiles = listOf(evening), focusUntil = end, focusApps = listOf("t"))
        assertEquals(FOCUS, config.profileAt(at(0, 19)))
        assertEquals("p", config.profileAt(at(0, 20)))
        assertTrue(config.asksToOpen("x", at(0, 19)))
        assertFalse(config.asksToOpen("t", at(0, 19)))
        assertFalse(config.asksToOpen("x", at(0, 20)))
        val moved = config.changeDuring(FOCUS) { it.toggleFavorite("u") }
        assertEquals(listOf("x") to listOf("t", "u"), moved.favorites to moved.focusApps)
        assertEquals(emptyList(), config.changeDuring(FOCUS) { it.copy(focusApps = emptyList()) }.focusApps)
    }

    @Test
    fun `un dossier créé pendant un profil se retrouve à toute heure`() {
        val config = LauncherConfig(favorites = listOf("x"), profiles = listOf(evening)).changeDuring("p") { it.createFolder("f", "F", "a") }.showFolderEverywhere("f")
        assertEquals(listOf("x", "f") to listOf("f"), config.favorites to config.profiles.single().favorites)
    }

    @Test
    fun `une durée se reconnaît, pas un simple nombre ni un nom d'appli`() {
        val expected = mapOf("10 min" to 600, "1h30" to 5400, "2 h" to 7200, "45s" to 45, "minuteur 5 minutes" to 300, "10" to null, "0 min" to null, "25 h" to null, "s" to null, "10x4" to null)
        assertEquals(expected, expected.mapValues { timerIn(it.key) })
    }

    @Test
    fun `une sauvegarde ne lève pas la protection et ne touche pas à ce téléphone`() {
        val here = LauncherConfig(lockHidden = true, focusUntil = 5, backupFolder = "ici", backupAt = 7)
        val restored = ConfigStore.import(ConfigStore.export(LauncherConfig(focusUntil = 9, backupFolder = "là")), here)
        assertEquals(here, restored)
    }

    @Test
    fun `supprimer le profil en cours garde les favoris habituels`() {
        val config = LauncherConfig(favorites = listOf("x"), profiles = listOf(evening)).changeDuring("p") { it.copy(profiles = emptyList()) }
        assertEquals(LauncherConfig(favorites = listOf("x")), config)
    }

    @Test
    fun `la limite d'un dossier additionne ses applis, et la plus proche l'emporte`() {
        val usage = mapOf("fr.a" to AppUsage(20 * 60_000, 1), "fr.b" to AppUsage(15 * 60_000, 1))
        val folder = Folder("f", "Réseaux", listOf("fr.a/A@0", "fr.b/B@0"), limit = 45)
        val config = LauncherConfig(folders = listOf(folder), limits = mapOf("fr.a/A@0" to 60))
        assertEquals(DayLimit("fr.a/A@0", 45, 35 * 60_000, "Réseaux"), dayLimitOf("fr.a", config, usage))
        assertEquals(DayLimit("fr.a/A@0", 25, 20 * 60_000), dayLimitOf("fr.a", config.limit("fr.a/A@0", 25), usage))
        assertNull(dayLimitOf("fr.c", config, usage))
    }

    @Test
    fun `confirmer lève la limite du jour jusqu'à la fin de l'ouverture`() {
        val clock = SessionClock()
        clock.grant("a", 0)
        clock.show("a", 1_000)
        assertTrue(clock.isGranted("a"))
        clock.show(null, 500_000)
        assertTrue(clock.isGranted("a"))
        clock.show("a", 500_000 + SAME_OPENING)
        assertFalse(clock.isGranted("a"))
    }

    @Test
    fun `la moyenne ignore aujourd'hui et les jours oubliés`() {
        fun day(back: Long, millis: Long?) = DayUsage(friday.minusDays(back), if (millis == null) emptyMap() else mapOf("a" to AppUsage(millis, 1)))
        assertEquals(20, averageOf(listOf(day(3, null), day(2, 10), day(1, 30), day(0, 500))))
        assertNull(averageOf(listOf(day(1, null), day(0, 500))))
    }
}
