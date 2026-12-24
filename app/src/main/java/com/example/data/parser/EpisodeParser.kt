package com.example.data.parser

import java.util.Locale

data class ParsedVideoInfo(
    val isEpisode: Boolean,
    val displayTitle: String,
    val seriesName: String?,
    val seriesNormalizedKey: String?,
    val seasonNumber: Int?,
    val episodeNumber: Int?,
    val episodeTitle: String?,
    val matchedPattern: String? = null,
    val matchedToken: String? = null,
)

object EpisodeParser {

    private data class PatternRule(
        val label: String,
        val regex: Regex,
        val extractor: (MatchResult) -> Pair<Int, Int>,
    )

    // Ordered from most specific to least specific.
    // All bracket/brace/paren/dash characters are strictly escaped for Android ICU regex compatibility.
    private val patterns: List<PatternRule> = listOf(
        // S01E02, s1e2, S01.E02, S01_E02, S01 E02, S01-E02 (also handles S01E02v2 / S01E02E03)
        PatternRule(
            label = "S01E02",
            regex = Regex("""(?:^|[\s._\(\[\-])s(\d{1,2})[\s._\-]*e(\d{1,3})(?=[\s._\)\]\-]|v\d|e\d|$)""", RegexOption.IGNORE_CASE),
            extractor = { m -> m.groupValues[1].toInt() to m.groupValues[2].toInt() },
        ),
        // ShowNameS01E02 (no separator before S01E02)
        PatternRule(
            label = "S01E02",
            regex = Regex("""s(\d{1,2})e(\d{1,3})(?=[\s._\)\]\-]|v\d|e\d|$)""", RegexOption.IGNORE_CASE),
            extractor = { m -> m.groupValues[1].toInt() to m.groupValues[2].toInt() },
        ),
        // Season 1 Episode 2 / Season.1.Ep.02
        PatternRule(
            label = "Season X Episode Y",
            regex = Regex("""(?:^|[\s._\(\[\-])season[\s._\-]*(\d{1,2})[\s._\-]*(?:episode|ep)[\s._\-]*(\d{1,3})(?=[\s._\)\]\-]|$)""", RegexOption.IGNORE_CASE),
            extractor = { m -> m.groupValues[1].toInt() to m.groupValues[2].toInt() },
        ),
        // 1x02, 01x2
        PatternRule(
            label = "1x02",
            regex = Regex("""(?:^|[\s._\(\[\-])(\d{1,2})x(\d{1,3})(?=[\s._\)\]\-]|$)""", RegexOption.IGNORE_CASE),
            extractor = { m -> m.groupValues[1].toInt() to m.groupValues[2].toInt() },
        ),
        // EP02, Ep.02, Ep 2, Episode 02, Episode.2
        PatternRule(
            label = "EP02",
            regex = Regex("""(?:^|[\s._\(\[\-])(?:episode|ep)[\s._\-]*(\d{1,3})(?=[\s._\)\]\-]|$)""", RegexOption.IGNORE_CASE),
            extractor = { m -> 1 to m.groupValues[1].toInt() },
        ),
        // " - 02 - " or " – 02 – " or trailing " - 02"
        PatternRule(
            label = " - 02 - ",
            regex = Regex("""\s+[\-–—]\s+(\d{1,3})(?:\s+[\-–—]\s+|\s*$)"""),
            extractor = { m -> 1 to m.groupValues[1].toInt() },
        ),
    )

