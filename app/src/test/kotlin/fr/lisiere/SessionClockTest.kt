package fr.lisiere

import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.SessionLimit
import fr.lisiere.info.SAME_OPENING
import fr.lisiere.info.SessionClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SessionClockTest {
    private val clock = SessionClock()

    @Test
    fun `une courte absence continue la même ouverture, sans compter elle-même`() {
        clock.show("a", 0)
        clock.show("b", 10_000)
        clock.show("a", 30_000)
        assertEquals(15_000, clock.spent("a", 35_000))
        assertEquals(20_000, clock.spent("b", 35_000))
    }

    @Test
    fun `après une minute ailleurs, l'appli repart de zéro`() {
        clock.show("a", 0)
        clock.show(null, 10_000)
        assertEquals(0, clock.spent("a", 10_000 + SAME_OPENING))
        clock.show("a", 10_000 + SAME_OPENING)
        assertEquals(5_000, clock.spent("a", 15_000 + SAME_OPENING))
    }

    @Test
    fun `confirmer rend tout le temps, que l'appli soit devant ou non`() {
        clock.show("a", 0)
        clock.restart("a", 10_000)
        assertEquals(1_000, clock.spent("a", 11_000))
        clock.show(null, 12_000)
        clock.restart("a", 13_000)
        assertEquals(0, clock.spent("a", 13_000))
    }

    @Test
    fun `la limite se retrouve par le nom exact du paquet`() {
        val config = LauncherConfig().session("fr.a/fr.a.Main@0", SessionLimit(5))
        assertEquals("fr.a/fr.a.Main@0" to SessionLimit(5), config.sessionOf("fr.a"))
        assertNull(config.sessionOf("fr"))
        assertNull(config.session("fr.a/fr.a.Main@0", null).sessionOf("fr.a"))
    }
}
