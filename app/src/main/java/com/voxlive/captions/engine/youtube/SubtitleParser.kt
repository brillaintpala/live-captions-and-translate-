package com.voxlive.captions.engine.youtube

import kotlin.math.roundToLong

data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val translatedText: String = ""
)

object SubtitleParser {

    private val urlRegex = Regex("""https?://[^\s<>"']+""")
    private val tagRegex = Regex("""<[^>]+>""")
    private val multiSpaceRegex = Regex("""\s+""")

    // YouTube timed-text v1 XML: <text start="1.23" dur="2.5">Hello</text>
    private val xmlTextTagRegex = Regex(
        """<text\s+[^>]*start="([^"]+)"(?:\s+dur="([^"]+)")?[^>]*>([\s\S]*?)</text>""",
        RegexOption.IGNORE_CASE
    )
    // Alternative attr ordering: dur before start
    private val xmlTextAltRegex = Regex(
        """<text\s+[^>]*dur="([^"]+)"[^>]*start="([^"]+)"[^>]*>([\s\S]*?)</text>""",
        RegexOption.IGNORE_CASE
    )
    // TTML / srv3 <p begin="00:00:01.200" end="00:00:03.500"> or <p t="1200" d="2300">
    private val ttmlPTagRegex = Regex(
        """<p\s+([^>]+)>([\s\S]*?)</p>""",
        RegexOption.IGNORE_CASE
    )
    private val attrRegex = Regex("(\\w+)=\"([^\"]*)\"")

    /** Extracts the first http(s) URL from pasted or Android-shared text (e.g. YouTube Share Sheet). */
    fun extractUrl(rawText: String): String? {
        val match = urlRegex.find(rawText.trim()) ?: return null
        return match.value.trimEnd('.', ',', ')', ']', '"', '\'')
    }

    /** Auto-detects WebVTT, SRT, TTML, or YouTube timed-text XML and returns clean chronological cues. */
    fun parse(rawContent: String): List<SubtitleCue> {
        val text = rawContent.removePrefix("\uFEFF").trim()
        if (text.isEmpty()) return emptyList()

        val rawCues = when {
            text.startsWith("WEBVTT", ignoreCase = true) -> parseVttOrSrt(text)
            text.contains("<transcript", ignoreCase = true) || text.contains("<text ", ignoreCase = true) -> parseYouTubeXml(text)
            text.contains("<tt", ignoreCase = true) || text.contains("<p ", ignoreCase = true) -> parseTtml(text)
            else -> parseVttOrSrt(text)
        }
        return deduplicateAndNormalize(rawCues)
    }

