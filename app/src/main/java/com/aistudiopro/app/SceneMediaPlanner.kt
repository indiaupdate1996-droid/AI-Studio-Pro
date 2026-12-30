package com.aistudiopro.app

import android.net.Uri

data class SceneMediaPlan(
    val sceneIndex: Int,
    val hindiCaption: String,
    val englishPrompt: String,
    val promptVariants: List<String> = emptyList(),
    val candidateUris: List<Uri> = emptyList(),
    val selectedUri: Uri? = null,
    val status: SceneMediaStatus = SceneMediaStatus.PENDING_REVIEW,
    val fallbackOptions: List<String> = listOf(
        "AI से दोबारा बनाएं",
        "गैलरी से चुनें",
        "सादा न्यूज़ कार्ड (बिना कटे टेक्स्ट के)"
    )
)

enum class SceneMediaStatus {
    PENDING_REVIEW,
    READY,
    DUPLICATE_SKIPPED,
    REJECTED_MISMATCH,
    NEEDS_USER_CHOICE
}

object ScenePromptBuilder {
    fun buildBaseEnglishPrompt(hindiCaption: String, headline: String = ""): String {
        val clean = hindiCaption.replace(Regex("\\s+"), " ").trim()
        val topicHint = when {
            listOf("ट्रेन", "रेल", "यात्री", "स्टेशन", "कोच", "चादर").any { clean.contains(it) } ->
                "Indian railways passenger coach, documentary news photography"
            listOf("कोर्ट", "सुप्रीम", "कानून", "संसद", "बिल", "जुर्माना").any { clean.contains(it) } ->
                "Indian parliament or courtroom editorial news scene"
            listOf("बाढ़", "बारिश", "मौसम", "तूफ़ान").any { clean.contains(it) } ->
                "severe weather and rain in India, documentary coverage"
            else -> "Indian editorial news documentary scene"
        }
        val titleContext = headline.trim().take(80)
        return "$topicHint, context: $titleContext, realistic lighting, no text, no watermark, no logos"
    }

    fun buildThreeVariants(hindiCaption: String, headline: String = ""): List<String> {
        val base = buildBaseEnglishPrompt(hindiCaption, headline)
        return listOf(
            "$base, wide establishing shot, natural camera framing",
            "$base, medium subject-focused shot, crisp depth of field",
            "$base, clean environmental detail shot, broadcast news style"
        )
    }
}
