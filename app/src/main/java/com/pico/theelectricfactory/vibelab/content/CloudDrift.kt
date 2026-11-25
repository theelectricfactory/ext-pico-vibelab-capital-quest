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
import kotlin.math.PI

/** The scene node holding the cloud layer — renaming it in the Editor breaks the drift and the slider. */
internal const val CLOUDS_NODE = "clouds"

/**
 * Fades [this] cloud layer to [opacity], 0–1 — 1 is the look authored in the Editor — through an
 * [OpacityControllerComponent]. At 0 the layer is disabled, so it costs nothing and stops drifting.
 */
internal fun Entity.setCloudOpacity(opacity: Float) {
    val controller = components[OpacityControllerComponent::class.java]
    if (controller != null) controller.opacity = opacity
    else components.set(OpacityControllerComponent(opacity))
    enabled = opacity > 0f
}

/**
 * Sets [this] cloud layer drifting: [CloudDriftSystem] turns it slowly about its own +Z, the
 * globe's polar axis — the mesh is a Blender UV sphere exported Z-up, north pole on +Z. The
 * layer is a child of `Globe`, so it drifts over the map while still following the globe when the
 * player spins it.
 */
internal fun Entity.startCloudDrift() {
    val transform = components[TransformComponent::class.java] ?: return
    components.set(CloudDriftComponent().also { it.base = transform.quaternion })
}

/** Per-layer drift state, advanced every frame by [CloudDriftSystem]. */
internal class CloudDriftComponent : Component() {
    /** The orientation the Editor gave the layer; the drift is applied on top of it. */
    var base: Quat = Quat.identity()

    /** Radians about the layer's own +Z so far. */
    var angle = 0f
}

/**
 * Turns every layer with a [CloudDriftComponent] by [CLOUD_DRIFT_DEGREES_PER_SECOND], once per
 * frame, in ECS rather than through Compose. Disabled layers (the cloud slider at 0) are skipped.
 *
 * Register it while the globe is on screen (`System.register`), unregister when it goes.
 */
internal class CloudDriftSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val step = context.deltaTime * CLOUD_DRIFT_DEGREES_PER_SECOND * PI.toFloat() / 180f
        val layers =
            context.scene.queryEntity(
                EntityQueryCondition.hasComponent(CloudDriftComponent::class.java)
            )
        for (layer in layers) {
            if (!layer.enabled) continue
            val drift = layer.components[CloudDriftComponent::class.java] ?: continue
            drift.angle = (drift.angle + step) % (2f * PI.toFloat())
            layer.components[TransformComponent::class.java]?.quaternion =
                (drift.base * Quat(POLAR_AXIS, drift.angle)).normalize()
        }
    }
}

/** The globe mesh's north pole, in its local frame (see GlobeTap.kt). */
private val POLAR_AXIS = Vector3(0f, 0f, 1f)

/**
 * Degrees about the pole per second. Positive turns counter-clockwise seen from above the north
 * pole (eastward, like the Earth itself); negative, westward. At 0.3 a full turn takes 20 minutes.
 */
private const val CLOUD_DRIFT_DEGREES_PER_SECOND = -0.3f
