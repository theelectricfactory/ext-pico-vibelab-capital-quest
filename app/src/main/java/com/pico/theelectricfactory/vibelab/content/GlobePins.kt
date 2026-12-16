package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Globe radius in the globe's own units — the pins' points sit on the surface. */
private const val PIN_SURFACE_RADIUS = 0.5f

/**
 * The pin's size, in the globe's units (the Globe node is itself scaled by 0.7). At 1 the pin is
 * ~2 cm tall there, about as high as the cloud layer; this lifts the head clearly above it.
 */
private const val PIN_SCALE = 1.6f

private const val PIN_DROP_SECONDS = 0.45f
/** When, in the drop, the pin strikes and its burst goes off ([HitBurst]): as it nears full size. */
private const val PIN_STRIKE_SECONDS = 0.12f

/** How far a pin is tipped from straight up (the model stands straight): at least, at most. */
private const val PIN_MIN_TILT_DEGREES = 5.0
private const val PIN_MAX_TILT_DEGREES = 30.0

/*
 * The pin's shape, at scale 1, point at the origin, standing up +Y: a map pushpin, in few
 * triangles — on the globe a pin is a few pixels tall, and up to 230 of them are drawn.
 *
 * The head is a solid of revolution of this profile, bottom to top, as (height, radius): a wide
 * dome-shaped base with a rounded rim, a narrow grip, a small cap.
 */
private val HEAD_PROFILE =
    listOf(
        0.01040f to 0f, // the base's underside
        0.01040f to 0.00420f,
        0.01049f to 0.00475f, // its rim, rounded
        0.01075f to 0.00501f,
        0.01110f to 0.00510f,
        0.01216f to 0.00503f, // the dome
        0.01304f to 0.00482f,
        0.01381f to 0.00447f,
        0.01446f to 0.00400f,
        0.01496f to 0.00342f,
        0.01526f to 0.00286f,
        0.01541f to 0.00236f,
        0.01548f to 0.00189f,
        0.01570f to 0.00172f, // into the grip
        0.01595f to 0.00150f,
        0.02040f to 0.00150f,
        0.02070f to 0.00180f, // the cap
        0.02080f to 0.00300f,
        0.02200f to 0.00290f,
        0.02200f to 0f,
    )
/**
 * Steps round the head: the wide parts (the base and the cap), whose outline the eye follows, get
 * many; the thin grip few — it is barely wider than a line, and the triangles add up over 230 pins.
 */
private const val HEAD_SIDES_WIDE = 24
private const val HEAD_SIDES_THIN = 8
/** A profile segment reaching this radius or more is a wide one. */
private const val HEAD_WIDE_RADIUS = 0.0022f
/** Profile turns sharper than this are hard edges; gentler ones are shaded smooth. */
private const val HEAD_SMOOTH_DEGREES = 40.0
private const val NEEDLE_RADIUS = 0.00075f
private const val NEEDLE_TOP_Y = 0.0112f // just inside the head
private const val NEEDLE_SIDES = 6

private const val HEAD_ROUGHNESS = 0.35f
private val NEEDLE_COLOR = Color4(0.78f, 0.78f, 0.8f, 1f)
private const val NEEDLE_METALLIC = 0.8f
private const val NEEDLE_ROUGHNESS = 0.3f

/** Bounds of a batch, in the globe's frame: every pin stands within this of its centre. */
private val BATCH_BOUNDS = BoundingBox(Vector3(-0.6f), Vector3(0.6f))

/**
 * Pins on the globe, on the capitals' real coordinates, in their difficulty's colour. Pins are
 * children of the globe, so they spin and zoom with it. Must be used on the main thread.
 *
 * - **Classic**: one on every capital hit this game; a new game (a new deck) clears them.
 * - **Collector**: one on every capital in the player's collection, gold ones in
 *   [COLLECTION_GOLD_COLOR] — up to every capital in [cities].
 *
 * **Cheap however many there are.** The pin is a low-poly mesh made here (~400 triangles), and
 * every pin that has landed is merged into one mesh per colour for the heads, plus one for all the
 * needles: five draws at most for the whole globe, rebuilt when a pin is added or removed. Only a
 * pin still landing is an entity of its own, so it can grow in ([PinDropSystem]); once landed it
 * joins its batch.
 *
 * A pin lands as soon as the hit is scored — right after the tap's flash ([RESULT_FLASH_SECONDS])
 * — while the result is on screen, so the player sees at once where the capital really is. Pins
 * already there when a game starts (a collection, a saved game) appear with the globe, unanimated.
 */
