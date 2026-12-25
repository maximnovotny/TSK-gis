package app.today.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.today.launcher.data.AppItem
import app.today.launcher.data.Place
import app.today.launcher.ui.AppMenu
import app.today.launcher.ui.DrawerScreen
import app.today.launcher.ui.HomeActions
import app.today.launcher.ui.HomeScreen
import app.today.launcher.ui.HomeState
import app.today.launcher.ui.SettingsActions
import app.today.launcher.ui.SettingsScreen
import app.today.launcher.ui.SettingsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm by viewModels<LauncherViewModel>()

    /** Zvýší se při každém návratu, aby se znovu načetla oprávnění a výchozí launcher. */
    private var resumes by mutableIntStateOf(0)

    private val askRole = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { resumes++ }
    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.useLocation() else vm.cityMessage.value = R.string.location_failed
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.light(clear, clear), SystemBarStyle.light(clear, clear))
        super.onCreate(savedInstanceState)
        setContent { Launcher() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    vm.refreshWeather(force = false)
                    delay(5 * 60_000L)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumes++
    }

    /** Tlačítko Domů vrací z kteréhokoli překrytí na plochu. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeOverlays()
    }

    private fun closeOverlays() {
        vm.menu.value = null
        vm.overlay.value = Overlay.NONE
        vm.clearSearch()
    }

    @Composable
    private fun Launcher() {
        val overlay by vm.overlay.collectAsStateWithLifecycle()
        val menu by vm.menu.collectAsStateWithLifecycle()
        val favorites by vm.favorites.collectAsStateWithLifecycle()
        val statusBar by vm.showStatusBar.collectAsStateWithLifecycle()

        LaunchedEffect(statusBar, resumes) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (statusBar) show(WindowInsetsCompat.Type.statusBars()) else hide(WindowInsetsCompat.Type.statusBars())
            }
        }
        // Na samotné ploše tlačítko Zpět nic nedělá.
        BackHandler { if (menu != null) vm.menu.value = null else closeOverlays() }

        Box {
            Home(favorites)
            AnimatedVisibility(
                overlay == Overlay.DRAWER,
                enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut(),
            ) {
                val apps by vm.apps.collectAsStateWithLifecycle()
                DrawerScreen(apps, ::launchApp, { vm.menu.value = it }, ::closeOverlays)
            }
            AnimatedVisibility(overlay == Overlay.SETTINGS, enter = fadeIn(), exit = fadeOut()) { SettingsOverlay() }
            menu?.let { AppSheet(it, favorites.any { f -> f.key == it.key }) }
        }
    }

    @Composable
    private fun Home(favorites: List<AppItem>) {
        val now by vm.now.collectAsStateWithLifecycle()
        val place by vm.place.collectAsStateWithLifecycle()
        val weather by vm.weather.collectAsStateWithLifecycle()
        val loading by vm.weatherLoading.collectAsStateWithLifecycle()
        val battery by vm.battery.collectAsStateWithLifecycle()
        val media by vm.media.collectAsStateWithLifecycle()
        val notifications by app.today.launcher.data.NotificationListener.count.collectAsStateWithLifecycle()
        val use24h = remember(resumes) { DateFormat.is24HourFormat(this) }
        HomeScreen(
            HomeState(now, use24h, place, weather, loading, battery, media, notifications, favorites), homeActions,
        )
    }

    @Composable
    private fun SettingsOverlay() {
        val isDefault = remember(resumes) { isDefaultLauncher() }
        val hasListener = remember(resumes) { if (BuildConfig.NOTIFICATION_ACCESS) hasListenerAccess() else null }
        val statusBar by vm.showStatusBar.collectAsStateWithLifecycle()
        val follow by vm.followLocation.collectAsStateWithLifecycle()
        val place by vm.place.collectAsStateWithLifecycle()
        val results by vm.cityResults.collectAsStateWithLifecycle()
        val message by vm.cityMessage.collectAsStateWithLifecycle()
        SettingsScreen(SettingsState(isDefault, hasListener, statusBar, follow, place, results, message), settingsActions)
    }

    @Composable
    private fun AppSheet(item: AppItem, pinned: Boolean) {
        val removable = remember(item) {
            item.user == Process.myUserHandle() && runCatching {
                packageManager.getApplicationInfo(item.component.packageName, 0).flags and ApplicationInfo.FLAG_SYSTEM == 0
            }.getOrDefault(false)
        }
        AppMenu(
            item, pinned, removable,
            onPin = {
                if (!vm.togglePin(item)) toast(R.string.pin_full)
                vm.menu.value = null
            },
            onInfo = { vm.menu.value = null; attempt { vm.catalog.showInfo(item) } },
            onUninstall = {
                vm.menu.value = null
                open(Intent(Intent.ACTION_DELETE, "package:${item.component.packageName}".toUri()))
            },
            onDismiss = { vm.menu.value = null },
        )
    }

    private fun launchApp(item: AppItem) {
        attempt { vm.catalog.launch(item) }
        closeOverlays()
    }

    private val homeActions = object : HomeActions {
        override fun openDrawer() { vm.overlay.value = Overlay.DRAWER }
        override fun openSettings() { vm.overlay.value = Overlay.SETTINGS }
        override fun openNotifications() = expandNotifications()
        override fun openCalendar() = open(
            Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()),
        )
        override fun openClock() = open(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        override fun openBattery() = open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        override fun openPlayer() {
            if (!BuildConfig.NOTIFICATION_ACCESS) {
                return open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            }
            if (!hasListenerAccess()) return this@MainActivity.settingsActions.openListenerSettings()
            vm.player.playerPackage?.let(packageManager::getLaunchIntentForPackage)?.let(::open)
        }
        override fun refreshWeather() = vm.refreshWeather(force = true)
        override fun playPause() = vm.player.playPause()
        override fun next() = vm.player.next()
        override fun previous() = vm.player.previous()
        override fun launch(app: AppItem) = launchApp(app)
        override fun menu(app: AppItem) { vm.menu.value = app }
    }

    private val settingsActions = object : SettingsActions {
        override fun chooseLauncher() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isDefaultLauncher()) {
                val roles = getSystemService(RoleManager::class.java)
                if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    return attempt { askRole.launch(roles.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                }
            }
            open(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        override fun openListenerSettings() = open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        override fun openAppInfo() =
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
        override fun toggleStatusBar() = vm.setStatusBar(!vm.showStatusBar.value)
        override fun useLocation() {
            if (vm.hasLocationPermission()) vm.useLocation()
            else askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        override fun searchCity(query: String) = vm.searchCity(query)
        override fun choose(place: Place) = vm.choosePlace(place)
    }

    private fun isDefaultLauncher(): Boolean {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName == packageName
    }

    private fun hasListenerAccess() = packageName in NotificationManagerCompat.getEnabledListenerPackages(this)

    /** Veřejné API pro rozbalení panelu neexistuje, launchery proto volají StatusBarManager reflexí. */
    @SuppressLint("WrongConstant", "PrivateApi")
    private fun expandNotifications() {
        runCatching {
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel")
                .invoke(getSystemService("statusbar"))
        }
    }

    private fun open(intent: Intent) = attempt { startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private inline fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (_: ActivityNotFoundException) {
            toast(R.string.cannot_open)
        } catch (_: SecurityException) {
            toast(R.string.cannot_open)
        }
    }

    private fun toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()
}
