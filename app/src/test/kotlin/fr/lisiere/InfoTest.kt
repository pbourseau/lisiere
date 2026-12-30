package fr.lisiere

import fr.lisiere.config.City
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.WeatherPlace
import fr.lisiere.info.Event
import fr.lisiere.info.OpenMeteo
import fr.lisiere.info.Sky
import fr.lisiere.info.WeatherSource
import fr.lisiere.info.nextEvents
import java.time.LocalDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InfoTest {
    private val now = LocalDateTime.parse("2026-12-30T10:10")
    private fun event(title: String, begin: String, end: String, allDay: Boolean = false) =
        Event(title.hashCode().toLong(), title, LocalDateTime.parse(begin), LocalDateTime.parse(end), allDay, 0)

    @Test
    fun `le rendez-vous en cours et le suivant passent avant la journée entière`() {
        val events = listOf(
            event("congé", "2026-12-30T00:00", "2026-12-31T00:00", allDay = true),
            event("suivant", "2026-12-30T14:00", "2026-12-30T15:00"),
            event("en cours", "2026-12-30T10:00", "2026-12-30T10:30"),
            event("fini", "2026-12-30T09:00", "2026-12-30T10:10"),
        )
        assertEquals(listOf("en cours", "suivant"), nextEvents(events, now).map { it.title })
    }

    @Test
    fun `demain vient en dernier, après-demain et la veille jamais`() {
        val events = listOf(
            event("après-demain", "2027-01-01T09:00", "2027-01-01T10:00"),
            event("demain", "2026-12-31T09:00", "2026-12-31T10:00"),
            event("hier", "2026-12-29T00:00", "2026-12-30T00:00", allDay = true),
            event("journée", "2026-12-30T00:00", "2026-12-31T00:00", allDay = true),
        )
        assertEquals(listOf("journée", "demain"), nextEvents(events, now).map { it.title })
    }

    @Test
    fun `lit un relevé d'Open-Meteo`() {
        val weather = OpenMeteo.weather("""{"latitude":48.85,"current":{"time":"2026-12-30T08:00","temperature_2m":-0.6,"weather_code":3,"is_day":0}}""", at = 5, place = "x")
        assertEquals(listOf<Any>(-1, Sky.OVERCAST, false), listOf(weather.degrees, weather.sky, weather.day))
    }

    @Test
    fun `lit les villes, même quand il n'y en a aucune`() {
        val lyon = """{"results":[{"id":1,"name":"Lyon","latitude":45.74906,"longitude":4.84789,"country":"France","admin1":"Auvergne-Rhône-Alpes"}]}"""
        assertEquals(listOf(City("Lyon", "Auvergne-Rhône-Alpes, France", 45.74906, 4.84789)), OpenMeteo.cities(lyon))
        assertEquals(emptyList(), OpenMeteo.cities("""{"generationtime_ms":0.05}"""))
    }

    @Test
    fun `la position envoyée est arrondie, avec un point quelle que soit la langue`() {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.FRANCE)
        try {
            assert("latitude=45.75&longitude=4.85&" in OpenMeteo.forecastUrl(45.74906, 4.84789))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `un relevé d'un autre lieu ou trop vieux n'est pas montré`() {
        val lyon = LauncherConfig(weather = WeatherPlace.CITY, city = City("Lyon", "", 45.7, 4.8))
        val weather = OpenMeteo.weather("""{"current":{"temperature_2m":7,"weather_code":0,"is_day":1}}""", at = 0, place = "45.7,4.8")
        assertEquals(weather, WeatherSource.usable(weather, lyon, now = 60_000))
        assertNull(WeatherSource.usable(weather, lyon, now = 4 * 3_600_000L))
        assertNull(WeatherSource.usable(weather, lyon.copy(weather = WeatherPlace.POSITION), now = 60_000))
    }

    @Test
    fun `lit les températures du jour et annonce la pluie de l'heure`() {
        val answer = """{"current":{"temperature_2m":7.4,"weather_code":2,"is_day":1},"daily":{"temperature_2m_min":[2.6],"temperature_2m_max":[9.2]},"minutely_15":{"time":[0,900,1800,2700],"precipitation":[0.0,null,0.3,0.5]}}"""
        val weather = OpenMeteo.weather(answer, at = 0, place = "x")
        assertEquals(listOf<Any?>(3, 9, listOf(1_800_000L, 2_700_000L)), listOf(weather.low, weather.high, weather.rain))
        assertEquals(1_800_000L, weather.rainSoon(now = 60_000))
        assertEquals(1_800_000L, weather.rainSoon(now = 2_000_000))
        assertNull(weather.rainSoon(now = 4_000_000))
        assertNull(weather.copy(sky = Sky.RAIN).rainSoon(now = 60_000))
        assertNull(weather.copy(rain = listOf(7_200_000L)).rainSoon(now = 60_000))
    }
}
