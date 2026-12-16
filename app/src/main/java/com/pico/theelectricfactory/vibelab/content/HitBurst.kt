package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * The burst when a hit's pin strikes the globe: a flash of light round it and sparks thrown up and
 * out, falling back as they die, in the pin's colour. All lengths are in the globe's own units
 * (its radius is 0.5), so the burst spins and zooms with it.
 */

private const val BURST_SECONDS = 1.1f

/** The flash: how wide it gets, how long it lasts, how far over the surface it lies (clear of the clouds). */
private const val FLASH_SIZE = 0.26f
private const val FLASH_SECONDS = 0.4f
private const val FLASH_RADIUS = 0.522f

/** How far up the pin the sparks come from. */
private const val SPARK_ORIGIN_HEIGHT = 0.025f
private const val SPARK_MIN_REACH = 0.08f
private const val SPARK_MAX_REACH = 0.21f
/** How far the sparks are thrown from straight up. */
private const val SPARK_MIN_TILT_DEGREES = 15.0
private const val SPARK_MAX_TILT_DEGREES = 80.0
private const val SPARK_FALL = 0.05f
private const val SPARK_WIDTH = 0.02f
/** A spark's streak: the stretch of its path it covered over this share of the burst, at least [SPARK_WIDTH] long. */
private const val SPARK_TRAIL = 0.13f

/** The burst's colours, in the atlas's order, each with how many sparks it throws: the harder the capital, the more. */
private val BURST_COLORS: List<Pair<Color, Int>> =
    listOf(
        Difficulty.Easy.color() to 16,
        Difficulty.Medium.color() to 22,
        Difficulty.Hard.color() to 30,
        COLLECTION_GOLD_COLOR to 30,
    )
private const val BURST_SPOT_PIXELS = 64

/** Bounds of the burst's mesh, in the globe's frame: fixed, as it is remade every frame. */
private val BURST_BOUNDS = BoundingBox(Vector3(-0.75f), Vector3(0.75f))

/**
 * One soft spot of light per burst colour, side by side: white-hot at its centre, the colour around
 * it. Opaque, for additive blending (see Glow.kt). Build it off the main thread.
 */
internal fun hitBurstAtlas(): Bitmap {
    val n = BURST_SPOT_PIXELS
    val width = n * BURST_COLORS.size
    val pixels = IntArray(width * n)
    BURST_COLORS.forEachIndexed { i, (color, _) ->
        for (y in 0 until n) {
            val v = (y + 0.5f) / n * 2f - 1f
            for (x in 0 until n) {
                val u = (x + 0.5f) / n * 2f - 1f
                val r2 = u * u + v * v
                val edge = 1f - smoothstep((sqrt(r2) - 0.75f) / 0.25f)
                val glow = exp(-r2 / 0.2f) * edge
                val core = exp(-r2 / 0.03f) * edge
                fun channel(c: Float) = ((c * glow + core * 0.8f).coerceIn(0f, 1f) * 255).toInt()
                pixels[y * width + i * n + x] =
                    (0xFF shl 24) or (channel(color.red) shl 16) or (channel(color.green) shl 8) or channel(color.blue)
            }
        }
    }
    return Bitmap.createBitmap(pixels, width, n, Bitmap.Config.ARGB_8888)
}

/**
 * The burst, under the globe. One mesh for the flash and every spark, so it takes a single slot of
 * the panels' sorting (RenderOrder.kt); off except while it plays. One at a time: a new one
 * replaces the last. Main thread.
 */
internal class HitBurst private constructor(private val entity: Entity, private val material: UnlitMaterial) {
    private class Spark(val sideways: Vector3, val up: Float, val reach: Float, val life: Float)

    private var origin = Vector3(0f, 0f, 0f)
    private var normal = Vector3.UP
    private var sparks: List<Spark> = emptyList()
    private var u0 = 0f
    private var u1 = 1f

    /** Bursts at [point] on the surface, in [color] (one of the pins'). */
    fun play(point: Vector3, color: Color) {
        val index = BURST_COLORS.indexOfFirst { it.first == color }.coerceAtLeast(0)
        val inset = 0.5f / (BURST_SPOT_PIXELS * BURST_COLORS.size) // Keeps neighbouring spots from bleeding in.
        u0 = index / BURST_COLORS.size.toFloat() + inset
        u1 = (index + 1) / BURST_COLORS.size.toFloat() - inset
        normal = point.normalize()
        origin = point + normal * SPARK_ORIGIN_HEIGHT
        val e1 = perpendicular(normal)
        val e2 = cross(normal, e1)
        val count = BURST_COLORS[index].second
        sparks =
            List(count) { i ->
                // Spread evenly round, then jittered: random alone leaves bald sides.
                val heading = (i + Random.nextFloat()) / count * 2f * PI.toFloat()
                val tilt = Math.toRadians(Random.nextDouble(SPARK_MIN_TILT_DEGREES, SPARK_MAX_TILT_DEGREES)).toFloat()
                Spark(
                    sideways = (e1 * cos(heading) + e2 * sin(heading)) * sin(tilt),
                    up = cos(tilt),
                    reach = SPARK_MIN_REACH + Random.nextFloat() * (SPARK_MAX_REACH - SPARK_MIN_REACH),
                    life = 0.6f + Random.nextFloat() * 0.4f,
                )
            }
        entity.components.set(HitBurstComponent().also { it.burst = this })
        draw(0f)
    }

