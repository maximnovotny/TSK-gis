package app.today.launcher.ui

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.today.launcher.R
import app.today.launcher.data.AppItem
import app.today.launcher.data.Battery
import app.today.launcher.data.Media
import app.today.launcher.data.Place
import app.today.launcher.data.Weather
import app.today.launcher.data.monthGrid
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale

data class HomeState(
    val now: LocalDateTime,
    val use24h: Boolean = true,
    val place: Place? = null,
    val weather: Weather? = null,
    val weatherLoading: Boolean = false,
    val battery: Battery = Battery(0, false),
    val media: Media = Media(),
    val notifications: Int? = null,
    val favorites: List<AppItem> = emptyList(),
)

interface HomeActions {
    fun openDrawer() {}
    fun openSettings() {}
    fun openNotifications() {}
    fun openCalendar() {}
    fun openClock() {}
    fun openBattery() {}
    fun openPlayer() {}
    fun refreshWeather() {}
    fun playPause() {}
    fun next() {}
    fun previous() {}
    fun launch(app: AppItem) {}
    fun menu(app: AppItem) {}
}

const val MAX_FAVORITES = 6

@Composable
fun HomeScreen(state: HomeState, actions: HomeActions) {
    val act by rememberUpdatedState(actions)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Surface)
            .pointerInput(Unit) { detectTapGestures(onLongPress = { act.openSettings() }) }
            .pointerInput(Unit) {
                var travelled = 0f
                var done = false
                val threshold = 48.dp.toPx()
                detectVerticalDragGestures(onDragStart = { travelled = 0f; done = false }) { _, delta ->
                    travelled += delta
                    if (!done && travelled < -threshold) { done = true; act.openDrawer() }
                    if (!done && travelled > threshold) { done = true; act.openNotifications() }
                }
            }
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Návrh je kreslený pro 393×800 dp, na jiných displejích se celý úměrně přizpůsobí.
        val scale = minOf(maxWidth / 393.dp, maxHeight / 800.dp).coerceIn(0.7f, 1.3f)
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * scale, density.fontScale.coerceAtMost(1.15f)),
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)) {
                Header(state, actions)
                Spacer(Modifier.height(18.dp))
                DateCard(state.now.toLocalDate(), actions)
                Spacer(Modifier.height(26.dp))
                BatteryCard(state.battery, actions)
                Spacer(Modifier.height(18.dp))
                MusicCard(state.media, actions)
                Dock(state.favorites, actions, Modifier.weight(1f).fillMaxWidth().padding(vertical = 14.dp))
                BottomBar(state, actions)
            }
        }
    }
}

private val locale: Locale
    @Composable get() = LocalConfiguration.current.locales[0]

private fun String.capital(locale: Locale) = replaceFirstChar { it.titlecase(locale) }

@Composable
private fun Header(state: HomeState, actions: HomeActions) {
    val weather = state.weather
    Row(Modifier.fillMaxWidth()) {
        Column(
            Modifier.weight(1f).press { if (state.place == null) actions.openSettings() else actions.refreshWeather() },
        ) {
            Label(stringResource(R.string.today), 27f, weight = FontWeight.Bold)
            Label(
                stringResource(
                    when {
                        weather != null -> Sky.of(weather.code).label
                        state.place == null -> R.string.set_city
                        state.weatherLoading -> R.string.weather_waiting
                        else -> R.string.weather_none
                    },
                ),
                34f, Modifier.width(190.dp), Thin, maxLines = 2, lineHeight = 38f,
            )
            if (weather != null) {
                Spacer(Modifier.height(8.dp))
                Label(stringResource(R.string.humidity, weather.humidity), 12.5f, weight = FontWeight.SemiBold)
                Label(stringResource(R.string.wind, weather.windKmh), 12.5f, weight = FontWeight.SemiBold)
            }
        }
        if (weather != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                WeatherIcon(Sky.of(weather.code), weather.isDay, Modifier.size(104.dp))
                Spacer(Modifier.height(8.dp))
                Label(stringResource(R.string.feels_like, weather.feelsLike), 14f, weight = FontWeight.SemiBold)
            }
        }
    }
    if (state.place != null) {
        Spacer(Modifier.height(8.dp))
        Label(state.place.name, 30f, Modifier.press { actions.openSettings() }, FontWeight.Bold)
        Box(Modifier.padding(start = 110.dp, top = 4.dp).size(64.dp, 1.dp).background(Faint))
    }
}

