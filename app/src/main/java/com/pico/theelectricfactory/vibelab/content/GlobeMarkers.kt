package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.OpacityControllerComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.math.Vector4
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Scene node names of the two rings in `MyScene` — red where the player tapped, green on the
 * capital. Renaming them in the Editor breaks this lookup.
 *
 * Each ring is a band of a sphere slightly larger than the globe (above the cloud layer), centred
 * on the ring's own +Y pole, 3.5°–4.5° from it — an outer edge 500 km out on the Earth's surface,
 * as authored ([RING_RADIUS_KM]); every ring is sized to the hit radius set in help ([setMarkerRadiusKm]) — and
 * parented to `Globe` at the globe's centre. Placing one is therefore just a rotation: turn its pole towards a point on the map and
 * the ring lands there, hugging the curve of the globe, and spins with it.
 */
internal const val TAP_MARKER_NODE = "TapMarker"
internal const val CITY_MARKER_NODE = "CityMarker"

// Ring animation. Times in seconds; scales are of the ring's size across the globe's surface.
private const val APPEAR_SECONDS = 0.35f
private const val DISAPPEAR_SECONDS = 0.3f
private const val APPEAR_FROM_SCALE = 0.5f
private const val DISAPPEAR_TO_SCALE = 1.3f
private const val PULSE_AMPLITUDE = 0.06f
private const val PULSE_PERIOD_SECONDS = 1.4f

/** Gets a scene ring ready to be animated: hidden, fully transparent. Must run on the main thread. */
internal fun Entity.prepareMarker() {
    enabled = false
    components.set(OpacityControllerComponent(0f))
    components.set(RingAnimationComponent())
}

/**
 * Gives [this] ring a glow: a soft halo of light in [tint] lying just above it, on the plane that
 * touches the globe at its pole (see Glow.kt). A child of the ring, so it fades, grows and pulses with
 * it. [texture] is [ringGlowLight] baked once and shared by every ring. Main thread.
 */
internal fun Entity.addRingGlow(texture: TextureResource, tint: Color4) {
    val glow = glowQuad(texture, RING_GLOW_SIZE, tint, lying = true)
    glow.components[TransformComponent::class.java]?.position = Vector3(0f, RING_GLOW_HEIGHT, 0f)
    addChild(glow)
    glow.sortBeforePanels(MARKERS_SORT_BIAS)
}

/**
 * The rings' glow, at (u, v) on its square, −1..1: brightest along the ring itself
 * ([RING_GLOW_RING] of the half-width), spreading softly either side, with a faint wash inside.
 */
internal fun ringGlowLight(u: Float, v: Float): FloatArray {
    val r = sqrt(u * u + v * v)
    val band = (r - RING_GLOW_RING) / RING_GLOW_SPREAD
    val glow = RING_GLOW_STRENGTH * (kotlin.math.exp(-band * band) + 0.18f * (1f - smoothstep(r / RING_GLOW_RING)))
    val g = glow * (1f - smoothstep((r - 0.8f) / 0.2f))
    return floatArrayOf(g, g, g)
}

/** The glow square's size across, in the ring's local units (the globe's radius is 0.5). */
private const val RING_GLOW_SIZE = 0.21f

/**
 * How bright the rings' glow is along the ring, 0–1. Lower than the arc's ([ARC_GLOW_STRENGTH]): the
 * ring itself is already bright and its glow spreads wider, so this keeps the two equally strong.
 */
private const val RING_GLOW_STRENGTH = 0.25f

/** Its height above the globe's centre, along the ring's pole: just above the ring band. */
private const val RING_GLOW_HEIGHT = 0.519f

/** Where the ring runs on the glow square (its ~0.036 radius over the 0.105 half-width), and the glow's spread either side. */
private const val RING_GLOW_RING = 0.35f
private const val RING_GLOW_SPREAD = 0.2f

/**
 * The markers' two colours: the tap's red and the capital's green. The rings, their glows and the
 * two ends of the miss arc all use exactly these, on the same kind of material ([paintMarker]), so a
 * ring and the dots beside it are one colour.
 */
internal val TAP_MARKER_COLOR: Color4 = Color4.fromLinearColor(Vector4(0.9f, 0.05f, 0.05f, 1f))
internal val CITY_MARKER_COLOR: Color4 = Color4.fromLinearColor(Vector4(0.05f, 0.8f, 0.15f, 1f))

