package fr.lisiere.info

private val duration = Regex("""(?i)(?:(?:minuteur|timer)\s+)?(?:(\d{1,2})\s*h(?:\s*(\d{1,2}))?|(\d{1,4})\s*(min(?:utes?)?|mn|s(?:ec(?:ondes?|onds?)?)?))""")

/** Le nombre de secondes d'une durée comme « 10 min », « 1h30 » ou « 45 s » ; `null` pour tout autre texte. */
fun timerIn(text: String): Int? {
    val (hours, rest, amount, unit) = duration.matchEntire(text.trim())?.destructured ?: return null
    val seconds = when {
        hours.isNotEmpty() -> hours.toInt() * 3600 + (rest.toIntOrNull() ?: 0) * 60
        unit.startsWith("s", ignoreCase = true) -> amount.toInt()
        else -> amount.toInt() * 60
    }
    // Android refuse un minuteur de plus de vingt-quatre heures.
    return seconds.takeIf { it in 1..86_400 }
}
