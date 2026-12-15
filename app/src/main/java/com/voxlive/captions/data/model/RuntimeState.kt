package com.voxlive.captions.data.model

enum class CaptureStatus {
    IDLE,
    STARTING,
    LISTENING,
    PAUSED,
    ERROR
}

data class VoskDownloadState(
    val modelId: String,
    val progress: Float = 0f,
    val isDownloading: Boolean = false,
    val isExtracting: Boolean = false,
    val error: String? = null
)

data class RuntimeState(
    val status: CaptureStatus = CaptureStatus.IDLE,
    val activeSessionId: String = "",
    val segments: List<CaptionSegment> = emptyList(),
    val partialOriginal: String = "",
    val partialTranslated: String = "",
    val detectedSourceLang: String = "",
    val rmsDb: Float = -60f,
    val waveformBars: List<Float> = List(32) { 0.06f },
    val soundTag: String = "",
    val lastLatencyMs: Long = 0L,
    val activeSpeechEngine: String = "",
    val activeTranslationEngine: String = "",
    val isOverlayVisible: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val currentSpeakerIndex: Int = 0
)
