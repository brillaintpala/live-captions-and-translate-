package com.voxlive.captions.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.voxlive.captions.data.model.AppSettings
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.DisplayMode
import com.voxlive.captions.data.model.GlossaryEntry
import com.voxlive.captions.data.model.SpeechEngineMode
import com.voxlive.captions.data.model.ThemeStyle
import com.voxlive.captions.data.model.TranslationMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.voxDataStore: DataStore<Preferences> by preferencesDataStore(name = "voxlive_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val SOURCE_LANG = stringPreferencesKey("source_lang")
        val TARGET_LANG = stringPreferencesKey("target_lang")
        val FAVORITE_LANGS = stringPreferencesKey("favorite_langs")
        val SPEECH_ENGINE = stringPreferencesKey("speech_engine")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val TRANSLATION_MODE = stringPreferencesKey("translation_mode")
        val DISPLAY_MODE = stringPreferencesKey("display_mode")
        val THEME_STYLE = stringPreferencesKey("theme_style")

        val CAPTION_FONT_SIZE = floatPreferencesKey("caption_font_size")
        val CAPTION_BOLD = booleanPreferencesKey("caption_bold")
        val CAPTION_BG_OPACITY = floatPreferencesKey("caption_bg_opacity")
        val SHOW_TIMESTAMPS = booleanPreferencesKey("show_timestamps")
        val SHOW_LATENCY = booleanPreferencesKey("show_latency")
        val SHOW_SOUND_TAGS = booleanPreferencesKey("show_sound_tags")
        val SHOW_SPEAKER_LABELS = booleanPreferencesKey("show_speaker_labels")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_SCROLL = booleanPreferencesKey("auto_scroll")

        val MUTE_BEEP = booleanPreferencesKey("mute_beep")
        val AUTO_RESTART = booleanPreferencesKey("auto_restart")
        val SMART_PUNCT = booleanPreferencesKey("smart_punct")
        val PROFANITY_FILTER = booleanPreferencesKey("profanity_filter")
        val VAD_THRESHOLD_DB = floatPreferencesKey("vad_threshold_db")
        val PARTIAL_DEBOUNCE_MS = longPreferencesKey("partial_debounce_ms")

        val OVERLAY_FONT_SIZE = floatPreferencesKey("overlay_font_size")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_WIDTH_PCT = intPreferencesKey("overlay_width_pct")
        val OVERLAY_SHOW_ORIGINAL = booleanPreferencesKey("overlay_show_original")
        val OVERLAY_LOCKED = booleanPreferencesKey("overlay_locked")
        val OVERLAY_AUTO_LAUNCH = booleanPreferencesKey("overlay_auto_launch")
        val OVERLAY_CINEMA_MODE = booleanPreferencesKey("overlay_cinema_mode")
        val OVERLAY_BOTTOM_ANCHOR = booleanPreferencesKey("overlay_bottom_anchor")

        val TTS_AUTO_LIVE = booleanPreferencesKey("tts_auto_live")
        val TTS_AUTO_CONVERSE = booleanPreferencesKey("tts_auto_converse")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")

        val LIBRE_URL = stringPreferencesKey("libre_url")
        val LIBRE_KEY = stringPreferencesKey("libre_key")
        val GLOSSARY_JSON = stringPreferencesKey("glossary_json")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
    }

    val settingsFlow: Flow<AppSettings> = context.voxDataStore.data.map { p ->
        AppSettings(
            sourceLang = p[Keys.SOURCE_LANG] ?: "en",
            targetLang = p[Keys.TARGET_LANG] ?: "es",
            favoriteLangs = p[Keys.FAVORITE_LANGS]?.split(",")?.filter { it.isNotBlank() }
                ?: AppSettings().favoriteLangs,
            speechEngine = enumOrDefault(p[Keys.SPEECH_ENGINE], SpeechEngineMode.ANDROID_FAST),
            audioSource = enumOrDefault(p[Keys.AUDIO_SOURCE], AudioSourceMode.MICROPHONE),
            translationMode = enumOrDefault(p[Keys.TRANSLATION_MODE], TranslationMode.AUTO_HYBRID),
            displayMode = enumOrDefault(p[Keys.DISPLAY_MODE], DisplayMode.BILINGUAL),
            themeStyle = enumOrDefault(p[Keys.THEME_STYLE], ThemeStyle.STUDIO_DARK),

            captionFontSizeSp = p[Keys.CAPTION_FONT_SIZE] ?: 20f,
            captionBold = p[Keys.CAPTION_BOLD] ?: true,
            captionBgOpacity = p[Keys.CAPTION_BG_OPACITY] ?: 0.92f,
            showTimestamps = p[Keys.SHOW_TIMESTAMPS] ?: true,
            showLatencyBadge = p[Keys.SHOW_LATENCY] ?: true,
            showSoundTags = p[Keys.SHOW_SOUND_TAGS] ?: true,
            showSpeakerLabels = p[Keys.SHOW_SPEAKER_LABELS] ?: false,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            autoScroll = p[Keys.AUTO_SCROLL] ?: true,

            muteBeepSound = p[Keys.MUTE_BEEP] ?: true,
            autoRestart = p[Keys.AUTO_RESTART] ?: true,
            smartPunctuation = p[Keys.SMART_PUNCT] ?: true,
            profanityFilter = p[Keys.PROFANITY_FILTER] ?: false,
            vadThresholdDb = p[Keys.VAD_THRESHOLD_DB] ?: -44f,
            partialTranslateDebounceMs = p[Keys.PARTIAL_DEBOUNCE_MS] ?: 160L,

            overlayFontSizeSp = p[Keys.OVERLAY_FONT_SIZE] ?: 16f,
            overlayOpacity = p[Keys.OVERLAY_OPACITY] ?: 0.86f,
            overlayWidthPercent = p[Keys.OVERLAY_WIDTH_PCT] ?: 92,
            overlayShowOriginal = p[Keys.OVERLAY_SHOW_ORIGINAL] ?: true,
            overlayLocked = p[Keys.OVERLAY_LOCKED] ?: false,
            overlayAutoLaunch = p[Keys.OVERLAY_AUTO_LAUNCH] ?: false,
            overlayCinemaMode = p[Keys.OVERLAY_CINEMA_MODE] ?: true,
            overlayBottomAnchor = p[Keys.OVERLAY_BOTTOM_ANCHOR] ?: true,

            ttsAutoSpeakLive = p[Keys.TTS_AUTO_LIVE] ?: false,
            ttsAutoSpeakConverse = p[Keys.TTS_AUTO_CONVERSE] ?: true,
            ttsSpeechRate = p[Keys.TTS_RATE] ?: 1.0f,
            ttsPitch = p[Keys.TTS_PITCH] ?: 1.0f,

            customLibreTranslateUrl = p[Keys.LIBRE_URL] ?: "",
            customLibreTranslateApiKey = p[Keys.LIBRE_KEY] ?: "",
            glossary = decodeGlossary(p[Keys.GLOSSARY_JSON]),
            autoSaveSessions = p[Keys.AUTO_SAVE] ?: true
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.voxDataStore.edit { p ->
            val current = AppSettings(
                sourceLang = p[Keys.SOURCE_LANG] ?: "en",
                targetLang = p[Keys.TARGET_LANG] ?: "es",
                favoriteLangs = p[Keys.FAVORITE_LANGS]?.split(",")?.filter { it.isNotBlank() }
                    ?: AppSettings().favoriteLangs,
                speechEngine = enumOrDefault(p[Keys.SPEECH_ENGINE], SpeechEngineMode.ANDROID_FAST),
                audioSource = enumOrDefault(p[Keys.AUDIO_SOURCE], AudioSourceMode.MICROPHONE),
                translationMode = enumOrDefault(p[Keys.TRANSLATION_MODE], TranslationMode.AUTO_HYBRID),
                displayMode = enumOrDefault(p[Keys.DISPLAY_MODE], DisplayMode.BILINGUAL),
                themeStyle = enumOrDefault(p[Keys.THEME_STYLE], ThemeStyle.STUDIO_DARK),
                captionFontSizeSp = p[Keys.CAPTION_FONT_SIZE] ?: 20f,
                captionBold = p[Keys.CAPTION_BOLD] ?: true,
                captionBgOpacity = p[Keys.CAPTION_BG_OPACITY] ?: 0.92f,
                showTimestamps = p[Keys.SHOW_TIMESTAMPS] ?: true,
                showLatencyBadge = p[Keys.SHOW_LATENCY] ?: true,
                showSoundTags = p[Keys.SHOW_SOUND_TAGS] ?: true,
                showSpeakerLabels = p[Keys.SHOW_SPEAKER_LABELS] ?: false,
                keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
                autoScroll = p[Keys.AUTO_SCROLL] ?: true,
                muteBeepSound = p[Keys.MUTE_BEEP] ?: true,
                autoRestart = p[Keys.AUTO_RESTART] ?: true,
                smartPunctuation = p[Keys.SMART_PUNCT] ?: true,
                profanityFilter = p[Keys.PROFANITY_FILTER] ?: false,
                vadThresholdDb = p[Keys.VAD_THRESHOLD_DB] ?: -44f,
                partialTranslateDebounceMs = p[Keys.PARTIAL_DEBOUNCE_MS] ?: 160L,
                overlayFontSizeSp = p[Keys.OVERLAY_FONT_SIZE] ?: 16f,
                overlayOpacity = p[Keys.OVERLAY_OPACITY] ?: 0.86f,
                overlayWidthPercent = p[Keys.OVERLAY_WIDTH_PCT] ?: 92,
                overlayShowOriginal = p[Keys.OVERLAY_SHOW_ORIGINAL] ?: true,
                overlayLocked = p[Keys.OVERLAY_LOCKED] ?: false,
                overlayAutoLaunch = p[Keys.OVERLAY_AUTO_LAUNCH] ?: false,
                overlayCinemaMode = p[Keys.OVERLAY_CINEMA_MODE] ?: true,
                overlayBottomAnchor = p[Keys.OVERLAY_BOTTOM_ANCHOR] ?: true,
                ttsAutoSpeakLive = p[Keys.TTS_AUTO_LIVE] ?: false,
                ttsAutoSpeakConverse = p[Keys.TTS_AUTO_CONVERSE] ?: true,
                ttsSpeechRate = p[Keys.TTS_RATE] ?: 1.0f,
                ttsPitch = p[Keys.TTS_PITCH] ?: 1.0f,
                customLibreTranslateUrl = p[Keys.LIBRE_URL] ?: "",
                customLibreTranslateApiKey = p[Keys.LIBRE_KEY] ?: "",
                glossary = decodeGlossary(p[Keys.GLOSSARY_JSON]),
                autoSaveSessions = p[Keys.AUTO_SAVE] ?: true
            )
            val next = transform(current)
            p[Keys.SOURCE_LANG] = next.sourceLang
            p[Keys.TARGET_LANG] = next.targetLang
            p[Keys.FAVORITE_LANGS] = next.favoriteLangs.distinct().take(12).joinToString(",")
            p[Keys.SPEECH_ENGINE] = next.speechEngine.name
            p[Keys.AUDIO_SOURCE] = next.audioSource.name
            p[Keys.TRANSLATION_MODE] = next.translationMode.name
            p[Keys.DISPLAY_MODE] = next.displayMode.name
            p[Keys.THEME_STYLE] = next.themeStyle.name

            p[Keys.CAPTION_FONT_SIZE] = next.captionFontSizeSp
            p[Keys.CAPTION_BOLD] = next.captionBold
            p[Keys.CAPTION_BG_OPACITY] = next.captionBgOpacity
            p[Keys.SHOW_TIMESTAMPS] = next.showTimestamps
            p[Keys.SHOW_LATENCY] = next.showLatencyBadge
            p[Keys.SHOW_SOUND_TAGS] = next.showSoundTags
            p[Keys.SHOW_SPEAKER_LABELS] = next.showSpeakerLabels
            p[Keys.KEEP_SCREEN_ON] = next.keepScreenOn
            p[Keys.AUTO_SCROLL] = next.autoScroll

            p[Keys.MUTE_BEEP] = next.muteBeepSound
            p[Keys.AUTO_RESTART] = next.autoRestart
            p[Keys.SMART_PUNCT] = next.smartPunctuation
            p[Keys.PROFANITY_FILTER] = next.profanityFilter
            p[Keys.VAD_THRESHOLD_DB] = next.vadThresholdDb
            p[Keys.PARTIAL_DEBOUNCE_MS] = next.partialTranslateDebounceMs

            p[Keys.OVERLAY_FONT_SIZE] = next.overlayFontSizeSp
            p[Keys.OVERLAY_OPACITY] = next.overlayOpacity
            p[Keys.OVERLAY_WIDTH_PCT] = next.overlayWidthPercent
            p[Keys.OVERLAY_SHOW_ORIGINAL] = next.overlayShowOriginal
            p[Keys.OVERLAY_LOCKED] = next.overlayLocked
            p[Keys.OVERLAY_AUTO_LAUNCH] = next.overlayAutoLaunch
            p[Keys.OVERLAY_CINEMA_MODE] = next.overlayCinemaMode
            p[Keys.OVERLAY_BOTTOM_ANCHOR] = next.overlayBottomAnchor

            p[Keys.TTS_AUTO_LIVE] = next.ttsAutoSpeakLive
            p[Keys.TTS_AUTO_CONVERSE] = next.ttsAutoSpeakConverse
            p[Keys.TTS_RATE] = next.ttsSpeechRate
            p[Keys.TTS_PITCH] = next.ttsPitch

            p[Keys.LIBRE_URL] = next.customLibreTranslateUrl
            p[Keys.LIBRE_KEY] = next.customLibreTranslateApiKey
            p[Keys.GLOSSARY_JSON] = encodeGlossary(next.glossary)
            p[Keys.AUTO_SAVE] = next.autoSaveSessions
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    private fun encodeGlossary(items: List<GlossaryEntry>): String {
        val arr = JSONArray()
        items.forEach {
            val obj = JSONObject()
            obj.put("find", it.find)
            obj.put("replace", it.replace)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeGlossary(raw: String?): List<GlossaryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val find = obj.optString("find")
                    val replace = obj.optString("replace")
                    if (find.isNotBlank()) add(GlossaryEntry(find, replace))
                }
            }
        }.getOrDefault(emptyList())
    }
}
