package com.titan.core.vision

enum class VisionTask(val label: String, val systemPrompt: String) {
    DESCRIBE("Explain scene", "Describe clearly what is visible in this image. Distinguish observed details from guesses."),
    OCR("Extract text (OCR)", "Extract all readable text verbatim from this image. Preserve line breaks where helpful."),
    TRANSLATE("Translate text", "Read the visible text and translate it clearly into the user's preferred language."),
    SUMMARIZE_DOC("Summarize document", "Summarize this document with key points, dates, and action items. Never fabricate missing text."),
    OBJECT_QA("Answer question", "Answer the user's question strictly from what is visible in this image."),
}

/** Explicit camera state tracker to guarantee a visible privacy indicator and no silent activation. */
data class VisionState(
    val cameraActive: Boolean = false,
    val usingFrontCamera: Boolean = false,
    val lastTask: VisionTask = VisionTask.DESCRIBE,
    val privacyNotice: String = "Camera activates only when you tap Capture or Start Preview.",
)
