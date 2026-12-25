package app.today.launcher

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.today.launcher.data.AppItem
import app.today.launcher.data.Apps
import app.today.launcher.data.Battery
import app.today.launcher.data.Media
import app.today.launcher.data.MediaMonitor
import app.today.launcher.data.Place
import app.today.launcher.data.Prefs
import app.today.launcher.data.Weather
import app.today.launcher.data.WeatherApi
import app.today.launcher.data.battery
import app.today.launcher.data.clock
import app.today.launcher.data.locate
import app.today.launcher.ui.MAX_FAVORITES
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONException
import java.io.IOException
import java.time.LocalDateTime

enum class Overlay { NONE, DRAWER, SETTINGS }

private const val FRESH_MS = 30 * 60_000L
private const val EXPIRED_MS = 6 * 60 * 60_000L

class LauncherViewModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    val catalog = Apps(app)
    val player = MediaMonitor(app)

    private val whileVisible = SharingStarted.WhileSubscribed(5_000)
    val now: StateFlow<LocalDateTime> = clock(app).stateIn(viewModelScope, whileVisible, LocalDateTime.now())
    val battery: StateFlow<Battery> = battery(app).stateIn(viewModelScope, whileVisible, Battery(0, false))
    val media: StateFlow<Media> = player.state.stateIn(viewModelScope, whileVisible, Media())

    private val _apps = MutableStateFlow(emptyList<AppItem>())
    val apps: StateFlow<List<AppItem>> = _apps
    private val favoriteKeys = MutableStateFlow(prefs.favorites)
    val favorites: StateFlow<List<AppItem>> = combine(_apps, favoriteKeys) { apps, keys -> resolve(apps, keys) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val overlay = MutableStateFlow(Overlay.NONE)
    val menu = MutableStateFlow<AppItem?>(null)
    val place = MutableStateFlow(prefs.place)
    val weather = MutableStateFlow(prefs.weather?.takeIf { System.currentTimeMillis() - it.fetchedAt < EXPIRED_MS })
    val weatherLoading = MutableStateFlow(false)
    val followLocation = MutableStateFlow(prefs.followLocation)
    val showStatusBar = MutableStateFlow(prefs.showStatusBar)
    val cityResults = MutableStateFlow(emptyList<Place>())
    val cityMessage = MutableStateFlow<Int?>(null)

    init {
        catalog.all.onEach { list ->
            if (favoriteKeys.value == null && list.isNotEmpty()) saveFavorites(catalog.defaultFavorites(list))
            _apps.value = list
        }.launchIn(viewModelScope)
    }

    private fun resolve(apps: List<AppItem>, keys: List<String>?): List<AppItem> {
        val byKey = apps.associateBy { it.key }
        return keys.orEmpty().mapNotNull(byKey::get)
    }

    private fun saveFavorites(keys: List<String>) {
        prefs.favorites = keys
        favoriteKeys.value = keys
    }

    /** Vrací false, když už je plocha plná. */
    fun togglePin(item: AppItem): Boolean {
        val keys = favoriteKeys.value.orEmpty()
        if (item.key in keys) {
            saveFavorites(keys - item.key)
            return true
        }
        // Klíče odinstalovaných aplikací místo nezabírají.
        val present = resolve(_apps.value, keys).map { it.key }
        if (present.size >= MAX_FAVORITES) return false
        saveFavorites(present + item.key)
        return true
    }

    fun setStatusBar(visible: Boolean) {
        prefs.showStatusBar = visible
        showStatusBar.value = visible
    }

    private var refreshing: Job? = null

    fun refreshWeather(force: Boolean) {
        if (refreshing?.isActive == true) return
        val age = weather.value?.let { System.currentTimeMillis() - it.fetchedAt }
        if (!force && age != null && age in 0..<FRESH_MS) return
        refreshing = viewModelScope.launch {
            weatherLoading.value = true
            try {
                if (followLocation.value && hasLocationPermission()) locate(app)?.let(::store)
                val target = place.value ?: return@launch
                update(WeatherApi.current(target))
            } catch (_: IOException) {
                dropExpired()
            } catch (_: JSONException) {
                dropExpired()
            } finally {
                if (isActive) weatherLoading.value = false // zrušené načítání už nahradilo nové
            }
        }
    }

    private fun update(value: Weather?) {
        prefs.weather = value
        weather.value = value
    }

    /** Bez připojení chvíli stačí poslední známé počasí, půl dne staré už by lhalo. */
    private fun dropExpired() {
        if (weather.value?.let { System.currentTimeMillis() - it.fetchedAt > EXPIRED_MS } == true) update(null)
    }

    private fun store(value: Place) {
        prefs.place = value
        place.value = value
    }

    private fun follow(value: Boolean) {
        prefs.followLocation = value
        followLocation.value = value
    }

    fun hasLocationPermission() = ContextCompat.checkSelfPermission(
        app, Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    fun choosePlace(value: Place) {
        follow(false)
        clearSearch()
        changePlace(value)
    }

    private fun changePlace(value: Place) {
        refreshing?.cancel()
        refreshing = null
        store(value)
        update(null)
        refreshWeather(force = true)
    }

    fun useLocation() {
        clearSearch()
        viewModelScope.launch {
            val found = locate(app)
            if (found == null) {
                cityMessage.value = R.string.location_failed
            } else {
                changePlace(found)
                follow(true)
            }
        }
    }

    fun searchCity(query: String) {
        clearSearch()
        viewModelScope.launch {
            try {
                cityResults.value = WeatherApi.search(query)
                if (cityResults.value.isEmpty()) cityMessage.value = R.string.city_not_found
            } catch (_: IOException) {
                cityMessage.value = R.string.network_error
            } catch (_: JSONException) {
                cityMessage.value = R.string.network_error
            }
        }
    }

    fun clearSearch() {
        cityResults.value = emptyList()
        cityMessage.value = null
    }
}
