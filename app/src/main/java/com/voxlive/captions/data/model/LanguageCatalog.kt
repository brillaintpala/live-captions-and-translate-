package com.voxlive.captions.data.model

data class LanguageInfo(
    val code: String,              // ISO 639-1 (e.g. "en", "ml", "hi", "es")
    val bcp47: String,             // Locale tag for Android SpeechRecognizer / TTS (e.g. "en-US", "ml-IN")
    val name: String,              // English display name
    val nativeName: String,        // Native script name
    val mlKitSupported: Boolean,   // Offline on-device neural translation via Google ML Kit
    val isRtl: Boolean = false
)

data class VoskModelSpec(
    val id: String,
    val langCode: String,
    val displayName: String,
    val nativeName: String,
    val sizeMb: Int,
    val url: String,
    val license: String,
    val note: String = ""
)

object LanguageCatalog {

    const val AUTO_DETECT_CODE = "auto"

    val autoDetectOption = LanguageInfo(
        code = AUTO_DETECT_CODE,
        bcp47 = "",
        name = "Auto Detect",
        nativeName = "Auto",
        mlKitSupported = true
    )

    // 59 ML Kit on-device offline languages + popular global & Indic languages via online fallback
    val languages: List<LanguageInfo> = listOf(
        LanguageInfo("en", "en-US", "English (US)", "English", true),
        LanguageInfo("en-IN", "en-IN", "English (India)", "English (IN)", true),
        LanguageInfo("en-GB", "en-GB", "English (UK)", "English (UK)", true),
        LanguageInfo("ml", "ml-IN", "Malayalam", "മലയാളം", false),
        LanguageInfo("hi", "hi-IN", "Hindi", "हिन्दी", true),
        LanguageInfo("ta", "ta-IN", "Tamil", "தமிழ்", true),
        LanguageInfo("te", "te-IN", "Telugu", "తెలుగు", true),
        LanguageInfo("kn", "kn-IN", "Kannada", "ಕನ್ನಡ", true),
        LanguageInfo("bn", "bn-IN", "Bengali", "বাংলা", true),
        LanguageInfo("gu", "gu-IN", "Gujarati", "ગુજરાતી", true),
        LanguageInfo("mr", "mr-IN", "Marathi", "मराठी", true),
        LanguageInfo("ur", "ur-PK", "Urdu", "اردو", true, isRtl = true),
        LanguageInfo("pa", "pa-IN", "Punjabi", "ਪੰਜਾਬੀ", false),
        LanguageInfo("ne", "ne-NP", "Nepali", "नेपाली", false),
        LanguageInfo("si", "si-LK", "Sinhala", "සිංහල", false),
        LanguageInfo("es", "es-ES", "Spanish", "Español", true),
        LanguageInfo("fr", "fr-FR", "French", "Français", true),
        LanguageInfo("de", "de-DE", "German", "Deutsch", true),
        LanguageInfo("pt", "pt-BR", "Portuguese", "Português", true),
        LanguageInfo("it", "it-IT", "Italian", "Italiano", true),
        LanguageInfo("ja", "ja-JP", "Japanese", "日本語", true),
        LanguageInfo("ko", "ko-KR", "Korean", "한국어", true),
        LanguageInfo("zh", "zh-CN", "Chinese (Simplified)", "中文 (简体)", true),
        LanguageInfo("ar", "ar-SA", "Arabic", "العربية", true, isRtl = true),
        LanguageInfo("ru", "ru-RU", "Russian", "Русский", true),
        LanguageInfo("tr", "tr-TR", "Turkish", "Türkçe", true),
        LanguageInfo("nl", "nl-NL", "Dutch", "Nederlands", true),
        LanguageInfo("pl", "pl-PL", "Polish", "Polski", true),
        LanguageInfo("uk", "uk-UA", "Ukrainian", "Українська", true),
        LanguageInfo("vi", "vi-VN", "Vietnamese", "Tiếng Việt", true),
        LanguageInfo("th", "th-TH", "Thai", "ไทย", true),
        LanguageInfo("id", "id-ID", "Indonesian", "Bahasa Indonesia", true),
        LanguageInfo("ms", "ms-MY", "Malay", "Bahasa Melayu", true),
        LanguageInfo("tl", "fil-PH", "Filipino / Tagalog", "Tagalog", true),
        LanguageInfo("fa", "fa-IR", "Persian (Farsi)", "فارسی", true, isRtl = true),
        LanguageInfo("he", "he-IL", "Hebrew", "עברית", true, isRtl = true),
        LanguageInfo("el", "el-GR", "Greek", "Ελληνικά", true),
        LanguageInfo("sv", "sv-SE", "Swedish", "Svenska", true),
        LanguageInfo("no", "nb-NO", "Norwegian", "Norsk", true),
        LanguageInfo("da", "da-DK", "Danish", "Dansk", true),
        LanguageInfo("fi", "fi-FI", "Finnish", "Suomi", true),
        LanguageInfo("cs", "cs-CZ", "Czech", "Čeština", true),
        LanguageInfo("sk", "sk-SK", "Slovak", "Slovenčina", true),
        LanguageInfo("ro", "ro-RO", "Romanian", "Română", true),
        LanguageInfo("hu", "hu-HU", "Hungarian", "Magyar", true),
        LanguageInfo("bg", "bg-BG", "Bulgarian", "Български", true),
        LanguageInfo("hr", "hr-HR", "Croatian", "Hrvatski", true),
        LanguageInfo("sl", "sl-SI", "Slovenian", "Slovenščina", true),
        LanguageInfo("sr", "sr-RS", "Serbian", "Српски", false),
        LanguageInfo("ca", "ca-ES", "Catalan", "Català", true),
        LanguageInfo("af", "af-ZA", "Afrikaans", "Afrikaans", true),
        LanguageInfo("sw", "sw-KE", "Swahili", "Kiswahili", true),
        LanguageInfo("sq", "sq-AL", "Albanian", "Shqip", true),
        LanguageInfo("be", "be-BY", "Belarusian", "Беларуская", true),
        LanguageInfo("et", "et-EE", "Estonian", "Eesti", true),
        LanguageInfo("gl", "gl-ES", "Galician", "Galego", true),
        LanguageInfo("ka", "ka-GE", "Georgian", "ქართული", true),
        LanguageInfo("ht", "ht-HT", "Haitian Creole", "Kreyòl", true),
        LanguageInfo("is", "is-IS", "Icelandic", "Íslenska", true),
        LanguageInfo("ga", "ga-IE", "Irish", "Gaeilge", true),
        LanguageInfo("lv", "lv-LV", "Latvian", "Latviešu", true),
        LanguageInfo("lt", "lt-LT", "Lithuanian", "Lietuvių", true),
        LanguageInfo("mk", "mk-MK", "Macedonian", "Македонски", true),
        LanguageInfo("mt", "mt-MT", "Maltese", "Malti", true),
        LanguageInfo("cy", "cy-GB", "Welsh", "Cymraeg", true),
        LanguageInfo("eo", "eo", "Esperanto", "Esperanto", true),
        LanguageInfo("my", "my-MM", "Burmese", "မြန်မာ", false),
        LanguageInfo("km", "km-KH", "Khmer", "ខ្មែរ", false),
        LanguageInfo("am", "am-ET", "Amharic", "አማርኛ", false),
        LanguageInfo("az", "az-AZ", "Azerbaijani", "Azərbaycan", false),
        LanguageInfo("kk", "kk-KZ", "Kazakh", "Қазақ", false),
        LanguageInfo("uz", "uz-UZ", "Uzbek", "Oʻzbek", false)
    )

