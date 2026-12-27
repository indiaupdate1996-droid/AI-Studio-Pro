package com.aistudiopro.app

data class MatchedMediaItem(
    val item: MediaIndexEntity,
    val score: Int,
    val matchedKeywords: List<String>
)

object SmartMediaMatcher {
    fun rankForScene(
        scene: NewsScene,
        candidates: List<MediaIndexEntity>,
        preferVideo: Boolean = false,
        limit: Int = 6
    ): List<MatchedMediaItem> {
        if (candidates.isEmpty()) return emptyList()

        val keywords = scene.visualKeywords
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

        return candidates
            .map { item ->
                val labels = item.labelsText.lowercase()
                val fileName = item.displayName.lowercase()
                val bucket = item.bucketName.lowercase()

                var score = 0
                val matched = mutableListOf<String>()

                for (kw in keywords) {
                    var hit = false
                    if (labels.contains(kw)) {
                        score += 50
                        hit = true
                    }
                    if (bucket.contains(kw)) {
                        score += 25
                        hit = true
                    }
                    if (fileName.contains(kw)) {
                        score += 20
                        hit = true
                    }
                    if (hit) matched += kw
                }

                if (preferVideo && item.mediaType.equals("video", ignoreCase = true)) {
                    score += 15
                }

                MatchedMediaItem(
                    item = item,
                    score = score,
                    matchedKeywords = matched
                )
            }
            .sortedWith(
                compareByDescending<MatchedMediaItem> { it.score }
                    .thenByDescending { it.item.dateAddedSec }
            )
            .take(limit)
    }
}
