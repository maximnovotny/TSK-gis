package app.today.launcher.data

import android.content.ComponentName
import android.os.UserHandle
import androidx.compose.ui.graphics.ImageBitmap
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class Place(val name: String, val lat: Double, val lon: Double, val region: String = "")

data class Weather(
    val temperature: Int,
    val feelsLike: Int,
    val humidity: Int,
    val windKmh: Int,
    val code: Int,
    val isDay: Boolean,
    val fetchedAt: Long,
)

data class Battery(val level: Int, val charging: Boolean)

/** [connected] = známe stav přehrávání; ve variantě full to vyžaduje přístup k oznámením. */
data class Media(
    val connected: Boolean = false,
    val active: Boolean = false,
    val playing: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val durationMs: Long = 0,
    val positionMs: Long = 0,
    val positionAt: Long = 0,
    val speed: Float = 1f,
) {
    /** Podíl přehrané části v čase [now] (SystemClock.elapsedRealtime), nebo null bez známé délky. */
    fun progress(now: Long): Float? {
        if (durationMs <= 0) return null
        val position = if (playing) positionMs + ((now - positionAt) * speed).toLong() else positionMs
        return (position.toFloat() / durationMs).coerceIn(0f, 1f)
    }
}

data class AppItem(
    val key: String,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    val icon: ImageBitmap,
) {
    val searchLabel: String = label.searchable()
}

/** Šest týdnů kalendáře tak, aby první den týdne odpovídal zvyklostem země. */
fun monthGrid(day: LocalDate, firstDay: DayOfWeek): List<LocalDate> {
    val start = day.withDayOfMonth(1).with(TemporalAdjusters.previousOrSame(firstDay))
    return List(42) { start.plusDays(it.toLong()) }
}

private val DIACRITICS = Regex("\\p{Mn}+")

/** „Počasí“ → „pocasi“, aby šlo hledat bez háčků a čárek. */
fun String.searchable(): String =
    java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD).replace(DIACRITICS, "").lowercase()

/** Nejdřív shoda na začátku názvu, pak na začátku slova, nakonec kdekoli. */
fun <T> filterByLabel(items: List<T>, query: String, label: (T) -> String): List<T> {
    val q = query.trim().searchable()
    if (q.isEmpty()) return items
    return items.mapNotNull { item ->
        val l = label(item)
        val rank = when {
            l.startsWith(q) -> 0
            l.contains(" $q") -> 1
            l.contains(q) -> 2
            else -> return@mapNotNull null
        }
        rank to item
    }.sortedBy { it.first }.map { it.second }
}
