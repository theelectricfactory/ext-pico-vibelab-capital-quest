package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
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
 * The confetti at the end of a game worth celebrating: it bursts out from behind the globe, every
 * way at once, and tumbles down round it. In every colour for a game won, cyan for a new best score,
 * all gold for a complete collection. Lengths are in globe radii, from the globe's centre, in the UI
 * rig's axes (+Z towards the player), so it fits the globe at any zoom.
 */

private val CONFETTI_PINK = Color(0xFFFF6FB5)
private val CONFETTI_VIOLET = Color(0xFF9B7BFF)
private val CONFETTI_CYAN = Color(0xFF2CC4DC)

/** Which confetti to throw. */
internal enum class ConfettiStyle(val colors: List<Color>, val pieces: Int, val volleys: Int) {
    /** Every capital played. */
    Win(
        listOf(
            ACCENT_BLUE,
            ACCENT_TURQUOISE,
            DIFFICULTY_EASY_COLOR,
            DIFFICULTY_MEDIUM_COLOR,
            DIFFICULTY_HARD_COLOR,
            CONFETTI_PINK,
            CONFETTI_VIOLET,
        ),
        pieces = 240,
        volleys = 2,
    ),
    /** A new best score, the game lost: the 3D title's cyan, from deep to pale. */
    Record(
        listOf(CONFETTI_CYAN, lerp(CONFETTI_CYAN, Color.Black, 0.3f), lerp(CONFETTI_CYAN, Color.White, 0.55f)),
        pieces = 160,
        volleys = 1,
    ),
    /** A complete collection. */
    Gold(
        listOf(COLLECTION_GOLD_COLOR, DIFFICULTY_MEDIUM_COLOR, lerp(COLLECTION_GOLD_COLOR, Color.White, 0.55f)),
        pieces = 240,
        volleys = 2,
    ),
}

/** Where the pieces start, out of sight: this far from the line through the globe's centre, and behind it. */
private const val BURST_RING = 0.7f
private const val BURST_Z = -0.6f

/** A volley's pieces leave over this long; the next volley follows this much later. */
private const val THROW_SECONDS = 0.35f
private const val VOLLEY_GAP_SECONDS = 0.9f

/** How far the burst carries a piece outwards, and how much higher than that it ends. */
private const val MIN_REACH = 0.5f
private const val MAX_REACH = 1.8f
private const val MIN_LIFT = 0.4f
private const val MAX_LIFT = 1.2f
/** How far it comes forward on the way: from still behind the globe to well in front of its centre. */
private const val MIN_FORWARD = 0f
private const val MAX_FORWARD = 1.4f
/** How quickly the air stops a piece, and how fast it then falls. */
private const val AIR_DRAG = 2.4f
private const val FALL_SPEED = 0.5f
private const val SWAY = 0.07f

/** Pieces slide over the globe rather than through it, and stay behind the panels in front of it. */
private const val CLEAR_OF_GLOBE = 1.06f
private const val MAX_FRONT = 1.1f

private const val PIECE_HALF_LENGTH = 0.04f
private const val PIECE_HALF_WIDTH = 0.025f
private const val PIECE_MIN_LIFE = 3.8f
private const val PIECE_MAX_LIFE = 5.5f
/** The last stretch of a piece's life, in which it shrinks away. */
private const val PIECE_SHRINK_SECONDS = 0.5f
/** How long the confetti takes to go when it is cut short. */
private const val STOP_SECONDS = 0.3f

/** Towards the light, for the shading of a piece as it turns: from above, on the player's side. */
private val LIGHT = Vector3(0f, 0.5f, 0.85f).normalize()
private const val SHADES = 5
private const val DARKEST_SHADE = 0.5f
private const val SWATCH_PIXELS = 4

/** Lazy: the styles read this file's colours, so neither may need the other while it is being set up. */
private val CONFETTI_COLORS: List<Color> by lazy { ConfettiStyle.entries.flatMap { it.colors }.distinct() }

/** Fixed, as the mesh is remade every frame. */
private val CONFETTI_BOUNDS = BoundingBox(Vector3(-4f), Vector3(4f))

