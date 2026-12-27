package com.aistudiopro.app

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SceneMatchResult(
    val scene: NewsScene,
    val matches: List<MatchedMediaItem>
)

object StudioIntegrationBridge {
    suspend fun matchScriptScenes(
        context: Context,
        script: String,
        preferVideo: Boolean = true
    ): List<SceneMatchResult> = withContext(Dispatchers.IO) {
        val dao = AiStudioDatabase.getInstance(context).mediaIndexDao()
        val indexedMedia = dao.getAll()
        val scenes = NewsScriptPlanner.createScenes(script)

        scenes.map { scene ->
            SceneMatchResult(
                scene = scene,
                matches = SmartMediaMatcher.rankForScene(
                    scene = scene,
                    candidates = indexedMedia,
                    preferVideo = preferVideo,
                    limit = 5
                )
            )
        }
    }

    suspend fun exportSceneClip(
        context: Context,
        sceneIndex: Int,
        sourceUri: Uri,
        treeUri: Uri,
        extension: String = "mp4",
        mimeType: String = "video/mp4"
    ): Uri? {
        val fileName = "scene_${sceneIndex.toString().padStart(2, '0')}.$extension"
        return SafMediaActions.copyToTree(
            context = context,
            sourceUri = sourceUri,
            treeUri = treeUri,
            targetDisplayName = fileName,
            mimeType = mimeType
        )
    }
}
