/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io

import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.RichLyricLine
import io.github.proify.lyricon.lyric.model.lyricMetadataOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RichLyricLineNormalizeTest {

    @Test
    fun normalizesEveryWordGroupAndRebuildsTexts() {
        val line = RichLyricLine(
            begin = 0,
            end = 1000,
            duration = 1000,
            isAlignedRight = true,
            metadata = lyricMetadataOf("k" to "v"),
            text = "stale",
            words = listOf(
                LyricWord(begin = 0, duration = 500, end = 500, text = "M"),
                LyricWord(begin = -1, end = -1, text = " "),
                LyricWord(begin = 500, duration = 500, end = 1000, text = "ain"),
            ),
            secondary = "stale",
            secondaryWords = listOf(LyricWord(begin = 0, duration = 500, end = 500, text = "S")),
            translation = "stale",
            translationWords = listOf(
                LyricWord(begin = 0, duration = 500, end = 500, text = "T"),
            ),
            roma = "roma",
        )

        val normalized = line.normalize()

        assertEquals("M ain", normalized.text)
        assertEquals("S", normalized.secondary)
        assertEquals("T", normalized.translation)
        assertEquals("roma", normalized.roma)
        assertEquals(2, normalized.words?.size)
        assertEquals(1, normalized.secondaryWords?.size)
        assertEquals(1, normalized.translationWords?.size)
        assertTrue(normalized.isAlignedRight)
        assertEquals(lyricMetadataOf("k" to "v"), normalized.metadata)
    }

    @Test
    fun keepsTextsWhenWordGroupsAreNull() {
        val line = RichLyricLine(
            begin = 0,
            end = 100,
            duration = 100,
            text = "main",
            words = null,
            secondary = "secondary",
            secondaryWords = null,
            translation = "translation",
            translationWords = null,
            roma = "roma",
        )

        val normalized = line.normalize()

        assertEquals("main", normalized.text)
        assertEquals("secondary", normalized.secondary)
        assertEquals("translation", normalized.translation)
        assertEquals("roma", normalized.roma)
        assertNull(normalized.words)
        assertNull(normalized.secondaryWords)
        assertNull(normalized.translationWords)
    }

    @Test
    fun keepsTextsWhenWordGroupsAreEmpty() {
        val line = RichLyricLine(
            begin = 0,
            end = 100,
            duration = 100,
            text = "main",
            words = emptyList(),
            secondary = "secondary",
            secondaryWords = emptyList(),
            translation = "translation",
            translationWords = emptyList(),
        )

        val normalized = line.normalize()

        assertEquals("main", normalized.text)
        assertEquals("secondary", normalized.secondary)
        assertEquals("translation", normalized.translation)
        assertEquals(emptyList<LyricWord>(), normalized.words)
        assertEquals(emptyList<LyricWord>(), normalized.secondaryWords)
        assertEquals(emptyList<LyricWord>(), normalized.translationWords)
    }

    @Test
    fun keepsTextWhenWordGroupNormalizesToEmpty() {
        val line = RichLyricLine(
            begin = 0,
            end = 100,
            duration = 100,
            text = "main",
            words = listOf(LyricWord(begin = 0, duration = 100, end = 100, text = "")),
        )

        val normalized = line.normalize()

        assertEquals("main", normalized.text)
        assertEquals(emptyList<LyricWord>(), normalized.words)
    }

    @Test
    fun keepsTextWhenAllWordsHaveInvalidTiming() {
        val line = RichLyricLine(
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
    fun returnsDeepCopyWithoutSharingWordInstances() {
        val line = RichLyricLine(
            begin = 0,
            end = 100,
            duration = 100,
            text = "main",
            words = listOf(LyricWord(begin = 0, duration = 100, end = 100, text = "M")),
            secondary = "secondary",
            secondaryWords = listOf(LyricWord(begin = 0, duration = 100, end = 100, text = "S")),
            translation = "translation",
            translationWords = listOf(
                LyricWord(begin = 0, duration = 100, end = 100, text = "T"),
            ),
        )

        val normalized = line.normalize()

        assertNotSame(line, normalized)
        assertNotSame(line.words?.first(), normalized.words?.first())
        assertNotSame(line.secondaryWords?.first(), normalized.secondaryWords?.first())
        assertNotSame(line.translationWords?.first(), normalized.translationWords?.first())
    }

    @Test
    fun doesNotMutateInput() {
        val line = RichLyricLine(
            begin = 0,
            end = 1000,
            duration = 1000,
            text = "stale",
            words = listOf(
                LyricWord(begin = 0, duration = 500, end = 500, text = "M"),
                LyricWord(begin = -1, end = -1, text = " "),
                LyricWord(begin = 500, duration = 500, end = 1000, text = "ain"),
            ),
            secondary = "stale",
            secondaryWords = listOf(LyricWord(begin = 0, duration = 500, end = 500, text = "S")),
            translation = "stale",
            translationWords = listOf(
                LyricWord(begin = 0, duration = 500, end = 500, text = "T"),
            ),
        )
        val snapshot = line.deepCopy()

        line.normalize()

        assertEquals(snapshot, line)
    }
}
