package com.voxlive.captions

import com.voxlive.captions.data.model.GlossaryEntry
import com.voxlive.captions.engine.text.TextProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class TextProcessorTest {

    @Test
    fun process_capitalizesAndAddsPeriodAndQuestionMark() {
        assertEquals("Hello world.", TextProcessor.process("hello   world", smartPunctuation = true, isFinal = true))
        assertEquals("Where is the train?", TextProcessor.process("where is the train", smartPunctuation = true, isFinal = true))
        assertEquals("Testing partial", TextProcessor.process("testing partial", smartPunctuation = true, isFinal = false))
    }

    @Test
    fun process_appliesGlossaryAndProfanityFilter() {
        val out = TextProcessor.process(
            raw = "vox live is damn fast",
            smartPunctuation = true,
            profanityFilter = true,
            glossary = listOf(GlossaryEntry("vox live", "VoxLive")),
            isFinal = true
        )
        assertEquals("VoxLive is d**n fast.", out)
    }

    @Test
    fun isDuplicate_ignoresCaseAndPunctuation() {
        assertTrue(TextProcessor.isDuplicate("Hello, world!", "hello world"))
        assertFalse(TextProcessor.isDuplicate("Hello world", "Goodbye world"))
    }

    @Test
    fun audioMetrics_computeRmsBarsAndSoundEvents() {
        val silence = ShortArray(512)
        val silenceDb = TextProcessor.computeRmsDb(silence, silence.size)
        assertEquals(-60f, silenceDb, 0.01f)
        assertEquals("Silence", TextProcessor.classifySoundEvent(silence, silence.size, silenceDb, -44f))

        // Generate a ~440Hz speech-band sine wave at moderate amplitude
        val tone = ShortArray(1024) { i ->
            (sin(2.0 * Math.PI * 440.0 * i / 16000.0) * 8000.0).toInt().toShort()
        }
        val db = TextProcessor.computeRmsDb(tone, tone.size)
        assertTrue("Expected audible dB, got $db", db > -25f && db < -5f)
        val bars = TextProcessor.computeWaveformBars(tone, tone.size, 32)
        assertEquals(32, bars.size)
        assertTrue(bars.all { it in 0.06f..1.0f })
        assertEquals("Speech", TextProcessor.classifySoundEvent(tone, tone.size, db, -44f))
    }
}
