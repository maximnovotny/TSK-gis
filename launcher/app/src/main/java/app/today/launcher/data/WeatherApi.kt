package app.today.launcher.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Open-Meteo: zdarma, bez klíče a registrace. */
object WeatherApi {
    suspend fun current(place: Place): Weather = parseWeather(
        get(
            "https://api.open-meteo.com/v1/forecast?latitude=${place.lat}&longitude=${place.lon}" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m",
        ),
        System.currentTimeMillis(),
    )

    suspend fun search(query: String): List<Place> = parsePlaces(
        get(
            "https://geocoding-api.open-meteo.com/v1/search?count=6&language=${Locale.getDefault().language}" +
                "&name=${URLEncoder.encode(query.trim(), "UTF-8")}",
        ),
    )

    internal fun parseWeather(json: String, now: Long): Weather {
        val c = JSONObject(json).getJSONObject("current")
        return Weather(
            temperature = c.getDouble("temperature_2m").roundToInt(),
            feelsLike = c.getDouble("apparent_temperature").roundToInt(),
            humidity = c.getDouble("relative_humidity_2m").roundToInt(),
            windKmh = c.getDouble("wind_speed_10m").roundToInt(),
            code = c.getInt("weather_code"),
            isDay = c.getInt("is_day") == 1,
            fetchedAt = now,
        )
    }

    internal fun parsePlaces(json: String): List<Place> {
        val results = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return List(results.length()) { i ->
            val r = results.getJSONObject(i)
            val region = listOf(r.optString("admin1"), r.optString("country")).filter { it.isNotEmpty() }
            Place(r.getString("name"), r.getDouble("latitude"), r.getDouble("longitude"), region.joinToString(", "))
        }
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}

/** Přibližná poloha a název obce. Volat jen s uděleným ACCESS_COARSE_LOCATION. */
@SuppressLint("MissingPermission")
suspend fun locate(context: Context): Place? {
    val manager = context.getSystemService(LocationManager::class.java)
    val provider = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.hasProvider(LocationManager.FUSED_PROVIDER) ->
            LocationManager.FUSED_PROVIDER
        LocationManager.NETWORK_PROVIDER in manager.allProviders -> LocationManager.NETWORK_PROVIDER
        else -> return null
    }
    val location: Location = withTimeoutOrNull(15_000) {
        suspendCancellableCoroutine<Location?> { continuation ->
            val cancel = CancellationSignal()
            continuation.invokeOnCancellation { cancel.cancel() }
            LocationManagerCompat.getCurrentLocation(
                manager, provider, cancel, ContextCompat.getMainExecutor(context),
            ) { if (continuation.isActive) continuation.resume(it) }
        }
    } ?: manager.getLastKnownLocation(provider) ?: return null

    val name = withContext(Dispatchers.IO) {
        runCatching {
            @Suppress("DEPRECATION") // náhrada s callbackem je až od API 33
            Geocoder(context).getFromLocation(location.latitude, location.longitude, 1)?.firstOrNull()
        }.getOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
    }
    return Place(name ?: "%.2f, %.2f".format(location.latitude, location.longitude), location.latitude, location.longitude)
}
