package com.pico.theelectricfactory.vibelab.content

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import com.pico.spatial.core.ecs.BoundingBox
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshModel
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Vector2
import com.pico.spatial.core.math.Vector3
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.i18n.AppLanguage
import com.pico.theelectricfactory.vibelab.i18n.Strings
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * The continents' names, written on the globe: each one a strip curved over the surface, north up,
 * just above the clouds and the rings, so it spins and zooms with the globe. All six are one mesh
 * with one texture (a row of text per continent), so the whole set is a single entity sorted with
 * the panels — a panel standing in front of them never cuts them out, and they cost the renderer's
 * limited panel sorting one slot, not six (see RenderOrder.kt).
 */

/** Where each name sits, its centre at latitude / longitude: over open land, clear of the densest capitals. */
private val LABEL_PLACES =
    mapOf(
        Continent.Africa to (6.0 to 20.0),
        Continent.Europe to (57.0 to 32.0),
        Continent.Asia to (47.0 to 95.0),
        Continent.NorthAmerica to (47.0 to -102.0),
        Continent.SouthAmerica to (-12.0 to -58.0),
        Continent.Oceania to (-24.0 to 134.0),
    )

/** The names' radius from the globe's centre, in its units (its surface is 0.5): above clouds and rings. */
private const val LABEL_RADIUS = 0.526f

/** The texture's row height in pixels, and how many pixels make one unit of the globe. */
private const val ROW_PIXELS = 96
private const val PIXELS_PER_UNIT = 1600f

/** The text: its size in pixels, tracking (em), and colour — white, a touch see-through, with a soft shadow. */
private const val TEXT_PIXELS = 52f
private const val TEXT_TRACKING = 0.22f
private const val TEXT_ALPHA = 0.86f

/** Segments across each strip: enough for it to follow the curve of the globe. */
private const val STRIP_SEGMENTS = 16

/** Sorted with the panels, after the clouds and before the rings (see RenderOrder.kt). */
private const val LABELS_SORT_BIAS = -4.5f

/** The bounds of the labels' mesh, given rather than measured (the runtime does not measure a built mesh). */
private val LABEL_BOUNDS = BoundingBox(Vector3.ZERO, Vector3(LABEL_RADIUS + 0.05f))

/**
 * Builds the continent names in [language] ([strings]' names) and hangs them from [globe]. The text
 * is drawn off the main thread; the rest must run on it. Null if the runtime cannot make them.
 */
internal suspend fun createContinentLabels(
    context: Context,
    globe: Entity,
    language: AppLanguage,
    strings: Strings,
): Entity? {
    val continents = Continent.entries
    val names = continents.map { strings.continentName(it) }
    val (atlas, widths) = withContext(Dispatchers.Default) { drawNames(context, language, names) }
    return runCatching {
            val model = labelsModel(continents, widths, atlas.width)
            val material =
                UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                    setBaseColorTexture(TextureResource.create(atlas))
                    setDepthWrite(false)
                    // Front faces only: a name on the far side faces away, and would otherwise show
                    // through the globe, mirrored.
                    setCullingMode(MaterialCullingMode.BACK)
                    setApplyToneMapping(false)
                }
            Entity().apply {
                components.set(
                    ModelComponent(MeshResource.createWithMeshModel(model, LABEL_BOUNDS, "ContinentLabels"), material)
                )
                globe.addChild(this)
                sortBeforePanels(LABELS_SORT_BIAS)
            }
        }
        .onFailure { Log.w(TAG, "continent labels unavailable", it) }
        .getOrNull()
}

/**
 * The names drawn one per row, left-aligned, capitals spaced out, in the language's own font; and
 * how wide each came out, in pixels. Rows are [ROW_PIXELS] tall, the bitmap as wide as the widest.
 */
