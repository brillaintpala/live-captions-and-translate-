package com.voxlive.captions.data.model

import java.util.UUID

data class TranscriptSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val sourceLang: String,
    val targetLang: String,
    val audioSource: AudioSourceMode = AudioSourceMode.MICROPHONE,
    val segments: List<CaptionSegment> = emptyList()
) {
    val wordCount: Int
        get() = segments.sumOf { it.originalText.trim().split(Regex("\\s+")).count { w -> w.isNotBlank() } }

    val starredCount: Int
        get() = segments.count { it.isStarred }
}
