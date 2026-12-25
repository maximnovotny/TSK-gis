package app.today.launcher.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var favorites: List<String>?
        get() = sp.getString("favorites", null)?.let { raw ->
            JSONArray(raw).let { a -> List(a.length()) { a.getString(it) } }
        }
        set(value) = sp.edit { putString("favorites", value?.let { JSONArray(it).toString() }) }

    var place: Place?
        get() = sp.getString("place", null)?.let { raw ->
            JSONObject(raw).let { Place(it.getString("name"), it.getDouble("lat"), it.getDouble("lon")) }
        }
        set(value) = sp.edit {
            putString("place", value?.let {
                JSONObject().put("name", it.name).put("lat", it.lat).put("lon", it.lon).toString()
            })
        }

    var weather: Weather?
        get() = sp.getString("weather", null)?.let { raw ->
            JSONObject(raw).let {
                Weather(
                    it.getInt("t"), it.getInt("f"), it.getInt("h"), it.getInt("w"),
                    it.getInt("c"), it.getBoolean("d"), it.getLong("at"),
                )
            }
        }
        set(value) = sp.edit {
            putString("weather", value?.let {
                JSONObject().put("t", it.temperature).put("f", it.feelsLike).put("h", it.humidity)
                    .put("w", it.windKmh).put("c", it.code).put("d", it.isDay).put("at", it.fetchedAt).toString()
            })
        }

    var followLocation: Boolean
        get() = sp.getBoolean("followLocation", false)
        set(value) = sp.edit { putBoolean("followLocation", value) }

    var showStatusBar: Boolean
        get() = sp.getBoolean("showStatusBar", false)
        set(value) = sp.edit { putBoolean("showStatusBar", value) }
}
