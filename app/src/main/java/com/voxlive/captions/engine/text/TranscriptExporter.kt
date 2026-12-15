package com.voxlive.captions.engine.text

import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.TranscriptSession
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    SRT("srt", "application/x-subrip", "SRT Subtitles"),
    VTT("vtt", "text/vtt", "WebVTT Subtitles"),
    TXT("txt", "text/plain", "Plain Text"),
    MD("md", "text/markdown", "Markdown Notes"),
    JSON("json", "application/json", "JSON Data")
}

object TranscriptExporter {

    fun export(
        session: TranscriptSession,
        format: ExportFormat,
        includeOriginal: Boolean = true,
        includeTranslated: Boolean = true
    ): String {
        return when (format) {
            ExportFormat.SRT -> toSrt(session.segments, includeOriginal, includeTranslated)
            ExportFormat.VTT -> toVtt(session.segments, includeOriginal, includeTranslated)
            ExportFormat.TXT -> toPlainText(session, includeOriginal, includeTranslated)
            ExportFormat.MD -> toMarkdown(session, includeOriginal, includeTranslated)
            ExportFormat.JSON -> toJson(session)
        }
    }

    fun toSrt(
        segments: List<CaptionSegment>,
        includeOriginal: Boolean = true,
        includeTranslated: Boolean = true
    ): String {
        if (segments.isEmpty()) return ""
        val originMs = segments.first().timestampMs
        val sb = StringBuilder()
        segments.forEachIndexed { idx, seg ->
            val startOffset = (seg.timestampMs - originMs).coerceAtLeast(0L)
            val nextStart = segments.getOrNull(idx + 1)?.let { (it.timestampMs - originMs).coerceAtLeast(startOffset + 400L) }
            val endOffset = minOf(
                startOffset + seg.durationMs.coerceAtLeast(1000L),
                nextStart ?: (startOffset + seg.durationMs.coerceAtLeast(1800L))
            )
            sb.append(idx + 1).append('\n')
            sb.append(formatTimecode(startOffset, ',')).append(" --> ").append(formatTimecode(endOffset, ',')).append('\n')
            sb.append(formatCueText(seg, includeOriginal, includeTranslated)).append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun toVtt(
        segments: List<CaptionSegment>,
        includeOriginal: Boolean = true,
        includeTranslated: Boolean = true
    ): String {
        val sb = StringBuilder("WEBVTT\n\n")
        if (segments.isEmpty()) return sb.toString()
        val originMs = segments.first().timestampMs
        segments.forEachIndexed { idx, seg ->
            val startOffset = (seg.timestampMs - originMs).coerceAtLeast(0L)
            val nextStart = segments.getOrNull(idx + 1)?.let { (it.timestampMs - originMs).coerceAtLeast(startOffset + 400L) }
            val endOffset = minOf(
                startOffset + seg.durationMs.coerceAtLeast(1000L),
                nextStart ?: (startOffset + seg.durationMs.coerceAtLeast(1800L))
            )
            sb.append(formatTimecode(startOffset, '.')).append(" --> ").append(formatTimecode(endOffset, '.')).append('\n')
            sb.append(formatCueText(seg, includeOriginal, includeTranslated)).append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun toPlainText(
        session: TranscriptSession,
        includeOriginal: Boolean = true,
        includeTranslated: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.append(session.title).append('\n')
        sb.append("${session.sourceLang.uppercase()} -> ${session.targetLang.uppercase()} · ${session.segments.size} lines\n")
        sb.append("=".repeat(40)).append("\n\n")
        for (seg in session.segments) {
            val time = TextProcessor.formatClock(seg.timestampMs)
            val star = if (seg.isStarred) "★ " else ""
            sb.append("[$time] $star${seg.speaker}\n")
            if (includeOriginal && seg.originalText.isNotBlank()) {
                sb.append("  ").append(seg.originalText).append('\n')
            }
            if (includeTranslated && seg.translatedText.isNotBlank()) {
                sb.append("  → ").append(seg.translatedText).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun toMarkdown(
        session: TranscriptSession,
        includeOriginal: Boolean = true,
        includeTranslated: Boolean = true
    ): String {
        val sb = StringBuilder()
        sb.append("# ").append(session.title).append("\n\n")
        sb.append("- **Languages:** `${session.sourceLang}` → `${session.targetLang}`\n")
        sb.append("- **Lines:** ${session.segments.size}\n")
        sb.append("- **Words:** ${session.wordCount}\n\n")
        sb.append("---\n\n")
        for (seg in session.segments) {
            val time = TextProcessor.formatClock(seg.timestampMs)
            val badge = if (seg.isStarred) " ⭐" else ""
            sb.append("**[$time] ${seg.speaker}**$badge\n")
            if (includeOriginal && seg.originalText.isNotBlank()) {
                sb.append("> ").append(seg.originalText).append("\n")
            }
            if (includeTranslated && seg.translatedText.isNotBlank()) {
                sb.append(seg.translatedText).append("\n")
            }
            sb.append('\n')
        }
        return sb.toString().trimEnd() + "\n"
    }

    fun toJson(session: TranscriptSession): String {
        val root = JSONObject()
        root.put("id", session.id)
        root.put("title", session.title)
        root.put("createdAtMs", session.createdAtMs)
        root.put("sourceLang", session.sourceLang)
        root.put("targetLang", session.targetLang)
        root.put("audioSource", session.audioSource.name)
        val arr = JSONArray()
        for (seg in session.segments) {
            val obj = JSONObject()
            obj.put("id", seg.id)
            obj.put("timestampMs", seg.timestampMs)
            obj.put("speaker", seg.speaker)
            obj.put("originalText", seg.originalText)
            obj.put("translatedText", seg.translatedText)
            obj.put("sourceLang", seg.sourceLang)
            obj.put("targetLang", seg.targetLang)
            obj.put("latencyMs", seg.latencyMs)
            obj.put("engine", seg.translationEngine)
            obj.put("starred", seg.isStarred)
            arr.put(obj)
        }
        root.put("segments", arr)
        return root.toString(2)
    }

    fun formatTimecode(offsetMs: Long, decimalSeparator: Char): String {
        val clamped = offsetMs.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val minutes = (clamped % 3_600_000L) / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(
            Locale.US,
            "%02d:%02d:%02d%c%03d",
            hours,
            minutes,
            seconds,
            decimalSeparator,
            millis
        )
    }

    private fun formatCueText(
        seg: CaptionSegment,
        includeOriginal: Boolean,
        includeTranslated: Boolean
    ): String {
        val lines = mutableListOf<String>()
        if (includeOriginal && seg.originalText.isNotBlank()) lines.add(seg.originalText)
        if (includeTranslated && seg.translatedText.isNotBlank()) lines.add(seg.translatedText)
        if (lines.isEmpty()) lines.add(seg.originalText.ifBlank { seg.translatedText })
        return lines.joinToString("\n")
    }
}
