package com.voxlive.captions

import com.voxlive.captions.engine.youtube.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleParserTest {

    @Test
    fun extractUrl_handlesYouTubeShareText() {
        assertEquals(
            "https://youtu.be/dQw4w9WgXcQ?si=abc",
            SubtitleParser.extractUrl("Check this out! https://youtu.be/dQw4w9WgXcQ?si=abc.")
        )
        assertNull(SubtitleParser.extractUrl("no link here"))
    }

    @Test
    fun parse_webVttAndDeduplicatesRollingLines() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:03.000 align:start
            Hello <c>world</c> &amp; friends

            00:00:02.500 --> 00:00:04.500
            Hello world & friends

            00:00:05.000 --> 00:00:07.250
            Welcome to VoxLive!
        """.trimIndent()
        val cues = SubtitleParser.parse(vtt)
        assertEquals(2, cues.size)
        assertEquals("Hello world & friends", cues[0].text)
        assertEquals(1000L, cues[0].startMs)
        assertEquals(4500L, cues[0].endMs)
        assertEquals("Welcome to VoxLive!", cues[1].text)
    }

    @Test
    fun parse_youTubeXmlAndTtml() {
        val xml = """<transcript><text start="1.5" dur="2.0">First &amp;#39;line&amp;#39;</text><text start="4.0" dur="1.5">Second</text></transcript>"""
        val xmlCues = SubtitleParser.parse(xml)
        assertEquals(2, xmlCues.size)
        assertEquals("First 'line'", xmlCues[0].text)
        assertEquals(1500L, xmlCues[0].startMs)

        val ttml = """<tt><body><div><p begin="00:00:10.500" end="00:00:13.000">Hola<br/>mundo</p></div></body></tt>"""
        val ttmlCues = SubtitleParser.parse(ttml)
        assertEquals(1, ttmlCues.size)
        assertEquals("Hola mundo", ttmlCues[0].text)
        assertEquals(10_500L, ttmlCues[0].startMs)
    }

    @Test
    fun findActiveCueIndex_binarySearchMatchesPlaybackTime() {
        val cues = SubtitleParser.parse(
            """
            1
            00:00:02,000 --> 00:00:05,000
            First

            2
            00:00:08,000 --> 00:00:10,000
            Second
            """.trimIndent()
        )
        assertEquals(-1, SubtitleParser.findActiveCueIndex(cues, 500L))
        assertEquals(0, SubtitleParser.findActiveCueIndex(cues, 3200L))
        assertEquals(-1, SubtitleParser.findActiveCueIndex(cues, 6500L))
        assertEquals(1, SubtitleParser.findActiveCueIndex(cues, 8000L))
    }
}
