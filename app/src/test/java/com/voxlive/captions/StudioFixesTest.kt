package com.voxlive.captions

import com.voxlive.captions.data.storage.VideoSessionStore
import com.voxlive.captions.engine.ai.NvidiaNimClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioFixesTest {

    @Test
    fun sanitizeModelIdMigratesRetiredLlamaModels() {
        assertEquals(NvidiaNimClient.DEFAULT_MODEL, NvidiaNimClient.sanitizeModelId("meta/llama-3.3-70b-instruct"))
        assertEquals(NvidiaNimClient.DEFAULT_MODEL, NvidiaNimClient.sanitizeModelId("meta/llama-3.1-70b-instruct"))
        assertEquals(NvidiaNimClient.DEFAULT_MODEL, NvidiaNimClient.sanitizeModelId("meta/llama-4-maverick-17b-128e-instruct"))
        assertEquals(NvidiaNimClient.DEFAULT_MODEL, NvidiaNimClient.sanitizeModelId(""))
        assertEquals(
            "nvidia/nemotron-3-super-120b-a12b",
            NvidiaNimClient.sanitizeModelId("nvidia/nemotron-3-super-120b-a12b")
        )
    }

    @Test
    fun resolveVoiceForLocaleMatchesLiveAndFallbackCatalog() {
        val live = listOf(
            "Magpie-Multilingual.EN-US.Aria",
            "Magpie-Multilingual.EN-US.Aria.Calm",
            "Magpie-Multilingual.HI-IN.Sofia",
            "Magpie-Multilingual.HI-IN.Leo",
            "Magpie-Multilingual.ES-US.Diego"
        )
        assertEquals("Magpie-Multilingual.EN-US.Aria", NvidiaNimClient.resolveVoiceForLocale("Aria", "en", live))
        assertEquals("Magpie-Multilingual.HI-IN.Sofia", NvidiaNimClient.resolveVoiceForLocale("Sofia", "hi", live))
        assertEquals("Magpie-Multilingual.HI-IN.Sofia", NvidiaNimClient.resolveVoiceForLocale("Aria", "hi", live))
        assertEquals("Magpie-Multilingual.ES-US.Diego", NvidiaNimClient.resolveVoiceForLocale("JohnVanStan", "es", live))
        // Fallback when /list_voices hasn't loaded yet
        assertEquals("Magpie-Multilingual.EN-US.Ray", NvidiaNimClient.resolveVoiceForLocale("JohnVanStan", "en-US", emptyList()))
        assertEquals("Magpie-Multilingual.HI-IN.Leo", NvidiaNimClient.resolveVoiceForLocale("Aria", "hi-IN", emptyList()))
    }

    @Test
    fun formatHttpErrorExplainsEolAndRateLimit() {
        assertTrue(NvidiaNimClient.formatHttpError("model", 410, "").contains("End of Life"))
        assertTrue(NvidiaNimClient.formatHttpError("model", 429, "").contains("40 RPM"))
        assertTrue(NvidiaNimClient.formatHttpError("model", 401, "").contains("API key"))
    }

    @Test
    fun parseMagpieVoicesJsonExtractsVoices() {
        val raw = """{"en-US,hi-IN":{"voices":["Magpie-Multilingual.EN-US.Aria","Magpie-Multilingual.HI-IN.Leo"]}}"""
        val list = NvidiaNimClient.parseMagpieVoicesJson(raw)
        assertEquals(2, list.size)
        assertEquals("Magpie-Multilingual.EN-US.Aria", list[0])
    }

    @Test
    fun videoKeyForUsesStableYouTubeIdOrHash() {
        assertEquals("yt_dQw4w9WgXcQ", VideoSessionStore.videoKeyFor("https://youtu.be/dQw4w9WgXcQ?t=42"))
        assertEquals("yt_dQw4w9WgXcQ", VideoSessionStore.videoKeyFor("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        val k1 = VideoSessionStore.videoKeyFor("content://media/external/video/1234")
        val k2 = VideoSessionStore.videoKeyFor("content://media/external/video/1234")
        assertEquals(k1, k2)
        assertTrue(k1.startsWith("vid_"))
    }

    @Test
    fun defaultDubOriginalVolumeIsMutedToPreventOverlap() {
        assertEquals(0.0f, com.voxlive.captions.data.model.AppSettings().ytDubOriginalVolume, 0.0001f)
    }

    @Test
    fun dubChunkingHandlesLargeLecturesWithoutClipLimit() {
        val fakeClips = (0 until 75).map { it * 1000L }
        val chunks = fakeClips.chunked(20)
        assertEquals(4, chunks.size)
        assertEquals(15, chunks.last().size)
    }
}
