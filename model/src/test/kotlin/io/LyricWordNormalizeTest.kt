/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io

import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.extensions.normalize
import io.github.proify.lyricon.lyric.model.lyricMetadataOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricWordNormalizeTest {

    @Test
    fun mergesAdjacentAsciiFragmentsWithoutSpace() {
        val words = listOf(
            LyricWord(begin = 296453, duration = 200, end = 296653, text = "For"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 296653, duration = 206, end = 296859, text = "we"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 296937, duration = 490, end = 297427, text = "all"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 297427, duration = 403, end = 297830, text = "live"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 297830, duration = 418, end = 298248, text = "under"),
            LyricWord(begin = 298248, duration = 447, end = 298695, text = "ground"),
        )

        val normalized = words.normalize()

        assertEquals(
            "For we all live underground",
            normalized.joinToString("") { it.text.orEmpty() })
        assertEquals(
            listOf("For ", "we", " ", "all ", "live ", "underground"),
            normalized.map { it.text })
        assertEquals(297830, normalized.last().begin)
        assertEquals(298695, normalized.last().end)
        assertEquals(865, normalized.last().duration)
    }

    @Test
    fun keepsAsciiFragmentsSeparateWhenSpaceExists() {
        val words = listOf(
            LyricWord(begin = 0, duration = 300, end = 300, text = "under"),
            LyricWord(begin = 0, end = 0, text = " "),
            LyricWord(begin = 400, duration = 300, end = 700, text = "ground"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("under", " ", "ground"), normalized.map { it.text })
        assertEquals("under ground", normalized.joinToString("") { it.text.orEmpty() })
    }

    @Test
    fun doesNotMergeNonAsciiTimedFragments() {
        val words = listOf(
            LyricWord(begin = 0, duration = 100, end = 100, text = "你"),
            LyricWord(begin = 100, duration = 100, end = 200, text = "好"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("你", "好"), normalized.map { it.text })
    }

    @Test
    fun returnsEmptyListWhenNoWordHasText() {
        val words = listOf(
            LyricWord(begin = 0, duration = 100, end = 100, text = null),
            LyricWord(begin = 100, duration = 100, end = 200, text = ""),
        )

        assertTrue(words.normalize().isEmpty())
    }

    @Test
    fun returnsEmptyListWhenAllWordsHaveInvalidTiming() {
        val words = listOf(
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = -5, end = -9, text = "Hi"),
        )

        assertTrue(words.normalize().isEmpty())
    }

    @Test
    fun dropsLeadingWhitespaceWhenFirstValidWordStartsLater() {
        val words = listOf(
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 1000, duration = 1000, end = 2000, text = "Hello"),
        )

        val normalized = words.normalize()

        assertEquals(1, normalized.size)
        assertEquals("Hello", normalized[0].text)
        assertEquals(1000L, normalized[0].begin)
    }

    @Test
    fun prependsLeadingNonBlankTextToFirstValidWord() {
        val words = listOf(
            LyricWord(begin = -1, end = -1, text = "Oh "),
            LyricWord(begin = 1000, duration = 1000, end = 2000, text = "Hello"),
        )

        val normalized = words.normalize()

        assertEquals(1, normalized.size)
        assertEquals("Oh Hello", normalized[0].text)
        assertEquals(1000L, normalized[0].begin)
    }

    @Test
    fun fillsGapWithUntimedSeparator() {
        val words = listOf(
            LyricWord(begin = 0, duration = 300, end = 300, text = "under"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 400, duration = 300, end = 700, text = "ground"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("under", " ", "ground"), normalized.map { it.text })
        assertEquals(listOf(0L, 300L, 400L), normalized.map { it.begin })
        assertEquals(listOf(300L, 400L, 700L), normalized.map { it.end })
        assertEquals(listOf(300L, 100L, 300L), normalized.map { it.duration })
    }

    @Test
    fun appendsUntimedSeparatorToPreviousWordWhenGapIsZero() {
        val words = listOf(
            LyricWord(begin = 0, duration = 100, end = 100, text = "For"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 100, duration = 100, end = 200, text = "we"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("For ", "we"), normalized.map { it.text })
        assertEquals(listOf(0L, 100L), normalized.map { it.begin })
        assertEquals(100L, normalized[0].end)
        assertEquals(100L, normalized[0].duration)
    }

    @Test
    fun appendsTrailingUntimedTextToLastWord() {
        val words = listOf(
            LyricWord(begin = 0, duration = 100, end = 100, text = "Hello"),
            LyricWord(begin = -1, end = -1, text = "!"),
        )

        val normalized = words.normalize()

        assertEquals(1, normalized.size)
        assertEquals("Hello!", normalized[0].text)
        assertEquals(0L, normalized[0].begin)
        assertEquals(100L, normalized[0].end)
        assertEquals(100L, normalized[0].duration)
    }

    @Test
    fun normalizesNonPositiveDurationFromBeginEnd() {
        val zeroDuration = LyricWord(begin = 0, end = 500, duration = 0, text = "x").apply {
            duration = 0
        }
        val negativeDuration = LyricWord(begin = 100, end = 400, duration = -10, text = "y")

        val normalized = listOf(zeroDuration, negativeDuration).normalize()

        assertEquals(listOf(500L, 300L), normalized.map { it.duration })
    }

    @Test
    fun keepsPositiveDurationEvenWhenItDiffersFromSpan() {
        val word = LyricWord(begin = 0, end = 100, duration = 100, text = "x").apply {
            duration = 999
        }

        val normalized = listOf(word).normalize()

        assertEquals(999L, normalized[0].duration)
    }

    @Test
    fun sortsOutOfOrderWordsBeforeMergingUntimedWords() {
        val words = listOf(
            LyricWord(begin = 1000, duration = 1000, end = 2000, text = "B"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 500, duration = 300, end = 800, text = "A"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("A", "B"), normalized.map { it.text })
        assertEquals(listOf(500L, 1000L), normalized.map { it.begin })
        assertEquals("AB", normalized.joinToString("") { it.text.orEmpty() })
    }

    @Test
    fun keepsUntimedSeparatorWithFollowingWordWhenInputIsOutOfOrder() {
        val words = listOf(
            LyricWord(begin = 2000, duration = 500, end = 2500, text = "C"),
            LyricWord(begin = 0, duration = 500, end = 500, text = "A"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 1000, duration = 500, end = 1500, text = "B"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("A", " ", "B", "C"), normalized.map { it.text })
        assertEquals(listOf(0L, 500L, 1000L, 2000L), normalized.map { it.begin })
        assertEquals(listOf(500L, 1000L, 1500L, 2500L), normalized.map { it.end })
    }

    @Test
    fun doesNotMergeAsciiFragmentsWhenUntimedWhitespaceSeparatesThem() {
        val words = listOf(
            LyricWord(begin = 0, duration = 100, end = 100, text = "un"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 100, duration = 100, end = 200, text = "der"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("un ", "der"), normalized.map { it.text })
        assertEquals("un der", normalized.joinToString("") { it.text.orEmpty() })
    }

    @Test
    fun doesNotMergeAsciiFragmentsAcrossTimeGap() {
        val words = listOf(
            LyricWord(begin = 0, duration = 100, end = 100, text = "un"),
            LyricWord(begin = 150, duration = 50, end = 200, text = "der"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("un", "der"), normalized.map { it.text })
    }

    @Test
    fun doesNotMergeOverlappingAsciiFragments() {
        val words = listOf(
            LyricWord(begin = 0, duration = 100, end = 100, text = "un"),
            LyricWord(begin = 90, duration = 110, end = 200, text = "der"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("un", "der"), normalized.map { it.text })
    }

    @Test
    fun doesNotCreateGapWordForOverlappingTimedWords() {
        val words = listOf(
            LyricWord(begin = 0, duration = 500, end = 500, text = "A"),
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 400, duration = 300, end = 700, text = "B"),
        )

        val normalized = words.normalize()

        assertEquals(listOf("A ", "B"), normalized.map { it.text })
        assertEquals(listOf(0L, 400L), normalized.map { it.begin })
        assertEquals(2, normalized.size)
    }

    @Test
    fun treatsZeroLengthWordAsLeadingText() {
        val words = listOf(
            LyricWord(begin = 0, end = 0, text = "x"),
            LyricWord(begin = 100, duration = 100, end = 200, text = "y"),
        )

        val normalized = words.normalize()

        assertEquals(1, normalized.size)
        assertEquals("xy", normalized[0].text)
        assertEquals(100L, normalized[0].begin)
    }

    @Test
    fun returnsNewInstancesAndPreservesMetadata() {
        val metadata = lyricMetadataOf("role" to "lead")
        val source = LyricWord(
            begin = 0,
            duration = 100,
            end = 100,
            text = "x",
            metadata = metadata,
        )

        val normalized = listOf(source).normalize()

        assertEquals(1, normalized.size)
        assertNotSame(source, normalized[0])
        assertEquals(source, normalized[0])
        assertEquals(metadata, normalized[0].metadata)
    }

    @Test
    fun doesNotMutateInputWhenLeadingTextIsMerged() {
        val words = listOf(
            LyricWord(begin = -1, end = -1, text = " "),
            LyricWord(begin = 1000, duration = 1000, end = 2000, text = "Hello"),
        )
        val snapshot = words.map { it.copy() }

        words.normalize()

        assertEquals(snapshot, words)
    }
}
