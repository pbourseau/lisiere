package fr.lisiere

import fr.lisiere.info.calculate
import fr.lisiere.info.roundedForDisplay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CalculatorTest {
    private fun shown(text: String) = calculate(text)?.let { roundedForDisplay(it).toPlainString() }

    @Test
    fun `respecte les priorités et les écritures courantes`() {
        mapOf(
            "2+3*4" to "14",
            "(2 + 3) × 4" to "20",
            "12,5*2" to "25",
            "3x4" to "12",
            "0,1+0,2" to "0.3",
            "200*15%" to "30",
            "-2^2" to "-4",
            "2^3^2" to "512",
            "10-4-3" to "3",
            "7/2" to "3.5",
            "5*-2" to "-10",
            "1-1" to "0",
        ).forEach { (text, result) -> assertEquals(result, shown(text), text) }
    }

    @Test
    fun `ignore ce qui n'est pas un calcul terminé`() {
        listOf("", "42", "-5", "2+", "(2+3", "1/0", "maps", "e-mail", "2048", "x", "a+b", "1.2.3+1").forEach { assertNull(calculate(it), it) }
    }
}
