package com.voxlive.captions

import com.voxlive.captions.engine.ai.BlueSkipStateMachine
import com.voxlive.captions.engine.ai.CutSegment
import com.voxlive.captions.engine.ai.LectureCutterEngine
import com.voxlive.captions.engine.ai.NvidiaNimClient
import com.voxlive.captions.engine.youtube.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LectureCutterTest {

    private val blue1 = CutSegment("b1", 10_000L, 30_000L, "greeting", "Greeting", "how are you", "On-Device", true)
    private val blue2 = CutSegment("b2", 60_000L, 90_000L, "promo", "Promo", "subscribe", "SponsorBlock", true)
    private val segs = listOf(blue1, blue2)

    @Test
    fun normalPlaybackSkipsBlueSegment() {
        val sm = BlueSkipStateMachine()
        assertNull(sm.checkSkip(9_000L, segs, skipEnabled = true))
        val skip = sm.checkSkip(10_500L, segs, skipEnabled = true)
        assertNotNull(skip)
        assertEquals("b1", skip?.id)
        assertEquals(30_000L, skip?.endMs)
    }

    @Test
    fun userSeekingInsideBlueLetsThemFinishAndReArmsSkipAfter() {
        val sm = BlueSkipStateMachine()
        // User seeks directly inside blue1 at 15s
        sm.onUserSeekedTo(15_000L, segs)
        assertNull(sm.checkSkip(15_200L, segs, skipEnabled = true))
        assertNull(sm.checkSkip(22_000L, segs, skipEnabled = true))
        assertNull(sm.checkSkip(29_500L, segs, skipEnabled = true))

        // Playback leaves blue1 into normal lecture content at 31s -> re-arms skip!
        assertNull(sm.checkSkip(31_000L, segs, skipEnabled = true))

        // Normal forward progression approaching blue2 (60s) -> MUST skip!
        assertNull(sm.checkSkip(59_500L, segs, skipEnabled = true))
        val skip2 = sm.checkSkip(60_400L, segs, skipEnabled = true)
        assertNotNull(skip2)
        assertEquals("b2", skip2?.id)

        // Jumping forward directly INTO blue2 from 31s -> lets user watch blue2!
        val smJump = BlueSkipStateMachine()
        assertNull(smJump.checkSkip(31_000L, segs, skipEnabled = true))
        assertNull(smJump.checkSkip(65_000L, segs, skipEnabled = true))
        assertNull(smJump.checkSkip(70_000L, segs, skipEnabled = true))
    }

    @Test
    fun userRewindingIntoBlueLetsThemWatchIt() {
        val sm = BlueSkipStateMachine()
        assertNull(sm.checkSkip(40_000L, segs, skipEnabled = true))
        // Unreported rewind jump straight into blue1 at 20s
        assertNull(sm.checkSkip(20_000L, segs, skipEnabled = true))
        assertNull(sm.checkSkip(25_000L, segs, skipEnabled = true))
    }

    @Test
    fun keepRangesSubtractBlueBlocksCleanly() {
        val keeps = LectureCutterEngine.computeKeepRanges(120_000L, segs)
        assertEquals(listOf(0L to 10_000L, 30_000L to 60_000L, 90_000L to 120_000L), keeps)
    }

    @Test
    fun onDeviceAnalyzerFlagsGreetingAndProtectsFormulas() {
        val cues = listOf(
            SubtitleCue(0, 0L, 5_000L, "Hello everyone, how are you doing today?"),
            SubtitleCue(1, 5_500L, 12_000L, "Did you do your homework from last class?"),
            SubtitleCue(2, 13_000L, 25_000L, "Therefore the formula for derivative equals zero at maximum"),
            SubtitleCue(3, 35_000L, 42_000L, "Like and subscribe to the channel and check the promo code")
        )
        val cuts = LectureCutterEngine.analyzeOnDevice(cues, totalDurationMs = 120_000L, sensitivity = 0.55f)
        assertTrue(cuts.any { it.category == "greeting" || it.category == "homework" })
        assertTrue(cuts.any { it.category == "promo" })
        assertTrue(cuts.none { it.startMs >= 13_000L && it.endMs <= 25_000L })
    }

    @Test
    fun nvidiaJsonParserExtractsCutSegments() {
        val json = """[{"start": 0.0, "end": 42.5, "category": "greeting", "label": "Intro banter", "reason": "Small talk"}]"""
        val list = NvidiaNimClient.parseCutArray(json, "NVIDIA AI", 0)
        assertEquals(1, list.size)
        assertEquals(0L, list[0].startMs)
        assertEquals(42_500L, list[0].endMs)
        assertEquals("NVIDIA AI", list[0].source)
    }

    @Test
    fun extractYouTubeIdWorksAcrossFormats() {
        assertEquals("dQw4w9WgXcQ", LectureCutterEngine.extractYouTubeVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=5s"))
        assertEquals("dQw4w9WgXcQ", LectureCutterEngine.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", LectureCutterEngine.extractYouTubeVideoId("https://youtube.com/live/dQw4w9WgXcQ?feature=share"))
    }
}