    val mlKitLanguages: List<LanguageInfo> by lazy {
        languages.filter { it.mlKitSupported && !it.code.contains("-") }
    }

    // Verified official small Vosk offline streaming acoustic models from alphacephei.com/vosk/models
    val voskModels: List<VoskModelSpec> = listOf(
        VoskModelSpec(
            id = "vosk-model-small-en-us-0.15",
            langCode = "en",
            displayName = "English (US)",
            nativeName = "English",
            sizeMb = 40,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            license = "Apache 2.0",
            note = "Best general English · Fast"
        ),
        VoskModelSpec(
            id = "vosk-model-small-en-in-0.4",
            langCode = "en-IN",
            displayName = "English (India)",
            nativeName = "English (IN)",
            sizeMb = 36,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip",
            license = "Apache 2.0",
            note = "Indian English accent model"
        ),
        VoskModelSpec(
            id = "vosk-model-small-hi-0.22",
            langCode = "hi",
            displayName = "Hindi",
            nativeName = "हिन्दी",
            sizeMb = 42,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-es-0.42",
            langCode = "es",
            displayName = "Spanish",
            nativeName = "Español",
            sizeMb = 39,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-fr-0.22",
            langCode = "fr",
            displayName = "French",
            nativeName = "Français",
            sizeMb = 41,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-de-0.15",
            langCode = "de",
            displayName = "German",
            nativeName = "Deutsch",
            sizeMb = 45,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-pt-0.3",
            langCode = "pt",
            displayName = "Portuguese / BR",
            nativeName = "Português",
            sizeMb = 31,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-pt-0.3.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-it-0.22",
            langCode = "it",
            displayName = "Italian",
            nativeName = "Italiano",
            sizeMb = 48,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-it-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-ru-0.22",
            langCode = "ru",
            displayName = "Russian",
            nativeName = "Русский",
            sizeMb = 45,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-cn-0.22",
            langCode = "zh",
            displayName = "Chinese (Mandarin)",
            nativeName = "中文",
            sizeMb = 42,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-cn-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-ja-0.22",
            langCode = "ja",
            displayName = "Japanese",
            nativeName = "日本語",
            sizeMb = 48,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ja-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-ko-0.22",
            langCode = "ko",
            displayName = "Korean",
            nativeName = "한국어",
            sizeMb = 82,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-ko-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-tr-0.3",
            langCode = "tr",
            displayName = "Turkish",
            nativeName = "Türkçe",
            sizeMb = 35,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-tr-0.3.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-nl-0.22",
            langCode = "nl",
            displayName = "Dutch",
            nativeName = "Nederlands",
            sizeMb = 39,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-nl-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-vn-0.4",
            langCode = "vi",
            displayName = "Vietnamese",
            nativeName = "Tiếng Việt",
            sizeMb = 32,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-vn-0.4.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-pl-0.22",
            langCode = "pl",
            displayName = "Polish",
            nativeName = "Polski",
            sizeMb = 50,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-pl-0.22.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-uk-v3-nano",
            langCode = "uk",
            displayName = "Ukrainian",
            nativeName = "Українська",
            sizeMb = 73,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-uk-v3-nano.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-fa-0.42",
            langCode = "fa",
            displayName = "Persian (Farsi)",
            nativeName = "فارسی",
            sizeMb = 53,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-gu-0.42",
            langCode = "gu",
            displayName = "Gujarati",
            nativeName = "ગુજરાતી",
            sizeMb = 100,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-gu-0.42.zip",
            license = "Apache 2.0"
        ),
        VoskModelSpec(
            id = "vosk-model-small-te-0.42",
            langCode = "te",
            displayName = "Telugu",
            nativeName = "తెలుగు",
            sizeMb = 58,
            url = "https://alphacephei.com/vosk/models/vosk-model-small-te-0.42.zip",
            license = "Apache 2.0"
        )
    )

