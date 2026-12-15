package com.voxlive.captions.engine.speech

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.engine.text.TextProcessor
import java.util.concurrent.atomic.AtomicBoolean

class AudioCaptureEngine(
    private val audioSourceMode: AudioSourceMode,
    private val mediaProjection: MediaProjection? = null,
    private val vadThresholdDb: Float = -44f,
    private val onPcmFrame: (ShortArray, Int) -> Unit,
    private val onMetrics: (rmsDb: Float, bars: List<Float>, soundTag: String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var recorder: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running.getAndSet(true)) return true

        val sampleRate = SAMPLE_RATE
        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
            .coerceAtLeast(FRAME_SIZE * 2)
        val bufferSize = (minBuf * 2).coerceAtLeast(FRAME_SIZE * 4)

        val audioRecord = try {
            if (audioSourceMode == AudioSourceMode.INTERNAL_AUDIO) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    onError("Internal app audio capture requires Android 10 (API 29) or newer.")
                    running.set(false)
                    return false
                }
                val projection = mediaProjection
                if (projection == null) {
                    onError("Screen/audio capture permission required for App Audio mode.")
                    running.set(false)
                    return false
                }
                val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(encoding)
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelConfig)
                    .build()
                AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(config)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .build()
            } else {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    channelConfig,
                    encoding,
                    bufferSize
                )
            }
        } catch (e: Exception) {
            onError("AudioRecord failed: ${e.message ?: "unknown error"}")
            running.set(false)
            return false
        }

        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { audioRecord.release() }
            onError("Could not initialize audio input (${audioSourceMode.label}).")
            running.set(false)
            return false
        }

        recorder = audioRecord
        return try {
            audioRecord.startRecording()
            worker = Thread({
                val frame = ShortArray(FRAME_SIZE)
                var metricTick = 0
                while (running.get()) {
                    val read = audioRecord.read(frame, 0, frame.size)
                    if (read > 0) {
                        onPcmFrame(frame, read)
                        metricTick++
                        if (metricTick % 2 == 0) {
                            val rmsDb = TextProcessor.computeRmsDb(frame, read)
                            val bars = TextProcessor.computeWaveformBars(frame, read, 32)
                            val tag = TextProcessor.classifySoundEvent(frame, read, rmsDb, vadThresholdDb)
                            onMetrics(rmsDb, bars, tag)
                        }
                    } else if (read == AudioRecord.ERROR_INVALID_OPERATION || read == AudioRecord.ERROR_DEAD_OBJECT) {
                        if (running.get()) onError("Audio stream interrupted (code $read).")
                        break
                    }
                }
            }, "voxlive-audio-capture").apply {
                priority = Thread.MAX_PRIORITY
                isDaemon = true
                start()
            }
            true
        } catch (e: Exception) {
            onError("Failed to start audio capture: ${e.message}")
            stop()
            false
        }
    }

    fun stop() {
        running.set(false)
        worker?.let { t ->
            runCatching { t.join(500) }
        }
        worker = null
        recorder?.let { rec ->
            runCatching {
                if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    rec.stop()
                }
                rec.release()
            }
        }
        recorder = null
    }

    companion object {
        const val SAMPLE_RATE = 16000
        const val FRAME_SIZE = 2048 // 128ms chunks -> fast streaming partials
    }
}
