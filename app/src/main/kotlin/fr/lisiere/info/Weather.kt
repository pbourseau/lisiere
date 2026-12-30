package fr.lisiere.info

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.edit
import androidx.core.location.LocationManagerCompat
import fr.lisiere.config.City
import fr.lisiere.config.LauncherConfig
import fr.lisiere.config.WeatherPlace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class Sky { CLEAR, CLOUDS, OVERCAST, FOG, DRIZZLE, RAIN, SHOWERS, SNOW, STORM }

@Serializable
data class Weather(
    val degrees: Int,
    val sky: Sky,
    val day: Boolean,
    /** Le moment du relevé, et le lieu demandé : un relevé d'un autre lieu ne vaut rien. */
    val at: Long,
    val place: String,
    val low: Int? = null,
    val high: Int? = null,
    /** Les quarts d'heure à venir où il pleuvra, par leur début. */
    val rain: List<Long> = emptyList(),
) {
    /** Le début de la pluie si elle arrive dans l'heure ; `null` s'il pleut déjà ou s'il fait sec. */
    fun rainSoon(now: Long): Long? {
        if (sky in setOf(Sky.DRIZZLE, Sky.RAIN, Sky.SHOWERS, Sky.SNOW, Sky.STORM)) return null
        return rain.filter { it + QUARTER > now }.minOrNull()?.takeIf { it <= now + 4 * QUARTER }
    }
}

private const val QUARTER = 15 * 60_000L

/** Les codes météo de l'OMM, tels que les donne Open-Meteo. */
fun skyOf(code: Int): Sky = when (code) {
    0, 1 -> Sky.CLEAR
    2 -> Sky.CLOUDS
    45, 48 -> Sky.FOG
    in 51..57 -> Sky.DRIZZLE
    in 61..67 -> Sky.RAIN
    in 71..77, 85, 86 -> Sky.SNOW
    in 80..82 -> Sky.SHOWERS
    in 95..99 -> Sky.STORM
    else -> Sky.OVERCAST
}

/** Les réponses d'Open-Meteo, réduites à ce qui sert. */
object OpenMeteo {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class Forecast(val current: Current, val daily: Daily? = null, @SerialName("minutely_15") val quarters: Quarters? = null)

    @Serializable
    private class Daily(@SerialName("temperature_2m_min") val low: List<Double?>, @SerialName("temperature_2m_max") val high: List<Double?>)

    @Serializable
    private class Quarters(val time: List<Long>, val precipitation: List<Double?>)

    @Serializable
    private class Current(@SerialName("temperature_2m") val temperature: Double, @SerialName("weather_code") val code: Int, @SerialName("is_day") val day: Int)

    @Serializable
    private class Places(val results: List<Place> = emptyList())

    @Serializable
    private class Place(val name: String, val latitude: Double, val longitude: Double, val country: String? = null, val admin1: String? = null)

    // Deux décimales situent à un kilomètre près : assez pour la météo, sans donner une adresse.
    fun forecastUrl(latitude: Double, longitude: Double): String =
        (
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code,is_day" +
                "&daily=temperature_2m_min,temperature_2m_max&minutely_15=precipitation&forecast_days=1&forecast_minutely_15=8&timezone=auto&timeformat=unixtime"
            ).format(Locale.ROOT, latitude, longitude)

    fun citiesUrl(name: String, language: String): String =
        "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(name, "UTF-8")}&count=5&language=$language"

    fun weather(answer: String, at: Long, place: String): Weather = json.decodeFromString(Forecast.serializer(), answer).run {
        Weather(
            current.temperature.roundToInt(),
            skyOf(current.code),
            current.day == 1,
            at,
            place,
            low = daily?.low?.firstOrNull()?.roundToInt(),
            high = daily?.high?.firstOrNull()?.roundToInt(),
            rain = quarters?.run { time.zip(precipitation).filter { (_, fall) -> (fall ?: 0.0) >= 0.1 }.map { (start, _) -> start * 1_000 } }.orEmpty(),
        )
    }

