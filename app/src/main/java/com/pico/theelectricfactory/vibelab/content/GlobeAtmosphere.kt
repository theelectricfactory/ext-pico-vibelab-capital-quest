package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The globe's atmosphere: the blue glow round its edge — a soft halo
 * spreading out past the silhouette, and a brighter rim just inside it, like light scattered by the
 * air seen edge-on (a Fresnel rim).
 *
 * There is no ShaderGraph here: the "shader" is a radial profile baked once into a texture
 * ([atmosphereLight], see Glow.kt) and drawn on a flat square, additively, that always faces the
 * player ([AtmosphereSystem]). The same square carries the globe's sheen, a soft highlight up on
 * the left, so the globe reads as a polished sphere. A sphere seen from any side is a disc, so a disc-shaped glow facing the eye
 * is exactly its rim. It sits at the globe's centre and draws without depth test, so the inner rim
 * lies over the globe's edge and the halo round it; additive light never darkens what is behind.
 */

/** The halo's outer edge, in globe radii: how far the glow reaches past the surface. */
private const val HALO_EXTENT = 1.7f

/**
 * Where the texture draws the globe's silhouette, in globe radii from the square's centre. The eye
 * sees a sphere's edge a little in front of its centre, so on a square through the centre the edge
 * falls at 1 / √(1 − r²/d²) radii — more the closer the eye is. [AtmosphereSystem] scales the square
 * every frame so that this mark lands exactly on the edge seen from where the head is.
 */
private const val SILHOUETTE = 1.02f

/** The texture's size in pixels: square, enough for a smooth gradient at arm's length. */
private const val PROFILE_SIZE = 512

/** The glow's colour: a sky blue, whitening towards the brightest part of the rim. */
private val GLOW_BLUE = floatArrayOf(0.30f, 0.62f, 1f)
private val GLOW_CORE = floatArrayOf(0.80f, 0.92f, 1f)

/** Peak strength of the inner rim (on the globe) and of the halo (just off it), 0–1. */
private const val RIM_STRENGTH = 0.5f
private const val HALO_STRENGTH = 0.55f

/** How far in from the edge the inner rim starts, in globe radii, and how sharply it rises. */
private const val RIM_DEPTH = 0.36f
private const val RIM_POWER = 2.2f

/** How quickly the halo fades past the edge: its 1/e distance, in globe radii. */
private const val HALO_FALLOFF = 0.2f

/**
 * The globe's sheen: a soft reflection of a light up and to the left, as on a polished sphere —
 * where it sits on the disc (globe radii from the centre, +y up), how wide it is and how bright.
 */
private const val SHEEN_X = -0.38f
private const val SHEEN_Y = 0.42f
private const val SHEEN_WIDTH = 0.32f
private const val SHEEN_STRENGTH = 0.26f

/** Sorted with the panels, after the globe's other see-through layers (see RenderOrder.kt). */
internal const val ATMOSPHERE_SORT_BIAS = -3f

/**
 * Builds the atmosphere for [globe] (whose radius is [globeRadius] meters in [parent]'s frame) and
 * hangs it from [parent] at [centre], the globe's centre. [hmd] gives the head it turns to face. The
 * texture is computed off the main thread; the rest must run on it. Null if the runtime cannot make it.
 */
internal suspend fun createAtmosphere(
    parent: Entity,
    globe: Entity,
    globeRadius: Float,
    centre: Vector3,
    hmd: HMDTrackingProvider,
): Entity? {
    val bitmap = withContext(Dispatchers.Default) { glowTexture(PROFILE_SIZE, ::atmosphereLight) }
    return runCatching {
            val quad =
                glowQuad(TextureResource.create(bitmap), 2f * globeRadius * HALO_EXTENT, depthTest = false)
            Entity().apply {
                addChild(quad)
                components[TransformComponent::class.java]?.position = centre
                components.set(
                    AtmosphereComponent().also {
                        it.hmd = hmd
                        it.globe = globe
                        it.authoredScale = globe.components[TransformComponent::class.java]?.scaleVector?.x ?: 1f
                        it.radius = globeRadius
                    }
                )
                parent.addChild(this)
                quad.sortBeforePanels(ATMOSPHERE_SORT_BIAS)
            }
        }
        .onFailure { Log.w(TAG, "atmosphere unavailable", it) }
        .getOrNull()
}

/** Shows or hides the atmosphere — on the quad itself too: hiding a plain parent leaves it drawn. */
internal fun Entity.setAtmosphereVisible(visible: Boolean) {
    enabled = visible
    getChildren().forEach { it.enabled = visible }
}

