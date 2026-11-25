package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.SpatialDragValue

/** How far the globe's axis may tilt towards or away from the player, in degrees, either way. */
private const val MAX_TILT_DEGREES = 50f

/**
 * Turns the globe by one step of a drag — controller ray or hand alike — like a desk globe:
 * - horizontal drag spins it about its own axis, pole to pole (its front follows left / right);
 * - vertical drag tilts that axis towards or away from the player (its front follows up / down),
 *   never past [MAX_TILT_DEGREES].
 *
 * The orientation is rebuilt from two angles each step — tilt, then the authored orientation,
 * then spin — rather than accumulated, so the axis can never drift sideways and the tilt limit is
 * exact. The angle is the drag distance over the globe's radius, so the point under the pointer
 * roughly follows it.
 *
 * "Left / right" and "towards the player" are [frame]'s — the UI rig, which turns to face the
 * player (UiFacing.kt) — not the room's. The drag arrives in the SpatialView's gesture space (view
 * pixels, +Y down, X and Z along the room); [pxToMeters] scales it and it is turned into [frame]'s
 * axes. Writes the transform directly — no Compose state in the loop. Must run on the main thread.
 */
internal fun spinGlobe(drag: SpatialDragValue, frame: Entity, pxToMeters: (Float) -> Float, globe: Entity) {
    val parent = globe.getParent() ?: return
    val transform = globe.components[TransformComponent::class.java] ?: return

    val step = drag.dragAmount
    val inRoom = Vector3(pxToMeters(step.x), -pxToMeters(step.y), pxToMeters(step.z))
    val dragMeters = frame.convertPositionFrom(inRoom, null) - frame.convertPositionFrom(Vector3.ZERO, null)
    val radius = globe.getVisualBounds(relativeTo = frame).size.x / 2f
    if (radius <= 0f || (dragMeters.x == 0f && dragMeters.y == 0f)) return

    // On the first drag, remember the orientation the Editor gave the globe, and its axis: the
    // room's "up" seen from the globe at that moment.
    val state =
        globe.components[GlobeSpinComponent::class.java]
            ?: GlobeSpinComponent().also {
                it.base = transform.quaternion
                it.axis = globe.direction(Vector3.UP, from = frame)
                globe.components.set(it)
            }

    val maxTilt = Math.toRadians(MAX_TILT_DEGREES.toDouble()).toFloat()
    state.spin += dragMeters.x / radius
    // A downward drag tips the front down, the north pole towards the player.
    state.tilt = (state.tilt - dragMeters.y / radius).coerceIn(-maxTilt, maxTilt)

    // Tilt about [frame]'s "right", expressed in the parent's frame, so it applies on top.
    val right = parent.direction(Vector3(1f, 0f, 0f), from = frame)
    transform.quaternion =
        (Quat(right, state.tilt) * state.base * Quat(state.axis, state.spin)).normalize()
}

/** The globe's turn so far, kept on the globe itself between drags. */
internal class GlobeSpinComponent : Component() {
    var base: Quat = Quat.identity()
    var axis: Vector3 = Vector3.UP

    /** Radians about [axis]. */
    var spin = 0f

    /** Radians about the UI rig's "right", within ±[MAX_TILT_DEGREES]. */
    var tilt = 0f
}

/** A direction given in [from]'s frame, expressed in this entity's own frame, unit length. */
private fun Entity.direction(vector: Vector3, from: Entity): Vector3 =
    (convertPositionFrom(vector, from) - convertPositionFrom(Vector3.ZERO, from)).normalize()
