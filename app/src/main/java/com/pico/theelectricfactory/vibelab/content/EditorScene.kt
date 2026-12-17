package com.pico.theelectricfactory.vibelab.content

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.resource.AssetBundle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The packed Spatial Editor scene, in `assets/`. */
private const val SCENE_BUNDLE = "editor-asset.bundle"

/** The scene's key in that bundle: its path under `Sources/` in the Spatial Editor project, without the extension. */
private const val SCENE_NAME = "Scenes/MyScene"

/**
 * Loads the scene authored in Spatial Editor (the project in `editor-asset/`).
 *
 * The app ships the scene already packed, so building it does not need Spatial Editor; after editing
 * the scene, the bundle has to be packed again. Load off the main thread, and close the bundle
 * straight after — the [Entity] outlives the handle.
 *
 * Every call returns a fresh [Entity]: the caller owns it.
 */
internal suspend fun loadEditorScene(): Entity {
    val bundle = withContext(Dispatchers.IO) { AssetBundle.load("asset://$SCENE_BUNDLE") }
    val scene = Entity.loadSuspend(modelName = SCENE_NAME, bundle = bundle)
    bundle.close()
    return scene
}