internal class GlobePins(
    private val globe: Entity,
    cities: List<City>,
    /** The light and sparks as a hit's pin strikes the globe; null when it could not be made. */
    private val burst: HitBurst? = null,
) {
    /** A pin's place on the globe: where its point is and how it stands. */
    private class Pin(val color: Color, val position: Vector3, val rotation: Quat)

    private val citiesById = cities.associateBy { it.id }
    /** Landed pins, by city id: a capital never holds two pins. */
    private val pins = linkedMapOf<String, Pin>()
    /** Pins still landing, by city id, each its own entity until it joins its batch. */
    private val landing = mutableMapOf<String, Entity>()
    private var mode: GameMode? = null
    private var deck: List<City>? = null

    private val headMaterials = mutableMapOf<Color, Material>()
    private val needleMaterial: Material =
        PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColor(NEEDLE_COLOR)
            setMetallic(NEEDLE_METALLIC)
            setRoughness(NEEDLE_ROUGHNESS)
            toGlobal()
        }
    /** The merged heads of each colour, and all the needles: made the first time they have a pin. */
    private val headBatches = mutableMapOf<Color, Entity>()
    private var needleBatch: Entity? = null
    /**
     * One pin's meshes, shared by every pin while it lands. They, and the materials, are made global
     * (`toGlobal`): otherwise destroying the first pin to land closes them, and no later pin can be
     * made. [close] releases them.
     */
    private val singleHead =
        lazy { MeshResource.createWithMeshModel(headModel(listOf(IDENTITY), 1f), BATCH_BOUNDS, "PinHead").apply { toGlobal() } }
    private val singleNeedle =
        lazy { MeshResource.createWithMeshModel(needleModel(listOf(IDENTITY), 1f), BATCH_BOUNDS, "PinNeedle").apply { toGlobal() } }

    /**
     * Brings the pins in line with [game]: clears them when the mode changes or a new classic game
     * has been dealt, and lands the current round's pin as soon as its result is a hit. Safe to
     * call any number of times.
     */
    fun sync(game: GameState?) {
        if (game == null) return
        if (game.mode != mode) {
            clear()
            mode = game.mode
            deck = null
        }
        val result = game.stage as? Stage.Result
        val roundHit = if (result?.hit == true) game.city.id else null
        val changed = mutableSetOf<Color>()
        val collection = game.collection
        if (collection != null) {
            // Collector: exactly the collection — a new collection empties the globe.
            for (id in pins.keys.filter { it !in collection.found }) pins.remove(id)?.let { changed += it.color }
            landing.keys.filter { it !in collection.found }.forEach { landing.remove(it)?.destroy() }
            for ((id, gold) in collection.found) {
                if (id in pins || id in landing) continue
                val city = citiesById[id] ?: continue
                val color = if (gold) COLLECTION_GOLD_COLOR else city.difficulty.color()
                if (id == roundHit) drop(city, color) else changed += place(city, color)
            }
        } else {
            if (game.deck !== deck) {
                clear()
                deck = game.deck
                // A saved game picked up again: the pins of what it had hit already.
                for (id in game.hitIds) {
                    if (id == roundHit) continue
                    val city = citiesById[id] ?: continue
                    changed += place(city, city.difficulty.color())
                }
            }
            if (roundHit != null && roundHit !in pins && roundHit !in landing) {
                drop(game.city, game.city.difficulty.color())
            }
        }
        if (changed.isNotEmpty()) rebuild(changed)
    }

    /** Records a landed pin on [city]; the caller rebuilds its batch. Returns its colour. */
    private fun place(city: City, color: Color): Color {
        val direction = globeSurfacePoint(city.lat, city.lon, 1f)
        pins[city.id] =
            Pin(color, globeSurfacePoint(city.lat, city.lon, PIN_SURFACE_RADIUS), rotationFromTo(Vector3.UP, direction) * randomLean())
        return color
    }

    /** A pin on [city] that grows in after the tap's flash, then joins its batch. */
    private fun drop(city: City, color: Color) {
        place(city, color)
        val pin = pins.getValue(city.id)
        val entity =
            runCatching {
                    Entity().apply {
                        addChild(Entity().apply { components.set(ModelComponent(singleHead.value, headMaterial(color))) })
                        addChild(Entity().apply { components.set(ModelComponent(singleNeedle.value, needleMaterial)) })
                    }
                }
                .onFailure { Log.w(TAG, "landing pin unavailable, placed without its drop", it) }
                .getOrNull()
        if (entity == null) {
            rebuild(setOf(color))
            return
        }
        pins.remove(city.id) // Back once it has landed.
        entity.components[TransformComponent::class.java]?.apply {
            setPosition(pin.position)
            quaternion = pin.rotation
            scaleVector = Vector3(0f, 0f, 0f) // Unseen until it lands.
        }
        entity.components.set(
            PinDropComponent().also {
                it.seconds = -RESULT_FLASH_SECONDS
                it.onStrike = { burst?.play(pin.position, color) }
                it.onLanded = { landed(city.id, pin, entity) }
            }
        )
        globe.addChild(entity)
        landing[city.id] = entity
    }

    private fun landed(id: String, pin: Pin, entity: Entity) {
        if (landing[id] !== entity) return // Cleared while it was landing.
        landing.remove(id)
        pins[id] = pin
        rebuild(setOf(pin.color))
        entity.destroy()
    }

    private fun headMaterial(color: Color): Material =
        headMaterials.getOrPut(color) {
            PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
                setBaseColor(Color4(color.red, color.green, color.blue, 1f)) // Color4 is gamma (sRGB), like Compose.
                setRoughness(HEAD_ROUGHNESS)
                setMetallic(0f)
                toGlobal()
            }
        }

    /** Remakes the head batches of [colors], and the needles, from the landed pins. */
    private fun rebuild(colors: Set<Color>) {
        runCatching {
                for (color in colors) {
                    val placed = pins.values.filter { it.color == color }.map { it.position to it.rotation }
                    batch(headBatches[color], placed, headMaterial(color), "PinHeads") { headModel(it, PIN_SCALE) }
                        ?.let { headBatches[color] = it }
                }
                needleBatch = batch(needleBatch, pins.values.map { it.position to it.rotation }, needleMaterial, "PinNeedles") {
                    needleModel(it, PIN_SCALE)
                }
            }
            .onFailure { Log.w(TAG, "pin batch not rebuilt", it) }
    }

    /** [existing], or a new entity, now showing [model] of [placed]; hidden when there are none. */
    private fun batch(
        existing: Entity?,
        placed: List<Pair<Vector3, Quat>>,
        material: Material,
        name: String,
        model: (List<Pair<Vector3, Quat>>) -> MeshModel,
    ): Entity? {
        if (placed.isEmpty()) {
            existing?.enabled = false
            return existing
        }
        val mesh = model(placed)
        val entity =
            existing?.also { e ->
                val replaced = e.components[ModelComponent::class.java]?.mesh?.replaceWithMeshModel(mesh, BATCH_BOUNDS)
                if (replaced != true) Log.w(TAG, "$name mesh not replaced")
            }
                ?: Entity().apply {
                    components.set(ModelComponent(MeshResource.createWithMeshModel(mesh, BATCH_BOUNDS, name), material))
                    globe.addChild(this)
                }
        entity.enabled = true
        return entity
    }

    private fun clear() {
        landing.values.forEach { it.destroy() }
        landing.clear()
        val colors = pins.values.map { it.color }.toSet()
        pins.clear()
        if (colors.isNotEmpty()) rebuild(colors)
    }

    /** Releases the shared meshes and materials; the pins must not be used after. */
    fun close() {
        listOf(singleHead, singleNeedle).filter { it.isInitialized() }.forEach { it.value.close() }
        headMaterials.values.forEach { it.close() }
        needleMaterial.close()
    }

    private companion object {
        const val TAG = "GlobePins"
        val IDENTITY = Vector3(0f, 0f, 0f) to Quat.identity()
    }
}