/** Every colour in every shade, dark to light, as flat swatches side by side. */
internal fun confettiAtlas(): Bitmap {
    val swatches = CONFETTI_COLORS.flatMap { color ->
        List(SHADES) { i -> lerp(Color.Black, color, DARKEST_SHADE + (1f - DARKEST_SHADE) * i / (SHADES - 1)).toArgb() }
    }
    val width = swatches.size * SWATCH_PIXELS
    val pixels = IntArray(width * SWATCH_PIXELS) { swatches[it % width / SWATCH_PIXELS] }
    return Bitmap.createBitmap(pixels, width, SWATCH_PIXELS, Bitmap.Config.ARGB_8888)
}

/**
 * The confetti, under the UI rig. One opaque mesh for every piece, so one draw, and nothing to sort
 * with the panels; off except while it falls. Main thread.
 */
internal class Confetti private constructor(private val entity: Entity) {
    private class Piece(
        val color: Int,
        val outX: Float,
        val outY: Float,
        val start: Float,
        val life: Float,
        val reach: Float,
        val lift: Float,
        val forward: Float,
        val phase: Float,
        val turn: Float,
        val tumble: Float,
        val lean: Float,
    )

    private var pieces: List<Piece> = emptyList()
    private var seconds = 0f
    private var stoppedAt = Float.NaN
    private var radius: () -> Float = { 0f }

    /** Throws [style]'s confetti round a globe of [globeRadius] meters, read every frame (the player may pinch it). */
    fun play(style: ConfettiStyle, globeRadius: () -> Float) {
        val colors = style.colors.map(CONFETTI_COLORS::indexOf)
        radius = globeRadius
        seconds = 0f
        stoppedAt = Float.NaN
        pieces =
            List(style.pieces) { i ->
                // Spread evenly round, then jittered: random alone leaves bald sides.
                val heading = (i + Random.nextFloat()) / style.pieces * 2f * PI.toFloat()
                Piece(
                    color = colors.random(),
                    outX = cos(heading),
                    outY = sin(heading),
                    start = i % style.volleys * VOLLEY_GAP_SECONDS + Random.nextFloat() * THROW_SECONDS,
                    life = between(PIECE_MIN_LIFE, PIECE_MAX_LIFE),
                    reach = between(MIN_REACH, MAX_REACH),
                    lift = between(MIN_LIFT, MAX_LIFT),
                    forward = between(MIN_FORWARD, MAX_FORWARD),
                    phase = between(0f, 2f * PI.toFloat()),
                    turn = between(-2f, 2f),
                    tumble = between(5f, 11f) * if (Random.nextBoolean()) 1f else -1f,
                    lean = between(-0.6f, 0.6f),
                )
            }
        entity.components.set(ConfettiComponent().also { it.confetti = this })
    }

    /** Cuts it short: what is still in the air shrinks away. */
    fun stop() {
        if (stoppedAt.isNaN()) stoppedAt = seconds
    }

    /** Moves it on by [deltaSeconds]. Returns false once it is over. */
    fun advance(deltaSeconds: Float): Boolean {
        seconds += deltaSeconds
        val left = if (stoppedAt.isNaN()) 1f else 1f - (seconds - stoppedAt) / STOP_SECONDS
        if (left <= 0f || pieces.all { seconds >= it.start + it.life }) return end()
        val mesh = PieceMesh()
        for (piece in pieces) {
            val age = seconds - piece.start
            if (age > 0f && age < piece.life) {
                mesh.add(piece, age, left * ((piece.life - age) / PIECE_SHRINK_SECONDS).coerceAtMost(1f))
            }
        }
        if (mesh.isEmpty()) return true // The first volley has not left yet.
        val replaced =
            entity.components[ModelComponent::class.java]?.mesh?.replaceWithMeshModel(mesh.build(), CONFETTI_BOUNDS)
        if (replaced != true) {
            Log.w(TAG, "confetti mesh not replaced")
            return end()
        }
        entity.components[TransformComponent::class.java]?.scaleVector = Vector3(radius())
        entity.enabled = true
        return true
    }

    private fun end(): Boolean {
        entity.enabled = false
        pieces = emptyList()
        return false
    }

    private fun Piece.at(age: Float): Vector3 {
        val slowed = 1f - exp(-AIR_DRAG * age) // How much of its throw the air has used up, 0–1.
        val out = BURST_RING + reach * slowed
        var x = outX * out + SWAY * slowed * sin(phase + age * 2.6f)
        var y = outY * out + (lift + FALL_SPEED / AIR_DRAG) * slowed - FALL_SPEED * age
        var z = BURST_Z + forward * slowed + SWAY * slowed * cos(phase + age * 2.1f)
        val distance = sqrt(x * x + y * y + z * z)
        if (distance < CLEAR_OF_GLOBE && distance > 1e-3f) {
            val push = CLEAR_OF_GLOBE / distance
            x *= push
            y *= push
            z *= push
        }
        return Vector3(x, y, z.coerceAtMost(MAX_FRONT))
    }

