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
    val captionFontSizeSp: Float = 20f,
    val captionBold: Boolean = true,
    val captionBgOpacity: Float = 0.92f,
    val showTimestamps: Boolean = true,
    val showLatencyBadge: Boolean = true,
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
    val overlayFontSizeSp: Float = 16f,
    val overlayOpacity: Float = 0.86f,
    val overlayWidthPercent: Int = 92,
    val overlayShowOriginal: Boolean = true,
    val overlayLocked: Boolean = false,
    val overlayAutoLaunch: Boolean = false,
    val overlayCinemaMode: Boolean = true,
    val overlayBottomAnchor: Boolean = true,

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
