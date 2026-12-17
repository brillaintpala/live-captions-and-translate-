package com.voxlive.captions.engine.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.voxlive.captions.data.model.LanguageCatalog
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class TtsSpeaker(context: Context) {

    @Volatile
    private var ready = false
    private var tts: TextToSpeech? = null
    private var lastLocaleTag: String = ""
    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ready = (status == TextToSpeech.SUCCESS)
            if (ready) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { id -> completionCallbacks.remove(id)?.invoke() }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { id -> completionCallbacks.remove(id)?.invoke() }
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        utteranceId?.let { id -> completionCallbacks.remove(id)?.invoke() }
                    }
                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        utteranceId?.let { id -> completionCallbacks.remove(id)?.invoke() }
                    }
                })
            }
        }
    }

    fun speak(
        text: String,
        langCode: String,
        speechRate: Float = 1.0f,
        pitch: Float = 1.0f,
        flush: Boolean = true,
        onComplete: (() -> Unit)? = null
    ) {
        val clean = text.trim()
        if (!ready || clean.isEmpty()) {
            onComplete?.invoke()
            return
        }
        val engine = tts ?: run {
            onComplete?.invoke()
            return
        }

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
        val id = "voxlive_${System.nanoTime()}"
        if (onComplete != null) completionCallbacks[id] = onComplete
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        val rc = engine.speak(clean, queueMode, null, id)
        if (rc != TextToSpeech.SUCCESS) {
            completionCallbacks.remove(id)?.invoke()
        }
    }

    fun stop() {
        val pending = completionCallbacks.values.toList()
        completionCallbacks.clear()
        runCatching { tts?.stop() }
        pending.forEach { runCatching { it() } }
    }

    fun shutdown() {
        completionCallbacks.clear()
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
