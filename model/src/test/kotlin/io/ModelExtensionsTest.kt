/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io

import io.github.proify.lyricon.lyric.model.LyricLine
import io.github.proify.lyricon.lyric.model.LyricTiming
import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.RichLyricLine
import io.github.proify.lyricon.lyric.model.extensions.deepCopy
import io.github.proify.lyricon.lyric.model.extensions.normalize
import io.github.proify.lyricon.lyric.model.extensions.rebuildTextOrKeep
import io.github.proify.lyricon.lyric.model.extensions.sortedByBegin
import io.github.proify.lyricon.lyric.model.fillZeroDuration
import io.github.proify.lyricon.lyric.model.hasValidTiming
import io.github.proify.lyricon.lyric.model.resolveDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelExtensionsTest {

    @Test
    fun listDeepCopyCreatesNewElements() {
        val source = listOf(
            RichLyricLine(
                begin = 0,
                end = 100,
                duration = 100,
                text = "main",
                words = listOf(LyricWord(begin = 0, end = 100, duration = 100, text = "w")),
            )
        )

        val copy = source.deepCopy()

        assertEquals(source, copy)
        assertNotSame(source[0], copy[0])
        assertNotSame(source[0].words?.first(), copy[0].words?.first())
    }

    @Test
    fun listNormalizeMapsEveryElement() {
        val lines = listOf(
            RichLyricLine(
                begin = 0,
                end = 100,
                duration = 100,
                text = "stale",
                words = listOf(LyricWord(begin = 0, end = 100, duration = 100, text = "new")),
            ),
            RichLyricLine(begin = 100, end = 200, duration = 100, text = "keep"),
        )

        val normalized = lines.normalize()

        assertEquals(listOf("new", "keep"), normalized.map { it.text })
        assertNotSame(lines[0], normalized[0])
        assertNotSame(lines[1], normalized[1])
    }

    @Test
    fun sortedByBeginIsStableAndDoesNotMutateInput() {
        val first = LyricLine(begin = 0, end = 100, duration = 100, text = "first")
        val second = LyricLine(begin = 0, end = 200, duration = 200, text = "second")
        val later = LyricLine(begin = 100, end = 200, duration = 100, text = "later")
        val source = listOf(later, first, second)

        val sorted = source.sortedByBegin()

        assertEquals(listOf("first", "second", "later"), sorted.map { it.text })
        assertSame(first, sorted[0])
        assertSame(second, sorted[1])
        assertEquals(listOf(later, first, second), source)
    }

    @Test
    fun rebuildTextOrKeepReturnsDefaultForMissingWords() {
        val nullWords: List<LyricWord>? = null

        assertEquals("keep", nullWords.rebuildTextOrKeep("keep"))
        assertNull(nullWords.rebuildTextOrKeep(null))
        assertEquals("keep", emptyList<LyricWord>().rebuildTextOrKeep("keep"))
    }

    @Test
    fun rebuildTextOrKeepJoinsWordTexts() {
        val words = listOf(
            LyricWord(begin = 0, end = 100, duration = 100, text = "a"),
            LyricWord(begin = 100, end = 200, duration = 100, text = null),
            LyricWord(begin = 200, end = 300, duration = 100, text = "b"),
        )

        assertEquals("ab", words.rebuildTextOrKeep("keep"))
    }

    @Test
    fun fillZeroDurationOnlyFillsZeroWithPositiveSpan() {
        assertEquals(100L, fillZeroDuration(0, 100, 0))
        assertEquals(0L, fillZeroDuration(100, 0, 0))
        assertEquals(75L, fillZeroDuration(0, 100, 75))
        assertEquals(-1L, fillZeroDuration(0, 100, -1))
    }

    @Test
    fun resolveDurationKeepsPositiveValueAndFallsBackFromSpan() {
        assertEquals(50L, resolveDuration(0, 100, 50))
        assertEquals(100L, resolveDuration(0, 100, 0))
        assertEquals(100L, resolveDuration(0, 100, -1))
        assertEquals(0L, resolveDuration(100, 100, 0))
        assertEquals(-100L, resolveDuration(200, 100, 0))
    }

    @Test
    fun hasValidTimingMatchesContract() {
        assertTrue(LyricTiming(begin = 0, end = 100, duration = 100).hasValidTiming())
        assertFalse(LyricTiming(begin = -1, end = 100, duration = 101).hasValidTiming())
        assertFalse(LyricTiming(begin = 0, end = 0, duration = 0).hasValidTiming())
        assertFalse(LyricTiming(begin = 200, end = 100, duration = -100).hasValidTiming())
    }
}
