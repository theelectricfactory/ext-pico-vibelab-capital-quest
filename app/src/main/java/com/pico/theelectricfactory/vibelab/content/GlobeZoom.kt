package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.math.Vector3

/** How small the player can pinch the globe, relative to its authored size. */
private const val MIN_GLOBE_ZOOM = 0.9f

/**
 * How large the player can pinch the globe, relative to its authored size. Nothing clips it in
 * the Stage, but the panels around the globe move out as it grows, towards the player — raise this
 * only as far as they stay comfortably in view and out of reach of the player's face.
 */
private const val MAX_GLOBE_ZOOM = 2.55f

/**
 * The globe's pinch zoom, and the panels that keep their distance from its surface as it changes.
 *
 * Everything parented to the globe (clouds, borders, rings, the miss arc) scales with it for free,
 * and the floating numbers follow through [positionIn]. The panels live beside it in the
 * SpatialView's root instead, so each one registered with [follow] is pushed out along its own
 * direction by however much the globe's radius has grown — or pulled in as it shrinks.
 *
 * [authoredRadius] is the globe's radius at its authored size, in the play area's meters, measured
 * when the scene loads — before anything is hung from the globe, whose glows would inflate its
 * bounds. Writes transforms directly, no Compose state in the loop. Must run on the main thread.
 */
internal class GlobeZoom(private val globe: Entity, private val authoredRadius: Float) {
    private class Follower(val panel: Entity, val base: Vector3, val direction: Vector3)

    private val authoredScale: Vector3 =
        globe.components[TransformComponent::class.java]?.scaleVector ?: Vector3(1f)
    private val followers = mutableListOf<Follower>()

    /** Current size relative to the authored one, within [MIN_GLOBE_ZOOM]..[MAX_GLOBE_ZOOM]. */
    var zoom = 1f
        private set

    /** The globe's radius as it is now, in the play area's meters. */
    val radius: Float
        get() = authoredRadius * zoom

    /**
     * Keeps [panel], laid out at [base] for the authored globe, clear of the surface: for every
     * meter the radius grows it moves by [direction] (in the root's axes) — a unit vector keeps its
     * distance to the surface, extra components drift it that way too. Shrinking reverses it.
     */
    fun follow(panel: Entity, base: Vector3, direction: Vector3) {
        followers += Follower(panel, base, direction)
        place(followers.last())
    }

    /** Stops moving [panel] with the zoom: it is placed somewhere else now (the title, back on the intro). */
    fun unfollow(panel: Entity) {
        followers.removeAll { it.panel === panel }
    }

    /** Applies one step of a pinch: [factor] is the gesture's change since the last step. */
    fun scaleBy(factor: Float, root: Entity) {
        val next = (zoom * factor).coerceIn(MIN_GLOBE_ZOOM, MAX_GLOBE_ZOOM)
        if (next == zoom) return
        zoom = next
        globe.components[TransformComponent::class.java]?.scaleVector =
            Vector3(authoredScale.x * zoom, authoredScale.y * zoom, authoredScale.z * zoom)
        followers.forEach(::place)
    }

    private fun place(follower: Follower) {
        val push = authoredRadius * (zoom - 1f)
        follower.panel.components[TransformComponent::class.java]?.position =
            Vector3(
                follower.base.x + follower.direction.x * push,
                follower.base.y + follower.direction.y * push,
                follower.base.z + follower.direction.z * push,
            )
    }
}
