package com.pico.theelectricfactory.vibelab.content

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * How a panel is drawn while it pops in or out, bounces or flies: the scale and alpha of its
 * content, applied in the draw phase by [MotionLayer].
 *
 * **Never animate a panel's entity scale.** The platform renders each panel for its size in the
 * room, so a panel whose entity scale changes is recomposed, re-measured and redrawn from scratch
 * on every frame of the animation, and the ECS systems (the title's flight, the badges, the pins)
 * run on the same thread, so the whole game would stutter. Scaling the content's layer instead
 * redraws only the panel's already-recorded picture.
 *
 * A layer cannot draw outside its panel, so no scale here goes above 1: the bounce dips instead.
 * A panel that must grow past its size (the streak) is set bigger once, before it shows, and its
 * content starts small.
 */
internal class PanelMotion {
    val scale = Animatable(1f)
    val alpha = Animatable(1f)

    /** From [POP_SMALL] to full size, with a little dip before settling. Suspends until done. */
    suspend fun pop() {
        scale.snapTo(POP_SMALL)
        alpha.snapTo(1f)
        POP_STEPS.forEach { (to, millis, easing) -> scale.animateTo(to, tween(millis, easing = easing)) }
    }

    /** [pop] played backwards, from full size down to [POP_SMALL]. Suspends until done. */
    suspend fun popOut() {
        val starts = listOf(POP_SMALL) + POP_STEPS.map { it.first }.dropLast(1)
        for (i in POP_STEPS.indices.reversed()) {
            val (_, millis, easing) = POP_STEPS[i]
            scale.animateTo(starts[i], tween(millis, easing = easing.reversed()))
        }
    }

    /** A quick bounce in place — a score or count that has just changed. Suspends until done. */
    suspend fun bump() {
        BUMP_STEPS.forEach { (to, millis, easing) -> scale.animateTo(to, tween(millis, easing = easing)) }
    }
}

/** Draws [content] at [motion]'s scale and alpha, read in the draw phase only: animating them never recomposes or re-measures. */
@Composable
internal fun MotionLayer(motion: PanelMotion, content: @Composable () -> Unit) {
    Box(
        Modifier.graphicsLayer {
            scaleX = motion.scale.value
            scaleY = motion.scale.value
            alpha = motion.alpha.value
        }
    ) {
        content()
    }
}

/** How small a panel starts its pop, relative to full size. */
internal const val POP_SMALL = 0.4f

private val EaseOutCubic: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)
private val EaseInCubic: Easing = CubicBezierEasing(0.32f, 0f, 0.67f, 0f)
private val EaseInOut: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val EaseOut: Easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val EaseIn: Easing = CubicBezierEasing(0.42f, 0f, 1f, 1f)

/** The same curve played backwards: easing out becomes easing in, and vice versa. */
private fun Easing.reversed(): Easing =
    when (this) {
        EaseOutCubic -> EaseInCubic
        EaseInCubic -> EaseOutCubic
        EaseOut -> EaseIn
        EaseIn -> EaseOut
        else -> this
    }

/**
 * The pop: (scale it heads for, milliseconds, easing), one after another from [POP_SMALL] — up to
 * full size, a dip, then settling. A springy, game-like entrance that never goes past full size.
 */
private val POP_STEPS =
    listOf(
        Triple(1f, 190, EaseOutCubic),
        Triple(0.95f, 110, EaseInOut),
        Triple(1f, 100, EaseOut),
    )

/** How long a pop takes, in or out. */
internal val POP_MILLIS = POP_STEPS.sumOf { it.second }.toLong()

/** The bounce of a bar whose count has just changed: a quick dip and back. */
private val BUMP_STEPS = listOf(Triple(BUMP_LOW, 100, EaseOut), Triple(1f, 150, EaseInOut))

/** How far a bar dips when it bounces, relative to full size; the 3D hearts follow the same curve. */
internal const val BUMP_LOW = 0.93f
