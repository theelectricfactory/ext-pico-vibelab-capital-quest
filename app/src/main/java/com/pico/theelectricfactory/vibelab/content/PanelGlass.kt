package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import kotlin.math.ceil

/*
 * The glass every panel is made of: dark, and lit from its edges inwards in the globe's blue, as if
 * the atmosphere's light reached it. Drawn in one place ([drawGlass]) for the 2D panels
 * ([panelGlass]) and for the 3D plate that must match them ([glassPlateBitmap]).
 */

private const val SURFACE_ALPHA = 0.86f
private val GLOW_LIGHT = Color(0xFF56B4FF)
private val GLOW_RIM = listOf(Color(0xFF9BE8FF), Color(0xFF4F9BFF), Color(0xFF6BE0E6))

/** The light's two layers, a wide haze and a tighter one at the rim: how far each is blurred, and how strong it is. */
private val HAZE_BLUR = 64.dp
private const val HAZE_ALPHA = 0.55f
private val RIM_BLUR = 20.dp
private const val RIM_BLUR_ALPHA = 0.3f
/** A blur is never wider than this share of the panel's shorter side, or it would fill a bar; less on a button, which it would flatten. */
private const val MAX_BLUR_SHARE = 0.45f
private const val MAX_BUTTON_BLUR_SHARE = 0.26f

/** How wide the band being blurred is, against its blur: narrow, or the light shows a flat stretch and then an end. */
private const val BAND_WIDTH = 0.6f

/** The fine line along the rim: faint, so the light seems to fade out of the edge, not to be framed by it. */
private const val RIM_ALPHA = 0.4f

/** The pool of light at the panel's foot. */
private const val FOOT_LIGHT_ALPHA = 0.22f

/** The light is drawn at this fraction of the panel's resolution: it is all blur, so nothing is lost. */
private const val GLOW_RESOLUTION = 0.5f

/** The gleam that crosses a panel once as it appears: after its pop, this long, this bright. */
private const val GLEAM_DELAY_MILLIS = 450
private const val GLEAM_MILLIS = 1100
private const val GLEAM_ALPHA = 0.22f

/**
 * The glass on a panel: clip → material → tint, light and edge, in that order (swapping it
 * flattens the glass). [tint] and [edge] replace its own colours, for a panel with a colour of its
 * own (a result, a tip); the light takes [edge]'s colour. [small] for a surface the size of a button.
 */
@Composable
internal fun Modifier.panelGlass(
    corner: Dp = PANEL_CORNER_RADIUS,
    tint: Color? = null,
    edge: Color? = null,
    edgeWidth: Dp = 1.5.dp,
    small: Boolean = false,
): Modifier {
    // 0–1 as the gleam crosses; read in the draw phase only, so it never recomposes the panel.
    val gleam = remember { Animatable(0f) }
    LaunchedEffect(Unit) { gleam.animateTo(1f, tween(GLEAM_MILLIS, GLEAM_DELAY_MILLIS, FastOutSlowInEasing)) }
    val light = remember(small) { EdgeLight(if (small) MAX_BUTTON_BLUR_SHARE else MAX_BLUR_SHARE) }
    return this.clip(RoundedCornerShape(corner))
        .backgroundMaterial(true, PANEL_MATERIAL)
        .drawBehind {
            drawGlass(light, corner.toPx(), tint, edge, edgeWidth.toPx())
            if (gleam.value > 0f && gleam.value < 1f) drawGleam(gleam.value)
        }
}

private fun DrawScope.drawGlass(light: EdgeLight, corner: Float, tint: Color?, edge: Color?, edgeWidth: Float) {
    if (tint != null) drawRect(tint)
    else
        drawRect(
            Brush.verticalGradient(
                listOf(PANEL_SURFACE_TOP.copy(alpha = SURFACE_ALPHA), PANEL_SURFACE_BOTTOM.copy(alpha = SURFACE_ALPHA))
            )
        )
    drawRect(
        Brush.radialGradient(
            listOf((edge ?: GLOW_LIGHT).copy(alpha = FOOT_LIGHT_ALPHA), Color.Transparent),
            center = Offset(size.width / 2, size.height),
            radius = size.width * 0.6f,
        )
    )
    drawEdgeLight(light, corner, edge ?: GLOW_LIGHT)
    // A colour of the panel's own is a signal: full strength.
    drawRim(edge?.let { SolidColor(it) } ?: rimBrush(GLOW_RIM.map { it.copy(alpha = RIM_ALPHA) }), corner, edgeWidth)
}

/**
 * The colours of a button: what it is filled with, and the [light] coming in from its edges, as on the
 * panels. Every button is the same glass with white text; only these change.
 */
internal enum class ButtonLook(val fill: List<Color>, val light: Color) {
    /** The main action: the 3D title's cyan, its shaded side within and its lit face at the edges. */
    Primary(listOf(Color(0xFF12809A), Color(0xFF1B93A9)), light = Color(0xFF6ADCEC)),
    /** The quiet one: the panels' own glass, in navy. */
    Secondary(listOf(Color(0xFF263449), Color(0xFF1A2434)), light = Color(0xFF4A8FD0)),
    /** The one that ends or gives up something: the hearts' red. */
    Danger(listOf(Color(0xFFB23A38), Color(0xFF8E2A2E)), light = Color(0xFFFF9A88)),
}

