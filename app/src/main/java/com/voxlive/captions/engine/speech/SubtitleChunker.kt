package com.voxlive.captions.engine.speech

/**
 * Splits continuous monologue speech (e.g., YouTube videos & livestreams without long pauses)
 * into crisp, readable subtitle chunks without resetting the underlying acoustic decoder.
 */
class SubtitleChunker(
    private val maxWordsPerChunk: Int = 14
) {
    private var committedWords: Int = 0

    /**
     * Given the latest full partial utterance from Vosk, returns:
     * - chunksToFinalize: completed chunks ready to commit as subtitle lines
     * - remainingPartial: the active trailing phrase still being spoken
     */
    fun onPartial(fullPartial: String): Pair<List<String>, String> {
        val words = fullPartial.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList<String>() to ""

        if (words.size < committedWords) {
            committedWords = 0
        }

        val finalized = mutableListOf<String>()
        while (words.size - committedWords >= maxWordsPerChunk) {
            val end = committedWords + maxWordsPerChunk
            val chunk = words.subList(committedWords, end).joinToString(" ")
            finalized.add(chunk)
            committedWords = end
        }

        val trailing = if (committedWords < words.size) {
            words.subList(committedWords, words.size).joinToString(" ")
        } else ""

        return finalized to trailing
    }

    /**
     * Given the finalized full utterance from Vosk, returns only the uncommitted tail
     * and resets the cursor for the next utterance.
     */
    fun onFinal(fullText: String): String {
        val words = fullText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val tail = if (committedWords < words.size) {
            words.subList(committedWords, words.size).joinToString(" ")
        } else ""
        committedWords = 0
        return tail
    }

    fun reset() {
        committedWords = 0
    }
}
