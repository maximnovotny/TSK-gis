package app.today.launcher

import app.today.launcher.data.Media
import app.today.launcher.data.WeatherApi
import app.today.launcher.data.filterByLabel
import app.today.launcher.data.monthGrid
import app.today.launcher.data.searchable
import app.today.launcher.ui.Sky
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.DayOfWeek
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class DataTest {
    @Test fun `mesic zacina podle zvyklosti zeme`() {
        val day = LocalDate.of(2024, 10, 20)
        val monday = monthGrid(day, DayOfWeek.MONDAY)
        assertEquals(42, monday.size)
        assertEquals(LocalDate.of(2024, 9, 30), monday.first())
        assertEquals(6, monday.indexOf(day) % 7) // neděle v posledním sloupci
        assertEquals(LocalDate.of(2024, 9, 29), monthGrid(day, DayOfWeek.SUNDAY).first())
        // Měsíc začínající přesně prvním dnem týdne nesmí mít prázdný řádek navíc.
        assertEquals(LocalDate.of(2024, 7, 1), monthGrid(LocalDate.of(2024, 7, 9), DayOfWeek.MONDAY).first())
    }

    @Test fun `pocasi z open-meteo`() {
        val json = """{"latitude":50.08,"current_units":{"temperature_2m":"°C"},"current":{"time":"2024-10-20T06:45",
            "interval":900,"temperature_2m":-0.6,"relative_humidity_2m":95,"apparent_temperature":-4.4,"is_day":0,
            "weather_code":61,"wind_speed_10m":35.7}}"""
        val w = WeatherApi.parseWeather(json, 5)
        assertEquals(listOf(-1, -4, 95, 36, 61), listOf(w.temperature, w.feelsLike, w.humidity, w.windKmh, w.code))
        assertEquals(false, w.isDay)
        assertEquals(Sky.RAIN, Sky.of(w.code))
    }

    @Test fun `mesta vcetne prazdneho vysledku`() {
        assertTrue(WeatherApi.parsePlaces("""{"generationtime_ms":0.5}""").isEmpty())
        val p = WeatherApi.parsePlaces(
            """{"results":[{"id":1,"name":"Brno","latitude":49.19,"longitude":16.6,"country":"Česko"}]}""",
        ).single()
        assertEquals("Brno", p.name)
        assertEquals("Česko", p.region)
    }

    @Test fun `hledani bez diakritiky a podle zacatku`() {
        val labels = listOf("Google Mapy", "Počasí", "Mapy.com", "Nápoje a mapy").map { it.searchable() }
        assertEquals(listOf("pocasi"), filterByLabel(labels, "POČ") { it })
        assertEquals("mapy.com", filterByLabel(labels, "mapy") { it }.first())
        assertEquals(3, filterByLabel(labels, "mapy") { it }.size)
    }

    @Test fun `prubeh skladby`() {
        val m = Media(true, true, true, durationMs = 100_000, positionMs = 10_000, positionAt = 1_000)
        assertEquals(0.2f, m.progress(11_000)!!, 0.001f)
        assertEquals(0.1f, m.copy(playing = false).progress(11_000)!!, 0.001f)
        assertEquals(1f, m.progress(9_000_000)!!, 0f)
        assertNull(m.copy(durationMs = 0).progress(1))
    }
}