/**
 * Paints [this] ring in [color] on the same material as the miss arc's dots — unlit, see-through so
 * it can fade — in place of the one it was authored with in the Editor, which lit it to a different
 * shade from the dots. Every model under it takes the one material. Main thread.
 */
internal fun Entity.paintMarker(color: Color4) {
    val material =
        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(color)
            setCullingMode(MaterialCullingMode.NONE)
        }
    fun paint(entity: Entity) {
        entity.components[ModelComponent::class.java]?.materials?.let { slots ->
            for (i in 0 until slots.size) slots[i] = material
        }
        entity.getChildren().forEach(::paint)
    }
    paint(this)
}

/**
 * Fades [this] ring in centred on [lat]/[lon]; if it was already showing, it pops in again at the
 * new place. Must run on the main thread.
 */
internal fun Entity.showMarkerAt(lat: Double, lon: Double) {
    components[TransformComponent::class.java]?.quaternion =
        rotationFromTo(Vector3.UP, directionOf(lat, lon))
    components[RingAnimationComponent::class.java]?.apply {
        visible = true
        progress = 0f
        pulseSeconds = 0f
        hideToScale = DISAPPEAR_TO_SCALE
        flashHold = null
    }
    enabled = true
}

/**
 * Centres [this] ring on [direction] — a unit vector in the globe's frame — for a ring that follows
 * something continuously: unlike [showMarkerAt] it never restarts the pop, it only fades in if it
 * was not already showing (or heading out). Must run on the main thread.
 */
internal fun Entity.followMarkerToward(direction: Vector3) {
    components[TransformComponent::class.java]?.quaternion = rotationFromTo(Vector3.UP, direction)
    components[RingAnimationComponent::class.java]?.let { if (!it.visible) it.visible = true }
    enabled = true
}

/**
 * Fades [this] ring out; [RingAnimationSystem] disables it once it is gone. [quick] fades it
 * [QUICK_HIDE_SPEEDUP] times faster — for a ring that has to get out of the way at once.
 */
internal fun Entity.hideMarker(quick: Boolean = false) {
    components[RingAnimationComponent::class.java]?.apply {
        visible = false
        hideSeconds = if (quick) DISAPPEAR_SECONDS / QUICK_HIDE_SPEEDUP else DISAPPEAR_SECONDS
        hideToScale = DISAPPEAR_TO_SCALE
        flashHold = null
    }
}

/** How much faster a quick [hideMarker] fades than the usual one. */
private const val QUICK_HIDE_SPEEDUP = 3f

// A result's flash: the ring pops in where the player tapped, holds a moment, then widens and fades.
private const val FLASH_HOLD_SECONDS = 0.15f
private const val FLASH_OUT_SECONDS = 0.45f
private const val FLASH_OUT_SCALE = 1.8f

/** How long a result's flash ([flashMarkerAt]) lasts, from the tap until the ring is gone: what the pin on a hit waits. */
internal const val RESULT_FLASH_SECONDS = APPEAR_SECONDS + FLASH_HOLD_SECONDS + FLASH_OUT_SECONDS

/**
 * A hit's effect: [this] ring pops in centred on [lat]/[lon], holds a moment, then widens and fades
 * out by itself, making way for the pin. Must run on the main thread.
 */
internal fun Entity.flashMarkerAt(lat: Double, lon: Double) {
    showMarkerAt(lat, lon)
    components[RingAnimationComponent::class.java]?.flashHold = FLASH_HOLD_SECONDS
}

/** Per-ring animation state, advanced every frame by [RingAnimationSystem]. */
internal class RingAnimationComponent : Component() {
    /** Where the ring is heading: shown or hidden. */
    var visible = false

    /** 0 = gone, 1 = fully shown; moves towards [visible]. */
    var progress = 0f

    var pulseSeconds = 0f

    /** How long the fade out takes; see [hideMarker]. */
    var hideSeconds = DISAPPEAR_SECONDS

    /** How far the fade out widens it, relative to its size: further for a flash. */
    var hideToScale = DISAPPEAR_TO_SCALE

    /** A flash ([flashMarkerAt]): once fully in, how long it holds before fading out by itself; null if it stays. */
    var flashHold: Float? = null