@Composable
private fun DateCard(today: LocalDate, actions: HomeActions) {
    val locale = locale
    val description = today.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
    Row(
        Modifier
            .fillMaxWidth()
            .press { actions.openCalendar() }
            .raised(RoundedCornerShape(30.dp), 9.dp)
            .padding(12.dp)
            .height(174.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Label("${today.dayOfMonth}", 88f, weight = Thin, lineHeight = 92f)
            Label(
                today.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale).capital(locale),
                23f, weight = FontWeight.Bold,
            )
        }
        Month(today, locale, Modifier.width(196.dp).fillMaxHeight())
    }
}

@Composable
private fun Month(today: LocalDate, locale: Locale, modifier: Modifier) {
    val days = remember(today, locale) { monthGrid(today, WeekFields.of(locale).firstDayOfWeek) }
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(Ink).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Label(
            today.month.getDisplayName(TextStyle.FULL_STANDALONE, locale).capital(locale), 14.5f,
            Modifier.fillMaxWidth().padding(end = 6.dp), FontWeight.SemiBold, Color.White, TextAlign.End,
        )
        Row {
            days.take(7).forEach {
                Label(
                    it.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, locale).capital(locale), 9f,
                    Modifier.weight(1f), FontWeight.SemiBold, Color.White, TextAlign.Center,
                )
            }
        }
        days.chunked(7).forEach { week ->
            Row {
                week.forEach { day ->
                    Box(Modifier.weight(1f).height(17.dp), Alignment.Center) {
                        if (day == today) Box(Modifier.size(17.dp).background(Accent, CircleShape))
                        val alpha = if (day.month == today.month) 1f else 0.28f
                        Label("${day.dayOfMonth}", 10f, weight = FontWeight.SemiBold, color = Color.White.copy(alpha))
                    }
                }
            }
        }
    }
}

private val Bubble = GenericShape { size, _ ->
    val body = size.height * 0.82f
    val r = size.height * 0.3f
    addRoundRect(
        androidx.compose.ui.geometry.RoundRect(
            0f, 0f, size.width, body, androidx.compose.ui.geometry.CornerRadius(r),
        ),
    )
    moveTo(size.width / 2 - r * 0.7f, body - 1)
    lineTo(size.width / 2, size.height)
    lineTo(size.width / 2 + r * 0.7f, body - 1)
    close()
}

@Composable
private fun BatteryCard(battery: Battery, actions: HomeActions) {
    val level by animateFloatAsState(battery.level / 100f, label = "battery")
    val description = stringResource(R.string.battery_desc, battery.level)
    Row(
        Modifier
            .fillMaxWidth()
            .press(stringResource(R.string.battery_settings)) { actions.openBattery() }
            .raised(CircleShape)
            .height(66.dp)
            .padding(start = 24.dp, end = 10.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(stringResource(R.string.battery), 13f, color = Color(0xFF9AA2AF), weight = FontWeight.SemiBold)
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(start = 26.dp, end = 34.dp)) {
            val track = maxWidth
            Canvas(Modifier.fillMaxSize()) {
                val y = size.height * 0.64f
                val x = size.width * level
                val thick = 2.2.dp.toPx()
                drawLine(Faint, Offset(x, y), Offset(size.width, y), thick)
                drawCircle(Faint, 4.dp.toPx(), Offset(size.width, y))
                drawLine(Ink, Offset(0f, y), Offset(x, y), thick)
                drawCircle(Ink, 4.5.dp.toPx(), Offset(0f, y))
                drawCircle(if (battery.level <= 15) Accent else Ink, 4.5.dp.toPx(), Offset(x, y))
            }
            Box(
                Modifier
                    .offset { IntOffset((track * level - 30.dp).roundToPx(), -11.dp.roundToPx()) }
                    .size(60.dp, 46.dp)
                    .shadow(6.dp, Bubble, ambientColor = Ink, spotColor = Ink)
                    .background(if (battery.level <= 15) Accent else Ink, Bubble)
                    .padding(bottom = 8.dp),
                Alignment.Center,
            ) { Label("${battery.level}%", 14f, weight = FontWeight.SemiBold, color = Color.White) }
        }
        Box(Modifier.size(46.dp).sunken(CircleShape), Alignment.Center) {
            Glyph(R.drawable.ic_bolt, null, 20.dp, color = if (battery.charging) Accent else Ink)
        }
    }
}

