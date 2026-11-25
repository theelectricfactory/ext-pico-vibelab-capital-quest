package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp

/**
 * Turns [this] UI rig — the entity every panel, the title and the move bar hang from, centred on
 * the globe — about the vertical so it keeps facing the player as they walk around the globe. The
 * globe itself is not under the rig and never turns. [hmd] gives the head. Must run on the main
 * thread; [UiFacingSystem] does the turning.
 */
internal fun Entity.faceThePlayer(hmd: HMDTrackingProvider) {
    components.set(UiFacingComponent().also { it.hmd = hmd })
}

/** The rig's turn: where it faces now, about +Y from facing +Z, in radians. */
internal class UiFacingComponent : Component() {
    var hmd: HMDTrackingProvider? = null
    var yaw = 0f
    var turning = false
}

/**
 * A point in the rig's parent frame (the play area), in [this] rig's own frame. The rig only ever
 * turns about its origin, so it is the turn undone.
 */
internal fun Entity.fromParentFrame(point: Vector3): Vector3 =
    components[TransformComponent::class.java]?.quaternion?.conjugate()?.rotateVector(point) ?: point

/**
 * Every frame, finds the player's head around the rig's centre — from the world into the rig's
 * parent frame — and eases the rig's yaw towards it. A dead band keeps the head's small sways from
 * stirring it: it starts turning once the player is [START_DEGREES] off, and settles within
 * [STOP_DEGREES]. Per-frame work in ECS, not Compose. Register it while the Stage is on screen
 * (`System.register`), unregister when it goes.
 */
internal class UiFacingSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val follow = 1f - exp(-context.deltaTime * TURN_PER_SECOND)
        val rigs = context.scene.queryEntity(EntityQueryCondition.hasComponent(UiFacingComponent::class.java))
        for (rig in rigs) {
            val facing = rig.components[UiFacingComponent::class.java] ?: continue
            val headWorld = facing.hmd?.latestData?.hmdPose?.position ?: continue
            val parent = rig.getParent() ?: continue
            val head = parent.convertPositionFrom(headWorld, null)
            // Right above or below the centre, there is no direction to face.
            if (head.x * head.x + head.z * head.z < MIN_DISTANCE_SQUARED) continue
            val off = wrap(atan2(head.x, head.z) - facing.yaw)
            if (!facing.turning && abs(off) > START) facing.turning = true
            if (!facing.turning) continue
            facing.yaw = wrap(facing.yaw + off * follow)
            if (abs(off) < STOP) facing.turning = false
            rig.components[TransformComponent::class.java]?.quaternion = Quat(Vector3.UP, facing.yaw)
        }
    }
}

/** [angle] brought into −π..π. */
private fun wrap(angle: Float): Float {
    var a = angle
    val full = (2 * PI).toFloat()
    while (a > PI) a -= full
    while (a < -PI) a += full
    return a
}

/** How far off the player must be before the UI starts turning after them, and when it stops. */
private const val START_DEGREES = 4f
private const val STOP_DEGREES = 0.5f
private val START = Math.toRadians(START_DEGREES.toDouble()).toFloat()
private val STOP = Math.toRadians(STOP_DEGREES.toDouble()).toFloat()

/**
 * How quickly the UI catches up: the share of the remaining angle covered per second,
 * exponentially — at 3 it is ~90% there in under a second. Higher snaps round faster; lower glides.
 */
private const val TURN_PER_SECOND = 3f

/** Closer than this to the globe's vertical axis (horizontally, 20 cm, squared), it holds still. */
private const val MIN_DISTANCE_SQUARED = 0.2f * 0.2f
