package com.voxlive.captions

import com.voxlive.captions.data.model.CaptionSegment
import com.voxlive.captions.data.model.TranscriptSession
import com.voxlive.captions.engine.text.ExportFormat
import com.voxlive.captions.engine.text.TranscriptExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptExporterTest {

    private val sampleSession = TranscriptSession(
        id = "sess-1",
        title = "Demo Session",
        createdAtMs = 1_700_000_000_000L,
        updatedAtMs = 1_700_000_005_000L,
        sourceLang = "en",
        targetLang = "es",
        segments = listOf(
            CaptionSegment(
                id = "1",
                originalText = "Hello everyone.",
                translatedText = "Hola a todos.",
                timestampMs = 1_700_000_000_000L,
                durationMs = 2000L,
                speaker = "Speaker 1",
                isStarred = true,
                latencyMs = 42L,
                translationEngine = "ML Kit"
            ),
            CaptionSegment(
                id = "2",
                originalText = "Welcome to VoxLive.",
                translatedText = "Bienvenidos a VoxLive.",
                timestampMs = 1_700_000_003_500L,
                durationMs = 2500L,
                speaker = "Speaker 2"
            )
        )
    )

    @Test
    fun formatTimecode_matchesSrtAndVttSpecs() {
        assertEquals("00:00:00,000", TranscriptExporter.formatTimecode(0L, ','))
        assertEquals("01:02:03.456", TranscriptExporter.formatTimecode(3_723_456L, '.'))
    }

    @Test
    fun toSrt_containsSequentialIndicesAndTimecodes() {
        val srt = TranscriptExporter.export(sampleSession, ExportFormat.SRT)
        assertTrue(srt.contains("1\n00:00:00,000 --> 00:00:02,000\nHello everyone.\nHola a todos."))
        assertTrue(srt.contains("2\n00:00:03,500 --> 00:00:06,000\nWelcome to VoxLive.\nBienvenidos a VoxLive."))
    }

    @Test
    fun toVtt_startsWithWebVttHeader() {
        val vtt = TranscriptExporter.export(sampleSession, ExportFormat.VTT, includeOriginal = false, includeTranslated = true)
        assertTrue(vtt.startsWith("WEBVTT\n\n"))
        assertTrue(vtt.contains("00:00:00.000 --> 00:00:02.000\nHola a todos."))
        assertTrue(!vtt.contains("Hello everyone."))
    }

    @Test
    fun toJson_andMarkdown_andTxt_succeed() {
        val json = TranscriptExporter.export(sampleSession, ExportFormat.JSON)
        assertTrue(json.contains("\"title\": \"Demo Session\""))
        assertTrue(json.contains("\"Hola a todos.\""))

        val md = TranscriptExporter.export(sampleSession, ExportFormat.MD)
        assertTrue(md.startsWith("# Demo Session"))
        assertTrue(md.contains("⭐"))

        val txt = TranscriptExporter.export(sampleSession, ExportFormat.TXT)
        assertTrue(txt.contains("EN -> ES"))
        assertTrue(txt.contains("→ Bienvenidos a VoxLive."))
    }
}
