package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3

private const val ENTRANCE_SECONDS = 2f

/** How small the globe starts, against its full size: never 0, which would break its transform. */
private const val ENTRANCE_START_SCALE = 0.02f

/** The share of the entrance in which the globe grows to full size; it goes on turning, ever slower, to the end. */
private const val ENTRANCE_GROW_SHARE = 0.6f

/** How far it turns on its way in, west to east like the Earth, ending as the player left it. */
private const val ENTRANCE_TURN_DEGREES = 270.0

/** How far past full size it swells before settling. */
private const val ENTRANCE_OVERSHOOT = 0.9f

/** When the atmosphere starts to light up, and when it is fully lit, as shares of the entrance. */
private const val LIGHT_START = 0.45f
private const val LIGHT_END = 1f

/**
 * Brings the globe in: [this] is the scene that holds it, hidden until now. It grows from almost
 * nothing while spinning to a stop, then [atmosphere] lights up round it. The scene's own transform
 * moves, never the globe's, which carries the player's spin ([spinGlobe]) and zoom ([GlobeZoom]) —
 * so either may be touched meanwhile. Run by [GlobeEntranceSystem]. Main thread.
 */
internal fun Entity.startGlobeEntrance(atmosphere: Entity?) {
    val entrance = GlobeEntranceComponent().also { it.atmosphere = atmosphere }
    components.set(entrance)
    entrance.apply(this, 0f)
    enabled = true
    atmosphere?.setAtmosphereVisible(true)
}

/** Takes the globe away, and its atmosphere, whatever stage its entrance was at. */
internal fun Entity.hideGlobe(atmosphere: Entity?) {
    components.remove(GlobeEntranceComponent::class.java)
    enabled = false
    atmosphere?.setAtmosphereVisible(false)
}

/** On the scene while the globe comes in. */
internal class GlobeEntranceComponent : Component() {
    var atmosphere: Entity? = null
    var seconds = 0f

    /** Poses [scene] and the atmosphere [t] of the way in, 0–1; at 1, exactly as authored. */
    fun apply(scene: Entity, t: Float) {
        val grow = (t / ENTRANCE_GROW_SHARE).coerceAtMost(1f)
        val scale = ENTRANCE_START_SCALE + (1f - ENTRANCE_START_SCALE) * easeOutBack(grow, ENTRANCE_OVERSHOOT)
        val left = 1f - t
        val turn = -Math.toRadians(ENTRANCE_TURN_DEGREES).toFloat() * left * left * left
        scene.components[TransformComponent::class.java]?.apply {
            scaleVector = Vector3(scale)
            quaternion = if (t >= 1f) Quat.identity() else Quat(Vector3.UP, turn)
        }
        atmosphere?.let {
            it.components[AtmosphereComponent::class.java]?.entrance = scale
            val light = smoothstep((t - LIGHT_START) / (LIGHT_END - LIGHT_START))
            val opacity = it.components[OpacityControllerComponent::class.java]
            if (opacity != null) opacity.opacity = light else it.components.set(OpacityControllerComponent(light))
        }
    }

    override fun clone(): Component =
        GlobeEntranceComponent().also {
            it.atmosphere = atmosphere
            it.seconds = seconds
        }
}

/** Plays the globe's entrance. Register it while the Stage is on screen, unregister after. */
internal class GlobeEntranceSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val entering =
            context.scene.queryEntity(EntityQueryCondition.hasComponent(GlobeEntranceComponent::class.java))
        for (scene in entering) {
            val entrance = scene.components[GlobeEntranceComponent::class.java] ?: continue
            // A long frame (the game's panels arrive at the same time) must not skip the growth.
            entrance.seconds += context.deltaTime.coerceAtMost(MAX_STEP_SECONDS)
            val t = (entrance.seconds / ENTRANCE_SECONDS).coerceAtMost(1f)
            entrance.apply(scene, t)
            if (t >= 1f) scene.components.remove(GlobeEntranceComponent::class.java)
        }
    }

    private companion object {
        const val MAX_STEP_SECONDS = 1f / 30f
    }
}
