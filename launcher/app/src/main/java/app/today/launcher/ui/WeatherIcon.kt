package app.today.launcher.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import app.today.launcher.R
import kotlin.math.cos
import kotlin.math.sin

enum class Sky(@param:StringRes val label: Int) {
    CLEAR(R.string.wx_clear), MOSTLY_CLEAR(R.string.wx_mostly_clear), PARTLY(R.string.wx_partly),
    OVERCAST(R.string.wx_overcast), FOG(R.string.wx_fog), DRIZZLE(R.string.wx_drizzle), RAIN(R.string.wx_rain),
    FREEZING(R.string.wx_freezing), SNOW(R.string.wx_snow), SHOWERS(R.string.wx_showers),
    SNOW_SHOWERS(R.string.wx_snow_showers), STORM(R.string.wx_storm);

    companion object {
        /** Kódy WMO, které vrací Open-Meteo. */
        fun of(code: Int) = when (code) {
            0 -> CLEAR
            1 -> MOSTLY_CLEAR
            2 -> PARTLY
            45, 48 -> FOG
            51, 53, 55 -> DRIZZLE
            56, 57, 66, 67 -> FREEZING
            61, 63, 65 -> RAIN
            71, 73, 75, 77 -> SNOW
            80, 81, 82 -> SHOWERS
            85, 86 -> SNOW_SHOWERS
            95, 96, 99 -> STORM
            else -> OVERCAST
        }
    }
}

private fun circle(x: Float, y: Float, r: Float) = Path().apply { addOval(Rect(Offset(x, y), r)) }
private operator fun Path.plus(o: Path) = Path.combine(PathOperation.Union, this, o)
private operator fun Path.minus(o: Path) = Path.combine(PathOperation.Difference, this, o)

/** Obrys mraku v souřadnicích 100×100; [grow] ho nafoukne, aby šel vyříznout ze slunce za ním. */
private fun cloud(grow: Float = 0f) =
    circle(40f, 44f, 20f + grow) + circle(63f, 48f, 15f + grow) + circle(24f, 55f, 14f + grow) +
        Path().apply {
            addRoundRect(RoundRect(10f - grow, 45f - grow, 82f + grow, 69f + grow, CornerRadius(12f + grow)))
        }

private fun moon(x: Float, y: Float, r: Float) = circle(x, y, r) - circle(x + r * 0.55f, y - r * 0.4f, r * 0.85f)

@Composable
fun WeatherIcon(sky: Sky, isDay: Boolean, modifier: Modifier = Modifier) = Canvas(modifier) {
    scale(size.minDimension / 100f, Offset.Zero) { sky(sky, isDay) }
}

private val line = Stroke(6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.sky(sky: Sky, isDay: Boolean) {
    if (sky == Sky.CLEAR) {
        if (!isDay) return drawPath(moon(48f, 52f, 32f), Ink, style = line)
        drawCircle(Ink, 18f, Offset(50f, 50f), style = line)
        repeat(8) {
            val a = Math.PI.toFloat() / 4 * it
            stroke(50 + 31 * cos(a), 50 + 31 * sin(a), 50 + 40 * cos(a), 50 + 40 * sin(a))
        }
        return
    }
    if (sky != Sky.OVERCAST && sky != Sky.FOG && sky != Sky.STORM) {
        if (isDay) drawPath(circle(71f, 25f, 15f) - cloud(9f), Ink, style = line)
        else drawPath(circle(72f, 25f, 20f) - circle(62f, 17f, 17f) - cloud(8f), Ink)
    }
    val falls = sky !in listOf(Sky.MOSTLY_CLEAR, Sky.PARTLY, Sky.OVERCAST)
    // Pod srážkami je mrak zespodu otevřený.
    if (falls) clipRect(22f, 60f, 72f, 100f, ClipOp.Difference) { drawPath(cloud(), Ink, style = line) }
    else drawPath(cloud(), Ink, style = line)

    when (sky) {
        Sky.RAIN, Sky.SHOWERS, Sky.DRIZZLE -> {
            val length = if (sky == Sky.DRIZZLE) 2f else 8f
            listOf(32f to 62f, 47f to 60f, 62f to 62f, 32f to 80f, 47f to 78f, 62f to 80f).forEach { (x, y) ->
                stroke(x, y, x, y + length)
            }
        }
        Sky.SNOW, Sky.SNOW_SHOWERS -> listOf(33f to 66f, 61f to 66f, 47f to 77f, 33f to 88f, 61f to 88f)
            .forEach { (x, y) -> drawCircle(Ink, 4.4f, Offset(x, y)) }
        Sky.FREEZING -> listOf(32f, 47f, 62f).forEach { x ->
            stroke(x, 62f, x, 71f)
            drawCircle(Ink, 4.4f, Offset(x, 86f))
        }
        Sky.FOG -> {
            stroke(28f, 66f, 66f, 66f); stroke(20f, 78f, 58f, 78f); stroke(34f, 90f, 72f, 90f)
        }
        Sky.STORM -> drawPath(
            Path().apply { moveTo(50f, 54f); lineTo(38f, 72f); lineTo(54f, 72f); lineTo(44f, 90f) }, Ink, style = line,
        )
        else -> Unit
    }
}

private fun DrawScope.stroke(x1: Float, y1: Float, x2: Float, y2: Float, color: Color = Ink) =
    drawLine(color, Offset(x1, y1), Offset(x2, y2), 6.5f, StrokeCap.Round)