    private inner class PieceMesh {
        private val positions = ArrayList<Vector3>(pieces.size * 4)
        private val uvs = ArrayList<Vector2>(pieces.size * 4)
        private val normals = ArrayList<Vector3>(pieces.size * 4)
        private val indices = ArrayList<Int>(pieces.size * 6)

        fun isEmpty() = positions.isEmpty()

        fun add(piece: Piece, age: Float, size: Float) {
            val center = piece.at(age)
            // It tumbles about its long side, which itself turns slowly about the vertical.
            val heading = piece.phase + piece.turn * age
            val spin = piece.phase * 3f + piece.tumble * age
            val along = Vector3(cos(heading) * cos(piece.lean), sin(piece.lean), sin(heading) * cos(piece.lean))
            val flat = Vector3(-sin(heading), 0f, cos(heading))
            val down = Vector3(sin(piece.lean) * cos(heading), -cos(piece.lean), sin(piece.lean) * sin(heading))
            val across = flat * cos(spin) + down * sin(spin)
            val normal = down * cos(spin) - flat * sin(spin)
            val facing = abs(normal.x * LIGHT.x + normal.y * LIGHT.y + normal.z * LIGHT.z)
            val shade = (facing * SHADES).toInt().coerceAtMost(SHADES - 1)
            val swatch = Vector2((piece.color * SHADES + shade + 0.5f) / (CONFETTI_COLORS.size * SHADES), 0.5f)
            val a = along * (PIECE_HALF_LENGTH * size)
            val b = across * (PIECE_HALF_WIDTH * size)
            val base = positions.size
            positions += center - a - b
            positions += center + a - b
            positions += center + a + b
            positions += center - a + b
            repeat(4) {
                uvs += swatch
                normals += normal
            }
            intArrayOf(0, 1, 2, 0, 2, 3).forEach { indices += base + it }
        }

        fun build() = MeshModel(positions = positions, triangleIndices = indices, normals = normals, uv0 = uvs)
    }

    companion object {
        private const val TAG = "Confetti"

        private fun between(from: Float, to: Float) = from + Random.nextFloat() * (to - from)

        /** Builds it under [rig], round [center]; throws (logged by the caller) if its resources fail. */
        fun create(rig: Entity, center: Vector3, atlas: TextureResource): Confetti {
            val material =
                UnlitMaterial.create(BlendingMode.OPAQUE).apply {
                    setBaseColorTexture(atlas)
                    setCullingMode(MaterialCullingMode.NONE)
                    setApplyToneMapping(false)
                }
            // Tiny, but not empty: the runtime refuses a mesh with an empty bounding box.
            val placeholder =
                MeshModel(
                    positions = listOf(Vector3(0f, 0f, 0f), Vector3(1e-4f, 0f, 0f), Vector3(0f, 1e-4f, 0f)),
                    triangleIndices = listOf(0, 1, 2),
                    normals = List(3) { Vector3(0f, 0f, 1f) },
                    uv0 = List(3) { Vector2(0f, 0f) },
                )
            val entity =
                Entity().apply {
                    components.set(
                        ModelComponent(
                            MeshResource.createWithMeshModel(placeholder, CONFETTI_BOUNDS, "Confetti"),
                            material,
                        )
                    )
                    components[TransformComponent::class.java]?.setPosition(center)
                    enabled = false
                    rig.addChild(this)
                }
            return Confetti(entity)
        }
    }
}

/** On the confetti's entity while it falls; [ConfettiSystem] takes it off at the end. */
internal class ConfettiComponent : Component() {
    var confetti: Confetti? = null

    override fun clone(): Component = ConfettiComponent().also { it.confetti = confetti }
}

/** Moves the confetti, frame by frame. Register it while the game is on screen, unregister when it goes. */
internal class ConfettiSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val falling = context.scene.queryEntity(EntityQueryCondition.hasComponent(ConfettiComponent::class.java))
        for (entity in falling) {
            val confetti = entity.components[ConfettiComponent::class.java]?.confetti
            if (confetti?.advance(context.deltaTime) != true) entity.components.remove(ConfettiComponent::class.java)
        }
    }
}
