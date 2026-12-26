package com.aistudiopro.app

/**
 * Offline news-script planner.
 *
 * Splits a Hindi/English news script into narration scenes without calling
 * a paid API. It deliberately does not invent facts or rewrite the script.
 */
data class NewsScene(
    val index: Int,
    val narration: String,
    val suggestedVisualQuery: String
)

object NewsScriptPlanner {
    private const val MAX_CHARS_PER_SCENE = 420

    fun createScenes(script: String, maxChars: Int = MAX_CHARS_PER_SCENE): List<NewsScene> {
        require(maxChars >= 80) { "maxChars must be at least 80" }
        val cleaned = script
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        val paragraphs = cleaned.split(Regex("\n\\s*\n+"))
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() }

        val chunks = mutableListOf<String>()
        for (paragraph in paragraphs) {
            val sentences = paragraph.split(Regex("(?<=[.!?।॥])\\s+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            var current = StringBuilder()
            for (sentence in sentences) {
                if (sentence.length > maxChars) {
                    if (current.isNotEmpty()) {
                        chunks += current.toString().trim()
                        current = StringBuilder()
                    }
                    var remaining = sentence
                    while (remaining.length > maxChars) {
                        var cut = remaining.lastIndexOf(' ', maxChars)
                        if (cut < maxChars / 2) cut = maxChars
                        chunks += remaining.substring(0, cut).trim()
                        remaining = remaining.substring(cut).trim()
                    }
                    if (remaining.isNotEmpty()) current.append(remaining)
                } else {
                    val proposedLength = current.length + if (current.isEmpty()) 0 else 1 + sentence.length
                    if (proposedLength > maxChars && current.isNotEmpty()) {
                        chunks += current.toString().trim()
                        current = StringBuilder(sentence)
                    } else {
                        if (current.isNotEmpty()) current.append(' ')
                        current.append(sentence)
                    }
                }
            }
            if (current.isNotEmpty()) chunks += current.toString().trim()
        }

        return chunks.filter { it.isNotBlank() }.mapIndexed { index, text ->
            NewsScene(
                index = index + 1,
                narration = text,
                suggestedVisualQuery = visualHint(text)
            )
        }
    }

    private fun visualHint(text: String): String {
        // A neutral visual cue only; no names, locations or facts are fabricated.
        val compact = text.replace(Regex("\\s+"), " ").trim()
        return if (compact.length <= 110) compact else compact.take(107).trimEnd() + "..."
    }
}
