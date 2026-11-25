package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3

/** How small the points end up as they reach the score bar, relative to full size. */
private const val FLIGHT_END_SCALE = 0.5f

/**
 * Sends [this] entity (the "+N" points) along a curve from [start] through the pull of [control]
 * to [end] over [seconds], scaling from [startScale] (full size, by default) to [endScale] as it goes
 * (shrinking, by default). [PointsFlightSystem] does the moving, frame by
 * frame. Positions are in the entity's parent frame. Must run on the main thread.
 */
internal fun Entity.startFlight(
    start: Vector3,
    control: Vector3,
    end: Vector3,
    seconds: Float,
    endScale: Float = FLIGHT_END_SCALE,
    startScale: Float = 1f,
) {
    val flight = components[PointsFlightComponent::class.java] ?: PointsFlightComponent().also { components.set(it) }
    flight.start = start
    flight.control = control
    flight.end = end
    flight.seconds = seconds
    flight.endScale = endScale
    flight.startScale = startScale
    flight.elapsed = 0f
    flight.active = true
}

/**
 * Shakes [this] entity side to side for a moment, around where it stands now — the score bar's
 * reaction to a lost life. [PointsFlightSystem] drives it. Must run on the main thread.
 */
internal fun Entity.shake() {
    val position = components[TransformComponent::class.java]?.position ?: return
    val shake = components[ShakeComponent::class.java] ?: ShakeComponent().also { components.set(it) }
    if (!shake.active) shake.base = position // A shake already running keeps its true rest place.
    shake.elapsed = 0f
    shake.active = true
}

private const val SHAKE_SECONDS = 0.4f
private const val SHAKE_AMPLITUDE = 0.012f // Meters either side.
private const val SHAKE_FREQUENCY = 11f // Swings per second.

/** A shake in progress; see [shake]. */
internal class ShakeComponent : Component() {
    var base: Vector3 = Vector3.ZERO
    var elapsed = 0f
    var active = false
}

/** A flight in progress; see [startFlight]. */
internal class PointsFlightComponent : Component() {
    var start: Vector3 = Vector3.ZERO
    var control: Vector3 = Vector3.ZERO
    var end: Vector3 = Vector3.ZERO
    var seconds = 1f
    var endScale = FLIGHT_END_SCALE
    var startScale = 1f
    var elapsed = 0f
    var active = false
}

/**
 * Moves every entity with an active [PointsFlightComponent] along its quadratic Bézier curve, easing
 * in and out, and scales it towards its end scale; also runs every [ShakeComponent]. Per-frame
 * work in ECS, not Compose.
 * Register it while the Stage is on screen (`System.register`), unregister when it goes.
 */
internal class PointsFlightSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val flying =
            context.scene.queryEntity(EntityQueryCondition.hasComponent(PointsFlightComponent::class.java))
        for (entity in flying) {
            val f = entity.components[PointsFlightComponent::class.java] ?: continue
            if (!f.active) continue
            f.elapsed += context.deltaTime
            val t = (f.elapsed / f.seconds).coerceIn(0f, 1f)
            val e = if (t < 0.5f) 2 * t * t else 1 - (-2 * t + 2).let { it * it } / 2 // ease in-out
            val u = 1 - e
            val p =
                Vector3(
                    u * u * f.start.x + 2 * u * e * f.control.x + e * e * f.end.x,
                    u * u * f.start.y + 2 * u * e * f.control.y + e * e * f.end.y,
                    u * u * f.start.z + 2 * u * e * f.control.z + e * e * f.end.z,
                )
            val scale = f.startScale + (f.endScale - f.startScale) * e
            entity.components[TransformComponent::class.java]?.apply {
                position = p
                scaleVector = Vector3(scale)
            }
            if (t >= 1f) f.active = false
        }

        val shaking = context.scene.queryEntity(EntityQueryCondition.hasComponent(ShakeComponent::class.java))
        for (entity in shaking) {
            val s = entity.components[ShakeComponent::class.java] ?: continue
            if (!s.active) continue
            s.elapsed += context.deltaTime
            val t = (s.elapsed / SHAKE_SECONDS).coerceIn(0f, 1f)
            // A sine swing that dies away, landing back exactly on the rest place.
            val dx = SHAKE_AMPLITUDE * (1 - t) * kotlin.math.sin(2 * Math.PI.toFloat() * SHAKE_FREQUENCY * s.elapsed)
            entity.components[TransformComponent::class.java]?.position =
                if (t >= 1f) s.base else Vector3(s.base.x + dx, s.base.y, s.base.z)
            if (t >= 1f) s.active = false
        }
    }
}

/**
 * Where [local] (a point in this entity's own frame) lies in [ancestor]'s frame, by walking the
 * transforms up the hierarchy — position + rotation · (scale ⊙ point) at each level.
 *
 * Used instead of `Entity.convertPositionTo`, which fails natively when the target is the
 * SpatialView's root ("Entity ConvertPositionTo … targetEntity id:1048576") and silently returns
 * a default.
 */
internal fun Entity.positionIn(ancestor: Entity, local: Vector3): Vector3 {
    var p = local
    var e: Entity? = this
    while (e != null && e != ancestor) {
        val t = e.components[TransformComponent::class.java]
        if (t != null) {
            val s = t.scaleVector
            p = t.position + t.quaternion.rotateVector(Vector3(p.x * s.x, p.y * s.y, p.z * s.z))
        }
        e = e.getParent()
    }
    return p
}
