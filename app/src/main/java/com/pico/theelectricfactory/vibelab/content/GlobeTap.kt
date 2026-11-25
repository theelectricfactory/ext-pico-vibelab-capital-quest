package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.util.Log
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ViewCoordinateSpace
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.SpatialTapValue
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt
import org.json.JSONObject

/** Scene node name of the globe in `MyScene` — renaming it in the Editor breaks this lookup. */
internal const val GLOBE_NODE = "Globe"

/**
 * Reads `assets/cities.json` — every city, its English texts and its place — and the Chinese texts
 * from `assets/cities_zh.json`, keyed by the same `id`. A city missing there shows in English.
 */
internal fun loadCities(context: Context): List<City> {
    val array = JSONObject(context.readAsset("cities.json")).getJSONArray("cities")
    val zh = JSONObject(context.readAsset("cities_zh.json"))
    return List(array.length()) { i ->
        array.getJSONObject(i).run {
            val id = getString("id")
            City(
                id = id,
                en = cityText(),
                zh = zh.optJSONObject(id)?.cityText()
                    ?: null.also { Log.w("CapitalQuest", "no Chinese text for $id") },
                difficulty = Difficulty.parse(getString("category")),
                population = getInt("population"),
                lat = getDouble("lat"),
                lon = getDouble("lon"),
                continent = Continent.parse(getString("continent")),
                region = Region.parse(getString("region")),
            )
        }
    }
}

private fun Context.readAsset(name: String) = assets.open(name).bufferedReader().use { it.readText() }

private fun JSONObject.cityText() =
    CityText(
        name = getString("name"),
        country = getString("country"),
        subtitle = optString("subtitle").ifEmpty { null },
        fact = getString("fact"),
        hint = getString("hint"),
    )

/**
 * Makes the globe tappable: an entity only receives spatial taps once it has both a collider and
 * an [InteractableComponent]. The collider is a sphere sized from the globe's own visual bounds
 * (clouds included), so it lines up with what the player sees whatever scale the Editor gives it.
 * Returns that sphere's radius, in the globe's frame: the aim ring casts against the same sphere
 * ([prepareGazeMarker]), so it sits exactly where a tap will land. Call it before hanging anything
 * else from the globe, which would grow its bounds. Must run on the main thread.
 */
internal fun Entity.makeTappableGlobe(): Float {
    val radius = getVisualBounds(relativeTo = this, recursive = true).size.x / 2f
    components.set(
        CollisionComponent(
            collisionShape = listOf(ShapeResource.createSphere(radius)),
            physicsMaterial = PhysicsMaterialResource(),
        )
    )
    components.set(InteractableComponent())
    return radius
}

/**
 * Where on Earth a tap on the globe landed, as latitude/longitude in degrees.
 *
 * The tap arrives in view pixels; [SpatialViewContent.convertPosition] turns it into meters
 * relative to the SpatialView's root entity, and [Entity.convertPositionFrom] takes it from there
 * into the globe's own frame, where the mesh lives — so however the globe has been spun, the
 * answer is the same place on the map.
 */
internal fun tapToLatLon(
    tap: SpatialTapValue,
    content: SpatialViewContent,
    globe: Entity,
): Pair<Double, Double>? {
    val root = content.localSpatialCoordinateSpace as? Entity ?: return null
    val inView =
        content.convertPosition(
            Vector3(tap.position.x, tap.position.y, tap.position.z),
            ViewCoordinateSpace.Local,
            root,
        )
    return latLonOf(globe.convertPositionFrom(inView, root))
}

/**
 * The globe mesh is a Blender UV sphere exported Z-up: north pole on +Z, longitude 0 on +X and
 * 90°E on +Y. Only the direction from the centre matters, so the radius cancels out.
 */
private fun latLonOf(p: Vector3): Pair<Double, Double> {
    val x = p.x.toDouble()
    val y = p.y.toDouble()
    val z = p.z.toDouble()
    val r = sqrt(x * x + y * y + z * z)
    val lat = Math.toDegrees(asin((z / r).coerceIn(-1.0, 1.0)))
    val lon = Math.toDegrees(atan2(y, x))
    return lat to lon
}
