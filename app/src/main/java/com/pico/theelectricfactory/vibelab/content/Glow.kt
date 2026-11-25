package com.pico.theelectricfactory.vibelab.content

import android.graphics.Bitmap
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3

/*
 * Light effects without a ShaderGraph: a shape of light is computed once, pixel by pixel, into a
 * texture ([glowTexture]), and drawn on a flat square with additive blending ([glowQuad]) — so it
 * only ever adds light, and black is "nothing". The atmosphere, the globe's sheen and the rings' glow
 * are all made this way.
 */

/**
 * A square [size]-pixel texture of light: [light] gets the pixel's position, −1..1 across and down
 * (y grows downwards), and returns its RGB, each 0–1 and already scaled by strength. Opaque: the
 * colour alone carries the light (a translucent pixel would be premultiplied again by the bitmap,
 * squaring the falloff). Heavy for large sizes: build it off the main thread.
 */
internal fun glowTexture(size: Int, light: (u: Float, v: Float) -> FloatArray): Bitmap {
    val pixels = IntArray(size * size)
    for (y in 0 until size) {
        val v = (y + 0.5f) / size * 2f - 1f
        for (x in 0 until size) {
            val u = (x + 0.5f) / size * 2f - 1f
            val (r, g, b) = light(u, v)
            pixels[y * size + x] =
                (0xFF shl 24) or
                    ((r.coerceIn(0f, 1f) * 255).toInt() shl 16) or
                    ((g.coerceIn(0f, 1f) * 255).toInt() shl 8) or
                    (b.coerceIn(0f, 1f) * 255).toInt()
        }
    }
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

/**
 * A [size]-meter square showing [texture] as additive light, tinted by [tint]. It stands facing +Z;
 * [lying] lays it down facing +Y instead (on a surface). [depthTest] off draws it over whatever is in
 * front of it — for a glow meant to lie over its subject's edge. Main thread.
 */
internal fun glowQuad(
    texture: TextureResource,
    size: Float,
    tint: Color4 = Color4(1f, 1f, 1f, 1f),
    lying: Boolean = false,
    depthTest: Boolean = true,
): Entity {
    val mesh = MeshResource.createPlane(size, size)
    val material =
        UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColorTexture(texture)
            setBaseColor(tint)
            setDepthTest(depthTest)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
            setApplyToneMapping(false)
        }
    // The runtime's plane stands facing +Z (it has no depth). Lying means turning +Z to +Y.
    val box = mesh.getBoundingBox()
    val standsUp = box.size.z <= box.size.y
    val turn =
        when {
            standsUp && lying -> Quat(Vector3(1f, 0f, 0f), (-Math.PI / 2).toFloat())
            !standsUp && !lying -> Quat(Vector3(1f, 0f, 0f), (Math.PI / 2).toFloat())
            else -> null
        }
    return Entity().apply {
        components.set(ModelComponent(mesh, material))
        if (turn != null) components[TransformComponent::class.java]?.quaternion = turn
    }
}

internal fun smoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}
