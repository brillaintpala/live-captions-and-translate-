package com.voxlive.captions.engine.ffmpeg

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.voxlive.captions.engine.ai.CutSegment
import com.voxlive.captions.engine.ai.LectureCutterEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale

data class FfmpegJobState(
    val isRunning: Boolean = false,
    val title: String = "",
    val progress: Float = 0f,
    val timecodeMs: Long = 0L,
    val outputFile: File? = null,
    val error: String? = null,
    val lastLog: String = ""
)

/**
 * Powered by FFmpeg 8.1.9 LTS (ffmpegkit-maintained, SDK 35, 16 KB page aligned, LGPL).
 * Exports:
 * 1) Smart-Cut Lecture `.MP4` (removes all BLUE non-lecture segments)
 * 2) AI-Dubbed `.MP4` / `.M4A` (mixes AI dub WAV clips positioned at exact timestamps over ducked audio)
 * 3) 16 kHz mono `.WAV` extraction from any local video
 */
class FFmpegStudioEngine(private val context: Context) {

    private val outputDir = File(context.cacheDir, "ffmpeg_exports").apply { mkdirs() }
    private var activeSessionId: Long? = null

    private val _state = MutableStateFlow(FfmpegJobState())
    val state: StateFlow<FfmpegJobState> = _state.asStateFlow()

    fun cancel() {
        activeSessionId?.let { runCatching { FFmpegKit.cancel(it) } }
        activeSessionId = null
        _state.value = _state.value.copy(isRunning = false, error = "Cancelled")
    }

    /**
     * Removes all active BLUE (non-lecture) segments and joins kept lecture intervals into one clean `.mp4`.
     */
    fun exportCleanLectureMp4(
        inputPathOrUrl: String,
        totalDurationMs: Long,
        segments: List<CutSegment>,
        baseName: String
    ) {
        val keeps = LectureCutterEngine.computeKeepRanges(totalDurationMs, segments)
        if (keeps.isEmpty()) {
            _state.value = FfmpegJobState(error = "No lecture segments remaining to export.")
            return
        }
        val safeName = baseName.replace(Regex("""[^a-zA-Z0-9_-]"""), "_").take(32).ifBlank { "lecture" }
        val outFile = File(outputDir, "${safeName}_clean.mp4")
        if (outFile.exists()) outFile.delete()

        val filter = buildString {
            keeps.forEachIndexed { i, (sMs, eMs) ->
                val s = fmtSec(sMs)
                val e = fmtSec(eMs)
                append("[0:v]trim=start=$s:end=$e,setpts=PTS-STARTPTS[v$i];")
                append("[0:a]atrim=start=$s:end=$e,asetpts=PTS-STARTPTS[a$i];")
            }
            keeps.indices.forEach { i -> append("[v$i][a$i]") }
            append("concat=n=${keeps.size}:v=1:a=1[outv][outa]")
        }
        val keptDurationMs = keeps.sumOf { (it.second - it.first).coerceAtLeast(0L) }.coerceAtLeast(1L)
        val cmd = "-y -i ${q(inputPathOrUrl)} -filter_complex ${q(filter)} -map \"[outv]\" -map \"[outa]\" -c:v libopenh264 -b:v 1800k -c:a aac -b:a 128k -movflags +faststart ${q(outFile.absolutePath)}"
        executeJob("Exporting clean lecture MP4", cmd, outFile, keptDurationMs)
    }