private fun drawNames(context: Context, language: AppLanguage, names: List<String>): Pair<Bitmap, List<Float>> {
    val font = if (language == AppLanguage.Chinese) R.font.noto_sans_sc else R.font.onest
    val typeface =
        runCatching { Typeface.create(context.resources.getFont(font), 700, false) }.getOrDefault(Typeface.DEFAULT_BOLD)
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = TEXT_PIXELS
            letterSpacing = if (language == AppLanguage.Chinese) TEXT_TRACKING / 4 else TEXT_TRACKING
            color = Color.argb((TEXT_ALPHA * 255).toInt(), 255, 255, 255)
            setShadowLayer(6f, 0f, 2f, Color.argb(150, 0, 20, 40))
        }
    val texts = names.map { if (language == AppLanguage.Chinese) it else it.uppercase() }
    val margin = 16f // Room for the shadow, all round.
    val widths = texts.map { paint.measureText(it) + 2 * margin }
    val width = widths.max().toInt() + 1
    val bitmap = Bitmap.createBitmap(width, ROW_PIXELS * texts.size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val metrics = paint.fontMetrics
    texts.forEachIndexed { i, text ->
        // Vertically centred on the row's cap height.
        val baseline = i * ROW_PIXELS + ROW_PIXELS / 2f - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, margin, baseline, paint)
    }
    return bitmap to widths
}

/**
 * One curved strip per continent at [LABEL_PLACES]: [STRIP_SEGMENTS] across, its width the name's
 * drawn width ([widths], pixels) over [PIXELS_PER_UNIT], laid along the parallel with north up, so
 * it reads left to right from outside the globe. UVs pick each name's row of the [atlasWidth]-wide atlas.
 */
private fun labelsModel(continents: List<Continent>, widths: List<Float>, atlasWidth: Int): MeshModel {
    val positions = mutableListOf<Vector3>()
    val normals = mutableListOf<Vector3>()
    val uvs = mutableListOf<Vector2>()
    val indices = mutableListOf<Int>()
    val rows = continents.size
    val height = ROW_PIXELS / PIXELS_PER_UNIT
    continents.forEachIndexed { row, continent ->
        val (lat, lon) = LABEL_PLACES.getValue(continent)
        val la = Math.toRadians(lat)
        val lo = Math.toRadians(lon)
        // The centre's direction, and the directions east and north along the surface there.
        val n = Vector3((cos(la) * cos(lo)).toFloat(), (cos(la) * sin(lo)).toFloat(), sin(la).toFloat())
        val east = Vector3((-sin(lo)).toFloat(), cos(lo).toFloat(), 0f)
        val north = Vector3((-sin(la) * cos(lo)).toFloat(), (-sin(la) * sin(lo)).toFloat(), cos(la).toFloat())
        val width = widths[row] / PIXELS_PER_UNIT
        val uRight = widths[row] / atlasWidth
        // The texture's V runs bottom to top, so the bitmap's first row is at the top of V.
        val vTop = 1f - row / rows.toFloat()
        val vBottom = 1f - (row + 1) / rows.toFloat()
        val base = positions.size
        for (i in 0..STRIP_SEGMENTS) {
            val t = i / STRIP_SEGMENTS.toFloat()
            val across = (t - 0.5f) * width
            for ((up, v) in listOf(height / 2 to vTop, -height / 2 to vBottom)) {
                // Step along the surface (angle = arc length / radius), then back onto the sphere.
                val d =
                    Vector3(
                        n.x + (east.x * across + north.x * up) / LABEL_RADIUS,
                        n.y + (east.y * across + north.y * up) / LABEL_RADIUS,
                        n.z + (east.z * across + north.z * up) / LABEL_RADIUS,
                    )
                val len = sqrt(d.x * d.x + d.y * d.y + d.z * d.z)
                val dir = Vector3(d.x / len, d.y / len, d.z / len)
                positions += Vector3(dir.x * LABEL_RADIUS, dir.y * LABEL_RADIUS, dir.z * LABEL_RADIUS)
                normals += dir
                uvs += Vector2(t * uRight, v)
            }
        }
        for (i in 0 until STRIP_SEGMENTS) {
            val a = base + i * 2 // Top, then bottom, of each column.
            indices += listOf(a, a + 1, a + 3, a, a + 3, a + 2)
        }
    }
    return MeshModel(positions = positions, triangleIndices = indices, normals = normals, uv0 = uvs)
}

/** Shows or hides the names. */
internal fun Entity.setContinentLabelsVisible(visible: Boolean) {
    enabled = visible
}

private const val TAG = "ContinentLabels"