    private val qualityTagRegex = Regex(
        """\b(2160p|1440p|1080p|1080i|720p|576p|480p|360p|4k|uhd|fhd|hd|sd|""" +
            """x264|x265|h\.?264|h\.?265|hevc|av1|xvid|divx|""" +
            """web-dl|webdl|webrip|web\.rip|web|bluray|blu-ray|bdrip|brrip|hdrip|dvdrip|remux|""" +
            """ddp?5\.?1|dd5\.?1|ddp?2\.?0|ddp?7\.?1|ddp|ac3|eac3|aac2?\.?0?|flac|dts-?hd|dts|truehd|atmos|mp3|opus|""" +
            """hdr10\+?|hdr|dv|dovi|dolby\.?vision|10bit|8bit|sdr|""" +
            """proper|repack|internal|extended|unrated|directors\.?cut|multi|dual\.?audio|""" +
            """yify|yts|rarbg|eztv|ettv|ntb|amzn|nf|dsnp|hmax|atvp|hulu|""" +
            """mkv|mp4|avi|mov|wmv|flv|webm|m4v)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val audioTagRegex = Regex("""(?:ddp5\.1|dd5\.1|5\.1|7\.1|2\.0)""", RegexOption.IGNORE_CASE)
    private val spacedCodecRegex = Regex("""\b(?:h\s+264|h\s+265)\b""", RegexOption.IGNORE_CASE)
    private val trailingGroupRegex = Regex("""\s+-\s*[A-Za-z0-9]{2,14}\s*$""")
    private val separatorRegex = Regex("""[._]+""")
    private val multiSpaceRegex = Regex("""\s+""")
    private val trailingJunkRegex = Regex("""[\s–—:.,\-]+$""")
    private val leadingJunkRegex = Regex("""^[\s–—:.,\-]+""")
    private val nonAlnumRegex = Regex("""[^a-z0-9]+""")

    fun parse(displayName: String): ParsedVideoInfo {
        val baseName = displayName.substringBeforeLast('.', displayName)
        val matchTarget = multiSpaceRegex.replace(stripBracketedGroups(baseName), " ").trim()
            .ifBlank { baseName }
        for (rule in patterns) {
            val match = rule.regex.find(matchTarget) ?: continue
            val (seasonNum, episodeNum) = rule.extractor(match)
            val rawSeries = matchTarget.substring(0, match.range.first)
            val cleanedSeries = cleanText(rawSeries)
            if (cleanedSeries.isBlank()) continue

            val rawAfter = matchTarget.substring(match.range.last + 1)
            val cleanedEpisodeTitle = cleanText(rawAfter)
                .takeIf { it.isNotBlank() && it.length <= 120 }

            val normalizedKey = normalizeKey(cleanedSeries)
            if (normalizedKey.isBlank()) continue

            return ParsedVideoInfo(
                isEpisode = true,
                displayTitle = cleanedEpisodeTitle ?: "Episode $episodeNum",
                seriesName = cleanedSeries,
                seriesNormalizedKey = normalizedKey,
                seasonNumber = seasonNum.coerceAtLeast(1),
                episodeNumber = episodeNum.coerceAtLeast(0),
                episodeTitle = cleanedEpisodeTitle,
                matchedPattern = rule.label,
                matchedToken = match.value.trim(),
            )
        }

        val movieTitle = cleanText(baseName).ifBlank { baseName }
        return ParsedVideoInfo(
            isEpisode = false,
            displayTitle = movieTitle,
            seriesName = null,
            seriesNormalizedKey = null,
            seasonNumber = null,
            episodeNumber = null,
            episodeTitle = null,
            matchedPattern = null,
            matchedToken = null,
        )
    }

    /**
     * Pure Kotlin bracketed-group remover so Android ICU regex never fails on unescaped braces/brackets.
     * Strips [...], (...), and {...} segments and replaces them with spaces.
     */
    private fun stripBracketedGroups(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val closing = when (ch) {
                '[' -> ']'
                '(' -> ')'
                '{' -> '}'
                else -> null
            }
            if (closing != null) {
                val endIdx = input.indexOf(closing, startIndex = i + 1)
                if (endIdx > i) {
                    sb.append(' ')
                    i = endIdx + 1
                    continue
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    fun cleanText(raw: String): String {
        var result = stripBracketedGroups(raw)
        // Preserve dots inside DDP5.1 / 5.1 / 7.1 / 2.0 before replacing dots with spaces
        result = audioTagRegex.replace(result, " ")
        result = separatorRegex.replace(result, " ")
        result = qualityTagRegex.replace(result, " ")
        result = spacedCodecRegex.replace(result, " ")
        // Drop trailing release group token after a hyphen (e.g., "-SPARKS", "-FLUX")
        result = trailingGroupRegex.replace(result, "")
        result = multiSpaceRegex.replace(result, " ")
        result = leadingJunkRegex.replace(result, "")
        result = trailingJunkRegex.replace(result, "")
        return result.trim()
    }

    fun normalizeKey(seriesName: String): String {
        return nonAlnumRegex.replace(seriesName.lowercase(Locale.ROOT), " ").trim()
    }
}