    /** The ring's size relative to its authored one ([RING_RADIUS_KM]); see [setMarkerRadiusKm]. */
    var sizeFactor = 1f
}

/**
 * The radius of the rings as authored in the Editor, on the Earth's surface: their outer edge sits
 * 4.5° from their pole, 500 km out.
 */
internal const val RING_RADIUS_KM = 500f

/**
 * Sizes [this] ring to [km] on the Earth's surface — the aim ring follows the hit radius set in the
 * help panel, so it shows how close a tap must land. Scales only along the surface (see
 * [RingAnimationSystem]), on top of its animations.
 */
internal fun Entity.setMarkerRadiusKm(km: Float) {
    components[RingAnimationComponent::class.java]?.sizeFactor = km / RING_RADIUS_KM
}

/**
 * Drives every ring with a [RingAnimationComponent] — and every [MissArc] — once per frame, in
 * ECS rather than through Compose. Rings:
 * - showing: fades in while growing from [APPEAR_FROM_SCALE] to full size, then pulses gently;
 * - hiding: fades out while widening towards [DISAPPEAR_TO_SCALE], then disables the entity.
 *
 * The scale only touches the ring's local X and Z — the two directions along the globe's surface —
 * never Y, its pole, so the ring grows and shrinks across the map without lifting off it.
 *
 * Register it while the globe is on screen (`System.register`), unregister when it goes.
 */
internal class RingAnimationSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val dt = context.deltaTime
        val rings =
            context.scene.queryEntity(
                EntityQueryCondition.hasComponent(RingAnimationComponent::class.java)
            )
        for (ring in rings) {
            val anim = ring.components[RingAnimationComponent::class.java] ?: continue
            if (!anim.visible && anim.progress == 0f) continue
            // A flash, fully in: hold, then fade out by itself, widening further than a plain hide.
            val hold = anim.flashHold
            if (anim.visible && anim.progress == 1f && hold != null) {
                if (hold > 0f) {
                    anim.flashHold = hold - dt
                } else {
                    anim.visible = false
                    anim.flashHold = null
                    anim.hideSeconds = FLASH_OUT_SECONDS
                    anim.hideToScale = FLASH_OUT_SCALE
                }
            }

            val seconds = if (anim.visible) APPEAR_SECONDS else anim.hideSeconds
            anim.progress =
                (anim.progress + (if (anim.visible) dt else -dt) / seconds).coerceIn(0f, 1f)
            val eased = easeOutCubic(anim.progress)

            val sizeFrom = if (anim.visible) APPEAR_FROM_SCALE else anim.hideToScale
            var size = sizeFrom + (1f - sizeFrom) * eased
            if (anim.visible && anim.progress == 1f && anim.flashHold == null) {
                anim.pulseSeconds += dt
                size *= 1f + PULSE_AMPLITUDE * sin(2f * PI.toFloat() * anim.pulseSeconds / PULSE_PERIOD_SECONDS)
            }

            val across = size * anim.sizeFactor
            ring.components[TransformComponent::class.java]?.scaleVector = Vector3(across, 1f, across)
            ring.components[OpacityControllerComponent::class.java]?.opacity = eased
            if (!anim.visible && anim.progress == 0f) ring.enabled = false
        }

        val arcs =
            context.scene.queryEntity(
                EntityQueryCondition.hasComponent(ArcAnimationComponent::class.java)
            )
        for (arc in arcs) arc.components[ArcAnimationComponent::class.java]?.step(arc, dt)
    }
}

// Miss arc: after a miss, a dotted path out of the red ring round the tap, ending on a dot at the
// capital's exact location, so the player learns where it really is.
private const val ARC_RADIUS = 0.518f // Same sphere as the rings, above the clouds (globe = 0.5).
private const val ARC_DOT_RADIUS = 0.005f // In the globe's own units, like ARC_RADIUS.
private const val ARC_DOT_SPACING_DEGREES = 2f
/** The dot on the capital's exact location: larger than the path's, in the city ring's colour. */
private const val CAPITAL_DOT_RADIUS = 0.011f
// Where the path starts: past the tap ring's outer edge (the hit radius, see [MissArc.show]) by this
// much more, room for a dot and its glow, so the two never touch.
private const val ARC_RING_GAP_DEGREES = 2f
// Where the path stops short of the capital's dot, so the last of its dots never touches it.
private const val ARC_END_GAP_DEGREES = 2.2f

