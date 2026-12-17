package com.voxlive.captions.engine.ai

import com.voxlive.captions.engine.youtube.SubtitleCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CutSegment(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val category: String,
    val label: String,
    val reason: String,
    val source: String, // "On-Device", "SponsorBlock", "NVIDIA AI"
    val isCut: Boolean = true
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Pure Kotlin state machine implementing the EXACT user BLUE-segment playback rule:
 * - Normal playback arriving at a BLUE (cut) segment -> SKIP immediately to `seg.endMs`.
 * - User seeks back or jumps/lands INSIDE a BLUE segment -> DO NOT skip!
 *   Allow the user to finish watching that entire blue segment uninterrupted.
 * - Once playback leaves that blue segment -> re-arm skipping for all subsequent blue segments.
 */
class BlueSkipStateMachine {

    private var allowedSegmentId: String? = null
    private var lastObservedPosMs: Long = -1L

    fun reset() {
        allowedSegmentId = null
        lastObservedPosMs = -1L
    }

    /**
     * Call whenever the user explicitly seeks (slider drag, chapter tap, rewind/forward,
     * double-tap, clicking a BLUE segment timestamp, or "Tap to watch skipped part").
     */
    fun onUserSeekedTo(positionMs: Long, segments: List<CutSegment>) {
        val landed = segments.firstOrNull { it.isCut && positionMs >= it.startMs && positionMs < it.endMs }
        allowedSegmentId = landed?.id
        lastObservedPosMs = positionMs
    }

    /**
     * Evaluates playback tick. Returns the target `CutSegment` to skip over, or `null` to keep playing.
     */
    fun checkSkip(positionMs: Long, segments: List<CutSegment>, skipEnabled: Boolean): CutSegment? {
        val prev = lastObservedPosMs
        lastObservedPosMs = positionMs
        if (!skipEnabled || segments.isEmpty()) return null

        // Detect an external/unreported jump backwards or large jump into a blue segment
        if (prev >= 0L && (positionMs < prev - 1500L || positionMs > prev + 3500L)) {
            val landed = segments.firstOrNull { it.isCut && positionMs >= it.startMs && positionMs < it.endMs }
            allowedSegmentId = landed?.id
            return null
        }

        val current = segments.firstOrNull { it.isCut && positionMs >= it.startMs && positionMs < it.endMs }
        if (current == null) {
            // Left the previously allowed blue segment -> re-arm skipping!
            if (allowedSegmentId != null) allowedSegmentId = null
            return null
        }

        // User intentionally entered/landed in this blue block -> let them finish it!
        if (current.id == allowedSegmentId) {
            return null
        }

        // Normal forward entry into a blue segment -> SKIP!
        return current
    }
}

object LectureCutterEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val nonLectureRules: List<Triple<String, String, List<String>>> = listOf(
        Triple(
            "greeting",
            "Greeting / small talk",
            listOf(
                "how are you", "how are u", "how's it going", "hope you are doing well",
                "good morning", "good evening", "good afternoon", "hello everyone",
                "hey guys", "hi everyone", "welcome back", "kaise ho", "kaise hain",
                "sab theek", "namaste", "namaskar", "hello students", "what's up guys"
            )
        ),
        Triple(
            "homework",
            "Homework / revision check",
            listOf(
                "did you do", "did you finish", "did you complete", "did you watch",
                "homework", "assignment check", "previous class", "last class",
                "who is absent", "attendance", "roll number", "present sir",
                "kal ka revise", "homework kiya", "padh kar aaye"
            )
        ),
        Triple(
            "setup",
            "Audio / setup / waiting",
            listOf(
                "can you hear me", "am i audible", "is my voice clear", "is my screen visible",
                "screen dikh rahi", "aawaz aa rahi", "voice clear", "audio check", "mic check",
                "let's wait", "wait a minute", "wait for everyone", "join fast",
                "share the link", "network issue", "technical issue", "sorry for the delay",
                "buffering", "let me drink water", "give me a second", "one minute guys",
                "camera on", "screen share", "comment if you can hear", "type yes in chat"
            )
        ),
        Triple(
            "promo",
            "Promo / subscribe / ads",
            listOf(
                "like and subscribe", "smash the like", "hit the bell", "hit subscribe",
                "subscribe to the channel", "share this video", "check out my",
                "description box", "link in the description", "promo code", "coupon code",
                "discount code", "sponsored by", "telegram channel", "telegram group",
                "follow me on instagram", "join our batch", "enroll now", "use code",
                "channel ko subscribe", "video ko like", "course purchase"
            )
        ),
        Triple(
            "chitchat",
            "Off-topic banter",
            listOf(
                "tell me in the chat", "write in the comments", "where are you from",
                "how is the weather", "did you eat", "khana khaya", "breakfast",
                "chai pe", "cricket match", "just kidding", "anyway guys", "on a lighter note",
                "before we start", "before starting the lecture", "are you guys ready",
                "josh kaisa hai", "how is the josh", "let's start in"
            )
        )
    )

    private val lectureProtectKeywords = listOf(
        "definition", "theorem", "formula", "equation", "derivative", "integral",
        "calculate", "therefore", "equals", "multiply", "divide", "example",
        "concept", "principle", "law of", "algorithm", "function", "variable",
        "important for exam", "pyq", "previous year question", "step one", "step 1",
        "solution", "let us solve", "let's solve", "chapter", "topic is", "notice that",
        "because", "experiment", "velocity", "acceleration", "molecule", "electron",
        "matrix", "probability", "theorem", "proof", "syntax", "compile", "memory"
    )

    /**
     * Extracts 11-char YouTube video ID from standard / short / live / shorts URLs.
     */
    fun extractYouTubeVideoId(url: String): String? {
        val patterns = listOf(
            Regex("""[?&]v=([a-zA-Z0-9_-]{11})"""),
            Regex("""youtu\.be/([a-zA-Z0-9_-]{11})"""),
            Regex("""youtube\.com/(?:shorts|embed|live)/([a-zA-Z0-9_-]{11})""")
        )
        return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
    }

    /**
     * Fetches free crowdsourced skip segments from SponsorBlock (zero API key!).
     */
    suspend fun fetchSponsorBlockSegments(videoUrl: String): List<CutSegment> =
        withContext(Dispatchers.IO) {
            val videoId = extractYouTubeVideoId(videoUrl) ?: return@withContext emptyList()
            val cats = URLEncoder.encode(
                """["sponsor","selfpromo","interaction","intro","outro","filler","music_offtopic","preview"]""",
                "UTF-8"
            )
            val req = Request.Builder()
                .url("https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$cats")
                .header("User-Agent", "VoxLive/1.5")
                .get()
                .build()

            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching emptyList()
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val seg = obj.optJSONArray("segment") ?: continue
                            if (seg.length() < 2) continue
                            val sMs = (seg.optDouble(0, 0.0) * 1000.0).toLong()
                            val eMs = (seg.optDouble(1, 0.0) * 1000.0).toLong()
                            if (eMs <= sMs + 1000L) continue
                            val cat = obj.optString("category", "sponsor")
                            add(
                                CutSegment(
                                    id = "sb_${obj.optString("UUID", "${i}_$sMs")}",
                                    startMs = sMs,
                                    endMs = eMs,
                                    category = cat,
                                    label = prettyCategory(cat),
                                    reason = "Community-verified SponsorBlock segment",
                                    source = "SponsorBlock",
                                    isCut = true
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

    /**
     * Fast, zero-key, offline heuristic lecture analyzer.
     * Flags greetings, homework checks, mic/audio checks, waiting, promos, banter, and dead silence gaps,
     * while protecting real teaching content.
     */
    fun analyzeOnDevice(
        cues: List<SubtitleCue>,
        totalDurationMs: Long,
        sensitivity: Float = 0.55f
    ): List<CutSegment> {
        if (cues.isEmpty()) return emptyList()
        val rawHits = mutableListOf<CutSegment>()
        val protectBypassScore = if (sensitivity >= 0.72f) 2 else 1

        cues.forEachIndexed { idx, cue ->
            val lower = cue.text.lowercase()
            val protectHits = lectureProtectKeywords.count { lower.contains(it) }
            if (protectHits >= protectBypassScore) return@forEachIndexed

            // Match strongest rule
            for ((cat, label, phrases) in nonLectureRules) {
                val matched = phrases.firstOrNull { lower.contains(it) }
                if (matched != null) {
                    // Slight preference: intro/outro positions get higher confidence
                    val nearEdge = cue.startMs < 180_000L || (totalDurationMs > 0 && cue.startMs > totalDurationMs - 150_000L)
                    if (nearEdge || sensitivity >= 0.45f || cat in setOf("promo", "setup", "homework")) {
                        rawHits += CutSegment(
                            id = "loc_${idx}_${cue.startMs}",
                            startMs = cue.startMs,
                            endMs = cue.endMs.coerceAtLeast(cue.startMs + 2500L),
                            category = cat,
                            label = label,
                            reason = "Matched \"$matched\"",
                            source = "On-Device",
                            isCut = true
                        )
                    }
                    break
                }
            }

            // Flag long dead-air silence gaps (> 7s on balanced, > 5s on aggressive)
            val silenceGapMs = if (sensitivity >= 0.72f) 5000L else 7000L
            if (idx + 1 < cues.size) {
                val gap = cues[idx + 1].startMs - cue.endMs
                if (gap >= silenceGapMs) {
                    rawHits += CutSegment(
                        id = "sil_${idx}_${cue.endMs}",
                        startMs = cue.endMs + 400L,
                        endMs = cues[idx + 1].startMs - 300L,
                        category = "silence",
                        label = "Dead air / pause",
                        reason = "${gap / 1000}s silence gap",
                        source = "On-Device",
                        isCut = true
                    )
                }
            }
        }

        // Merge adjacent hits separated by <= 2.6 seconds into clean contiguous BLUE blocks
        return mergeSegments(rawHits, mergeGapMs = 2600L)
    }

    /**
     * Combines segments from SponsorBlock, On-Device AI, and NVIDIA NIM LLM into sorted,
     * non-overlapping BLUE segments.
     */
    fun mergeSegments(segments: List<CutSegment>, mergeGapMs: Long = 1500L): List<CutSegment> {
        if (segments.isEmpty()) return emptyList()
        val sorted = segments.filter { it.endMs > it.startMs + 800L }.sortedBy { it.startMs }
        if (sorted.isEmpty()) return emptyList()

        val merged = mutableListOf<CutSegment>()
        var cur = sorted.first()
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.startMs <= cur.endMs + mergeGapMs) {
                val preferNext = sourcePriority(next.source) > sourcePriority(cur.source) ||
                    (sourcePriority(next.source) == sourcePriority(cur.source) && cur.category == "silence" && next.category != "silence")
                cur = cur.copy(
                    endMs = maxOf(cur.endMs, next.endMs),
                    category = if (preferNext) next.category else cur.category,
                    label = if (preferNext) next.label else cur.label,
                    reason = if (preferNext) next.reason else cur.reason,
                    source = if (preferNext) next.source else cur.source
                )
            } else {
                merged += cur
                cur = next
            }
        }
        merged += cur
        return merged
    }

    private fun sourcePriority(src: String): Int = when (src) {
        "NVIDIA AI" -> 3
        "SponsorBlock" -> 2
        else -> 1
    }

    private fun prettyCategory(cat: String): String = when (cat) {
        "sponsor" -> "Sponsor"
        "selfpromo" -> "Self-promo"
        "interaction" -> "Subscribe reminder"
        "intro" -> "Intro"
        "outro" -> "Outro"
        "filler" -> "Filler / tangent"
        "music_offtopic" -> "Off-topic music"
        "preview" -> "Recap / preview"
        else -> cat.replaceFirstChar { it.uppercase() }
    }

    /**
     * Computes kept lecture intervals `[startMs, endMs]` by subtracting active cut (BLUE) blocks.
     */
    fun computeKeepRanges(totalDurationMs: Long, segments: List<CutSegment>): List<Pair<Long, Long>> {
        if (totalDurationMs <= 0L) return emptyList()
        val cuts = segments.filter { it.isCut }.sortedBy { it.startMs }
        if (cuts.isEmpty()) return listOf(0L to totalDurationMs)
        val keeps = mutableListOf<Pair<Long, Long>>()
        var cursor = 0L
        for (c in cuts) {
            val s = c.startMs.coerceIn(0L, totalDurationMs)
            val e = c.endMs.coerceIn(0L, totalDurationMs)
            if (s > cursor + 500L) keeps += cursor to s
            if (e > cursor) cursor = e
        }
        if (totalDurationMs > cursor + 500L) keeps += cursor to totalDurationMs
        return keeps
    }
}
