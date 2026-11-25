package com.pico.theelectricfactory.vibelab.content

import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.controller.ControllerAction
import com.pico.spatial.tracking.controller.ControllerPose
import com.pico.spatial.tracking.controller.ControllerTrackingProvider
import com.pico.spatial.tracking.eye.EyeTrackingProvider
import kotlin.coroutines.resume
import kotlin.math.exp
import kotlin.math.sqrt
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Scene node name of the white ring in `MyScene` that shows where the player is aiming on the globe —
 * the controller's ray in controller mode, the eyes otherwise. A duplicate of `CityMarker` under
 * `Globe`, its `CityMarker_mat` overridden to unlit white. Renaming it in the Editor breaks this
 * lookup.
 */
internal const val GAZE_MARKER_NODE = "GazeMarker"

/** PICO's runtime permission for the player's gaze. Eye tracking also only works in full space. */
internal const val EYE_TRACKING_PERMISSION = "com.picovr.permission.EYE_TRACKING"

/**
 * Asks for [EYE_TRACKING_PERMISSION] if it is not granted yet, and returns once the player has
 * answered: true if eye tracking may be used. Goes through the activity's own result registry, so
 * it needs no change to the activity and can be asked at any point.
 */
internal suspend fun ComponentActivity.requestEyeTracking(): Boolean {
    if (checkSelfPermission(EYE_TRACKING_PERMISSION) == PackageManager.PERMISSION_GRANTED) return true
    return suspendCancellableCoroutine { answer ->
        var launcher: ActivityResultLauncher<String>? = null
        launcher =
            activityResultRegistry.register(EYE_TRACKING_PERMISSION, ActivityResultContracts.RequestPermission()) {
                granted ->
                launcher?.unregister()
                if (answer.isActive) answer.resume(granted)
            }
        answer.invokeOnCancellation { launcher?.unregister() }
        launcher.launch(EYE_TRACKING_PERMISSION)
    }
}

/**
 * Gets the scene's white ring ready to follow the player's aim: under [globe] (where the Editor
 * puts it — made sure of here), at the globe's centre like the other rings, hidden, and hands it
 * its two sources, [controllers] and [eyes]. [tapRadius] is the globe's tap collider radius
 * ([makeTappableGlobe]), the sphere the aim is cast against. Must run on the main thread.
 */
internal fun Entity.prepareGazeMarker(
    globe: Entity,
    controllers: ControllerAim,
    eyes: EyeTrackingProvider,
    tapRadius: Float,
) {
    setParent(globe)
    components[TransformComponent::class.java]?.apply {
        position = Vector3.ZERO
        quaternion = Quat.identity()
        scaleVector = Vector3(1f)
    }
    prepareMarker()
    components.set(
        GazeMarkerComponent().also {
            it.controllers = controllers
            it.eyes = eyes
            it.sphereRadius = tapRadius
        }
    )
}

/**
 * The controllers' aim: their poses, and which one the player is using — the last one with a
 * trigger, grip, stick or button touched; the right one until then. Call [start] / [stop] with the
 * Stage. Controller tracking only works in full space, which the app always is.
 */
internal class ControllerAim {
    val provider = ControllerTrackingProvider()

    @Volatile private var leftInUse = false // Written on the tracking thread, read in the system.

    private val listener =
        ControllerTrackingProvider.ControllerActionListener { action ->
            when {
                action.left.inUse() -> leftInUse = true
                action.right.inUse() -> leftInUse = false
            }
        }

    fun start() {
        provider.addControllerActionListener(listener)
        provider.start()
    }

    fun stop() {
        provider.removeControllerActionListener(listener)
        provider.stop()
    }

    /** The pose of the controller in use, in the world, or null when no controller is tracked. */
    fun activePose(): ControllerPose? {
        // An untracked controller has no pose (null), not a stale one.
        val data = provider.latestData ?: return null
        return if (leftInUse) data.left ?: data.right else data.right ?: data.left
    }

    private fun ControllerAction.inUse() =
        triggerTouched || triggerPressed || gripPressed || thumbstickTouched ||
            aButtonTouched || bButtonTouched || xButtonTouched || yButtonTouched
}

/**
 * Whether the aim ring may show at all now; it still only shows while the aim is on the globe.
 * [quickHide]: when not wanted, it fades out three times faster — for a drag or a pinch zoom, where
 * it is in the way.
 */
