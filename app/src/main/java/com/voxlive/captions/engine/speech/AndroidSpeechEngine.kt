package com.voxlive.captions.engine.speech

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioManager
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.voxlive.captions.data.model.AudioSourceMode
import com.voxlive.captions.data.model.LanguageCatalog
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AndroidSpeechEngine(
    private val context: Context,
    private val sourceLang: String,
    private val preferOnDevice: Boolean,
    private val audioSourceMode: AudioSourceMode,
    private val mediaProjection: MediaProjection?,
    private val muteBeep: Boolean,
    private val autoRestart: Boolean,
    private val vadThresholdDb: Float,
    private val listener: SpeechEngineListener
) : SpeechEngine {

    override val engineLabel: String =
        if (preferOnDevice) "On-Device OS" else "Fast Speech"

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var restartAttempt = 0
    private var audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var beepMuted = false
    private var pipeReadFd: ParcelFileDescriptor? = null
    private var pipeWriteFd: ParcelFileDescriptor? = null
    private var audioPipeCapture: AudioCaptureEngine? = null
    private val waveHistory = ArrayDeque<Float>(32).apply {
        repeat(32) { addLast(0.06f) }
    }

    private val restartRunnable = Runnable {
        if (running) startRecognitionCycle()
    }

    override fun start() {
        mainHandler.post {
            if (running) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                listener.onError(
                    "System speech service unavailable. Install Google Speech Services or switch to Vosk Offline.",
                    isFatal = true
                )
                return@post
            }
            running = true
            restartAttempt = 0
            createRecognizer()
            if (audioSourceMode == AudioSourceMode.INTERNAL_AUDIO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                startInternalAudioPipeAndRecognize()
            } else {
                startRecognitionCycle()
            }
        }
    }

    override fun stop() {
        mainHandler.post {
            running = false
            mainHandler.removeCallbacks(restartRunnable)
            closeAudioPipe()
            restoreSystemBeep()
            recognizer?.let { rec ->
                runCatching { rec.stopListening() }
                runCatching { rec.cancel() }
                runCatching { rec.destroy() }
            }
            recognizer = null
        }
    }

    private fun createRecognizer() {
        recognizer?.let { runCatching { it.destroy() } }
        recognizer = if (preferOnDevice &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                restartAttempt = 0
                listener.onStatus(
                    if (audioSourceMode == AudioSourceMode.INTERNAL_AUDIO)
                        "Captioning app audio…"
                    else if (preferOnDevice) "Listening (on-device)"
                    else "Listening live"
                )
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                if (audioSourceMode == AudioSourceMode.INTERNAL_AUDIO) return
                // Android SpeechRecognizer reports roughly -2..10 dB; normalize to 0.06..1.0 bars
                val norm = ((rmsdB + 2f) / 12f).coerceIn(0.06f, 1.0f)
                if (waveHistory.size >= 32) waveHistory.removeFirst()
                waveHistory.addLast(norm)
                val approxDb = (norm * 54f - 54f).coerceIn(-60f, 0f)
                val tag = when {
                    approxDb > -10f -> "Loud"
                    approxDb >= vadThresholdDb -> "Speech"
                    else -> "Silence"
                }
                listener.onAudioMetrics(approxDb, waveHistory.toList(), tag)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (!running) return
                val transient = error == SpeechRecognizer.ERROR_NO_MATCH ||
                    error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                    error == SpeechRecognizer.ERROR_CLIENT
                if (transient && autoRestart) {
                    scheduleRestart(delayMs = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 450L else 120L)
                    return
                }
                val msg = describeError(error)
                val fatal = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                    error == SpeechRecognizer.ERROR_AUDIO ||
                    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                if (fatal || !autoRestart) {
                    listener.onError(msg, isFatal = fatal)
                    if (fatal) {
                        running = false
                        restoreSystemBeep()
                    }
                } else {
                    listener.onStatus(msg)
                    scheduleRestart(delayMs = (350L + restartAttempt * 250L).coerceAtMost(2000L))
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isNotEmpty()) {
                    listener.onFinal(text)
                }
                if (running && autoRestart) {
                    scheduleRestart(delayMs = 80L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isNotEmpty()) {
                    listener.onPartial(text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
    }

    private fun startInternalAudioPipeAndRecognize() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        closeAudioPipe()
        try {
            val pipe = ParcelFileDescriptor.createPipe()
            pipeReadFd = pipe[0]
            pipeWriteFd = pipe[1]
            val writeStream = FileOutputStream(pipe[1].fileDescriptor)
            val byteBuf = ByteBuffer.allocate(AudioCaptureEngine.FRAME_SIZE * 2)
                .order(ByteOrder.LITTLE_ENDIAN)

            val capture = AudioCaptureEngine(
                audioSourceMode = AudioSourceMode.INTERNAL_AUDIO,
                mediaProjection = mediaProjection,
                vadThresholdDb = vadThresholdDb,
                onPcmFrame = { samples, count ->
                    runCatching {
                        byteBuf.clear()
                        for (i in 0 until count) byteBuf.putShort(samples[i])
                        writeStream.write(byteBuf.array(), 0, count * 2)
                    }
                },
                onMetrics = { rmsDb, bars, tag ->
                    listener.onAudioMetrics(rmsDb, bars, tag)
                },
                onError = { msg ->
                    listener.onError(msg, isFatal = true)
                }
            )
            audioPipeCapture = capture
            if (!capture.start()) {
                closeAudioPipe()
                running = false
                return
            }

            val intent = buildIntent().apply {
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipeReadFd)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, AudioCaptureEngine.SAMPLE_RATE)
            }
            recognizer?.startListening(intent)
        } catch (e: Exception) {
            closeAudioPipe()
            listener.onError(
                "App audio pipe failed (${e.message}). Download a Vosk Offline pack for universal Android 10+ app audio.",
                isFatal = true
            )
            running = false
        }
    }

    private fun startRecognitionCycle() {
        if (!running) return
        if (muteBeep && audioSourceMode == AudioSourceMode.MICROPHONE) {
            muteSystemBeep()
        }
        val intent = buildIntent()
        if (audioSourceMode == AudioSourceMode.INTERNAL_AUDIO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pipeReadFd?.let { fd ->
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, fd)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, AudioCaptureEngine.SAMPLE_RATE)
            }
        }
        runCatching { recognizer?.startListening(intent) }
            .onFailure {
                scheduleRestart(400L)
            }
    }

    private fun buildIntent(): Intent {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            if (preferOnDevice) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        if (sourceLang != LanguageCatalog.AUTO_DETECT_CODE) {
            val info = LanguageCatalog.findByCode(sourceLang)
            val tag = info.bcp47.ifBlank { sourceLang }
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
        }
        return intent
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!running) return
        restartAttempt = (restartAttempt + 1).coerceAtMost(8)
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun closeAudioPipe() {
        audioPipeCapture?.stop()
        audioPipeCapture = null
        runCatching { pipeWriteFd?.close() }
        runCatching { pipeReadFd?.close() }
        pipeWriteFd = null
        pipeReadFd = null
    }

    private fun muteSystemBeep() {
        if (beepMuted) return
        runCatching {
            audioManager?.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_MUTE, 0)
            audioManager?.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_MUTE, 0)
            beepMuted = true
        }
    }

    private fun restoreSystemBeep() {
        if (!beepMuted) return
        runCatching {
            audioManager?.adjustStreamVolume(AudioManager.STREAM_SYSTEM, AudioManager.ADJUST_UNMUTE, 0)
            audioManager?.adjustStreamVolume(AudioManager.STREAM_NOTIFICATION, AudioManager.ADJUST_UNMUTE, 0)
            beepMuted = false
        }
    }

    private fun describeError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error"
        SpeechRecognizer.ERROR_CLIENT -> "Speech client reset"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        SpeechRecognizer.ERROR_NETWORK -> "Network error — try On-Device or Vosk Offline"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout — retrying…"
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech heard"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy"
        SpeechRecognizer.ERROR_SERVER -> "Speech server error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech pause"
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Selected language pack not installed on OS"
        else -> "Speech error ($code)"
    }
}
