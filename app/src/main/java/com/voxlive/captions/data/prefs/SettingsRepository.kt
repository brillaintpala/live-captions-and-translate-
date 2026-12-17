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

        val YT_SUB_OFFSET_X = floatPreferencesKey("yt_sub_offset_x")
        val YT_SUB_OFFSET_Y = floatPreferencesKey("yt_sub_offset_y")
        val YT_SUB_FONT_SIZE = floatPreferencesKey("yt_sub_font_size")
        val YT_SUB_BG_OPACITY = floatPreferencesKey("yt_sub_bg_opacity")
        val YT_SUB_TEXT_COLOR = stringPreferencesKey("yt_sub_text_color")
        val YT_SUB_ORIG_COLOR = stringPreferencesKey("yt_sub_orig_color")
        val YT_SUB_SHOW_ORIG = booleanPreferencesKey("yt_sub_show_orig")
        val YT_SUB_SHOW_TRANS = booleanPreferencesKey("yt_sub_show_trans")
        val YT_SUB_BOLD = booleanPreferencesKey("yt_sub_bold")
        val YT_SUB_SHADOW = booleanPreferencesKey("yt_sub_shadow")
        val YT_SUB_MAX_LINES = intPreferencesKey("yt_sub_max_lines")
        val YT_SUB_LINE_SPACING = floatPreferencesKey("yt_sub_line_spacing")
        val YT_SUB_PADDING_H = intPreferencesKey("yt_sub_padding_h")
        val YT_SUB_CORNER_RADIUS = intPreferencesKey("yt_sub_corner_radius")
        val YT_SUB_WIDTH_PCT = intPreferencesKey("yt_sub_width_pct")
        val YT_SUB_ALIGN = stringPreferencesKey("yt_sub_align")
        val YT_SUB_LOCKED = booleanPreferencesKey("yt_sub_locked")
        val YT_SUB_SYNC_OFFSET_MS = longPreferencesKey("yt_sub_sync_offset_ms")
        val YT_PLAYBACK_SPEED = floatPreferencesKey("yt_playback_speed")
        val YT_REPEAT_VIDEO = booleanPreferencesKey("yt_repeat_video")
        val YT_AUTO_SCROLL = booleanPreferencesKey("yt_auto_scroll")
        val YT_COMPACT_TRANSCRIPT = booleanPreferencesKey("yt_compact_transcript")
        val YT_TRANSLATE_MODE = stringPreferencesKey("yt_translate_mode")
        val YT_RESIZE_MODE = stringPreferencesKey("yt_resize_mode")
        val YT_VOSK_FALLBACK = booleanPreferencesKey("yt_vosk_fallback")

        val NVIDIA_API_KEY = stringPreferencesKey("nvidia_api_key")
        val NVIDIA_LLM_MODEL = stringPreferencesKey("nvidia_llm_model")
        val NVIDIA_TTS_VOICE = stringPreferencesKey("nvidia_tts_voice")
        val YT_DUB_ENABLED = booleanPreferencesKey("yt_dub_enabled")
        val YT_DUB_PROVIDER = stringPreferencesKey("yt_dub_provider")
        val YT_DUB_ORIG_VOL = floatPreferencesKey("yt_dub_orig_vol")
        val YT_DUB_SPEED_MATCH = booleanPreferencesKey("yt_dub_speed_match")
        val YT_VOICE_PACK_ID = stringPreferencesKey("yt_voice_pack_id")
        val YT_SPEAKER_ID = intPreferencesKey("yt_speaker_id")

        val YT_CUT_ENABLED = booleanPreferencesKey("yt_cut_enabled")
        val YT_SHOW_BLUE_SEGS = booleanPreferencesKey("yt_show_blue_segs")
        val YT_USE_SPONSORBLOCK = booleanPreferencesKey("yt_use_sponsorblock")
        val YT_CUT_SENSITIVITY = floatPreferencesKey("yt_cut_sensitivity")

        val TTS_AUTO_LIVE = booleanPreferencesKey("tts_auto_live")
        val TTS_AUTO_CONVERSE = booleanPreferencesKey("tts_auto_converse")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")

        val LIBRE_URL = stringPreferencesKey("libre_url")
        val LIBRE_KEY = stringPreferencesKey("libre_key")
        val GLOSSARY_JSON = stringPreferencesKey("glossary_json")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
    }

    val settingsFlow: Flow<AppSettings> = context.voxDataStore.data.map(::readFromPrefs)

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.voxDataStore.edit { p ->
            val next = transform(readFromPrefs(p))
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

            p[Keys.YT_SUB_OFFSET_X] = next.ytSubOffsetX
            p[Keys.YT_SUB_OFFSET_Y] = next.ytSubOffsetY
            p[Keys.YT_SUB_FONT_SIZE] = next.ytSubFontSizeSp
            p[Keys.YT_SUB_BG_OPACITY] = next.ytSubBgOpacity
            p[Keys.YT_SUB_TEXT_COLOR] = next.ytSubTextColorHex
            p[Keys.YT_SUB_ORIG_COLOR] = next.ytSubOriginalColorHex
            p[Keys.YT_SUB_SHOW_ORIG] = next.ytSubShowOriginal
            p[Keys.YT_SUB_SHOW_TRANS] = next.ytSubShowTranslated
            p[Keys.YT_SUB_BOLD] = next.ytSubBold
            p[Keys.YT_SUB_SHADOW] = next.ytSubShadow
            p[Keys.YT_SUB_MAX_LINES] = next.ytSubMaxLines
            p[Keys.YT_SUB_LINE_SPACING] = next.ytSubLineSpacingSp
            p[Keys.YT_SUB_PADDING_H] = next.ytSubPaddingH
            p[Keys.YT_SUB_CORNER_RADIUS] = next.ytSubCornerRadius
            p[Keys.YT_SUB_WIDTH_PCT] = next.ytSubWidthPct
            p[Keys.YT_SUB_ALIGN] = next.ytSubAlign
            p[Keys.YT_SUB_LOCKED] = next.ytSubLocked
            p[Keys.YT_SUB_SYNC_OFFSET_MS] = next.ytSubSyncOffsetMs
            p[Keys.YT_PLAYBACK_SPEED] = next.ytPlaybackSpeed
            p[Keys.YT_REPEAT_VIDEO] = next.ytRepeatVideo
            p[Keys.YT_AUTO_SCROLL] = next.ytAutoScrollTranscript
            p[Keys.YT_COMPACT_TRANSCRIPT] = next.ytCompactTranscript
            p[Keys.YT_TRANSLATE_MODE] = next.ytTranslateMode
            p[Keys.YT_RESIZE_MODE] = next.ytResizeMode
            p[Keys.YT_VOSK_FALLBACK] = next.ytVoskFallbackEnabled

            p[Keys.NVIDIA_API_KEY] = next.nvidiaApiKey.trim()
            p[Keys.NVIDIA_LLM_MODEL] = com.voxlive.captions.engine.ai.NvidiaNimClient.sanitizeModelId(next.nvidiaLlmModel)
            p[Keys.NVIDIA_TTS_VOICE] = next.nvidiaTtsVoice
            p[Keys.YT_DUB_ENABLED] = next.ytDubEnabled
            p[Keys.YT_DUB_PROVIDER] = next.ytDubProvider
            p[Keys.YT_DUB_ORIG_VOL] = next.ytDubOriginalVolume.coerceIn(0f, 1f)
            p[Keys.YT_DUB_SPEED_MATCH] = next.ytDubSpeedMatch
            p[Keys.YT_VOICE_PACK_ID] = next.ytSelectedVoicePackId
            p[Keys.YT_SPEAKER_ID] = next.ytSelectedSpeakerId.coerceAtLeast(0)

            p[Keys.YT_CUT_ENABLED] = next.ytCutEnabled
            p[Keys.YT_SHOW_BLUE_SEGS] = next.ytShowBlueSegments
            p[Keys.YT_USE_SPONSORBLOCK] = next.ytUseSponsorBlock
            p[Keys.YT_CUT_SENSITIVITY] = next.ytCutSensitivity.coerceIn(0.2f, 0.9f)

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

    private fun readFromPrefs(p: Preferences): AppSettings {
        val d = AppSettings()
        return AppSettings(
            sourceLang = p[Keys.SOURCE_LANG] ?: d.sourceLang,
            targetLang = p[Keys.TARGET_LANG] ?: d.targetLang,
            favoriteLangs = p[Keys.FAVORITE_LANGS]?.split(",")?.filter { it.isNotBlank() } ?: d.favoriteLangs,
            speechEngine = enumOrDefault(p[Keys.SPEECH_ENGINE], d.speechEngine),
            audioSource = enumOrDefault(p[Keys.AUDIO_SOURCE], d.audioSource),
            translationMode = enumOrDefault(p[Keys.TRANSLATION_MODE], d.translationMode),
            displayMode = enumOrDefault(p[Keys.DISPLAY_MODE], d.displayMode),
            themeStyle = enumOrDefault(p[Keys.THEME_STYLE], d.themeStyle),

            captionFontSizeSp = p[Keys.CAPTION_FONT_SIZE] ?: d.captionFontSizeSp,
            captionBold = p[Keys.CAPTION_BOLD] ?: d.captionBold,
            captionBgOpacity = p[Keys.CAPTION_BG_OPACITY] ?: d.captionBgOpacity,
            showTimestamps = p[Keys.SHOW_TIMESTAMPS] ?: d.showTimestamps,
            showLatencyBadge = p[Keys.SHOW_LATENCY] ?: d.showLatencyBadge,
            showSoundTags = p[Keys.SHOW_SOUND_TAGS] ?: d.showSoundTags,
            showSpeakerLabels = p[Keys.SHOW_SPEAKER_LABELS] ?: d.showSpeakerLabels,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: d.keepScreenOn,
            autoScroll = p[Keys.AUTO_SCROLL] ?: d.autoScroll,

            muteBeepSound = p[Keys.MUTE_BEEP] ?: d.muteBeepSound,
            autoRestart = p[Keys.AUTO_RESTART] ?: d.autoRestart,
            smartPunctuation = p[Keys.SMART_PUNCT] ?: d.smartPunctuation,
            profanityFilter = p[Keys.PROFANITY_FILTER] ?: d.profanityFilter,
            vadThresholdDb = p[Keys.VAD_THRESHOLD_DB] ?: d.vadThresholdDb,
            partialTranslateDebounceMs = p[Keys.PARTIAL_DEBOUNCE_MS] ?: d.partialTranslateDebounceMs,

            overlayFontSizeSp = p[Keys.OVERLAY_FONT_SIZE] ?: d.overlayFontSizeSp,
            overlayOpacity = p[Keys.OVERLAY_OPACITY] ?: d.overlayOpacity,
            overlayWidthPercent = p[Keys.OVERLAY_WIDTH_PCT] ?: d.overlayWidthPercent,
            overlayShowOriginal = p[Keys.OVERLAY_SHOW_ORIGINAL] ?: d.overlayShowOriginal,
            overlayLocked = p[Keys.OVERLAY_LOCKED] ?: d.overlayLocked,
            overlayAutoLaunch = p[Keys.OVERLAY_AUTO_LAUNCH] ?: d.overlayAutoLaunch,
            overlayCinemaMode = p[Keys.OVERLAY_CINEMA_MODE] ?: d.overlayCinemaMode,
            overlayBottomAnchor = p[Keys.OVERLAY_BOTTOM_ANCHOR] ?: d.overlayBottomAnchor,

            ytSubOffsetX = p[Keys.YT_SUB_OFFSET_X] ?: d.ytSubOffsetX,
            ytSubOffsetY = p[Keys.YT_SUB_OFFSET_Y] ?: d.ytSubOffsetY,
            ytSubFontSizeSp = p[Keys.YT_SUB_FONT_SIZE] ?: d.ytSubFontSizeSp,
            ytSubBgOpacity = p[Keys.YT_SUB_BG_OPACITY] ?: d.ytSubBgOpacity,
            ytSubTextColorHex = p[Keys.YT_SUB_TEXT_COLOR] ?: d.ytSubTextColorHex,
            ytSubOriginalColorHex = p[Keys.YT_SUB_ORIG_COLOR] ?: d.ytSubOriginalColorHex,
            ytSubShowOriginal = p[Keys.YT_SUB_SHOW_ORIG] ?: d.ytSubShowOriginal,
            ytSubShowTranslated = p[Keys.YT_SUB_SHOW_TRANS] ?: d.ytSubShowTranslated,
            ytSubBold = p[Keys.YT_SUB_BOLD] ?: d.ytSubBold,
            ytSubShadow = p[Keys.YT_SUB_SHADOW] ?: d.ytSubShadow,
            ytSubMaxLines = p[Keys.YT_SUB_MAX_LINES] ?: d.ytSubMaxLines,
            ytSubLineSpacingSp = p[Keys.YT_SUB_LINE_SPACING] ?: d.ytSubLineSpacingSp,
            ytSubPaddingH = p[Keys.YT_SUB_PADDING_H] ?: d.ytSubPaddingH,
            ytSubCornerRadius = p[Keys.YT_SUB_CORNER_RADIUS] ?: d.ytSubCornerRadius,
            ytSubWidthPct = p[Keys.YT_SUB_WIDTH_PCT] ?: d.ytSubWidthPct,
            ytSubAlign = p[Keys.YT_SUB_ALIGN] ?: d.ytSubAlign,
            ytSubLocked = p[Keys.YT_SUB_LOCKED] ?: d.ytSubLocked,
            ytSubSyncOffsetMs = p[Keys.YT_SUB_SYNC_OFFSET_MS] ?: d.ytSubSyncOffsetMs,
            ytPlaybackSpeed = p[Keys.YT_PLAYBACK_SPEED] ?: d.ytPlaybackSpeed,
            ytRepeatVideo = p[Keys.YT_REPEAT_VIDEO] ?: d.ytRepeatVideo,
            ytAutoScrollTranscript = p[Keys.YT_AUTO_SCROLL] ?: d.ytAutoScrollTranscript,
            ytCompactTranscript = p[Keys.YT_COMPACT_TRANSCRIPT] ?: d.ytCompactTranscript,
            ytTranslateMode = p[Keys.YT_TRANSLATE_MODE] ?: d.ytTranslateMode,
            ytResizeMode = p[Keys.YT_RESIZE_MODE] ?: d.ytResizeMode,
            ytVoskFallbackEnabled = p[Keys.YT_VOSK_FALLBACK] ?: d.ytVoskFallbackEnabled,

            nvidiaApiKey = p[Keys.NVIDIA_API_KEY] ?: d.nvidiaApiKey,
            nvidiaLlmModel = com.voxlive.captions.engine.ai.NvidiaNimClient.sanitizeModelId(p[Keys.NVIDIA_LLM_MODEL] ?: d.nvidiaLlmModel),
            nvidiaTtsVoice = p[Keys.NVIDIA_TTS_VOICE] ?: d.nvidiaTtsVoice,
            ytDubEnabled = p[Keys.YT_DUB_ENABLED] ?: d.ytDubEnabled,
            ytDubProvider = p[Keys.YT_DUB_PROVIDER] ?: d.ytDubProvider,
            ytDubOriginalVolume = p[Keys.YT_DUB_ORIG_VOL] ?: d.ytDubOriginalVolume,
            ytDubSpeedMatch = p[Keys.YT_DUB_SPEED_MATCH] ?: d.ytDubSpeedMatch,
            ytSelectedVoicePackId = p[Keys.YT_VOICE_PACK_ID] ?: d.ytSelectedVoicePackId,
            ytSelectedSpeakerId = p[Keys.YT_SPEAKER_ID] ?: d.ytSelectedSpeakerId,

            ytCutEnabled = p[Keys.YT_CUT_ENABLED] ?: d.ytCutEnabled,
            ytShowBlueSegments = p[Keys.YT_SHOW_BLUE_SEGS] ?: d.ytShowBlueSegments,
            ytUseSponsorBlock = p[Keys.YT_USE_SPONSORBLOCK] ?: d.ytUseSponsorBlock,
            ytCutSensitivity = p[Keys.YT_CUT_SENSITIVITY] ?: d.ytCutSensitivity,

            ttsAutoSpeakLive = p[Keys.TTS_AUTO_LIVE] ?: d.ttsAutoSpeakLive,
            ttsAutoSpeakConverse = p[Keys.TTS_AUTO_CONVERSE] ?: d.ttsAutoSpeakConverse,
            ttsSpeechRate = p[Keys.TTS_RATE] ?: d.ttsSpeechRate,
            ttsPitch = p[Keys.TTS_PITCH] ?: d.ttsPitch,

            customLibreTranslateUrl = p[Keys.LIBRE_URL] ?: d.customLibreTranslateUrl,
            customLibreTranslateApiKey = p[Keys.LIBRE_KEY] ?: d.customLibreTranslateApiKey,
            glossary = decodeGlossary(p[Keys.GLOSSARY_JSON]),
            autoSaveSessions = p[Keys.AUTO_SAVE] ?: d.autoSaveSessions
        )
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
