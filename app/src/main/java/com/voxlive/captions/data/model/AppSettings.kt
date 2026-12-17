package com.voxlive.captions.data.model

enum class SpeechEngineMode(val label: String, val subtitle: String) {
    ANDROID_FAST("Fast Speech", "Zero-setup streaming · Best accuracy"),
    ANDROID_ON_DEVICE("On-Device OS", "Android 12+ offline system pack"),
    VOSK_OFFLINE("Vosk Offline", "Zero-beep PCM · Works for app audio")
}

enum class AudioSourceMode(val label: String) {
    MICROPHONE("Mic"),
    INTERNAL_AUDIO("App Audio")
}

enum class TranslationMode(val label: String, val subtitle: String) {
    AUTO_HYBRID("Smart Hybrid", "ML Kit offline first, free online fallback"),
    OFFLINE_ONLY("Offline Only", "100% private Google ML Kit on-device"),
    ONLINE_FAST("Online Fallback", "MyMemory or custom LibreTranslate"),
    OFF("Captions Only", "Disable translation for lowest latency")
}

enum class DisplayMode(val label: String) {
    BILINGUAL("Bilingual"),
    TRANSLATED_ONLY("Translated"),
    ORIGINAL_ONLY("Original")
}

enum class ThemeStyle(val label: String) {
    STUDIO_DARK("Studio Dark"),
    OLED_BLACK("OLED Black"),
    LIGHT("Daylight")
}

data class GlossaryEntry(
    val find: String,
    val replace: String
)

data class AppSettings(
    val sourceLang: String = "en",
    val targetLang: String = "es",
    val favoriteLangs: List<String> = listOf("en", "hi", "ml", "ta", "es", "fr", "ar", "ja", "zh", "de"),
    val speechEngine: SpeechEngineMode = SpeechEngineMode.ANDROID_FAST,
    val audioSource: AudioSourceMode = AudioSourceMode.MICROPHONE,
    val translationMode: TranslationMode = TranslationMode.AUTO_HYBRID,
    val displayMode: DisplayMode = DisplayMode.BILINGUAL,
    val themeStyle: ThemeStyle = ThemeStyle.STUDIO_DARK,

    // Caption presentation
    val captionFontSizeSp: Float = 15f,
    val captionBold: Boolean = false,
    val captionBgOpacity: Float = 1.0f,
    val showTimestamps: Boolean = true,
    val showLatencyBadge: Boolean = false,
    val showSoundTags: Boolean = true,
    val showSpeakerLabels: Boolean = false,
    val keepScreenOn: Boolean = true,
    val autoScroll: Boolean = true,

    // Speech tuning
    val muteBeepSound: Boolean = true,
    val autoRestart: Boolean = true,
    val smartPunctuation: Boolean = true,
    val profanityFilter: Boolean = false,
    val vadThresholdDb: Float = -44f,
    val partialTranslateDebounceMs: Long = 160L,

    // Floating overlay
    val overlayFontSizeSp: Float = 13f,
    val overlayOpacity: Float = 0.80f,
    val overlayWidthPercent: Int = 88,
    val overlayShowOriginal: Boolean = true,
    val overlayLocked: Boolean = false,
    val overlayAutoLaunch: Boolean = false,
    val overlayCinemaMode: Boolean = true,
    val overlayBottomAnchor: Boolean = true,

    // NewPipe Direct Player subtitle & playback customization
    val ytSubOffsetX: Float = 0f,
    val ytSubOffsetY: Float = -0.08f,
    val ytSubFontSizeSp: Float = 12.5f,
    val ytSubBgOpacity: Float = 0.72f,
    val ytSubTextColorHex: String = "#FFFFFF",
    val ytSubOriginalColorHex: String = "#D4D4D8",
    val ytSubShowOriginal: Boolean = true,
    val ytSubShowTranslated: Boolean = true,
    val ytSubBold: Boolean = false,
    val ytSubShadow: Boolean = true,
    val ytSubMaxLines: Int = 2,
    val ytSubLineSpacingSp: Float = 1.0f,
    val ytSubPaddingH: Int = 8,
    val ytSubCornerRadius: Int = 6,
    val ytSubWidthPct: Int = 88,
    val ytSubAlign: String = "CENTER",
    val ytSubLocked: Boolean = false,
    val ytSubSyncOffsetMs: Long = 0L,
    val ytPlaybackSpeed: Float = 1.0f,
    val ytRepeatVideo: Boolean = false,
    val ytAutoScrollTranscript: Boolean = true,
    val ytCompactTranscript: Boolean = true,
    val ytTranslateMode: String = "MLKIT", // OFF, MLKIT, HYBRID, YT_TLANG
    val ytResizeMode: String = "FIT",      // FIT, FILL, ZOOM
    val ytVoskFallbackEnabled: Boolean = false,

    // AI Voice Dubbing (NVIDIA MagpieTTS free API + downloadable offline Sherpa-ONNX neural voices)
    val nvidiaApiKey: String = "",
    val nvidiaLlmModel: String = "nvidia/nemotron-3.5-lightning-30b-a3b",
    val nvidiaTtsVoice: String = "Magpie-Multilingual.EN-US.Aria",
    val ytDubEnabled: Boolean = false,
    val ytDubProvider: String = "AUTO",    // AUTO, NVIDIA, SHERPA, SYSTEM
    val ytDubOriginalVolume: Float = 0.0f,  // Default 0% muted so original & AI dub never talk over each other!
    val ytDubSpeedMatch: Boolean = true,
    val ytSelectedVoicePackId: String = "supertonic-3-int8",
    val ytSelectedSpeakerId: Int = 0,

    // Smart AI Lecture Cutter (independent toggles + BLUE segment timeline rule)
    val ytCutEnabled: Boolean = false,
    val ytShowBlueSegments: Boolean = true,
    val ytUseSponsorBlock: Boolean = true,
    val ytCutSensitivity: Float = 0.55f,

    // TTS / Voice Interpreter
    val ttsAutoSpeakLive: Boolean = false,
    val ttsAutoSpeakConverse: Boolean = true,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,

    // Custom online endpoint (optional LibreTranslate)
    val customLibreTranslateUrl: String = "",
    val customLibreTranslateApiKey: String = "",

    // Glossary replacements
    val glossary: List<GlossaryEntry> = emptyList(),

    // Speaker counter for manual turn-taking
    val autoSaveSessions: Boolean = true
)
