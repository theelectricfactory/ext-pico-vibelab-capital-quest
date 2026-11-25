package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import android.util.Log
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI
import kotlin.math.sin

/** The 3D heart that marks each life still held. Y up, facing +Z, centred near its origin. */
private const val HEART_MODEL = "asset://models/heart.glb"

/** The heart's width as authored, in meters — used only if its bounds cannot be measured. */
private const val HEART_FALLBACK_WIDTH = 0.133f

/** The heart's depth relative to its width as authored — used only if its bounds cannot be measured. */
private const val HEART_FALLBACK_DEPTH_RATIO = 0.52f

/** Gap between the lives bar's surface and the back of a heart, in meters. */
private const val HEART_CLEARANCE = 0.004f

/** Loads the heart model. Must run on the main thread. */
internal suspend fun loadHeart(): Entity = Entity.loadSuspend(HEART_MODEL)

/**
 * The lives as 3D hearts standing in front of the lives bar, one per slot: glossy red while held,
 * dark slate once lost — the empty slots are hearts too, only spent.
 *
 * [row] is an entity placed and turned exactly like the lives bar (same position, same tilt), so
 * a slot is just an offset along its X: [slotsX], in meters from the bar's centre. Each heart is
 * [widthMeters] wide. [template] becomes the first heart; the others are clones of it, each with
 * its own materials so each can change colour alone.
 *
 * [plate], if given, is the bar's glass as a 3D plate behind them ([createGlassPlate]); it shows and
 * hides with the hearts.
 *
 * [show] sets how many are held: a heart that changes swells, turns colour and settles.
 * [LivesHeartSystem] animates it, and sways every heart gently about its vertical. Main thread.
 */
internal class LivesHearts(
    template: Entity,
    private val row: Entity,
    slotsX: List<Float>,
    widthMeters: Float,
    lives: Int,
    private val plate: Entity? = null,
) {
    private val hearts: List<Entity>

    init {
        row.addChild(template)
        // Measured as loaded, at scale 1, in the row's frame; the authored size if that fails.
        val bounds = template.getVisualBounds(relativeTo = row).takeUnless { it.isEmpty() }
        val authoredWidth = bounds?.size?.x?.takeIf { it > 0f } ?: HEART_FALLBACK_WIDTH
        val fit = widthMeters / authoredWidth
        val centre =
            bounds?.let { Vector3((it.min.x + it.max.x) / 2, (it.min.y + it.max.y) / 2, (it.min.z + it.max.z) / 2) }
                ?: Vector3.ZERO
        val halfDepth = (bounds?.size?.z ?: (authoredWidth * HEART_FALLBACK_DEPTH_RATIO)) / 2 * fit
        hearts =
            slotsX.mapIndexed { index, x ->
                val heart =
                    if (index == 0) template
                    else
                        template.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = false))
                            ?: template.also { Log.w(TAG, "heart clone failed") }
                heart.apply {
                    if (getParent() !== row) row.addChild(this)
                    val held = index < lives
                    components[TransformComponent::class.java]?.apply {
                        // The model's own centre on the slot, its back just clear of the bar.
                        position =
                            Vector3(x - centre.x * fit, -centre.y * fit, HEART_CLEARANCE + halfDepth - centre.z * fit)
                        scaleVector = Vector3(fit)
                    }
                    val materials = pbrMaterials()
                    materials.forEach { it.setRoughness(HEART_ROUGHNESS) }
                    components.set(
                        LivesHeartComponent().also {
                            it.fit = fit
                            it.held = held
                            it.colour = if (held) 1f else 0f
                            it.from = it.colour
                            it.phase = index * HEART_SWAY_PHASE_STEP
                            it.materials = materials
                        }
                    )
                    paint(materials, if (held) 1f else 0f)
                }
            }
    }

    /** Whether the hearts are up at all (not on the intro). Set on each heart: hiding the row alone leaves them drawn. */
    var visible = true
        set(value) {
            field = value
            hearts.forEach { it.enabled = value }
            plate?.enabled = value
        }

    /** Turns hearts red or slate until exactly the first [lives] are held. Not [visible]: at once. */
    fun show(lives: Int) {
        hearts.forEachIndexed { index, heart ->
            val state = heart.components[LivesHeartComponent::class.java] ?: return@forEachIndexed
            val held = index < lives
            if (held == state.held) return@forEachIndexed
            state.held = held
            if (!visible) {
                state.colour = if (held) 1f else 0f
                state.animating = false
                paint(state.materials, state.colour)
                return@forEachIndexed
            }
            state.from = state.colour
            state.elapsed = 0f
            state.animating = true
        }
    }

    private companion object {
        const val TAG = "LivesHearts"
    }
}

/**
 * The lives bar's glass as a 3D plate, hung from [row] just behind the bar's plane: a [width] ×
 * [height] meter plane with [radius] corners showing [glass] (PanelStyle's [glassPlateBitmap]),
 * unlit like the panels. The hearts stand on it rather than on a 2D panel: a 2D panel behind 3D
 * content shows a light, jagged fringe round its edges, a 3D plate does not. Main thread.
 */
internal fun createGlassPlate(row: Entity, width: Float, height: Float, radius: Float, glass: Bitmap): Entity {
    val material =
        UnlitMaterial.create(BlendingMode.OPAQUE).apply {
            setBaseColorTexture(TextureResource.create(glass))
            setApplyToneMapping(false)
        }
    return Entity().apply {
        components.set(ModelComponent(MeshResource.createPlane(width, height, radius), material))
        components[TransformComponent::class.java]?.position = Vector3(0f, 0f, -PLATE_BEHIND_BAR)
        row.addChild(this)
    }
}

