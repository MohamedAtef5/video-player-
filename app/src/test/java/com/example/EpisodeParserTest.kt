package com.example

import com.example.data.parser.EpisodeParser
import com.example.data.parser.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeParserTest {

    @Test
    fun parsesStandardS01E02WithQualityTags() {
        val parsed = EpisodeParser.parse("Breaking.Bad.S01E02.1080p.WEB-DL.DDP5.1.x265-NTb.mkv")
        assertTrue(parsed.isEpisode)
        assertEquals("Breaking Bad", parsed.seriesName)
        assertEquals(1, parsed.seasonNumber)
        assertEquals(2, parsed.episodeNumber)
    }

    @Test
    fun parsesLowercaseS1E2() {
        val parsed = EpisodeParser.parse("severed_s1e2_pilot_720p_aac.mp4")
        assertTrue(parsed.isEpisode)
        assertEquals("severed", parsed.seriesName)
        assertEquals(1, parsed.seasonNumber)
        assertEquals(2, parsed.episodeNumber)
        assertEquals("pilot", parsed.episodeTitle)
    }

    @Test
    fun parses1x02Pattern() {
        val parsed = EpisodeParser.parse("Dark.2x05.Lost.and.Found.2160p.HEVC.mkv")
        assertTrue(parsed.isEpisode)
        assertEquals("Dark", parsed.seriesName)
        assertEquals(2, parsed.seasonNumber)
        assertEquals(5, parsed.episodeNumber)
        assertEquals("Lost and Found", parsed.episodeTitle)
    }

    @Test
    fun parsesSeasonEpisodeWords() {
        val parsed = EpisodeParser.parse("Planet Earth Season 2 Episode 3 Jungles [BluRay].mp4")
        assertTrue(parsed.isEpisode)
        assertEquals("Planet Earth", parsed.seriesName)
        assertEquals(2, parsed.seasonNumber)
        assertEquals(3, parsed.episodeNumber)
        assertEquals("Jungles", parsed.episodeTitle)
    }

    @Test
    fun parsesEpWithoutSeasonDefaultsToSeason1() {
        val parsed = EpisodeParser.parse("My_Show_EP04_WEBRip.mp4")
        assertTrue(parsed.isEpisode)
        assertEquals("My Show", parsed.seriesName)
        assertEquals(1, parsed.seasonNumber)
        assertEquals(4, parsed.episodeNumber)
    }

    @Test
    fun parsesDashEpisodePattern() {
        val parsed = EpisodeParser.parse("Cosmos - 07 - The Clean Room.mp4")
        assertTrue(parsed.isEpisode)
        assertEquals("Cosmos", parsed.seriesName)
        assertEquals(1, parsed.seasonNumber)
        assertEquals(7, parsed.episodeNumber)
        assertEquals("The Clean Room", parsed.episodeTitle)
    }

    @Test
    fun treatsNonEpisodeAsMovie() {
        val parsed = EpisodeParser.parse("Interstellar.2014.1080p.BluRay.x264.AAC.mp4")
        assertFalse(parsed.isEpisode)
        assertEquals("Interstellar 2014", parsed.displayTitle)
    }

    @Test
    fun stripsBracketParenAndBraceGroups() {
        val parsed = EpisodeParser.parse("[SubsPlease] My_Show {HEVC} (1080p) S02E09 [AAC].mkv")
        assertTrue(parsed.isEpisode)
        assertEquals("My Show", parsed.seriesName)
        assertEquals(2, parsed.seasonNumber)
        assertEquals(9, parsed.episodeNumber)

        val unclosed = EpisodeParser.parse("Unclosed [Tag Movie.2024.mp4")
        assertFalse(unclosed.isEpisode)
        assertTrue(unclosed.displayTitle.contains("Movie"))
    }

    @Test
    fun parsesUnseparatedShowNameS01E02AndMatchedPattern() {
        val parsed = EpisodeParser.parse("SeveranceS02E03.1080p.WEB-DL.DDP5.1.H.265.mkv")
        assertTrue(parsed.isEpisode)
        assertEquals("Severance", parsed.seriesName)
        assertEquals(2, parsed.seasonNumber)
        assertEquals(3, parsed.episodeNumber)
        assertEquals("S01E02", parsed.matchedPattern)
        assertEquals("S02E03", parsed.matchedToken)
    }

    @Test
    fun parsesEpisodeWordAndTrailingDashPatterns() {
        val epWord = EpisodeParser.parse("Andor Episode 04 2160p x265 HEVC AAC.mkv")
        assertTrue(epWord.isEpisode)
        assertEquals("Andor", epWord.seriesName)
        assertEquals(1, epWord.seasonNumber)
        assertEquals(4, epWord.episodeNumber)
        assertEquals("EP02", epWord.matchedPattern)

        val trailingDash = EpisodeParser.parse("Frieren - 12 [1080p].mkv")
        assertTrue(trailingDash.isEpisode)
        assertEquals("Frieren", trailingDash.seriesName)
        assertEquals(1, trailingDash.seasonNumber)
        assertEquals(12, trailingDash.episodeNumber)
        assertEquals(" - 02 - ", trailingDash.matchedPattern)
    }

    @Test
    fun formatsDurationAndSpeed() {
        assertEquals("1:05:09", FormatUtils.formatDuration(3_909_000L))
        assertEquals("0:42", FormatUtils.formatDuration(42_000L))
        assertEquals("1.25x", FormatUtils.formatSpeed(1.25f))
        assertEquals("1x", FormatUtils.formatSpeed(1.0f))
        assertEquals("60%", FormatUtils.formatPercent(0.60f))
    }
}
