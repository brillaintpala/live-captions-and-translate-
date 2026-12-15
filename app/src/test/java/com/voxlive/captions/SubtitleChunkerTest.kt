package com.voxlive.captions

import com.voxlive.captions.engine.speech.SubtitleChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleChunkerTest {

    @Test
    fun splitsLongMonologueWithoutLosingWords() {
        val chunker = SubtitleChunker(maxWordsPerChunk = 5)

        val (c1, p1) = chunker.onPartial("one two three four")
        assertTrue(c1.isEmpty())
        assertEquals("one two three four", p1)

        val (c2, p2) = chunker.onPartial("one two three four five six seven")
        assertEquals(listOf("one two three four five"), c2)
        assertEquals("six seven", p2)

        val (c3, p3) = chunker.onPartial("one two three four five six seven eight nine ten eleven")
        assertEquals(listOf("six seven eight nine ten"), c3)
        assertEquals("eleven", p3)

        val tail = chunker.onFinal("one two three four five six seven eight nine ten eleven twelve")
        assertEquals("eleven twelve", tail)

        // Next utterance starts fresh
        val (c4, p4) = chunker.onPartial("hello world")
        assertTrue(c4.isEmpty())
        assertEquals("hello world", p4)
    }

    @Test
    fun handlesShortUtteranceDirectlyOnFinal() {
        val chunker = SubtitleChunker(maxWordsPerChunk = 12)
        assertEquals("short clip", chunker.onFinal("short clip"))
    }
}
