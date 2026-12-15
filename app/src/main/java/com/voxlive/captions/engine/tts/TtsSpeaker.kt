package com.voxlive.captions.engine.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import com.voxlive.captions.data.model.LanguageCatalog
import java.util.Locale

class TtsSpeaker(context: Context) {

    @Volatile
    private var ready = false
    private var tts: TextToSpeech? = null
    private var lastLocaleTag: String = ""

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = (status == TextToSpeech.SUCCESS)
        }
    }

    fun speak(
        text: String,
        langCode: String,
        speechRate: Float = 1.0f,
        pitch: Float = 1.0f,
        flush: Boolean = true
    ) {
        val clean = text.trim()
        if (!ready || clean.isEmpty()) return
        val engine = tts ?: return

        val info = LanguageCatalog.findByCode(langCode)
        val tag = info.bcp47.ifBlank { langCode }
        if (tag != lastLocaleTag) {
            val locale = Locale.forLanguageTag(tag)
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.forLanguageTag(LanguageCatalog.baseLangCode(langCode))
            }
            lastLocaleTag = tag
        }

        engine.setSpeechRate(speechRate.coerceIn(0.5f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        engine.speak(clean, queueMode, null, "voxlive_${System.nanoTime()}")
    }

    fun stop() {
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
