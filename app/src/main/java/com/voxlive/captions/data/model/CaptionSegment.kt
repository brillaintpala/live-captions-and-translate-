package com.voxlive.captions.data.model

import java.util.UUID

data class CaptionSegment(
    val id: String = UUID.randomUUID().toString(),
    val originalText: String,
    val translatedText: String = "",
    val sourceLang: String = "en",
    val targetLang: String = "es",
    val timestampMs: Long = System.currentTimeMillis(),
    val durationMs: Long = 2200L,
    val speaker: String = "Speaker 1",
    val speakerIndex: Int = 0,
    val isStarred: Boolean = false,
    val latencyMs: Long = 0L,
    val translationEngine: String = "",
    val soundTag: String = ""
)