/**
 * The light at (u, v) on the square, −1..1 (v down), the globe's silhouette at [SILHOUETTE] /
 * [HALO_EXTENT] of the half-width. Inside it the rim rises towards the edge and the sheen sits up
 * on the left; outside, the halo falls off exponentially; everything fades to nothing before the
 * square's edge so no border shows.
 */
private fun atmosphereLight(u: Float, v: Float): FloatArray {
    val edge = SILHOUETTE / HALO_EXTENT // The silhouette, in units of the half-width.
    val rimStart = (SILHOUETTE - RIM_DEPTH) / HALO_EXTENT
    val falloff = HALO_FALLOFF / HALO_EXTENT
    val r = sqrt(u * u + v * v)
    val glow =
        if (r < edge) {
            RIM_STRENGTH * smoothstep((r - rimStart) / (edge - rimStart)).pow(RIM_POWER)
        } else {
            HALO_STRENGTH * exp(-(r - edge) / falloff)
        }
    // Fade out over the last 15% of the square, so its edge never shows.
    val g = (glow * (1f - smoothstep((r - 0.85f) / 0.15f))).coerceIn(0f, 1f)
    // The brightest part of the rim whitens a little, as a real limb does.
    val core = smoothstep((g - 0.35f) / 0.3f) * 0.3f
    // The sheen: a soft white spot, only on the globe, fading out well inside its edge.
    val sx = (u / edge * SILHOUETTE - SHEEN_X) / SHEEN_WIDTH
    val sy = (-v / edge * SILHOUETTE - SHEEN_Y) / SHEEN_WIDTH
    val sheen = SHEEN_STRENGTH * exp(-(sx * sx + sy * sy)) * (1f - smoothstep((r / edge - 0.75f) / 0.2f))
    return floatArrayOf(
        (GLOW_BLUE[0] + (GLOW_CORE[0] - GLOW_BLUE[0]) * core) * g + sheen,
        (GLOW_BLUE[1] + (GLOW_CORE[1] - GLOW_BLUE[1]) * core) * g + sheen,
        (GLOW_BLUE[2] + (GLOW_CORE[2] - GLOW_BLUE[2]) * core) * g + sheen,
    )
}

/** The atmosphere's state: the head to face and the globe whose zoom it follows. */
internal class AtmosphereComponent : Component() {
    var hmd: HMDTrackingProvider? = null
    var globe: Entity? = null
    var authoredScale = 1f

    /** The globe's size while it comes in, against its full size (GlobeEntrance.kt). */
    var entrance = 1f

    /** The globe's radius at its authored size, in meters in the atmosphere's parent frame. */
    var radius = 0f
}

/**
 * Every frame, turns each atmosphere's +Z to the player's head — a full billboard, so the glow stays
 * a ring round the globe from above or below too — and sizes it so its rim lies on the globe's edge
 * as seen from the head, at any distance and through the globe's pinch zoom.
 * Per-frame work in ECS, not Compose. Register it while the Stage is on screen, unregister after.
 */
internal class AtmosphereSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val atmospheres =
            context.scene.queryEntity(EntityQueryCondition.hasComponent(AtmosphereComponent::class.java))
        for (atmosphere in atmospheres) {
            if (!atmosphere.enabled) continue
            val a = atmosphere.components[AtmosphereComponent::class.java] ?: continue
            val transform = atmosphere.components[TransformComponent::class.java] ?: continue
            val zoom = (a.globe?.components?.get(TransformComponent::class.java)?.scaleVector?.x ?: a.authoredScale) /
                a.authoredScale * a.entrance
            val headWorld = a.hmd?.latestData?.hmdPose?.position
            val parent = atmosphere.getParent()
            if (headWorld == null || parent == null) {
                transform.scaleVector = Vector3(zoom)
                continue
            }
            val head = parent.convertPositionFrom(headWorld, null)
            val d = Vector3(head.x - transform.position.x, head.y - transform.position.y, head.z - transform.position.z)
            val len = sqrt(d.x * d.x + d.y * d.y + d.z * d.z)
            if (len < 1e-3f) continue
            // Where the edge falls on a square through the centre, seen from this distance, in globe
            // radii; the texture draws it at SILHOUETTE, so scale by the difference.
            val ratio = (a.radius * zoom / len).coerceAtMost(0.95f)
            val edge = 1f / sqrt(1f - ratio * ratio)
            transform.scaleVector = Vector3(zoom * edge / SILHOUETTE)
            transform.quaternion = rotationFromTo(Vector3(0f, 0f, 1f), Vector3(d.x / len, d.y / len, d.z / len))
        }
    }
}

private const val TAG = "GlobeAtmosphere"
