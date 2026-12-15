package com.voxlive.captions.engine.text

import com.voxlive.captions.data.model.GlossaryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

object TextProcessor {

    private val profanityWords = listOf(
        "fuck", "fucking", "fucker", "shit", "shitty", "bullshit",
        "bitch", "asshole", "bastard", "damn", "crap"
    )

    private val profanityRegex by lazy {
        Regex("\\b(${profanityWords.joinToString("|")})\\b", RegexOption.IGNORE_CASE)
    }

    private val multiSpaceRegex = Regex("\\s+")

    fun process(
        raw: String,
        smartPunctuation: Boolean = true,
        profanityFilter: Boolean = false,
        glossary: List<GlossaryEntry> = emptyList(),
        isFinal: Boolean = true
    ): String {
        var text = raw.replace(multiSpaceRegex, " ").trim()
        if (text.isEmpty()) return ""

        // Apply user custom glossary replacements
        for (entry in glossary) {
            val target = entry.find.trim()
            if (target.isEmpty()) continue
            val regex = Regex("\\b${Regex.escape(target)}\\b", RegexOption.IGNORE_CASE)
            text = regex.replace(text) { entry.replace }
        }

        if (profanityFilter) {
            text = profanityRegex.replace(text) { m ->
                val word = m.value
                if (word.length <= 2) "*".repeat(word.length)
                else word.first() + "*".repeat(word.length - 2) + word.last()
            }
        }

        if (smartPunctuation && text.isNotEmpty()) {
            val first = text[0]
            if (first.isLetter() && first.isLowerCase()) {
                text = first.titlecaseChar() + text.substring(1)
            }
            if (isFinal) {
                val last = text.last()
                if (last.isLetterOrDigit()) {
                    val lower = text.lowercase()
                    val isQuestion = lower.startsWith("what ") ||
                        lower.startsWith("where ") ||
                        lower.startsWith("when ") ||
                        lower.startsWith("why ") ||
                        lower.startsWith("how ") ||
                        lower.startsWith("who ") ||
                        lower.startsWith("is ") ||
                        lower.startsWith("are ") ||
                        lower.startsWith("can ") ||
                        lower.startsWith("could ") ||
                        lower.startsWith("would ") ||
                        lower.startsWith("do you ") ||
                        lower.startsWith("did you ")
                    text += if (isQuestion) "?" else "."
                }
            }
        }

        return text
    }

    /** Suppresses near-identical consecutive partial/final strings emitted by speech recognizers. */
    fun isDuplicate(previous: String, current: String): Boolean {
        val a = previous.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
        val b = current.trim().lowercase().replace(Regex("[^\\p{L}\\p{N}\\s]"), "")
        return a.isNotEmpty() && a == b
    }

    /** Computes RMS decibels (-60f .. 0f) from 16-bit mono PCM samples. */
    fun computeRmsDb(samples: ShortArray, count: Int): Float {
        if (count <= 0) return -60f
        var sum = 0.0
        for (i in 0 until count) {
            val norm = samples[i] / 32768.0
            sum += norm * norm
        }
        val rms = sqrt(sum / count)
        if (rms < 1e-6) return -60f
        val db = (20.0 * log10(rms)).toFloat()
        return db.coerceIn(-60f, 0f)
    }

    /**
     * Generates 32 normalized waveform bars (0.06f..1.0f) from raw PCM samples.
     */
    fun computeWaveformBars(samples: ShortArray, count: Int, bins: Int = 32): List<Float> {
        if (count <= 0 || bins <= 0) return List(bins.coerceAtLeast(1)) { 0.06f }
        val chunk = (count / bins).coerceAtLeast(1)
        val out = ArrayList<Float>(bins)
        for (b in 0 until bins) {
            val start = b * chunk
            if (start >= count) {
                out.add(0.06f)
                continue
            }
            val end = (start + chunk).coerceAtMost(count)
            var peak = 0
            for (i in start until end) {
                val amp = abs(samples[i].toInt())
                if (amp > peak) peak = amp
            }
            val normalized = (peak / 18000f).coerceIn(0.06f, 1.0f)
            out.add(normalized)
        }
        return out
    }

    /** Classifies audio energy & zero-crossing rate into a lightweight live sound event tag. */
    fun classifySoundEvent(
        samples: ShortArray,
        count: Int,
        rmsDb: Float,
        vadThresholdDb: Float
    ): String {
        if (count < 64 || rmsDb < vadThresholdDb - 6f) return "Silence"
        if (rmsDb > -10f) return "Loud"
        var zeroCrossings = 0
        var prev = samples[0].toInt()
        for (i in 1 until count) {
            val cur = samples[i].toInt()
            if ((cur >= 0 && prev < 0) || (cur < 0 && prev >= 0)) zeroCrossings++
            prev = cur
        }
        val zcr = zeroCrossings.toFloat() / count.toFloat()
        return when {
            zcr > 0.24f -> "High/Noise"
            zcr in 0.04f..0.22f && rmsDb >= vadThresholdDb -> "Speech"
            rmsDb >= vadThresholdDb - 2f -> "Music/Tone"
            else -> "Ambient"
        }
    }

    fun formatClock(timestampMs: Long): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
    }

    fun formatShortDate(timestampMs: Long): String {
        return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestampMs))
    }
}
