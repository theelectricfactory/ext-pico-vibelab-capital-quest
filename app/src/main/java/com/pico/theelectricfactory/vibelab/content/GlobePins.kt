package com.pico.theelectricfactory.vibelab.content

import android.util.Log
import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.Component
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.EntityQueryCondition
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SceneUpdateContext
import com.pico.spatial.core.ecs.System
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.random.Random

/**
 * Scene node name of the pin template in `MyScene` — hidden, never shown itself; every pin on the
 * globe is a clone of it. Renaming it in the Editor breaks this lookup.
 *
 * The model (`pin.usdz`) has its point at its origin and its head up +Y, so placing a clone is the
 * same as placing a ring: put it on the globe's surface and turn its +Y towards the outward normal.
 */
internal const val PIN_NODE = "pin"

/**
 * The pin's plastic head inside `pin.usdz` — the only part tinted; the needle (`Pin_Needle`) keeps
 * its metal material. Renaming it in the model breaks this lookup (the whole pin is tinted instead).
 */
private const val PIN_HEAD_NODE = "Pin_Head"

/** Globe radius in the globe's own units — the pins' points sit on the surface. */
private const val PIN_SURFACE_RADIUS = 0.5f

/**
 * The pin's size, in the globe's units (the Globe node is itself scaled by 0.7). At 1 the model is
 * ~2 cm tall there, about as high as the cloud layer; this lifts the head clearly above it.
 */
private const val PIN_SCALE = 1.6f

private const val PIN_DROP_SECONDS = 0.45f

/** How far a pin is tipped from straight up (the model stands straight): at least, at most. */
private const val PIN_MIN_TILT_DEGREES = 5.0
private const val PIN_MAX_TILT_DEGREES = 30.0

/**
 * One pin on every capital hit this game, on the capital's real coordinates and in its
 * difficulty's colour. Pins are children of the globe, so they spin and zoom with it. Kept for the
 * whole game; a new game (a new deck) clears them. Must be used on the main thread.
 *
 * A pin is made, hidden, the moment the hit is scored, but only lands once the round is over and
 * [ring] — the green ring on the hit — has faded out: [PinDropSystem] waits for both.
 */
internal class GlobePins(
    private val template: Entity,
    private val globe: Entity,
    private val ring: Entity?,
) {
    private val pins = mutableListOf<Entity>()
    private val pinnedRounds = mutableSetOf<Int>()
    private var deck: List<City>? = null

    /**
     * Brings the pins in line with [game]: clears them when a new game has been dealt, makes the
     * current round's pin once its result is a hit, and lets it land once that result is gone.
     * Safe to call any number of times.
     */
    fun sync(game: GameState?) {
        if (game == null) return
        if (game.deck !== deck) {
            clear()
            deck = game.deck
        }
        val result = game.stage as? Stage.Result
        if (result?.hit == true && pinnedRounds.add(game.round)) add(game.city)
        // Every pin but the one whose result is still on screen may land.
        val showing = if (result != null) pins.lastOrNull().takeIf { result.hit } else null
        for (pin in pins) {
            if (pin === showing) continue
            pin.components[PinDropComponent::class.java]?.released = true
        }
    }

    private fun add(city: City) {
        val pin =
            template.clone(Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = false))
                ?: run {
                    Log.w(TAG, "pin clone failed")
                    return
                }
        val direction = globeSurfacePoint(city.lat, city.lon, 1f)
        pin.components[TransformComponent::class.java]?.apply {
            setPosition(globeSurfacePoint(city.lat, city.lon, PIN_SURFACE_RADIUS))
            quaternion = rotationFromTo(Vector3.UP, direction) * randomLean()
            scaleVector = Vector3(0f, 0f, 0f)
        }
        val head =
            pin.findEntity(PIN_HEAD_NODE)
                ?: pin.also { Log.w(TAG, "no '$PIN_HEAD_NODE' in the pin: tinting all of it") }
        head.tint(city.difficulty.color())
        pin.components.set(PinDropComponent().also { it.waitFor = ring })
        pin.enabled = true // At scale 0, unseen until it lands.
        globe.addChild(pin)
        pins += pin
    }

    private fun clear() {
        pins.forEach { it.destroy() }
        pins.clear()
        pinnedRounds.clear()
    }

    private companion object {
        const val TAG = "GlobePins"
    }
}

/**
 * Sets the base colour of every material in [this] tree. The head's material has no base-colour
 * texture, so it takes [color] as it is.
 */
private fun Entity.tint(color: Color) {
    val c = Color4(color.red, color.green, color.blue, color.alpha) // Color4 is gamma (sRGB), like Compose.
    components[ModelComponent::class.java]?.materials?.forEach { m ->
        when (m) {
            is PhysicallyBasedMaterial -> m.setBaseColor(c)
            is UnlitMaterial -> m.setBaseColor(c)
            else -> Log.w("GlobePins", "pin material ${m.javaClass.simpleName} cannot be tinted")
        }
    }
    getChildren().forEach { it.tint(color) }
}

/**
 * A random way for a pin to stand, in its own frame: tipped [PIN_MIN_TILT_DEGREES] to
 * [PIN_MAX_TILT_DEGREES] away from straight up, towards any side, then turned any way about its own
 * axis — so each pin points somewhere different.
 */
private fun randomLean(): Quat {
    val heading = Random.nextFloat() * 2f * Math.PI.toFloat()
    val sideways = Vector3(kotlin.math.cos(heading), 0f, kotlin.math.sin(heading))
    val tilt = Quat(sideways, Math.toRadians(Random.nextDouble(PIN_MIN_TILT_DEGREES, PIN_MAX_TILT_DEGREES)).toFloat())
    val twist = Quat(Vector3.UP, Random.nextFloat() * 2f * Math.PI.toFloat())
    return tilt * twist
}

/**
 * A pin waiting to land, then growing in; [PinDropSystem] removes it when done. It waits until
 * [released] (its round is over) and [waitFor] (the hit ring) is gone.
 */
internal class PinDropComponent : Component() {
    var released = false
    var waitFor: Entity? = null
    var seconds = 0f

    override fun clone(): Component =
        PinDropComponent().also {
            it.released = released
            it.waitFor = waitFor
            it.seconds = seconds
        }
}

/**
 * Lands each new pin once its [PinDropComponent] lets it, growing it from nothing to [PIN_SCALE]
 * with a slight overshoot, then drops the component. Register it while the globe is on screen,
 * unregister when it goes.
 */
internal class PinDropSystem : System() {
    override fun update(context: SceneUpdateContext) {
        val dropping =
            context.scene.queryEntity(EntityQueryCondition.hasComponent(PinDropComponent::class.java))
        for (pin in dropping) {
            val drop = pin.components[PinDropComponent::class.java] ?: continue
            if (!drop.released || drop.waitFor?.enabled == true) continue
            drop.seconds += context.deltaTime
            val t = (drop.seconds / PIN_DROP_SECONDS).coerceAtMost(1f)
            val s = PIN_SCALE * easeOutBack(t)
            pin.components[TransformComponent::class.java]?.scaleVector = Vector3(s, s, s)
            if (t >= 1f) pin.components.remove(PinDropComponent::class.java)
        }
    }
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val u = t - 1f
    return 1f + c3 * u * u * u + c1 * u * u
}