/** The Earth's radius, to turn the ring's radius in km into an angle on the globe. */
private const val EARTH_RADIUS_KM = 6371f
private const val ARC_MAX_LIFT = 0.0f // How high the middle of a half-world arc rises.
private const val ARC_DRAW_SECONDS = 0.6f
private const val ARC_FADE_SECONDS = 0.3f
// The dots shade from the tap ring's colour to the city ring's ([TAP_MARKER_COLOR] →
// [CITY_MARKER_COLOR]), so each end matches its ring exactly. The shade sweeps hue, saturation and
// value (red → orange → yellow → green) rather than mixing RGB, which would turn muddy brown.
private val ARC_COLOR_FROM = TAP_MARKER_COLOR
private val ARC_COLOR_TO = CITY_MARKER_COLOR
private const val ARC_MAX_DOTS = (180f / ARC_DOT_SPACING_DEGREES).toInt() + 1

/**
 * The arc's glow, like the rings': under every dot a soft spot of light lying on the globe, in that
 * dot's shade of the red-to-green sweep. All the spots are one mesh, rebuilt as the arc draws in
 * ([MissArc]): one entity, so it can be sorted with the panels like every other see-through layer —
 * a floating badge's rectangle never cuts it out — without overflowing the renderer, which can
 * only sort so many entities with the panels (past that limit it draws nothing at all).
 *
 * The texture is an atlas: [ARC_GLOW_SHADES] spots side by side, each already tinted with its shade
 * ([arcGlowAtlas]); each dot's square maps to the spot nearest its place along the arc.
 * [ARC_GLOW_SIZE] is a square's size across, in the globe's units.
 */
private const val ARC_GLOW_SIZE = 0.06f
private const val ARC_GLOW_SHADES = 16
private const val ARC_GLOW_SPOT_PIXELS = 64

/**
 * The glow mesh's bounds, given rather than measured (the runtime does not measure a built mesh):
 * the whole sphere the arc can run on, so any arc fits.
 */
private val ARC_GLOW_BOUNDS = BoundingBox(Vector3.ZERO, Vector3(ARC_RADIUS + ARC_GLOW_SIZE))

/** How bright each dot's glow is at its centre, 0–1: soft, so the overlapping glows read as a faint trail, not neon. */
private const val ARC_GLOW_STRENGTH = 0.55f

/** The arc's shade at [t], 0 (the tap ring's colour) to 1 (the city ring's), sweeping hue, saturation and value. */
private fun arcShade(t: Float): Color4 {
    val from = ARC_COLOR_FROM.toHSV()
    val to = ARC_COLOR_TO.toHSV()
    return Color4.fromHSV(Vector3(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t, from.z + (to.z - from.z) * t))
}

/**
 * The glow atlas: [ARC_GLOW_SHADES] soft round spots in a row, the first in the tap ring's colour,
 * the last in the city ring's. Opaque, light carried in the colour (additive: black adds nothing).
 * Heavy-ish: build it off the main thread.
 */
internal fun arcGlowAtlas(): Bitmap {
    val n = ARC_GLOW_SPOT_PIXELS
    val width = n * ARC_GLOW_SHADES
    val pixels = IntArray(width * n)
    for (shade in 0 until ARC_GLOW_SHADES) {
        val c = arcShade(shade / (ARC_GLOW_SHADES - 1f))
        for (y in 0 until n) {
            val v = (y + 0.5f) / n * 2f - 1f
            for (x in 0 until n) {
                val u = (x + 0.5f) / n * 2f - 1f
                val r2 = u * u + v * v
                val g = ARC_GLOW_STRENGTH * kotlin.math.exp(-r2 / 0.12f) * (1f - smoothstep((sqrt(r2) - 0.8f) / 0.2f))
                pixels[y * width + shade * n + x] =
                    (0xFF shl 24) or
                        ((c.red * g).coerceIn(0f, 1f) * 255).toInt().shl(16) or
                        ((c.green * g).coerceIn(0f, 1f) * 255).toInt().shl(8) or
                        ((c.blue * g).coerceIn(0f, 1f) * 255).toInt()
            }
        }
    }
    return Bitmap.createBitmap(pixels, width, n, Bitmap.Config.ARGB_8888)
}

