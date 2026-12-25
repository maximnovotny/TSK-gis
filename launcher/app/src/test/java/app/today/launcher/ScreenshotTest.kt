package app.today.launcher

import android.content.ComponentName
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.os.Process
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import app.today.launcher.data.AppItem
import app.today.launcher.data.Battery
import app.today.launcher.data.Media
import app.today.launcher.data.Place
import app.today.launcher.data.Weather
import app.today.launcher.data.roundIcon
import app.today.launcher.ui.AppMenu
import app.today.launcher.ui.DrawerScreen
import app.today.launcher.ui.HomeActions
import app.today.launcher.ui.HomeScreen
import app.today.launcher.ui.HomeState
import app.today.launcher.ui.SettingsActions
import app.today.launcher.ui.SettingsScreen
import app.today.launcher.ui.SettingsState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

private const val PIXEL = "w411dp-h914dp-420dpi"

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "cs-rCZ-$PIXEL")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val colors = listOf(0xFF2F343F, 0xFF3C78D8, 0xFFE0533D, 0xFF2E9E6B, 0xFFF2B632, 0xFF7B5BD6)
    private fun app(label: String, i: Int) = AppItem(
        "$label#0", label, ComponentName("x.$i", "x"), Process.myUserHandle(),
        roundIcon(
            AdaptiveIconDrawable(ColorDrawable(colors[i % colors.size].toInt()), null), 147,
        ).asImageBitmap(),
    )
    private val apps = listOf(
        "Budík", "Fotoaparát", "Fotky", "Chrome", "Kalendář", "Kalkulačka", "Kontakty", "Mapy", "Počasí",
        "Spotify", "Telefon", "WhatsApp", "Zprávy",
    ).mapIndexed { i, s -> app(s, i) }

    private val home = HomeState(
        now = LocalDateTime.of(2024, 10, 20, 6, 59),
        place = Place("Southampton", 50.9, -1.4),
        weather = Weather(16, 16, 95, 36, 61, false, 0),
        battery = Battery(86, false),
        media = Media(connected = true, active = true, artist = "Emancipator"),
        notifications = 1,
        favorites = apps.take(2),
    )

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent(content)
        compose.onRoot().captureRoboImage("build/screenshots/${BuildConfig.FLAVOR}/$name.png")
    }

    private fun home(name: String, state: HomeState = home) = shot(name) { HomeScreen(state, object : HomeActions {}) }

    @Test @Config(qualifiers = "en-rGB-$PIXEL") fun homeEnglish() = home("home_en")

    @Test fun homeCzechPlaying() = home(
        "home_cs",
        home.copy(
            now = LocalDateTime.of(2026, 9, 30, 21, 5), place = Place("Ústí nad Labem", 0.0, 0.0),
            weather = Weather(-12, -18, 100, 104, 85, true, 0), battery = Battery(12, true), notifications = 23,
            media = Media(true, true, true, "Velmi dlouhý název skladby, co se nevejde", "Žlutý pes", 100, 40, 0, 0f),
            favorites = apps.take(6),
        ),
    )

    @Test fun homeFirstRun() = home(
        "home_first_run", HomeState(LocalDateTime.of(2026, 12, 25, 9, 30), battery = Battery(100, false)),
    )

    @Test @Config(qualifiers = "cs-rCZ-w360dp-h640dp-xhdpi") fun homeSmall() =
        home("home_small", home.copy(favorites = apps.take(6), battery = Battery(0, false)))

    /** Varianta basic: bez názvu skladby a počtu oznámení. */
    @Test fun homeBasicPlaying() = home(
        "home_basic", home.copy(media = Media(connected = true, active = true, playing = true), notifications = null),
    )

    @Test fun settingsBasic() = shot("settings_basic") { SettingsScreen(SettingsState(place = home.place), object : SettingsActions {}) }

    @Test fun drawer() = shot("drawer") { DrawerScreen(apps, {}, {}, {}) }

    @Test fun menu() = shot("menu") { AppMenu(apps[1], false, true, {}, {}, {}, {}) }

    @Test fun settings() = shot("settings") {
        SettingsScreen(
            SettingsState(isDefault = true, hasListener = false, place = home.place, results = listOf(Place("Brno", 0.0, 0.0, "Jihomoravský kraj, Česko"))),
            object : SettingsActions {},
        )
    }

    @Test fun gesturesAndButtons() {
        val log = mutableListOf<String>()
        compose.setContent {
            HomeScreen(home, object : HomeActions {
                override fun openDrawer() { log += "drawer" }
                override fun openNotifications() { log += "notifications" }
                override fun playPause() { log += "play" }
                override fun launch(app: AppItem) { log += app.label }
            })
        }
        compose.onRoot().performTouchInput { swipeUp() }
        compose.onRoot().performTouchInput { swipeDown() }
        compose.onNodeWithContentDescription("Přehrát").performClick()
        compose.onNodeWithContentDescription("Budík").performClick()
        compose.runOnIdle { assertEquals(listOf("drawer", "notifications", "play", "Budík"), log) }
    }

    @Test fun drawerSearchLaunches() {
        var launched = ""
        compose.setContent { DrawerScreen(apps, { launched = it.label }, {}, {}) }
        compose.onNodeWithContentDescription("Hledat aplikaci").performTextInput("pocasi")
        compose.onNodeWithText("Mapy").assertDoesNotExist()
        compose.onNodeWithText("Počasí").performClick()
        compose.runOnIdle { assertEquals("Počasí", launched) }
    }
}