    fun cities(answer: String): List<City> = json.decodeFromString(Places.serializer(), answer).results.map {
        City(it.name, listOfNotNull(it.admin1, it.country).joinToString(), it.latitude, it.longitude)
    }
}

/** La météo du lieu choisi. Le dernier relevé est gardé, et rafraîchi quand l'accueil s'affiche. */
class WeatherSource(private val context: Context) {
    private val preferences = context.getSharedPreferences("meteo", Context.MODE_PRIVATE)
    private val _weather = MutableStateFlow(preferences.getString(KEY, null)?.let { runCatching { Json.decodeFromString(Weather.serializer(), it) }.getOrNull() })
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    private var lastTry = 0L
    private var lastPlace = ""

    suspend fun refresh(config: LauncherConfig) {
        val place = placeOf(config) ?: return
        val now = System.currentTimeMillis()
        val known = _weather.value
        if (known != null && known.place == place && now - known.at in 0 until FRESH) return
        if (place == lastPlace && now - lastTry in 0 until RETRY) return
        lastTry = now
        lastPlace = place
        try {
            val (latitude, longitude) = when (config.weather) {
                WeatherPlace.CITY -> config.city?.let { it.latitude to it.longitude }
                WeatherPlace.POSITION -> position()
                WeatherPlace.NONE -> null
            } ?: return
            val read = OpenMeteo.weather(get(OpenMeteo.forecastUrl(latitude, longitude)), now, place)
            _weather.value = read
            preferences.edit { putString(KEY, Json.encodeToString(Weather.serializer(), read)) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sans réseau, l'ancien relevé reste affiché jusqu'à sa péremption.
        }
    }

    /** Les villes de ce nom ; `null` si le service n'a pas répondu. */
    suspend fun cities(name: String): List<City>? = try {
        OpenMeteo.cities(get(OpenMeteo.citiesUrl(name, Locale.getDefault().language)))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        // Sans cela, Android enverrait le modèle du téléphone.
        connection.setRequestProperty("User-Agent", "Lisiere")
        try {
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun position(): Pair<Double, Double>? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val manager = context.getSystemService(LocationManager::class.java)
        // Avant Android 12, la position approximative ne donne pas accès au GPS.
        val known = manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
        val fresh = known?.takeIf { System.currentTimeMillis() - it.time < FRESH }
        // À défaut de position neuve, la dernière connue : elle change rarement assez pour fausser la météo.
        val found = fresh ?: currentPosition(manager) ?: known
        return found?.let { it.latitude to it.longitude }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentPosition(manager: LocationManager): Location? {
        val provider = listOfNotNull(if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else null, LocationManager.NETWORK_PROVIDER)
            .firstOrNull { manager.isProviderEnabled(it) } ?: return null
        return withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine { waiting ->
                val signal = CancellationSignal()
                waiting.invokeOnCancellation { signal.cancel() }
                LocationManagerCompat.getCurrentLocation(manager, provider, signal, context.mainExecutor) { waiting.resume(it) }
            }
        }
    }

    companion object {
        private const val KEY = "releve"
        private const val FRESH = 30 * 60_000L
        private const val RETRY = 2 * 60_000L
        private const val STALE = 3 * 60 * 60_000L

        private fun placeOf(config: LauncherConfig): String? = when (config.weather) {
            WeatherPlace.NONE -> null
            WeatherPlace.POSITION -> "position"
            WeatherPlace.CITY -> config.city?.let { "${it.latitude},${it.longitude}" }
        }

        /** Le relevé, s'il concerne le lieu choisi et n'a pas plus de trois heures. */
        fun usable(weather: Weather?, config: LauncherConfig, now: Long): Weather? = weather?.takeIf { it.place == placeOf(config) && now - it.at < STALE }
    }
}