/**
 * A dotted great-circle arc on the globe, from one point to another — the shortest way between
 * them along the surface, rising a little in the middle like a flight route. Built once, in code:
 * a pool of small unlit dots under one container parented to the globe, so it spins with it, and
 * the glow under them as one mesh. [show] lays the dots out and lets [RingAnimationSystem] draw them
 * in from start to end, the glow following; [hide] fades the whole arc out. Main thread only.
 */
internal class MissArc
private constructor(
    private val container: Entity,
    private val dots: List<Entity>,
    /** One per dot, so each dot can take its own shade of the gradient. */
    private val materials: List<UnlitMaterial>,
    /** The glow under the dots, one mesh; null when it could not be made. */
    private val glow: Entity?,
    /** On the capital's exact location, at the path's end. */
    private val capitalDot: Entity,
) {
    /** Where the current arc's dots are, in the container's frame, and how many glow squares are up. */
    private val dotPositions = mutableListOf<Vector3>()
    private var glowShown = -1

    /**
     * Marks the capital at [toLat]/[toLon] with a dot, and draws the path to it from the tap at
     * [fromLat]/[fromLon] — out of the tap's ring, [ringRadiusKm] across the Earth's surface, to
     * just short of the dot.
     */
    fun show(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double, ringRadiusKm: Float) {
        val a = directionOf(fromLat, fromLon)
        val b = directionOf(toLat, toLon)
        val angle = acos((a.x * b.x + a.y * b.y + a.z * b.z).coerceIn(-1f, 1f))
        // The plane of the arc: through a and b. When they are (nearly) the same or opposite
        // points it is undefined — any plane through a will do.
        val axis = cross(a, b).takeIf { it.length() > 1e-4f }?.normalize() ?: anyPerpendicular(a)
        val towardsB = cross(axis, a) // Unit, perpendicular to a, in the arc's plane.

        val step = Math.toRadians(ARC_DOT_SPACING_DEGREES.toDouble()).toFloat()
        val startGap = ringRadiusKm / EARTH_RADIUS_KM + Math.toRadians(ARC_RING_GAP_DEGREES.toDouble()).toFloat()
        val endGap = Math.toRadians(ARC_END_GAP_DEGREES.toDouble()).toFloat()
        val lift = ARC_MAX_LIFT * angle / PI.toFloat()
        dotPositions.clear()
        var theta = startGap
        while (theta <= angle - endGap && dotPositions.size < dots.size) {
            val t = theta / angle
            val r = ARC_RADIUS + lift * sin(PI.toFloat() * t)
            val c = cos(theta)
            val s = sin(theta)
            val p = Vector3((a.x * c + towardsB.x * s) * r, (a.y * c + towardsB.y * s) * r, (a.z * c + towardsB.z * s) * r)
            dots[dotPositions.size].components[TransformComponent::class.java]?.setPosition(p)
            dotPositions += p
            theta += step
        }
        // Colour along the arc: the tap ring's colour at the tap end, the city ring's at the other.
        val count = dotPositions.size
        for (i in 0 until count) materials[i].setBaseColor(arcShade(if (count > 1) i / (count - 1f) else 0f))
        dots.forEach { it.enabled = false }
        capitalDot.components[TransformComponent::class.java]?.setPosition(
            Vector3(b.x * ARC_RADIUS, b.y * ARC_RADIUS, b.z * ARC_RADIUS)
        )
        capitalDot.enabled = true
        glowShown = -1
        showGlow(0)
        container.components[ArcAnimationComponent::class.java]?.start(count) { showGlow(it) }
        container.components[OpacityControllerComponent::class.java]?.opacity = 1f
        container.enabled = true
    }

    fun hide() {
        container.components[ArcAnimationComponent::class.java]?.visible = false
    }

    /** Rebuilds the glow mesh with a square under each of the first [shown] dots. */
    private fun showGlow(shown: Int) {
        val entity = glow ?: return
        if (shown == glowShown) return
        glowShown = shown
        if (shown == 0) {
            entity.enabled = false
            return
        }
        val count = dotPositions.size
        val positions = ArrayList<Vector3>(shown * 4)
        val uvs = ArrayList<Vector2>(shown * 4)
        val normals = ArrayList<Vector3>(shown * 4)
        val indices = ArrayList<Int>(shown * 6)
        val half = ARC_GLOW_SIZE / 2f
        val inset = 0.5f / (ARC_GLOW_SPOT_PIXELS * ARC_GLOW_SHADES) // Keeps neighbouring spots from bleeding in.
        for (i in 0 until shown) {
            val p = dotPositions[i]
            val n = p.normalize()
            // Two directions along the globe's surface here.
            val e1 = cross(n, anyPerpendicular(n)).normalize()
            val e2 = cross(n, e1)
            val shade = ((if (count > 1) i / (count - 1f) else 0f) * (ARC_GLOW_SHADES - 1)).roundToInt()
            val u0 = shade / ARC_GLOW_SHADES.toFloat() + inset
            val u1 = (shade + 1) / ARC_GLOW_SHADES.toFloat() - inset
            val base = positions.size
            for ((du, dv) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) {
                positions += Vector3(
                    p.x + (e1.x * du + e2.x * dv) * half,
                    p.y + (e1.y * du + e2.y * dv) * half,
                    p.z + (e1.z * du + e2.z * dv) * half,
                )
                uvs += Vector2(if (du < 0) u0 else u1, if (dv < 0) 0f else 1f)
                normals += n
            }
            indices += listOf(base, base + 1, base + 2, base, base + 2, base + 3)
        }
        runCatching {
                val replaced =
                    entity.components[ModelComponent::class.java]?.mesh?.replaceWithMeshModel(
                        MeshModel(positions = positions, triangleIndices = indices, normals = normals, uv0 = uvs),
                        ARC_GLOW_BOUNDS,
                    ) == true
                if (!replaced) android.util.Log.w("MissArc", "arc glow mesh not replaced ($shown squares)")
                entity.enabled = true
            }
            .onFailure { android.util.Log.w("MissArc", "arc glow update failed", it) }
    }

    companion object {
        /**
         * Builds the dot pool and its glow under [globe]; throws (logged by the caller) if the dots'
         * resources fail. [glowAtlas] is [arcGlowAtlas] baked; without it the dots have no glow.
         */
        fun create(globe: Entity, glowAtlas: TextureResource?): MissArc {
            val mesh = MeshResource.createSphere(ARC_DOT_RADIUS)
            val materials = List(ARC_MAX_DOTS) { UnlitMaterial.create(BlendingMode.TRANSPARENT) }
            val container =
                Entity().apply {
                    components.set(OpacityControllerComponent(0f))
                    enabled = false
                }
            val dots =
                List(ARC_MAX_DOTS) { i ->
                    ModelEntity(mesh, materials[i]).apply {
                        sortBeforePanels(MARKERS_SORT_BIAS)
                        enabled = false
                        container.addChild(this)
                    }
                }
            val glow =
                glowAtlas?.let { atlas ->
                    runCatching {
                            // A placeholder square until the first arc replaces it: tiny, but not empty —
                            // the runtime refuses a mesh with an empty bounding box.
                            val tiny = 1e-4f
                            val placeholder =
                                MeshModel(
                                    positions =
                                        listOf(
                                            Vector3(-tiny, 0f, -tiny),
                                            Vector3(tiny, 0f, -tiny),
                                            Vector3(tiny, 0f, tiny),
                                            Vector3(-tiny, 0f, tiny),
                                        ),
                                    triangleIndices = listOf(0, 1, 2, 0, 2, 3),
                                    uv0 = List(4) { Vector2(0f, 0f) },
                                )
                            val material =
                                UnlitMaterial.create(BlendingMode.ADD).apply {
                                    setBaseColorTexture(atlas)
                                    setDepthWrite(false)
                                    setCullingMode(MaterialCullingMode.NONE)
                                    setApplyToneMapping(false)
                                }
                            Entity().apply {
                                components.set(
                                    ModelComponent(
                                        MeshResource.createWithMeshModel(placeholder, ARC_GLOW_BOUNDS, "MissArcGlow"),
                                        material,
                                    )
                                )
                                sortBeforePanels(MARKERS_SORT_BIAS)
                                enabled = false
                                container.addChild(this)
                            }
                        }
                        .onFailure { android.util.Log.w("MissArc", "arc glow unavailable", it) }
                        .getOrNull()
                }
            val capitalDot =
                ModelEntity(
                        MeshResource.createSphere(CAPITAL_DOT_RADIUS),
                        UnlitMaterial.create(BlendingMode.TRANSPARENT).apply { setBaseColor(CITY_MARKER_COLOR) },
                    )
                    .apply {
                        sortBeforePanels(MARKERS_SORT_BIAS)
                        enabled = false
                        container.addChild(this)
                    }
            container.components.set(ArcAnimationComponent().also { it.dots = dots })
            globe.addChild(container)
            return MissArc(container, dots, materials, glow, capitalDot)
        }
    }
}