internal val BUTTON_TEXT_COLOR = Color.White
private const val BUTTON_LIGHT_ALPHA = 0.8f
private const val BUTTON_RIM_ALPHA = 0.75f

/** The glass on a button: clip → fill → light → rim, as on the panels. No backdrop material: it stands on one. */
@Composable
internal fun Modifier.buttonGlass(look: ButtonLook, corner: Dp): Modifier {
    val light = remember { EdgeLight(MAX_BUTTON_BLUR_SHARE) }
    return this.clip(RoundedCornerShape(corner)).drawBehind {
        drawRect(rimBrush(look.fill))
        drawEdgeLight(light, corner.toPx(), look.light.copy(alpha = BUTTON_LIGHT_ALPHA))
        // Brightest at the top, as if the globe above lit it.
        drawRim(
            Brush.verticalGradient(
                listOf(look.light.copy(alpha = BUTTON_RIM_ALPHA), look.light.copy(alpha = BUTTON_RIM_ALPHA / 3))
            ),
            corner.toPx(),
            1.5.dp.toPx(),
        )
    }
}

/** [colors] from corner to corner. */
private fun DrawScope.rimBrush(colors: List<Color>) =
    Brush.linearGradient(colors, start = Offset.Zero, end = Offset(size.width, size.height))

private fun DrawScope.drawEdgeLight(light: EdgeLight, corner: Float, color: Color) =
    drawImage(
        image = light.image(this, corner),
        dstSize = IntSize(ceil(size.width).toInt(), ceil(size.height).toInt()),
        colorFilter = ColorFilter.tint(color),
    )

/** An outline [width] wide, wholly inside the edge. */
private fun DrawScope.drawRim(brush: Brush, corner: Float, width: Float) {
    val radius = minOf(corner, size.minDimension / 2)
    drawRoundRect(
        brush = brush,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius((radius - width / 2).coerceAtLeast(0f)),
        style = Stroke(width),
    )
}

/**
 * The light coming in from a panel's edges, as a white mask to be tinted: its outline, blurred. Kept
 * for as long as the panel keeps its size, so the gleam, or a tip's blinking, never blurs it again.
 */
private class EdgeLight(private val maxBlurShare: Float = MAX_BLUR_SHARE) {
    private var size = Size.Unspecified
    private var image: ImageBitmap? = null

    fun image(scope: DrawScope, corner: Float): ImageBitmap {
        image?.let { if (size == scope.size) return it }
        size = scope.size
        val width = ceil(size.width * GLOW_RESOLUTION).toInt().coerceAtLeast(1)
        val height = ceil(size.height * GLOW_RESOLUTION).toInt().coerceAtLeast(1)
        return ImageBitmap(width, height).also {
            val canvas = Canvas(it)
            val longest = minOf(width, height) * maxBlurShare
            with(scope) {
                canvas.blurredOutline(width, height, corner, minOf(HAZE_BLUR.toPx() * GLOW_RESOLUTION, longest), HAZE_ALPHA)
                canvas.blurredOutline(width, height, corner, minOf(RIM_BLUR.toPx() * GLOW_RESOLUTION, longest / 2), RIM_BLUR_ALPHA)
            }
            image = it
        }
    }

    /** The outline as a band centred on the edge, [blur] pixels soft; at the edge itself, [alpha] strong. */
    private fun Canvas.blurredOutline(width: Int, height: Int, corner: Float, blur: Float, alpha: Float) {
        val paint =
            Paint().apply {
                style = PaintingStyle.Stroke
                strokeWidth = blur * BAND_WIDTH
                color = Color.White.copy(alpha = alpha)
                asFrameworkPaint().maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
            }
        val radius = minOf(corner * GLOW_RESOLUTION, minOf(width, height) / 2f)
        drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
    }
}

/** A slanted band of light, [t] of the way across. */
private fun DrawScope.drawGleam(t: Float) {
    val band = 90.dp.toPx()
    val slant = size.height * 0.4f
    val x = -band - slant + (size.width + 2 * band + 2 * slant) * t
    drawRect(
        Brush.linearGradient(
            0f to Color.Transparent,
            0.5f to Color.White.copy(alpha = GLEAM_ALPHA),
            1f to Color.Transparent,
            start = Offset(x - band, size.height / 2 - band * 0.35f),
            end = Offset(x + band, size.height / 2 + band * 0.35f),
        )
    )
}

/**
 * The glass baked into a bitmap, [width] × [height] pixels at [pixelsPerDp], for a 3D plate that
 * must look like a panel. Opaque: a plate has no backdrop to see through. Used where 3D content
 * stands on a panel: a 2D panel behind 3D shows a light fringe round the 3D edges, a 3D plate does
 * not (LivesHearts.kt).
 */
internal fun glassPlateBitmap(width: Int, height: Int, pixelsPerDp: Float): Bitmap {
    val image = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        Density(pixelsPerDp),
        LayoutDirection.Ltr,
        Canvas(image),
        Size(width.toFloat(), height.toFloat()),
    ) {
        drawRect(Brush.verticalGradient(listOf(PANEL_SURFACE_TOP, PANEL_SURFACE_BOTTOM)))
        drawGlass(EdgeLight(), PANEL_CORNER_RADIUS.toPx(), tint = null, edge = null, edgeWidth = 1.5.dp.toPx())
    }
    return image.asAndroidBitmap()
}
