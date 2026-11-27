/*
 * Copyright 2026 Proify, Tomakino
 * Licensed under the Apache License, Version 2.0
 * http://www.apache.org/licenses/LICENSE-2.0
 */

package io

import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.RichLyricLine
import io.github.proify.lyricon.lyric.model.Song
import io.github.proify.lyricon.lyric.model.lyricMetadataOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongNormalizeTest {

    private fun line(
        begin: Long,
        end: Long,
        text: String? = null,
        words: List<LyricWord>? = null,
        duration: Long = 0,
    ) = RichLyricLine(
        begin = begin,
        end = end,
        duration = duration,
        text = text,
        words = words,
    )

    private fun word(begin: Long, end: Long, text: String?) =
        LyricWord(begin = begin, end = end, duration = 0, text = text)

    @Test
    fun keepsNullLyricsAsNull() {
        val normalized = Song(lyrics = null).normalize()

        assertNull(normalized.lyrics)
    }

    @Test
    fun keepsEmptyLyricsAsEmpty() {
        val normalized = Song(lyrics = emptyList()).normalize()

        assertEquals(emptyList<RichLyricLine>(), normalized.lyrics)
    }

    @Test
    fun dropsLinesWithInvalidTimingOrBlankText() {
        val song = Song(
            lyrics = listOf(
                line(begin = -1, end = 1000, text = "negative-begin"),
                line(begin = 1000, end = 1000, text = "zero-span"),
                line(begin = 2000, end = 1500, text = "reversed"),
                line(begin = 0, end = 1000, text = "   "),
                line(begin = 0, end = 1000, text = null),
                line(begin = 0, end = 500, text = "ok"),
            )
        )

        val normalized = song.normalize()

        assertEquals(1, normalized.lyrics?.size)
        assertEquals("ok", normalized.lyrics?.first()?.text)
    }

    @Test
    fun resolvesNegativeDurationFromSpan() {
        val song = Song(lyrics = listOf(line(begin = 0, end = 1000, text = "x", duration = -5)))

        val normalized = song.normalize()

        assertEquals(1000L, normalized.lyrics?.first()?.duration)
    }

    @Test
    fun keepsPositiveDurationEvenWhenItDiffersFromSpan() {
        val song = Song(lyrics = listOf(line(begin = 0, end = 1000, text = "x", duration = 999)))

        val normalized = song.normalize()

        assertEquals(999L, normalized.lyrics?.first()?.duration)
    }

    @Test
    fun rebuildsTextFromWordsBeforeRenderabilityCheck() {
        val song = Song(
            lyrics = listOf(
                line(
                    begin = 0,
                    end = 1000,
                    text = null,
                    words = listOf(
                        word(begin = 0, end = 400, text = "For"),
                        word(begin = -1, end = -1, text = " "),
                        word(begin = 400, end = 800, text = "we"),
                    ),
                )
            )
        )

        val normalized = song.normalize()

        assertEquals(1, normalized.lyrics?.size)
        assertEquals("For we", normalized.lyrics?.first()?.text)
    }

    @Test
    fun keepsLineTextWhenAllWordsHaveInvalidTiming() {
        val song = Song(
            lyrics = listOf(
                line(
                    begin = 0,
                    end = 1000,
                    text = "stale",
                    words = listOf(
                        word(begin = 0, end = 0, text = "stale"),
                        word(begin = 0, end = 0, text = "stale2"),
                    ),
                )
            )
        )

        val normalized = song.normalize()

        assertEquals(1, normalized.lyrics?.size)
        assertEquals("stale", normalized.lyrics?.first()?.text)
        assertEquals(emptyList<LyricWord>(), normalized.lyrics?.first()?.words)
    }

    @Test
    fun dropsLineWhenAllWordsHaveInvalidTimingAndTextIsMissing() {
        val song = Song(
            lyrics = listOf(
                line(
                    begin = 0,
                    end = 1000,
                    text = null,
                    words = listOf(word(begin = 0, end = 0, text = "stale")),
                ),
                line(begin = 1000, end = 2000, text = "ok"),
            )
        )

        val normalized = song.normalize()

        assertEquals(1, normalized.lyrics?.size)
        assertEquals("ok", normalized.lyrics?.first()?.text)
    }

    @Test
    fun dropsTranslationOnlyLine() {
        val translationOnly = RichLyricLine(
            begin = 0,
            end = 1000,
            duration = 0,
            text = null,
            words = null,
            translation = "translation",
            translationWords = listOf(word(begin = 0, end = 500, text = "T")),
        )

        val normalized = Song(lyrics = listOf(translationOnly)).normalize()

        assertTrue(normalized.lyrics?.isEmpty() == true)
    }

    @Test
    fun sortsLinesByBeginStably() {
        val song = Song(
            lyrics = listOf(
                line(begin = 3000, end = 3500, text = "C"),
                line(begin = 1000, end = 1500, text = "A"),
                line(begin = 2000, end = 2500, text = "B"),
            )
        )

        val normalized = song.normalize()

        assertEquals(listOf("A", "B", "C"), normalized.lyrics?.map { it.text })
        assertEquals(listOf(1000L, 2000L, 3000L), normalized.lyrics?.map { it.begin })
    }

    @Test
    fun keepsInputOrderForEqualBegin() {
        val song = Song(
            lyrics = listOf(
                line(begin = 0, end = 100, text = "first"),
                line(begin = 0, end = 100, text = "second"),
            )
        )

        val normalized = song.normalize()

        assertEquals(listOf("first", "second"), normalized.lyrics?.map { it.text })
    }

    @Test
    fun preservesSongFields() {
        val metadata = lyricMetadataOf("k" to "v")
        val song = Song(
            id = "id",
            name = "name",
            artist = "artist",
            duration = 10000,
            metadata = metadata,
            lyrics = listOf(line(begin = 0, end = 1000, text = "x")),
        )

        val normalized = song.normalize()

        assertEquals("id", normalized.id)
        assertEquals("name", normalized.name)
        assertEquals("artist", normalized.artist)
        assertEquals(10000L, normalized.duration)
        assertEquals(metadata, normalized.metadata)
    }

    @Test
    fun doesNotMutateInputAndReturnsIsolatedCopy() {
        val song = Song(
            id = "1",
            lyrics = listOf(
                line(
                    begin = 0,
                    end = 1000,
                    text = null,
                    words = listOf(
                        word(begin = 0, end = 400, text = "For"),
                        word(begin = -1, end = -1, text = " "),
                        word(begin = 400, end = 800, text = "we"),
                    ),
                )
            ),
        )
        val snapshot = song.deepCopy()

        val normalized = song.normalize()

        assertEquals(snapshot, song)
        assertNotSame(song.lyrics?.first(), normalized.lyrics?.first())
        assertNotSame(
            song.lyrics?.first()?.words?.first(),
            normalized.lyrics?.first()?.words?.first(),
        )
    }
}
