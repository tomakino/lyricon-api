/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io

import io.github.proify.lyricon.lyric.model.LyricLine
import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.lyricMetadataOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricLineNormalizeTest {

    @Test
    fun rebuildsTextFromNormalizedWords() {
        val line = LyricLine(
            begin = 0,
            end = 1000,
            duration = 1000,
            isAlignedRight = true,
            metadata = lyricMetadataOf("role" to "chorus"),
            text = "stale",
            words = listOf(
                LyricWord(begin = 0, duration = 500, end = 500, text = "Hello"),
                LyricWord(begin = -1, end = -1, text = " "),
                LyricWord(begin = 500, duration = 500, end = 1000, text = "world"),
            ),
        )

        val normalized = line.normalize()

        assertEquals("Hello world", normalized.text)
        assertEquals(2, normalized.words?.size)
        assertEquals(listOf("Hello ", "world"), normalized.words?.map { it.text })
        assertEquals(0L, normalized.begin)
        assertEquals(1000L, normalized.end)
        assertEquals(1000L, normalized.duration)
        assertTrue(normalized.isAlignedRight)
        assertEquals(lyricMetadataOf("role" to "chorus"), normalized.metadata)
    }

    @Test
    fun keepsTextWhenWordsAreNull() {
        val line = LyricLine(begin = 0, end = 100, duration = 100, text = "keep", words = null)

        val normalized = line.normalize()

        assertEquals("keep", normalized.text)
        assertNull(normalized.words)
    }

    @Test
    fun keepsTextWhenWordsAreEmpty() {
        val line = LyricLine(
            begin = 0,
            end = 100,
            duration = 100,
            text = "keep",
            words = emptyList(),
        )

        val normalized = line.normalize()

        assertEquals("keep", normalized.text)
        assertEquals(emptyList<LyricWord>(), normalized.words)
    }

    @Test
    fun keepsTextWhenAllWordsLackText() {
        val line = LyricLine(
            begin = 0,
            end = 100,
            duration = 100,
            text = "keep",
            words = listOf(LyricWord(begin = 0, duration = 100, end = 100, text = "")),
        )

        val normalized = line.normalize()

        assertEquals("keep", normalized.text)
        assertEquals(emptyList<LyricWord>(), normalized.words)
    }

    @Test
    fun keepsOriginalTextWhenAllWordsHaveInvalidTiming() {
        val line = LyricLine(
            begin = 0,
            end = 1000,
            duration = 1000,
            text = "stale",
            words = listOf(
                LyricWord(text = "stale"),
                LyricWord(text = "stale2"),
            ),
        )

        val normalized = line.normalize()

        assertEquals(emptyList<LyricWord>(), normalized.words)
        assertEquals("stale", normalized.text)
    }

    @Test
    fun returnsDeepCopyWithoutSharingWords() {
        val line = LyricLine(
            begin = 0,
            end = 100,
            duration = 100,
            text = "x",
            words = listOf(LyricWord(begin = 0, duration = 100, end = 100, text = "x")),
        )

        val normalized = line.normalize()

        assertNotSame(line, normalized)
        assertNotSame(line.words?.first(), normalized.words?.first())
        assertEquals(line.words, normalized.words)
    }

    @Test
    fun doesNotMutateInput() {
        val line = LyricLine(
            begin = 0,
            end = 1000,
            duration = 1000,
            text = "stale",
            words = listOf(
                LyricWord(begin = 0, duration = 500, end = 500, text = "Hello"),
                LyricWord(begin = -1, end = -1, text = " "),
                LyricWord(begin = 500, duration = 500, end = 1000, text = "world"),
            ),
        )
        val snapshot = line.deepCopy()

        line.normalize()

        assertEquals(snapshot, line)
    }
}
