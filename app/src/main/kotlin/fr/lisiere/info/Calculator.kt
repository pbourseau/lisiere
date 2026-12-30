package fr.lisiere.info

import kotlin.math.abs
import kotlin.math.pow

/** Le résultat d'un calcul tapé dans la recherche ; `null` si [text] n'en est pas un, ou n'est pas fini. */
fun calculate(text: String): Double? {
    val simple = text.filterNot { it.isWhitespace() }.replace(',', '.').replace('×', '*').replace('÷', '/').replace('−', '-').replace(':', '/')
        // « 3x4 » se tape plus vite que « 3*4 ».
        .replace(Regex("(?<=[0-9)])[xX](?=[0-9(.])"), "*")
    // Un nombre seul n'est pas un calcul, un moins devant ne suffit pas.
    if (simple.length > 200 || simple.drop(1).none { it in "+-*/^%" }) return null
    return runCatching { Expression(simple).value() }.getOrNull()?.takeIf { it.isFinite() }
}

private class Expression(private val text: String) {
    private var at = 0

    fun value(): Double = sum().also { require(at == text.length) }

    private fun take(symbols: String): Char? = text.getOrNull(at)?.takeIf { it in symbols }?.also { at++ }

    private fun sum(): Double {
        var total = product()
        while (true) {
            when (take("+-")) {
                '+' -> total += product()
                '-' -> total -= product()
                else -> return total
            }
        }
    }

    private fun product(): Double {
        var total = signed()
        while (true) {
            when (take("*/")) {
                '*' -> total *= signed()
                '/' -> total /= signed()
                else -> return total
            }
        }
    }

    private fun signed(): Double = if (take("-") != null) -signed() else power()

    private fun power(): Double {
        val base = percent()
        return if (take("^") != null) base.pow(signed()) else base
    }

    private fun percent(): Double {
        var value = atom()
        while (take("%") != null) value /= 100
        return value
    }

    private fun atom(): Double {
        if (take("(") != null) return sum().also { require(take(")") != null) }
        val start = at
        while (text.getOrNull(at)?.let { it in '0'..'9' || it == '.' } == true) at++
        return text.substring(start, at).toDouble()
    }
}

/** Dix chiffres utiles : assez pour lire, sans les traces du calcul binaire (0,1 + 0,2). */
fun roundedForDisplay(value: Double): java.math.BigDecimal =
    if (abs(value) < 1e-12) java.math.BigDecimal.ZERO else java.math.BigDecimal(value).round(java.math.MathContext(10)).stripTrailingZeros()
