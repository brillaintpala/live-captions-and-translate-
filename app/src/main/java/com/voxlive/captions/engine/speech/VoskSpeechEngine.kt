package com.voxlive.captions.engine.speech

import android.media.projection.MediaProjection
import com.voxlive.captions.data.model.AudioSourceMode
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class VoskSpeechEngine(
    private val modelDir: File,
    private val audioSourceMode: AudioSourceMode,
    private val mediaProjection: MediaProjection?,
    private val vadThresholdDb: Float,
    private val listener: SpeechEngineListener
) : SpeechEngine {

    override val engineLabel: String = "Vosk Offline"

    private val running = AtomicBoolean(false)
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var audioCapture: AudioCaptureEngine? = null
    private var lastPartial: String = ""
    private val chunker = SubtitleChunker(
        maxWordsPerChunk = if (audioSourceMode == AudioSourceMode.INTERNAL_AUDIO) 12 else 14
    )
    private val lock = Any()

    override fun start() {
        if (running.getAndSet(true)) return
        chunker.reset()
        listener.onStatus("Loading offline model…")

        Thread({
            try {
                val loadedModel = Model(modelDir.absolutePath)
                val loadedRec = Recognizer(loadedModel, AudioCaptureEngine.SAMPLE_RATE.toFloat())
                if (!running.get()) {
                    runCatching { loadedRec.close() }
                    runCatching { loadedModel.close() }
                    return@Thread
                }
                synchronized(lock) {
                    model = loadedModel
                    recognizer = loadedRec
                }

                val capture = AudioCaptureEngine(
                    audioSourceMode = audioSourceMode,
                    mediaProjection = mediaProjection,
                    vadThresholdDb = vadThresholdDb,
                    onPcmFrame = { frame, count ->
                        handlePcmFrame(frame, count)
                    },
                    onMetrics = { rmsDb, bars, tag ->
                        listener.onAudioMetrics(rmsDb, bars, tag)
                    },
                    onError = { msg ->
                        listener.onError(msg, isFatal = true)
                    }
                )
                audioCapture = capture
                if (capture.start()) {
                    listener.onStatus(
                        if (audioSourceMode == AudioSourceMode.INTERNAL_AUDIO)
                            "Captioning app audio (offline)"
                        else "Listening offline (zero-beep)"
                    )
                } else {
                    running.set(false)
                }
            } catch (e: Exception) {
                running.set(false)
                listener.onError("Vosk load failed: ${e.message ?: "unknown error"}", isFatal = true)
            }
        }, "voxlive-vosk-init").apply {
            isDaemon = true
            start()
        }
    }

    private fun handlePcmFrame(samples: ShortArray, count: Int) {
        if (!running.get()) return
        synchronized(lock) {
            val rec = recognizer ?: return
            val accepted = runCatching { rec.acceptWaveForm(samples, count) }.getOrDefault(false)
            if (accepted) {
                val rawFinal = extractField(runCatching { rec.result }.getOrDefault(""), "text")
                val tail = chunker.onFinal(rawFinal)
                lastPartial = ""
                if (tail.isNotBlank()) {
                    listener.onFinal(tail)
                }
            } else {
                val rawPartial = extractField(runCatching { rec.partialResult }.getOrDefault(""), "partial")
                if (rawPartial.isNotBlank()) {
                    val (completed, trailing) = chunker.onPartial(rawPartial)
                    completed.forEach { chunk ->
                        if (chunk.isNotBlank()) listener.onFinal(chunk)
                    }
                    if (trailing.isNotBlank() && trailing != lastPartial) {
                        lastPartial = trailing
                        listener.onPartial(trailing)
                    }
                }
            }
        }
    }

    override fun stop() {
        if (!running.getAndSet(false)) return
        audioCapture?.stop()
        audioCapture = null

        synchronized(lock) {
            recognizer?.let { rec ->
                val rawTail = extractField(runCatching { rec.finalResult }.getOrDefault(""), "text")
                val tail = chunker.onFinal(rawTail)
                if (tail.isNotBlank()) listener.onFinal(tail)
                runCatching { rec.close() }
            }
            recognizer = null
            model?.let { m -> runCatching { m.close() } }
            model = null
        }
        chunker.reset()
    }

    private fun extractField(json: String, field: String): String {
        if (json.isBlank()) return ""
        return runCatching {
            JSONObject(json).optString(field, "").trim()
        }.getOrDefault("")
    }
}