    fun findByCode(code: String): LanguageInfo {
        if (code == AUTO_DETECT_CODE) return autoDetectOption
        val exact = languages.firstOrNull { it.code.equals(code, ignoreCase = true) }
        if (exact != null) return exact
        val base = baseLangCode(code)
        return languages.firstOrNull { baseLangCode(it.code).equals(base, ignoreCase = true) }
            ?: LanguageInfo(code, code, code.uppercase(), code.uppercase(), false)
    }

    /** Returns normalized ISO 639-1 base code used by ML Kit and online APIs (e.g. "en-IN" -> "en"). */
    fun baseLangCode(code: String): String {
        val trimmed = code.trim()
        if (trimmed.equals(AUTO_DETECT_CODE, ignoreCase = true)) return AUTO_DETECT_CODE
        val idx = trimmed.indexOfAny(charArrayOf('-', '_'))
        return (if (idx > 0) trimmed.substring(0, idx) else trimmed).lowercase()
    }

    fun isMlKitSupported(code: String): Boolean {
        val base = baseLangCode(code)
        return mlKitLanguages.any { it.code == base }
    }

    fun findVoskModelForLang(code: String): VoskModelSpec? {
        voskModels.firstOrNull { it.langCode.equals(code, ignoreCase = true) }?.let { return it }
        val base = baseLangCode(code)
        return voskModels.firstOrNull { baseLangCode(it.langCode) == base }
    }

    fun search(query: String, includeAuto: Boolean = false): List<LanguageInfo> {
        val baseList = if (includeAuto) listOf(autoDetectOption) + languages else languages
        val q = query.trim().lowercase()
        if (q.isEmpty()) return baseList
        return baseList.filter {
            it.name.lowercase().contains(q) ||
                it.nativeName.lowercase().contains(q) ||
                it.code.lowercase().contains(q)
        }
    }
}