    /**
     * Mixes timestamped AI-dubbed WAV clips onto ducked original audio into an `.m4a` studio track
     * (fast — runs in seconds even on long lectures!).
     */
    fun exportAiDubbedAudioM4a(
        inputAudioOrVideo: String,
        totalDurationMs: Long,
        timedClips: List<Pair<Long, File>>,
        originalVolume: Float,
        baseName: String
    ) {
        val validClips = timedClips.filter { it.second.exists() && it.second.length() > 100L }.take(64)
        if (validClips.isEmpty()) {
            _state.value = FfmpegJobState(error = "Pre-dub captions first so AI WAV clips are cached.")
            return
        }
        val safeName = baseName.replace(Regex("""[^a-zA-Z0-9_-]"""), "_").take(32).ifBlank { "dub" }
        val outFile = File(outputDir, "${safeName}_ai_dub.m4a")
        if (outFile.exists()) outFile.delete()

        val inputs = buildString {
            append("-i ${q(inputAudioOrVideo)} ")
            validClips.forEach { (_, file) -> append("-i ${q(file.absolutePath)} ") }
        }
        val vol = String.format(Locale.US, "%.2f", originalVolume.coerceIn(0f, 1f))
        val filter = buildString {
            append("[0:a]volume=$vol[orig];")
            validClips.forEachIndexed { idx, (startMs, _) ->
                val delay = startMs.coerceAtLeast(0L)
                append("[${idx + 1}:a]adelay=$delay|$delay[d$idx];")
            }
            append("[orig]")
            validClips.indices.forEach { idx -> append("[d$idx]") }
            append("amix=inputs=${validClips.size + 1}:duration=first:dropout_transition=0[aout]")
        }
        val cmd = "-y $inputs -filter_complex ${q(filter)} -map \"[aout]\" -c:a aac -b:a 160k ${q(outFile.absolutePath)}"
        executeJob("Muxing AI dub M4A (${validClips.size} clips)", cmd, outFile, totalDurationMs.coerceAtLeast(1L))
    }

    /**
     * Extracts 16 kHz mono PCM16 WAV from any local video/audio file for offline Vosk / AI processing.
     */
    fun extractWav16k(inputPath: String, totalDurationMs: Long, baseName: String) {
        val safeName = baseName.replace(Regex("""[^a-zA-Z0-9_-]"""), "_").take(32).ifBlank { "audio" }
        val outFile = File(outputDir, "${safeName}_16k.wav")
        if (outFile.exists()) outFile.delete()
        val cmd = "-y -i ${q(inputPath)} -vn -ac 1 -ar 16000 -c:a pcm_s16le ${q(outFile.absolutePath)}"
        executeJob("Extracting 16 kHz WAV", cmd, outFile, totalDurationMs.coerceAtLeast(1L))
    }

    fun shareOutput(file: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = when (file.extension.lowercase(Locale.ROOT)) {
                "mp4" -> "video/mp4"
                "m4a" -> "audio/mp4"
                "wav" -> "audio/wav"
                else -> "*/*"
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${file.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun executeJob(title: String, command: String, outFile: File, expectedDurationMs: Long) {
        cancel()
        _state.value = FfmpegJobState(isRunning = true, title = title, progress = 0.02f)

        val session = FFmpegKit.executeAsync(
            command,
            { completed ->
                activeSessionId = null
                val ok = ReturnCode.isSuccess(completed.returnCode) && outFile.exists() && outFile.length() > 0L
                _state.value = if (ok) {
                    FfmpegJobState(isRunning = false, title = "Done!", progress = 1f, outputFile = outFile)
                } else if (ReturnCode.isCancel(completed.returnCode)) {
                    FfmpegJobState(isRunning = false, error = "Export cancelled")
                } else {
                    val tail = completed.failStackTrace ?: completed.logsAsString?.takeLast(220) ?: "FFmpeg failed"
                    FfmpegJobState(isRunning = false, error = tail)
                }
            },
            { log ->
                val line = log.message?.trim().orEmpty()
                if (line.isNotBlank()) {
                    _state.value = _state.value.copy(lastLog = line.takeLast(120))
                }
            },
            { stats ->
                val tMs = stats.time.toLong().coerceAtLeast(0L)
                val pct = (tMs.toFloat() / expectedDurationMs.toFloat()).coerceIn(0.02f, 0.99f)
                _state.value = _state.value.copy(progress = pct, timecodeMs = tMs)
            }
        )
        activeSessionId = session.sessionId
    }

    private fun fmtSec(ms: Long): String = String.format(Locale.US, "%.2f", ms / 1000.0)
    private fun q(path: String): String {
        val esc = path.replace("\"", "\\\"")
        return "\"$esc\""
    }
}