/** Per-arc animation state, advanced every frame by [RingAnimationSystem]. */
internal class ArcAnimationComponent : Component() {
    var dots: List<Entity> = emptyList()
    var visible = false
    private var count = 0
    private var drawSeconds = 0f
    private var fade = 0f
    private var onShown: (Int) -> Unit = {}

    /** Starts drawing [dotCount] dots in after [delay] seconds; [onShown] hears how many are up as they come. */
    fun start(dotCount: Int, delay: Float = 0f, onShown: (Int) -> Unit) {
        count = dotCount
        drawSeconds = -delay
        fade = 1f
        visible = true
        this.onShown = onShown
    }

    /** Draw in: switch dots on from start to end. Hide: fade the container, then switch it off. */
    fun step(container: Entity, dt: Float) {
        if (visible) {
            if (drawSeconds >= ARC_DRAW_SECONDS) return
            drawSeconds += dt
            if (drawSeconds < 0f) return
            val shown = (count * (drawSeconds / ARC_DRAW_SECONDS).coerceAtMost(1f)).toInt()
            for (i in 0 until shown) if (!dots[i].enabled) dots[i].enabled = true
            onShown(shown)
            return
        }
        if (fade == 0f) return
        fade = (fade - dt / ARC_FADE_SECONDS).coerceAtLeast(0f)
        container.components[OpacityControllerComponent::class.java]?.opacity = fade
        if (fade == 0f) container.enabled = false
    }
}