@Composable
private fun MusicCard(media: Media, actions: HomeActions) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(media) {
        now = SystemClock.elapsedRealtime()
        while (media.playing && media.durationMs > 0) {
            delay(1000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val title = when {
        media.playing -> media.title ?: stringResource(R.string.music_unknown)
        media.active -> stringResource(R.string.music_stopped)
        else -> stringResource(R.string.music_none)
    }
    val subtitle = when {
        !media.connected -> stringResource(R.string.music_allow)
        media.playing -> media.artist
        else -> media.artist ?: media.title
    }
    Row(
        Modifier.fillMaxWidth().raised(CircleShape).height(72.dp).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val progress = media.progress(now)
        Box(
            Modifier.size(54.dp).press { actions.playPause() }.sunken(CircleShape),
            Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize().padding(1.5.dp)) {
                val ring = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                if (media.playing && progress != null) {
                    drawCircle(Faint, style = ring)
                    drawArc(Ink, -90f, 360 * progress, false, Offset.Zero, Size(size.width, size.height), style = ring)
                } else {
                    drawCircle(Brush.linearGradient(listOf(Color(0xFF9AA2AF), Ink)), style = ring)
                }
            }
            Glyph(
                if (media.playing) R.drawable.ic_pause else R.drawable.ic_play,
                stringResource(if (media.playing) R.string.pause else R.string.play), 24.dp,
            )
        }
        Column(Modifier.weight(1f).press { actions.openPlayer() }.padding(start = 16.dp, end = 8.dp)) {
            Label(title, 16.5f, weight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) Label(subtitle, 13.5f, color = Muted)
        }
        Box(Modifier.size(48.dp).press { actions.previous() }, Alignment.Center) {
            Glyph(R.drawable.ic_prev, stringResource(R.string.previous), 21.dp)
        }
        Box(Modifier.size(1.dp, 24.dp).background(Faint.copy(alpha = 0.6f)))
        Box(Modifier.size(48.dp).press { actions.next() }, Alignment.Center) {
            Glyph(R.drawable.ic_next, stringResource(R.string.next), 21.dp)
        }
    }
}

/** Připnuté aplikace u pravého okraje; co se nevejde na výšku, pokračuje dalším sloupcem doleva. */
@Composable
private fun Dock(favorites: List<AppItem>, actions: HomeActions, modifier: Modifier) = BoxWithConstraints(modifier) {
    val rows = (maxHeight / 62.dp).toInt().coerceAtLeast(1)
    Row(
        Modifier.align(Alignment.CenterEnd),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        favorites.chunked(rows).reversed().forEach { column ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                column.forEach { app ->
                    Image(
                        app.icon, app.label,
                        Modifier
                            .size(48.dp)
                            .press(onLongClick = { actions.menu(app) }) { actions.launch(app) }
                            .shadow(7.dp, CircleShape, clip = false, ambientColor = Ink, spotColor = Ink),
                    )
                }
            }
        }
    }
    Box(
        Modifier.align(Alignment.BottomStart).size(48.dp).press { actions.openDrawer() },
        Alignment.Center,
    ) { Glyph(R.drawable.ic_up, stringResource(R.string.apps), 24.dp, color = Color(0xFF9AA2AF)) }
}

@Composable
private fun BottomBar(state: HomeState, actions: HomeActions) = Row(
    Modifier.fillMaxWidth().height(56.dp),
    Arrangement.spacedBy(14.dp),
) {
    val pattern = if (state.use24h) "HH:mm" else "h:mm"
    val pill = Modifier.fillMaxHeight()
    Box(
        pill.weight(1f).press { actions.openClock() }.raised(CircleShape),
        Alignment.Center,
    ) { Label(state.now.format(DateTimeFormatter.ofPattern(pattern)), 20f, weight = FontWeight.Bold) }

    val refresh = stringResource(R.string.refresh_weather)
    Row(
        pill.weight(0.86f)
            .press(refresh) { if (state.place == null) actions.openSettings() else actions.refreshWeather() }
            .raised(CircleShape),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(17.dp)) {
            val style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
            val brush = Brush.linearGradient(listOf(Color(0xFFB18CF0), Color(0xFF6C7BF2)))
            drawArc(brush, 20f, 130f, false, style = style)
            drawArc(brush, 200f, 90f, false, style = style)
        }
        Spacer(Modifier.width(8.dp))
        Label(state.weather?.let { "${it.temperature}°" } ?: "–", 16f, weight = FontWeight.SemiBold)
    }

    val count = state.notifications ?: 0
    val description = if (state.notifications == null) stringResource(R.string.notifications)
    else stringResource(R.string.notifications_count, count)
    Row(
        pill.weight(1.75f)
            .press { actions.openNotifications() }
            .raised(CircleShape)
            .padding(start = 18.dp, end = 7.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(stringResource(R.string.notifications), 15f, Modifier.weight(1f), FontWeight.SemiBold)
        Box(Modifier.size(42.dp).sunken(CircleShape), Alignment.Center) {
            Glyph(R.drawable.ic_bell, null, 19.dp, color = if (count > 0) Color(0xFF9AA2AF) else Faint)
            if (count > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 1.dp, y = (-1).dp).size(18.dp).background(Ink, CircleShape),
                    Alignment.Center,
                ) { Label(if (count > 9) "9+" else "$count", 10f, color = Color.White, weight = FontWeight.Bold) }
            }
        }
    }
}
