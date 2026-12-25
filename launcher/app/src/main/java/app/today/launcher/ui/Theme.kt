@file:OptIn(ExperimentalTextApi::class)

package app.today.launcher.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.today.launcher.R

val Surface = Color(0xFFECF0F3)
val Ink = Color(0xFF252B37)
val Muted = Color(0xFF6B7280)
val Faint = Color(0xFFC3C9D3)
val Accent = Color(0xFFF4591F)
private val Shade = Color(0xFFC3CADA)

val Thin = FontWeight(200)
val Urbanist = FontFamily(
    listOf(200, 300, 400, 500, 600, 700).map {
        Font(R.font.urbanist, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    },
)

@Composable
fun Label(
    text: String,
    size: Float,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
    color: Color = Ink,
    align: TextAlign = TextAlign.Start,
    maxLines: Int = 1,
    lineHeight: Float = size * 1.2f,
) = BasicText(
    text, modifier,
    TextStyle(color, size.sp, weight, fontFamily = Urbanist, textAlign = align, lineHeight = lineHeight.sp),
    overflow = TextOverflow.Ellipsis, maxLines = maxLines,
)

@Composable
fun Glyph(@DrawableRes id: Int, description: String?, size: Dp, modifier: Modifier = Modifier, color: Color = Ink) =
    Image(painterResource(id), description, modifier.size(size), colorFilter = ColorFilter.tint(color))

/** Vystouplá plocha: světlý stín vlevo nahoře, tmavý vpravo dole. */
fun Modifier.raised(shape: Shape, depth: Dp = 7.dp) = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val d = depth.toPx()
    fun shadow(offset: Float, color: Color) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = Surface.toArgb()
        setShadowLayer(d * 1.7f, offset, offset, color.toArgb())
    }
    val dark = shadow(d * 0.8f, Shade.copy(alpha = 0.85f))
    val light = shadow(-d * 0.8f, Color.White)
    val rim = Brush.linearGradient(listOf(Color.White, Color.White.copy(alpha = 0.25f)))
    onDrawBehind {
        drawIntoCanvas {
            it.nativeCanvas.drawPath(path.asAndroidPath(), dark)
            it.nativeCanvas.drawPath(path.asAndroidPath(), light)
        }
        drawPath(path, rim, style = Stroke(1.5.dp.toPx()))
    }
}

/** Prohloubená plocha pro kulatá tlačítka a vyhledávání. */
fun Modifier.sunken(shape: Shape, wide: Boolean = false) = drawWithCache {
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
    val tones = listOf(Color(0xFFDDE2EA), Color(0xFFF7F9FB))
    val fill = if (wide) Brush.verticalGradient(tones) else Brush.linearGradient(tones)
    val rim = Brush.linearGradient(listOf(Shade.copy(alpha = 0.5f), Color.White))
    onDrawBehind {
        drawPath(path, fill)
        drawPath(path, rim, style = Stroke(1.5.dp.toPx()))
    }
}

/** Místo ripplu se prvek pod prstem jemně zmenší. */
fun Modifier.press(label: String? = null, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, label = "press")
    graphicsLayer { scaleX = scale; scaleY = scale }
        .combinedClickable(
            source, null, role = Role.Button, onClickLabel = label, onLongClick = onLongClick, onClick = onClick,
        )
}