private fun cross(a: Vector3, b: Vector3) =
    Vector3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)

private fun anyPerpendicular(v: Vector3): Vector3 {
    val other = if (kotlin.math.abs(v.x) < 0.9f) Vector3(1f, 0f, 0f) else Vector3(0f, 1f, 0f)
    return cross(v, other).normalize()
}

private fun easeOutCubic(t: Float): Float {
    val u = 1f - t
    return 1f - u * u * u
}

/**
 * The unit direction of [lat]/[lon] in the globe's frame — the inverse of the tap's `latLonOf`:
 * north pole on +Z, longitude 0 on +X, 90°E on +Y.
 */
/** The point at [lat]/[lon], [radius] from the centre, in the globe's own frame and units. */
internal fun globeSurfacePoint(lat: Double, lon: Double, radius: Float): Vector3 {
    val d = directionOf(lat, lon)
    return Vector3(d.x * radius, d.y * radius, d.z * radius)
}

private fun directionOf(lat: Double, lon: Double): Vector3 {
    val la = Math.toRadians(lat)
    val lo = Math.toRadians(lon)
    return Vector3((cos(la) * cos(lo)).toFloat(), (cos(la) * sin(lo)).toFloat(), sin(la).toFloat())
}

/** The shortest rotation that turns unit vector [from] onto unit vector [to]. */
internal fun rotationFromTo(from: Vector3, to: Vector3): Quat {
    val dot = (from.x * to.x + from.y * to.y + from.z * to.z).coerceIn(-1f, 1f)
    if (dot > 0.9999f) return Quat.identity()
    // Opposite vectors: any axis perpendicular to `from` works.
    if (dot < -0.9999f) return Quat(Vector3(1f, 0f, 0f), Math.PI.toFloat())
    val axis =
        Vector3(
            from.y * to.z - from.z * to.y,
            from.z * to.x - from.x * to.z,
            from.x * to.y - from.y * to.x,
        )
    val len = sqrt(axis.x * axis.x + axis.y * axis.y + axis.z * axis.z)
    return Quat(Vector3(axis.x / len, axis.y / len, axis.z / len), acos(dot))
}
