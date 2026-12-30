package fr.lisiere

import fr.lisiere.info.Event
import fr.lisiere.info.addressIn
import fr.lisiere.info.destinations
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DepartureTest {
    private val now = LocalDateTime.parse("2026-12-30T10:10")
    private fun event(title: String, begin: String, end: String, location: String = "$title, 1 rue Neuve", allDay: Boolean = false) =
        Event(title.hashCode().toLong(), title, LocalDateTime.parse(begin), LocalDateTime.parse(end), allDay, 0, location)

    @Test
    fun `reconnaît une adresse`() {
        listOf(
            "12 rue Sainte-Catherine",
            "Cabinet dentaire, 4 Av. Thiers, 33100 Bordeaux, France",
            "Bordeaux Saint-Jean, 33800 Bordeaux",
            "1600 Amphitheatre Pkwy, Mountain View, CA 94043, USA",
            "Place de la Bourse, Bordeaux",
            "8 cours de l'Intendance",
            "Allées de Tourny",
            "Hauptstraße 5, Berlin",
        ).forEach { assertEquals(it, addressIn(it)) }
    }

    @Test
    fun `une salle ou une visio n'est pas une adresse`() {
        listOf(
            "",
            "Réunion Microsoft Teams",
            "https://meet.google.com/abc-defg-hij",
            "https://exemple.zoom.us/j/12345 rue",
            "Salle Garonne, 2e étage, bâtiment B",
            "Bordeaux-2-Garonne (10)",
            "Sur place",
            "Cours de yoga",
        ).forEach { assertNull(addressIn(it), it) }
    }

    @Test
    fun `garde la seule adresse d'un lieu multiple`() {
        assertEquals("12 rue Neuve, Bordeaux", addressIn("Réunion Microsoft Teams; 12 rue Neuve, Bordeaux"))
    }

    @Test
    fun `propose les deux premiers rendez-vous proches à une adresse`() {
        val events = listOf(
            event("troisième", "2026-12-30T13:30", "2026-12-30T14:00"),
            event("deuxième", "2026-12-30T12:00", "2026-12-30T13:00"),
            event("en cours", "2026-12-30T10:00", "2026-12-30T11:00"),
            event("visio", "2026-12-30T11:00", "2026-12-30T11:30", location = "Teams"),
            event("fini", "2026-12-30T09:00", "2026-12-30T10:10"),
            event("journée", "2026-12-30T00:00", "2026-12-31T00:00", allDay = true),
        )
        assertEquals(listOf("en cours", "deuxième"), destinations(events, now).map { it.event.title })
        assertEquals(emptyList(), destinations(listOf(event("ce soir", "2026-12-30T19:00", "2026-12-30T20:00")), now))
    }
}