    fun parseVttOrSrt(content: String): List<SubtitleCue> {
        val lines = content.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val out = mutableListOf<SubtitleCue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.contains("-->")) {
                val parts = line.split("-->")
                if (parts.size >= 2) {
                    val startMs = parseTimestampToMs(parts[0].trim().substringBefore(" "))
                    val endMs = parseTimestampToMs(parts[1].trim().substringBefore(" "))
                    i++
                    val textLines = mutableListOf<String>()
                    while (i < lines.size && lines[i].isNotBlank()) {
                        textLines.add(lines[i].trim())
                        i++
                    }
                    val cleaned = cleanCueText(textLines.joinToString(" "))
                    if (cleaned.isNotBlank() && endMs >= startMs) {
                        out.add(SubtitleCue(out.size, startMs, maxOf(endMs, startMs + 600L), cleaned))
                    }
                    continue
                }
            }
            i++
        }
        return out
    }

    fun parseYouTubeXml(xml: String): List<SubtitleCue> {
        val out = mutableListOf<SubtitleCue>()
        xmlTextTagRegex.findAll(xml).forEach { m ->
            val startSec = m.groupValues[1].toDoubleOrNull() ?: return@forEach
            val durSec = m.groupValues[2].toDoubleOrNull() ?: 2.0
            val body = cleanCueText(m.groupValues[3])
            if (body.isNotBlank()) {
                val startMs = (startSec * 1000.0).roundToLong().coerceAtLeast(0L)
                val endMs = startMs + (durSec * 1000.0).roundToLong().coerceAtLeast(500L)
                out.add(SubtitleCue(out.size, startMs, endMs, body))
            }
        }
        if (out.isEmpty()) {
            xmlTextAltRegex.findAll(xml).forEach { m ->
                val durSec = m.groupValues[1].toDoubleOrNull() ?: 2.0
                val startSec = m.groupValues[2].toDoubleOrNull() ?: return@forEach
                val body = cleanCueText(m.groupValues[3])
                if (body.isNotBlank()) {
                    val startMs = (startSec * 1000.0).roundToLong().coerceAtLeast(0L)
                    val endMs = startMs + (durSec * 1000.0).roundToLong().coerceAtLeast(500L)
                    out.add(SubtitleCue(out.size, startMs, endMs, body))
                }
            }
        }
        return out
    }

    fun parseTtml(ttml: String): List<SubtitleCue> {
        val out = mutableListOf<SubtitleCue>()
        ttmlPTagRegex.findAll(ttml).forEach { m ->
            val attrs = attrRegex.findAll(m.groupValues[1]).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
            val startMs = when {
                attrs.containsKey("t") -> attrs["t"]?.toLongOrNull() ?: -1L
                attrs.containsKey("begin") -> parseTimestampToMs(attrs["begin"]!!)
                else -> -1L
            }
            if (startMs < 0L) return@forEach
            val endMs = when {
                attrs.containsKey("d") -> startMs + (attrs["d"]?.toLongOrNull() ?: 2000L)
                attrs.containsKey("end") -> parseTimestampToMs(attrs["end"]!!)
                attrs.containsKey("dur") -> startMs + parseTimestampToMs(attrs["dur"]!!)
                else -> startMs + 2000L
            }
            val body = cleanCueText(m.groupValues[2])
            if (body.isNotBlank()) {
                out.add(SubtitleCue(out.size, startMs, maxOf(endMs, startMs + 500L), body))
            }
        }
        return out
    }

    fun parseTimestampToMs(raw: String): Long {
        val cleaned = raw.trim().replace(',', '.').removeSuffix("s")
        // Plain seconds (e.g. "12.345")
        if (!cleaned.contains(':')) {
            val sec = cleaned.toDoubleOrNull() ?: return 0L
            return (sec * 1000.0).roundToLong().coerceAtLeast(0L)
        }
        val parts = cleaned.split(':')
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val s = parts[2].toDoubleOrNull() ?: 0.0
                (h * 3_600_000L + m * 60_000L + (s * 1000.0).roundToLong()).coerceAtLeast(0L)
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val s = parts[1].toDoubleOrNull() ?: 0.0
                (m * 60_000L + (s * 1000.0).roundToLong()).coerceAtLeast(0L)
            }
            else -> 0L
        }
    }

    fun cleanCueText(raw: String): String {
        val decodedTwice = decodeEntities(decodeEntities(raw))
        return decodedTwice
            .replace("<br/>", " ")
            .replace("<br />", " ")
            .replace("<br>", " ")
            .replace(tagRegex, "")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    /** Strips HTML tags while preserving line breaks (for YouTube descriptions & comments). */
    fun stripHtml(raw: String): String {
        if (raw.isBlank()) return ""
        return decodeEntities(raw)
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n\n")
            .replace(tagRegex, "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    /** Finds the active cue index at the current ExoPlayer playback position using binary search. */
    fun findActiveCueIndex(cues: List<SubtitleCue>, positionMs: Long): Int {
        if (cues.isEmpty()) return -1
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cue = cues[mid]
            if (positionMs >= cue.startMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return -1
        val cue = cues[candidate]
        return if (positionMs <= cue.endMs + 450L) candidate else -1
    }

    private fun deduplicateAndNormalize(raw: List<SubtitleCue>): List<SubtitleCue> {
        val sorted = raw.sortedBy { it.startMs }
        val result = ArrayList<SubtitleCue>(sorted.size)
        for (cue in sorted) {
            val prev = result.lastOrNull()
            if (prev != null && prev.text.equals(cue.text, ignoreCase = true) && cue.startMs - prev.startMs < 3500L) {
                result[result.lastIndex] = prev.copy(endMs = maxOf(prev.endMs, cue.endMs))
            } else {
                result.add(cue.copy(index = result.size))
            }
        }
        return result
    }

    private fun decodeEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
    }
}