internal fun Entity.setGazeWanted(wanted: Boolean, quickHide: Boolean = false) {
    components[GazeMarkerComponent::class.java]?.apply {
        this.wanted = wanted
        this.quickHide = quickHide
    }
}

/** The gaze ring's state; see [GazeMarkerSystem]. */
internal class GazeMarkerComponent : Component() {
    var controllers: ControllerAim? = null
    var eyes: EyeTrackingProvider? = null

    var wanted = false
    var quickHide = false

    /** Where the ring is centred now, smoothed: a unit vector in the globe's frame. */
    var direction: Vector3? = null

    /**
     * The sphere the aim is cast against, in the globe's frame: the globe's tap collider
     * ([makeTappableGlobe]). Cast against any other (the bare map, without the clouds), the ring
     * would land off the spot a tap then hits — more so the more slanting the aim.
     */
    var sphereRadius = DEFAULT_SPHERE_RADIUS
}

/**
 * Every frame, casts the player's aim at the globe's sphere and centres the white ring where it
 * lands, smoothed so the eyes' natural flicker does not shake it. The aim is the controller in use
 * — its ray, the pose's −Z — whenever a controller is tracked, since that is the pointer the system
 * draws; otherwise the eyes (position and −Z of the eye pose). Either comes from the world into the
 * globe's frame. Aim off the globe, or the ring not wanted, and it fades out. Per-frame work in ECS,
 * not Compose. Register it while the Stage is on screen (`System.register`), unregister when it
 * goes. The rings' fades are [RingAnimationSystem]'s.
 */
internal class GazeMarkerSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val follow = 1f - exp(-context.deltaTime * GAZE_SMOOTHING_PER_SECOND)
        val rings = context.scene.queryEntity(EntityQueryCondition.hasComponent(GazeMarkerComponent::class.java))
        for (ring in rings) {
            val gaze = ring.components[GazeMarkerComponent::class.java] ?: continue
            val globe = ring.getParent()
            val hit = if (gaze.wanted && globe != null) gaze.hitOn(globe) else null
            if (hit == null) {
                gaze.direction = null
                ring.hideMarker(quick = !gaze.wanted && gaze.quickHide)
                continue
            }
            // A ring already showing glides to the new spot; a new one appears right there.
            val shown =
                gaze.direction?.let { from ->
                    Vector3(
                        from.x + (hit.x - from.x) * follow,
                        from.y + (hit.y - from.y) * follow,
                        from.z + (hit.z - from.z) * follow,
                    ).normalize()
                } ?: hit
            gaze.direction = shown
            ring.followMarkerToward(shown)
        }
    }

    /** Where the aim meets the globe's sphere, as a unit vector in [globe]'s frame; null if it misses. */
    private fun GazeMarkerComponent.hitOn(globe: Entity): Vector3? {
        val controller = controllers?.activePose()
        val eyePose = eyes?.latestData?.takeIf { it.timestamp != 0L }?.eyePose
        val (position, rotation) =
            when {
                controller != null -> controller.position to controller.rotation
                eyePose != null -> eyePose.position to eyePose.rotation
                else -> return null
            }
        val origin = globe.convertPositionFrom(position, null)
        val ahead = globe.convertPositionFrom(position + rotation.rotateVector(FORWARD), null)
        val d = (ahead - origin).normalize()
        // |origin + t·d|² = R², the nearest t ahead of the eyes.
        val b = origin.x * d.x + origin.y * d.y + origin.z * d.z
        val c = origin.x * origin.x + origin.y * origin.y + origin.z * origin.z - sphereRadius * sphereRadius
        val disc = b * b - c
        if (disc < 0f) return null
        val t = -b - sqrt(disc)
        if (t < 0f) return null
        return Vector3(origin.x + d.x * t, origin.y + d.y * t, origin.z + d.z * t).normalize()
    }
}

/** Both the eye pose and the controller's ray look down their own −Z. */
private val FORWARD = Vector3(0f, 0f, -1f)


/** The globe mesh's radius in its own frame and units: the aim's sphere until the collider's is known. */
private const val DEFAULT_SPHERE_RADIUS = 0.5f

/**
 * How quickly the ring catches up with the gaze: the share of the remaining angle covered per
 * second, exponentially — at 14 it is ~90% there in a sixth of a second. Higher follows the eyes
 * tighter but shows their flicker; lower glides more.
 */
private const val GAZE_SMOOTHING_PER_SECOND = 14f