/** Places a point of the pin's own shape: scaled to [PIN_SCALE], turned, moved to the pin's point. */
private fun Pair<Vector3, Quat>.apply(p: Vector3, scale: Float): Vector3 {
    val r = second.rotateVector(Vector3(p.x * scale, p.y * scale, p.z * scale))
    return Vector3(first.x + r.x, first.y + r.y, first.z + r.z)
}

/**
 * The heads of every pin in [placed], merged into one mesh, each [scale] times the pin's own size.
 * (The landing pin's own mesh is at scale 1: its entity scales it.)
 */
private fun headModel(placed: List<Pair<Vector3, Quat>>, scale: Float): MeshModel {
    val positions = ArrayList<Vector3>(placed.size * HEAD_SHAPE.positions.size)
    val normals = ArrayList<Vector3>(placed.size * HEAD_SHAPE.positions.size)
    val indices = ArrayList<Int>(placed.size * HEAD_SHAPE.indices.size)
    for (pin in placed) {
        val base = positions.size
        HEAD_SHAPE.positions.forEach { positions += pin.apply(it, scale) }
        HEAD_SHAPE.normals.forEach { normals += pin.second.rotateVector(it) }
        HEAD_SHAPE.indices.forEach { indices += base + it }
    }
    return MeshModel(positions = positions, triangleIndices = indices, normals = normals)
}

