package com.voxlive.captions.engine.youtube

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

data class LiveBridgeCaption(
    val partialText: String = "",
    val finalText: String = "",
    val isActive: Boolean = false,
    val statusMessage: String = ""
)

/**
 * Taps decoded PCM directly from Media3 ExoPlayer via TeeAudioProcessor (with OFFLOAD_MODE_DISABLED),
 * downmixes + resamples to 16 kHz mono PCM16 on a worker coroutine, and feeds Vosk offline STT.
 *
 * Zero MediaProjection, zero floating overlay, zero microphone permission needed — ideal for
 * caption-less videos & local files on any Android device (including managed devices).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ExoPlayerVoskBridge : TeeAudioProcessor.AudioBufferSink {

    private data class PcmChunk(val bytes: ByteArray, val sampleRate: Int, val channels: Int, val encoding: Int)

    private val queue = ArrayBlockingQueue<PcmChunk>(64)
    private var scope: CoroutineScope? = null
    private var workerJob: Job? = null
    private var model: Model? = null
    private var recognizer: Recognizer? = null

    @Volatile private var active = false
    @Volatile private var curSampleRate = 48000
    @Volatile private var curChannels = 2
    @Volatile private var curEncoding = C.ENCODING_PCM_16BIT

    private val _state = MutableStateFlow(LiveBridgeCaption())
    val state: StateFlow<LiveBridgeCaption> = _state.asStateFlow()

    fun start(modelDir: File): Boolean {
        stop()
        if (!modelDir.exists() || !modelDir.isDirectory) {
            _state.value = LiveBridgeCaption(statusMessage = "Download a Vosk model in Models tab first.")
            return false
        }
        return runCatching {
            val loadedModel = Model(modelDir.absolutePath)
            val rec = Recognizer(loadedModel, TARGET_SAMPLE_RATE.toFloat())
            model = loadedModel
            recognizer = rec
            queue.clear()
            active = true
            _state.value = LiveBridgeCaption(isActive = true, statusMessage = "Listening to player audio…")

            val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope = s
            workerJob = s.launch {
                val outShorts = ShortArray(4096)
                while (isActive && active) {
                    val chunk = queue.poll(120, TimeUnit.MILLISECONDS) ?: continue
                    val mono16k = resampleTo16kMono(chunk, outShorts)
                    if (mono16k.isEmpty()) continue
                    val r = recognizer ?: break
                    val isFinal = r.acceptWaveForm(mono16k, mono16k.size)
                    if (isFinal) {
                        val txt = parseField(r.result, "text")
                        if (txt.isNotBlank()) {
                            _state.value = LiveBridgeCaption(
                                partialText = "",
                                finalText = txt,
                                isActive = true
                            )
                        }
                    } else {
                        val partial = parseField(r.partialResult, "partial")
                        if (partial.isNotBlank()) {
                            _state.value = _state.value.copy(
                                partialText = partial,
                                isActive = true
                            )
                        }
                    }
                }
            }
            true
        }.getOrElse { err ->
            stop()
            _state.value = LiveBridgeCaption(statusMessage = "Vosk error: ${err.message}")
            false
        }
    }

    fun stop() {
        active = false
        workerJob?.cancel()
        workerJob = null
        scope?.cancel()
        scope = null
        queue.clear()
        runCatching { recognizer?.close() }
        runCatching { model?.close() }
        recognizer = null
        model = null
        _state.value = LiveBridgeCaption()
    }

    fun clearText() {
        _state.value = _state.value.copy(partialText = "", finalText = "")
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        if (sampleRateHz > 0) curSampleRate = sampleRateHz
        if (channelCount > 0) curChannels = channelCount
        curEncoding = encoding
        queue.clear()
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!active || !buffer.hasRemaining()) return
        val dup = buffer.duplicate()
        val copy = ByteArray(dup.remaining())
        dup.get(copy)
        // Non-blocking drop-oldest so ExoPlayer audio rendering NEVER stalls
        if (!queue.offer(PcmChunk(copy, curSampleRate, curChannels, curEncoding))) {
            queue.poll()
            queue.offer(PcmChunk(copy, curSampleRate, curChannels, curEncoding))
        }
    }

    private fun resampleTo16kMono(chunk: PcmChunk, reusable: ShortArray): ByteArray {
        val ch = chunk.channels.coerceAtLeast(1)
        val srcRate = chunk.sampleRate.coerceAtLeast(8000)
        val bb = ByteBuffer.wrap(chunk.bytes).order(ByteOrder.LITTLE_ENDIAN)

        val monoSamples: FloatArray = when (chunk.encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameCount = chunk.bytes.size / (2 * ch)
                FloatArray(frameCount) { i ->
                    var sum = 0f
                    for (c in 0 until ch) {
                        val idx = (i * ch + c) * 2
                        if (idx + 1 < chunk.bytes.size) {
                            sum += bb.getShort(idx) / 32768f
                        }
                    }
                    sum / ch
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frameCount = chunk.bytes.size / (4 * ch)
                FloatArray(frameCount) { i ->
                    var sum = 0f
                    for (c in 0 until ch) {
                        val idx = (i * ch + c) * 4
                        if (idx + 3 < chunk.bytes.size) {
                            sum += bb.getFloat(idx).coerceIn(-1f, 1f)
                        }
                    }
                    sum / ch
                }
            }
            else -> return ByteArray(0)
        }

        if (monoSamples.isEmpty()) return ByteArray(0)
        val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val outLen = (monoSamples.size / ratio).toInt().coerceAtLeast(1)
        val outBytes = ByteArray(outLen * 2)
        val outBuf = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until outLen) {
            val pos = i * ratio
            val i0 = pos.toInt().coerceIn(0, monoSamples.lastIndex)
            val i1 = (i0 + 1).coerceIn(0, monoSamples.lastIndex)
            val frac = (pos - i0).toFloat()
            val sample = monoSamples[i0] + (monoSamples[i1] - monoSamples[i0]) * frac
            val s16 = (sample * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            if (i < reusable.size) reusable[i] = s16
            outBuf.putShort(s16)
        }
        return outBytes
    }

    private fun parseField(json: String?, key: String): String {
        if (json.isNullOrBlank()) return ""
        return runCatching { JSONObject(json).optString(key, "").trim() }.getOrDefault("")
    }

    companion object {
        const val TARGET_SAMPLE_RATE = 16000
    }
}
