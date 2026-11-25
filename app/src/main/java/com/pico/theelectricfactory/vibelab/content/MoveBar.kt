package com.pico.theelectricfactory.vibelab.content

import androidx.compose.ui.graphics.Color
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.PI

/**
 * The bar under the game that moves it: one 3D capsule in [MOVE_BAR_COLOR], the panels' light slate, its
 * collider, [InteractableComponent] and [HoverEffectComponent] on a holder so the system's hover
 * highlight lights it as one.
 *
 * A 3D entity, not a 2D panel, so the drag is caught by the SpatialView, which never moves: its drag
 * amount is measured against that still view. A panel moving with the game would measure each step
 * against itself as it moves, and the game would jump and shake.
 */
internal fun createMoveBar(): Entity {
    val bar =
        Entity().apply {
            components.set(ModelComponent(MeshResource.createCapsule(MOVE_BAR_LENGTH_M, MOVE_BAR_RADIUS_M), glossy(MOVE_BAR_COLOR)))
            // Capsules stand along Y: lay it along X.
            components[TransformComponent::class.java]?.setQuaternion(Quat(Vector3(0f, 0f, 1f), (PI / 2).toFloat()))
        }
    val holder = Entity().apply { addChild(bar) }
    // One hover area for the whole bar, thicker than it so a ray or the eyes catch it easily, but
    // only a little longer: the round buttons sit just past its right end and must keep the pointer.
    val thickness = 2 * MOVE_BAR_RADIUS_M
    holder.components.set(
        CollisionComponent(
            listOf(ShapeResource.createBox(Vector3(2 * MOVE_BAR_HIT_HALF_WIDTH_M, thickness * HIT_MARGIN, thickness * HIT_MARGIN))),
            PhysicsMaterialResource(),
        )
    )
    holder.components.set(InteractableComponent())
    holder.components.set(HoverEffectComponent())
    return holder
}

/**
 * Moves the play area by one drag step — ([dx], [dy], [dz]) in the SpatialView's gesture space,
 * already in meters: +Y down, X and Z along the room. Only moves it: the globe never turns, and the
 * UI turns on its own to face the player (UiFacing.kt). Writes the transform directly, no Compose
 * state in the loop. Must run on the main thread.
 */
internal fun Entity.moveBy(dx: Float, dy: Float, dz: Float) {
    val transform = components[TransformComponent::class.java] ?: return
    val parent = getParent()
    val inRoom = Vector3(dx, -dy, dz)
    val delta =
        if (parent == null) inRoom
        else parent.convertPositionFrom(inRoom, null) - parent.convertPositionFrom(Vector3.ZERO, null)
    transform.position = transform.position + delta
}

/**
 * Switches whether [this] 3D entity takes the pointer. Panels that stand in front of it — the leave
 * question — would otherwise lose the ray or the eyes to its collider behind them.
 */
internal fun Entity.setInteractive(on: Boolean) {
    val has = components[InteractableComponent::class.java] != null
    if (on && !has) components.set(InteractableComponent())
    if (!on && has) components.remove(InteractableComponent::class.java)
}

/**
 * A polished, lit material in [color] (sRGB, like the panels): smooth, a touch metallic, so the bar
 * catches the room's light along its length, with a faint glow of its own so it never goes black
 * in a dark room.
 */
private fun glossy(color: Color) =
    PhysicallyBasedMaterial.create(BlendingMode.OPAQUE).apply {
        setBaseColor(Color4(color.red, color.green, color.blue, 1f))
        setEmissiveColor(Color4(color.red * MOVE_BAR_GLOW, color.green * MOVE_BAR_GLOW, color.blue * MOVE_BAR_GLOW, 1f))
        setRoughness(MOVE_BAR_ROUGHNESS)
        setMetallic(MOVE_BAR_METALLIC)
    }

private const val MOVE_BAR_ROUGHNESS = 0.3f
private const val MOVE_BAR_METALLIC = 0.3f
private const val MOVE_BAR_GLOW = 0.12f

/** The bar: length (between the round ends' centres) and radius, in meters. */
private const val MOVE_BAR_LENGTH_M = 0.2f
private const val MOVE_BAR_RADIUS_M = 0.014f

/** How much thicker than the bar its hit box is, up-down and front-back. */
private const val HIT_MARGIN = 1.6f

/** How far the hit box reaches past each round end of the bar, in meters. */
private const val HIT_END_MARGIN_M = 0.01f

/**
 * Half the width of the bar's hit box — the bar with its round ends, plus [HIT_END_MARGIN_M] — so
 * things beside it can be placed clear of it, never inside the area that takes the pointer.
 */
internal const val MOVE_BAR_HIT_HALF_WIDTH_M = MOVE_BAR_LENGTH_M / 2 + MOVE_BAR_RADIUS_M + HIT_END_MARGIN_M