private class Shape(val positions: List<Vector3>, val normals: List<Vector3>, val indices: List<Int>)

/**
 * One head, made once: [HEAD_PROFILE] turned round the +Y axis, in [HEAD_SIDES_WIDE] or
 * [HEAD_SIDES_THIN] steps depending on how wide each band is. Each profile
 * segment is a band of its own, so sharp turns (the base's flat bottom, the cap's rim) stay crisp,
 * while each band's normals lean towards its neighbours' where the profile bends gently.
 */
private val HEAD_SHAPE: Shape by lazy {
    // Each segment's outward normal in the profile's plane, as (radial, up).
    val segments = HEAD_PROFILE.zipWithNext()
    val segNormals =
        segments.map { (p0, p1) ->
            val dy = p1.first - p0.first
            val dr = p1.second - p0.second
            val len = kotlin.math.sqrt(dy * dy + dr * dr)
            dy / len to -dr / len
        }
    val smooth = cos(Math.toRadians(HEAD_SMOOTH_DEGREES)).toFloat()
    fun blended(i: Int, j: Int): Pair<Float, Float> {
        val a = segNormals[i]
        val b = segNormals.getOrNull(j) ?: return a
        if (a.first * b.first + a.second * b.second < smooth) return a
        val r = a.first + b.first
        val u = a.second + b.second
        val len = kotlin.math.sqrt(r * r + u * u)
        return r / len to u / len
    }
    val positions = ArrayList<Vector3>()
    val normals = ArrayList<Vector3>()
    val indices = ArrayList<Int>()
    segments.forEachIndexed { i, (p0, p1) ->
        val n0 = blended(i, i - 1)
        val n1 = blended(i, i + 1)
        val base = positions.size
        val sides = if (maxOf(p0.second, p1.second) >= HEAD_WIDE_RADIUS) HEAD_SIDES_WIDE else HEAD_SIDES_THIN
        for (side in 0..sides) {
            val t = 2 * PI * side / sides
            val c = cos(t).toFloat()
            val s = sin(t).toFloat()
            for ((p, n) in listOf(p0 to n0, p1 to n1)) {
                positions += Vector3(p.second * c, p.first, p.second * s)
                normals += Vector3(n.first * c, n.second, n.first * s)
            }
        }
        for (side in 0 until sides) {
            val a = base + side * 2 // This band's lower, then upper, point at each step.
            indices += listOf(a + 1, a + 3, a, a + 3, a + 2, a)
        }
    }
    Shape(positions, normals, indices)
}