    /** Draws the burst [seconds] in. Returns false once it is over. */
    fun draw(seconds: Float): Boolean {
        if (seconds >= BURST_SECONDS) {
            entity.enabled = false
            return false
        }
        val mesh = QuadMesh(u0, u1)
        val flash = seconds / FLASH_SECONDS
        if (flash < 1f) {
            // Opens at once, then closes: additive light has no other way to fade within one mesh.
            val half = FLASH_SIZE / 2f * (if (flash < 0.2f) 0.4f + 3f * flash else 1f - smoothstep((flash - 0.2f) / 0.8f))
            val e1 = perpendicular(normal)
            mesh.quad(normal * FLASH_RADIUS, e1 * half, cross(normal, e1) * half, normal)
        }
        val t = seconds / BURST_SECONDS
        for (spark in sparks) {
            val age = t / spark.life
            if (age >= 1f) continue
            val head = spark.at(age)
            val tail = spark.at((age - SPARK_TRAIL).coerceAtLeast(0f))
            val width = SPARK_WIDTH * (1f - age * age * age)
            val path = head - tail
            val length = path.length()
            val along = if (length > 1e-5f) path * (1f / length) else normal
            val halfAlong = along * (maxOf(length, width) / 2f + width / 2f)
            val middle = (head + tail) * 0.5f
            // Two squares crossed along the path: seen from any side without having to face the head.
            val a = perpendicular(along)
            val b = cross(along, a)
            mesh.quad(middle, halfAlong, a * (width / 2f), b)
            mesh.quad(middle, halfAlong, b * (width / 2f), a)
        }
        if (mesh.isEmpty()) {
            entity.enabled = false
            return false
        }
        val light = 1f - smoothstep((t - 0.7f) / 0.3f)
        material.setBaseColor(Color4(light, light, light, 1f))
        val replaced =
            entity.components[ModelComponent::class.java]?.mesh?.replaceWithMeshModel(mesh.build(), BURST_BOUNDS)
        if (replaced != true) Log.w(TAG, "burst mesh not replaced")
        entity.enabled = replaced == true
        return entity.enabled
    }

    private fun Spark.at(age: Float): Vector3 {
        val u = 1f - age
        val out = reach * (1f - u * u * u)
        return origin + sideways * out + normal * (up * out - SPARK_FALL * age * age)
    }

    companion object {
        private const val TAG = "HitBurst"

        /** Builds it under [globe]; throws (logged by the caller) if its resources fail. */
        fun create(globe: Entity, atlas: TextureResource): HitBurst {
            val material =
                UnlitMaterial.create(BlendingMode.ADD).apply {
                    setBaseColorTexture(atlas)
                    setDepthWrite(false)
                    setCullingMode(MaterialCullingMode.NONE)
                    setApplyToneMapping(false)
                }
            // Tiny, but not empty: the runtime refuses a mesh with an empty bounding box.
            val placeholder =
                QuadMesh(0f, 1f).apply {
                    quad(Vector3(0f, 0f, 0f), Vector3(1e-4f, 0f, 0f), Vector3(0f, 0f, 1e-4f), Vector3.UP)
                }
            val entity =
                Entity().apply {
                    components.set(
                        ModelComponent(
                            MeshResource.createWithMeshModel(placeholder.build(), BURST_BOUNDS, "HitBurst"),
                            material,
                        )
                    )
                    sortBeforePanels(MARKERS_SORT_BIAS)
                    enabled = false
                    globe.addChild(this)
                }
            return HitBurst(entity, material)
        }
    }
}

/** A mesh made of squares, every one showing the same [u0]–[u1] slice of the atlas. */
private class QuadMesh(private val u0: Float, private val u1: Float) {
    private val positions = ArrayList<Vector3>()
    private val uvs = ArrayList<Vector2>()
    private val normals = ArrayList<Vector3>()
    private val indices = ArrayList<Int>()

    fun isEmpty() = positions.isEmpty()

    /** A square round [center], reaching [x] and [y] to either side. */
    fun quad(center: Vector3, x: Vector3, y: Vector3, normal: Vector3) {
        val base = positions.size
        positions += center - x - y
        positions += center + x - y
        positions += center + x + y
        positions += center - x + y
        uvs += listOf(Vector2(u0, 0f), Vector2(u1, 0f), Vector2(u1, 1f), Vector2(u0, 1f))
        repeat(4) { normals += normal }
        indices += listOf(base, base + 1, base + 2, base, base + 2, base + 3)
    }

    fun build() = MeshModel(positions = positions, triangleIndices = indices, normals = normals, uv0 = uvs)
}

private fun cross(a: Vector3, b: Vector3) =
    Vector3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x)

private fun perpendicular(v: Vector3): Vector3 =
    cross(v, if (abs(v.x) < 0.9f) Vector3(1f, 0f, 0f) else Vector3(0f, 1f, 0f)).normalize()

/** On the burst's entity while it plays; [HitBurstSystem] takes it off at the end. */
internal class HitBurstComponent : Component() {
    var burst: HitBurst? = null
    var seconds = 0f

    override fun clone(): Component =
        HitBurstComponent().also {
            it.burst = burst
            it.seconds = seconds
        }
}

/** Plays the burst, frame by frame. Register it while the globe is on screen, unregister when it goes. */
internal class HitBurstSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val playing = context.scene.queryEntity(EntityQueryCondition.hasComponent(HitBurstComponent::class.java))
        for (entity in playing) {
            val state = entity.components[HitBurstComponent::class.java] ?: continue
            state.seconds += context.deltaTime
            if (state.burst?.draw(state.seconds) != true) entity.components.remove(HitBurstComponent::class.java)
        }
    }
}
