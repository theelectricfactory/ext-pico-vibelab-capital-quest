package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.SortAsUIElementComponent

/*
 * 3D entities and 2D panels are sorted for drawing by two separate systems that know nothing of
 * each other. A panel covers its whole rectangle, transparent parts included, so a see-through 3D
 * layer drawn after a panel that stands in front of it is cut out in that rectangle — the floating
 * badges (points, hearts) showed a box with no clouds or borders in it. Opaque panels hide this,
 * since they cover what is behind them anyway.
 *
 * The cure is SortAsUIElementComponent: it puts a 3D renderable into the panels' sorting, and a
 * negative bias draws it before every panel. Only the globe's see-through layers need it; opaque 3D
 * is drawn first regardless. Among them, the deeper layer goes first so they still blend in order.
 */

/** The country borders, on the globe's surface: the deepest see-through layer, drawn first. */
internal const val BORDERS_SORT_BIAS = -6f

/** The cloud layer, just outside the borders. */
internal const val CLOUDS_SORT_BIAS = -5f

/** The rings and the miss arc, outside the clouds: the last of the globe's layers. */
internal const val MARKERS_SORT_BIAS = -4f

/**
 * Sorts [this] entity and every renderable under it with the panels, [bias] meters back — before
 * all of them for any bias well below zero. The component acts only on the entity that carries it,
 * so it goes on each one with a model. Must run on the main thread.
 */
internal fun Entity.sortBeforePanels(bias: Float) {
    if (components[ModelComponent::class.java] != null) components.set(SortAsUIElementComponent(bias))
    getChildren().forEach { it.sortBeforePanels(bias) }
}