/** The needles of every pin in [placed], merged into one mesh: a thin cone each, point down. */
private fun needleModel(placed: List<Pair<Vector3, Quat>>, scale: Float): MeshModel {
    val positions = ArrayList<Vector3>()
    val normals = ArrayList<Vector3>()
    val indices = ArrayList<Int>()
    for (pin in placed) {
        for (side in 0 until NEEDLE_SIDES) {
            // Each side its own triangle with flat-ish normals, so the metal catches the light.
            val t0 = 2 * PI * side / NEEDLE_SIDES
            val t1 = 2 * PI * (side + 1) / NEEDLE_SIDES
            val tm = (t0 + t1) / 2
            val base = positions.size
            positions += pin.apply(Vector3(0f, 0f, 0f), scale)
            positions += pin.apply(Vector3((cos(t0) * NEEDLE_RADIUS).toFloat(), NEEDLE_TOP_Y, (sin(t0) * NEEDLE_RADIUS).toFloat()), scale)
            positions += pin.apply(Vector3((cos(t1) * NEEDLE_RADIUS).toFloat(), NEEDLE_TOP_Y, (sin(t1) * NEEDLE_RADIUS).toFloat()), scale)
            val n = pin.second.rotateVector(Vector3(cos(tm).toFloat(), 0f, sin(tm).toFloat()))
            repeat(3) { normals += n }
            indices += listOf(base, base + 1, base + 2)
        }
    }
    return MeshModel(positions = positions, triangleIndices = indices, normals = normals)
}

/**
 * A random way for a pin to stand, in its own frame: tipped [PIN_MIN_TILT_DEGREES] to
 * [PIN_MAX_TILT_DEGREES] away from straight up, towards any side, then turned any way about its own
 * axis — so each pin points somewhere different.
 */
private fun randomLean(): Quat {
    val heading = Random.nextFloat() * 2f * PI.toFloat()
    val sideways = Vector3(cos(heading), 0f, sin(heading))
    val tilt = Quat(sideways, Math.toRadians(Random.nextDouble(PIN_MIN_TILT_DEGREES, PIN_MAX_TILT_DEGREES)).toFloat())
    val twist = Quat(Vector3.UP, Random.nextFloat() * 2f * PI.toFloat())
    return tilt * twist
}

/**
 * A pin growing in from nothing — [seconds] starts below 0 to wait first; [PinDropSystem] calls
 * [onStrike] once, as it strikes the globe, then [onLanded], and removes it when done.
 */
internal class PinDropComponent : Component() {
    var seconds = 0f
    var onStrike: (() -> Unit)? = null
    var onLanded: (() -> Unit)? = null

    override fun clone(): Component =
        PinDropComponent().also {
            it.seconds = seconds
            it.onStrike = onStrike
            it.onLanded = onLanded
        }
}

/**
 * Lands each new pin, growing it from nothing to [PIN_SCALE] with a slight overshoot, then hands
 * it back ([PinDropComponent.onLanded]) to join its batch. Register it while the globe is on
 * screen, unregister when it goes.
 */
internal class PinDropSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val dropping =
            context.scene.queryEntity(EntityQueryCondition.hasComponent(PinDropComponent::class.java))
        for (pin in dropping) {
            val drop = pin.components[PinDropComponent::class.java] ?: continue
            drop.seconds += context.deltaTime
            if (drop.seconds < 0f) continue // Still waiting for the tap's flash.
            if (drop.seconds >= PIN_STRIKE_SECONDS) {
                drop.onStrike?.invoke()
                drop.onStrike = null
            }
            val t = (drop.seconds / PIN_DROP_SECONDS).coerceAtMost(1f)
            val s = PIN_SCALE * easeOutBack(t)
            pin.components[TransformComponent::class.java]?.scaleVector = Vector3(s, s, s)
            if (t >= 1f) {
                pin.components.remove(PinDropComponent::class.java)
                drop.onLanded?.invoke()
            }
        }
    }
}

/** 0 to 1, going past 1 before settling — further with more [overshoot]. */
internal fun easeOutBack(t: Float, overshoot: Float = 1.70158f): Float {
    val c1 = overshoot
    val c3 = c1 + 1f
    val u = t - 1f
    return 1f + c3 * u * u * u + c1 * u * u
}
