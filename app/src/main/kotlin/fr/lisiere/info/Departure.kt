package fr.lisiere.info

import java.time.LocalDateTime

/** Un rendez-vous où se rendre. */
data class Destination(val event: Event, val address: String)

/** Au-delà, il est trop tôt pour penser au trajet. */
private const val HOURS_AHEAD = 4L

/** Les deux prochains rendez-vous, commencés ou non, qui ont une adresse. */
fun destinations(events: List<Event>, now: LocalDateTime): List<Destination> = events
    .filter { !it.allDay && it.end > now && it.begin <= now.plusHours(HOURS_AHEAD) }
    .sortedBy { it.begin }
    .mapNotNull { event -> addressIn(event.location)?.let { Destination(event, it) } }
    .distinctBy { it.address }
    .take(2)

private val street = Regex("""(?iu)\b(rue|avenue|av\.|boulevard|bd|bld|impasse|chemin|route|allées?|quai|esplanade|faubourg|street|road|lane|stra(ß|ss)e|via|calle)(?=\s|$)|stra(ß|ss)e\b""")

/** Ces mots désignent aussi autre chose (« sur place », « cours de yoga ») : il faut en plus un numéro ou une virgule. */
private val maybeStreet = Regex("""(?iu)\b(place|cours|square|passage|parvis|rond-point)\s""")
private val postcode = Regex("""(?u)\b\d{5}\s+\p{L}|\b[A-Z]{2} \d{5}\b""")

/**
 * L'adresse contenue dans un lieu de rendez-vous ; `null` pour une salle ou une visioconférence. Les agendas
 * d'entreprise en mettent plusieurs, séparées par des points-virgules.
 */
fun addressIn(location: String): String? = location.split(';', '\n').map { it.trim() }.firstOrNull { part ->
    "://" !in part && (street in part || postcode in part || (maybeStreet in part && part.any { it.isDigit() || it == ',' }))
}

private operator fun Regex.contains(text: String) = containsMatchIn(text)