/** How far behind the bar's own plane the plate sits, so the bar's label never fights it for depth. */
private const val PLATE_BEHIND_BAR = 0.003f

/** Every PBR material under [this] entity — both of the model's meshes. */
private fun Entity.pbrMaterials(): List<PhysicallyBasedMaterial> =
    (components[ModelComponent::class.java]?.materials?.filterIsInstance<PhysicallyBasedMaterial>() ?: emptyList()) +
        getChildren().flatMap { it.pbrMaterials() }

/** Paints [materials] between the spent slate (0) and the held red (1). */
private fun paint(materials: List<PhysicallyBasedMaterial>, held: Float) {
    val base = mix(HEART_SPENT, HEART_RED, held)
    val glow = mix(HEART_SPENT_GLOW, HEART_RED_GLOW, held)
    materials.forEach {
        it.setBaseColor(base)
        it.setEmissiveColor(glow)
    }
}

private fun mix(a: Color4, b: Color4, t: Float) =
    Color4(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)

// Colour4 is gamma (sRGB), like Compose. The held red has a little glow of its own, so it stays
// vivid in a dim room; the spent slate has none.
private val HEART_RED = Color4(0.96f, 0.10f, 0.16f, 1f)
private val HEART_RED_GLOW = Color4(0.30f, 0.01f, 0.03f, 1f)
private val HEART_SPENT = Color4(0.36f, 0.39f, 0.46f, 1f)
private val HEART_SPENT_GLOW = Color4(0.07f, 0.08f, 0.10f, 1f)
/**
 * Smooth enough to shine, not so smooth that the silhouette's reflection shrinks to a line thinner
 * than a pixel — that sparkles round the outline as white dots.
 */
private const val HEART_ROUGHNESS = 0.38f

/** One heart's state; see [LivesHearts]. */
internal class LivesHeartComponent : Component() {
    /** The scale that makes the model [LIFE_HEART_WIDTH] wide. */
    var fit = 1f
    var held = true

    /** Where its colour is, from the spent slate (0) to the held red (1), and where the change began. */
    var colour = 1f
    var from = 1f
    var elapsed = 0f
    var animating = false
    var materials: List<PhysicallyBasedMaterial> = emptyList()

    /** Where in its sway this heart starts, so neighbours never swing in step. */
    var phase = 0f
    var time = 0f
}

/**
 * Animates every [LivesHeartComponent]: a heart that changes swells, turns colour and settles
 * back — a jolt when a life is lost, a bounce when one is won — and every heart sways gently about
 * its vertical. Per-frame work in ECS, not Compose. Register it while the Stage is on screen.
 */
internal class LivesHeartSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val hearts = context.scene.queryEntity(EntityQueryCondition.hasComponent(LivesHeartComponent::class.java))
        for (heart in hearts) {
            if (!heart.enabled) continue
            val h = heart.components[LivesHeartComponent::class.java] ?: continue
            h.time += context.deltaTime
            var pop = 0f
            if (h.animating) {
                h.elapsed += context.deltaTime
                val t = (h.elapsed / HEART_CHANGE_SECONDS).coerceIn(0f, 1f)
                val to = if (h.held) 1f else 0f
                h.colour = h.from + (to - h.from) * easeOutBack(t).coerceIn(0f, 1f)
                // A swell that dies away: up fast, back with a small overshoot below.
                pop = HEART_POP * sin(PI.toFloat() * easeOutBack(t)) * (1f - t)
                paint(h.materials, h.colour)
                if (t >= 1f) {
                    h.animating = false
                    h.colour = to
                    paint(h.materials, to)
                }
            }
            val sway = HEART_SWAY_RADIANS * sin(2f * PI.toFloat() * h.time / HEART_SWAY_SECONDS + h.phase)
            // A held heart beats: two quick swells, then a rest, every [HEART_BEAT_SECONDS].
            val beat = if (h.held) HEART_BEAT * heartbeat((h.time + h.phase) % HEART_BEAT_SECONDS) else 0f
            heart.components[TransformComponent::class.java]?.apply {
                scaleVector = Vector3(h.fit * (1f + pop + beat))
                quaternion = Quat(Vector3.UP, sway)
            }
        }
    }
}

/** A heartbeat's shape over one cycle, 0–1: a swell at 0 s and a smaller one 0.25 s after. */
private fun heartbeat(t: Float): Float {
    fun swell(at: Float) = kotlin.math.exp(-((t - at) / 0.07f).let { it * it })
    return swell(0.1f) + 0.6f * swell(0.35f)
}

/** How much a held heart swells on each beat, and how often it beats. */
private const val HEART_BEAT = 0.07f
private const val HEART_BEAT_SECONDS = 1.6f

/** Overshoots past 1, then settles on it. */
private fun easeOutBack(t: Float): Float {
    val u = t - 1f
    return 1f + (EASE_BACK + 1f) * u * u * u + EASE_BACK * u * u
}

private const val EASE_BACK = 1.70158f

/** How long a heart takes to change colour, and how much it swells on the way. */
private const val HEART_CHANGE_SECONDS = 0.6f
private const val HEART_POP = 0.45f

/** How far each heart swings either side about its vertical, and how long one full swing takes. */
private const val HEART_SWAY_RADIANS = 0.35f // About 20°.
private const val HEART_SWAY_SECONDS = 3.2f
private const val HEART_SWAY_PHASE_STEP = 0.9f
