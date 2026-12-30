package fr.lisiere

import fr.lisiere.info.AppUsage
import fr.lisiere.info.UsageMark
import fr.lisiere.info.UsageMark.Kind.BOOT
import fr.lisiere.info.UsageMark.Kind.FRONT
import fr.lisiere.info.UsageMark.Kind.GONE
import fr.lisiere.info.UsageMark.Kind.OFF
import fr.lisiere.info.usageOf
import kotlin.test.Test
import kotlin.test.assertEquals

class ScreenTimeTest {
    @Test
    fun `passer d'un écran à l'autre dans une appli ne compte ni deux fois ni comme une ouverture`() {
        val marks = listOf(UsageMark(FRONT, 10, "a", "1"), UsageMark(FRONT, 20, "a", "2"), UsageMark(GONE, 21, "a", "1"), UsageMark(GONE, 40, "a", "2"))
        assertEquals(mapOf("a" to AppUsage(30, 1)), usageOf(marks, from = 0, now = 100))
    }

    @Test
    fun `revenir dans une appli après une autre compte une ouverture de plus`() {
        val marks = listOf(
            UsageMark(FRONT, 0, "a", "1"),
            UsageMark(GONE, 10, "a", "1"),
            UsageMark(FRONT, 10, "b", "1"),
            UsageMark(GONE, 15, "b", "1"),
            UsageMark(FRONT, 15, "a", "1"),
        )
        // La dernière est encore ouverte : elle compte jusqu'à maintenant.
        assertEquals(mapOf("a" to AppUsage(15, 2), "b" to AppUsage(5, 1)), usageOf(marks, from = 0, now = 20))
    }

    @Test
    fun `l'écran éteint arrête le compte, même si l'appli ne l'a pas signalé`() {
        val marks = listOf(UsageMark(FRONT, 0, "a", "1"), UsageMark(OFF, 10), UsageMark(GONE, 50, "a", "1"))
        assertEquals(mapOf("a" to AppUsage(10, 1)), usageOf(marks, from = 0, now = 100))
    }

    @Test
    fun `après un arrêt brutal, l'appli ne compte que jusqu'au dernier signe de vie`() {
        val marks = listOf(UsageMark(FRONT, 0, "a", "1"), UsageMark(FRONT, 10, "a", "2"), UsageMark(BOOT, 500))
        assertEquals(mapOf("a" to AppUsage(10, 1)), usageOf(marks, from = 0, now = 600))
    }

    @Test
    fun `une appli ouverte avant minuit compte depuis minuit`() {
        assertEquals(mapOf("a" to AppUsage(5, 1)), usageOf(listOf(UsageMark(GONE, 1005, "a", "1")), from = 1000, now = 2000))
    }
}
