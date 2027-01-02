package space.nicart.watchbox.ui.player

/**
 * One subtitle line and the window it is shown in.
 *
 * Times are milliseconds from the start of the media, matching the player's own clock.
 */
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
) {
    fun contains(positionMs: Long): Boolean = positionMs in startMs until endMs
}

/** Detected container syntax of a subtitle file's contents. */
enum class SubtitleFormat {
    VTT,
    SRT,
    ASS,
    UNKNOWN,
}

/** Parsed subtitle cues alongside the format detected from the raw file text. */
data class ParsedSubtitles(
    val format: SubtitleFormat,
    val cues: List<SubtitleCue>,
    /** Raw ASS/SSA script text (BOM stripped) for native `libass` rendering when [format] is [SubtitleFormat.ASS]. */
    val rawAssText: String? = null,
)

/**
 * Parses WebVTT, SubRip, and SubStation Alpha (ASS/SSA) into clean dialogue cues.
 *
 * Exists for two reasons:
 * 1. Subtitle timing shifts in either direction (negative or positive) require owning the
 *    full cue list rather than relying solely on `Player.Listener.onCues`.
 * 2. Real-world anime ASS/SSA files frequently contain vector drawing commands (`{\p1}m 0 0 l ...`),
 *    strict-header quirks, or extensionless URLs that Media3's `SsaParser` either drops
 *    completely or leaks onto the screen as raw coordinate numbers. Parsing and sanitizing
 *    them here guarantees clean dialogue rendering both at zero offset and when shifted.
 */
object SubtitleParser {

    /** Byte-order mark, legal in all text subtitle formats and not part of the first cue. */
    private const val BOM = '\uFEFF'

    /**
     * A WebVTT / SubRip timing line, capturing both endpoints.
     *
     * Accepts `,` or `.` before the fraction, an optional hour field, and one or two
     * fractional digits as well as three - all of which occur in files in the wild.
     * Trailing WebVTT cue settings (`align:start position:10%`) are matched and ignored.
     */
    private val TIMING = Regex(
        """^\s*(?:(\d{1,3}):)?(\d{1,2}):(\d{2})[,.](\d{1,3})\s*-->\s*""" +
            """(?:(\d{1,3}):)?(\d{1,2}):(\d{2})[,.](\d{1,3})""",
    )

    /** ASS/SSA timestamp: `H:MM:SS.cc` (accepts 1-3 fractional digits and `.` / `,` / `:`). */
    private val ASS_TIME = Regex("""^\s*(\d{1,3}):(\d{1,2}):(\d{1,2})[.,:](\d{1,3})\s*$""")

    /**
     * Inline ASS override blocks `{...}` and HTML tags `<i>`, `<b>`.
     *
     * The closing brace is escaped on purpose. Desktop Java accepts a bare `}` here, so the
     * unit tests passed, but Android's ICU regex rejects it: the object failed to initialise on
     * every device, no subtitle ever parsed, and timing corrections silently did nothing.
     */
    private val MARKUP = Regex("""</?[a-zA-Z][^>]*>|\{[^}]*\}""")

    /** Unclosed trailing ASS override tag fragment such as `{\an8\pos(10,20`. */
    private val UNCLOSED_ASS_TAG = Regex("""\{\\[^}]*$""")

    /** Matches an ASS override block containing `\p1`..`\p9` (vector drawing mode ON). */
    private val ASS_DRAWING_START = Regex("""\{[^}]*\\p[1-9]\d*(?![a-zA-Z])[^}]*\}""")

    /** Matches an ASS override block containing `\p0` (vector drawing mode OFF). */
    private val ASS_DRAWING_END = Regex("""\{[^}]*\\p0(?![0-9a-zA-Z])[^}]*\}""")

    /**
     * Detects a bare ASS vector drawing path left behind when an external decoder (such as
     * Media3's `SsaParser`) strips `{\p1}` tags but leaves the coordinate payload intact,
     * e.g. `m 0 0 l 120 0 120 40 0 40` or `m -15 0 b 10 20 30 40 50 60 c`.
     *
     * Requires a leading ASS drawing verb (`m`/`n`/`l`/`b`/`s`/`p`) followed by coordinates
     * and only valid ASS vector tokens (`m`, `n`, `l`, `b`, `s`, `p`, `c`, or signed numbers),
     * with at least 4 numeric/command tokens after the verb so normal dialogue never matches.
     */
    private val BARE_ASS_DRAWING_LINE = Regex(
        """^\s*[mnlbsp]\s+-?\d+(?:\.\d+)?\s+-?\d+(?:\.\d+)(?:\s+(?:[mnlbspc]|-?\d+(?:\.\d+)?)){2,}\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Simpler integer-only form of [BARE_ASS_DRAWING_LINE] (`m 0 0 l 120 0 120 40` where the
     * second coordinate is an integer without a decimal point).
     */
    private val BARE_ASS_DRAWING_LINE_ANY = Regex(
        """^\s*[mnlbsp]\s+-?\d+(?:\.\d+)?\s+-?\d+(?:\.\d+)?(?:\s+(?:[mnlbspc]|-?\d+(?:\.\d+)?)){2,}\s*$""",
        RegexOption.IGNORE_CASE,
    )

    /** Detects whether [content] is WebVTT, SubRip, or ASS/SSA from its text body. */
    fun detectFormat(content: String): SubtitleFormat {
        val text = content.removePrefix(BOM.toString()).trimStart()
        if (text.isEmpty()) return SubtitleFormat.UNKNOWN
        if (isAssOrSsa(text)) return SubtitleFormat.ASS
        if (text.startsWith("WEBVTT", ignoreCase = true)) return SubtitleFormat.VTT
        val sampleLines = text.lineSequence().take(40)
        if (sampleLines.any { TIMING.containsMatchIn(it) }) {
            return if (sampleLines.any { "-->" in it && ',' in it }) SubtitleFormat.SRT else SubtitleFormat.VTT
        }
        return SubtitleFormat.UNKNOWN
    }

    /**
     * Strips ASS vector drawing payloads, override tags, HTML tags, and escaped line breaks
     * from a single cue string. Returns `null` when nothing readable remains (e.g. a pure
     * vector drawing sign or empty styling line).
     *
     * Used both by [parseWithFormat] and by [ComposeSubtitleView] on Media3's live `onCues`
     * output so embedded ASS tracks never leak raw drawing coordinates ("weird numbers").
     */
    fun sanitizeCueText(raw: String): String? {
        if (raw.isBlank()) return null

        // Process each literal line independently: in ASS each Dialogue is a single line,
        // and in ASS-converted SRT cues a literal newline separates merged events where an
        // unclosed `{\p1}...` drawing on line 1 must not swallow readable English on line 2.
        val readableLines = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .flatMap { rawLine ->
                val withoutDrawings = stripAssDrawingSpans(rawLine)
                val cleaned = withoutDrawings
                    .replace(MARKUP, "")
                    .replace(UNCLOSED_ASS_TAG, "")
                    .replace("\\N", "\n")
                    .replace("\\n", "\n")
                    .replace("\\h", " ")
                cleaned.split('\n')
            }
            .map { it.trim() }
            .filter { line -> line.isNotEmpty() && !isAssDrawingLine(line) }

        if (readableLines.isEmpty()) return null
        return readableLines.joinToString("\n")
    }

    /**
     * Parses [content] into cues, or returns an empty list when the format is not supported.
     *
     * Malformed cues are skipped rather than failing the whole file: a single bad
     * timestamp in a long subtitle should not cost every other line.
     */
    fun parse(content: String): List<SubtitleCue> = parseWithFormat(content).cues

    /** Parses [content] and reports both the detected [SubtitleFormat] and clean cues. */
    fun parseWithFormat(content: String): ParsedSubtitles {
        val text = content.removePrefix(BOM.toString())
        if (text.isBlank()) return ParsedSubtitles(SubtitleFormat.UNKNOWN, emptyList())

        val format = detectFormat(text)
        if (format == SubtitleFormat.ASS) {
            return ParsedSubtitles(
                format = SubtitleFormat.ASS,
                cues = parseAss(text),
                rawAssText = text,
            )
        }

        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val cues = mutableListOf<SubtitleCue>()

        var index = 0
        while (index < lines.size) {
            val match = TIMING.find(lines[index])
            if (match == null) {
                index++
                continue
            }

            val start = match.startMs()
            val end = match.endMs()

            // Collect the body up to the blank line that ends the cue.
            val body = StringBuilder()
            index++
            while (index < lines.size && lines[index].isNotBlank()) {
                // A following timing line means the previous cue had no body and this is
                // the next one; do not swallow it.
                if (TIMING.containsMatchIn(lines[index])) break
                if (body.isNotEmpty()) body.append('\n')
                body.append(lines[index].trim())
                index++
            }

            val cleaned = sanitizeCueText(body.toString())
            // A zero-length or reversed window would never match a position.
            if (!cleaned.isNullOrEmpty() && end > start) {
                cues += SubtitleCue(startMs = start, endMs = end, text = cleaned)
            }
        }

        // Sorted so a lookup can rely on order; files are usually sorted already, but
        // merged or appended ones are not.
        return ParsedSubtitles(format, cues.sortedBy { it.startMs })
    }

    private fun isAssOrSsa(text: String): Boolean {
        if ("[Script Info]" in text || "[Events]" in text ||
            "[V4+ Styles]" in text || "[V4 Styles]" in text
        ) {
            return true
        }
        return text.lineSequence().take(60).any { line ->
            line.trimStart().startsWith("Dialogue:", ignoreCase = true)
        }
    }

    private fun parseAss(text: String): List<SubtitleCue> {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val cues = mutableListOf<SubtitleCue>()

        // Default ASS v4+ `[Events]` column layout when a file omits `Format:` or puts
        // `Dialogue:` lines directly after headers.
        var inEvents = false
        var startIdx = 1
        var endIdx = 2
        var textIdx = 9
        var fieldCount = 10

        for (rawLine in lines) {
            val line = rawLine.trimStart()
            if (line.isEmpty() || line.startsWith(';')) continue

            if (line.startsWith('[') && line.endsWith(']')) {
                inEvents = line.equals("[Events]", ignoreCase = true)
                continue
            }

            if (inEvents && line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(':').split(',').map { it.trim().lowercase() }
                val s = cols.indexOf("start")
                val e = cols.indexOf("end")
                val t = cols.indexOf("text")
                if (s >= 0 && e >= 0 && t >= 0) {
                    startIdx = s
                    endIdx = e
                    textIdx = t
                    fieldCount = cols.size
                }
                continue
            }

            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue

            val payload = line.substringAfter(':').trimStart()
            // `limit = fieldCount` preserves every comma inside the trailing `Text` column.
            val parts = payload.split(',', limit = fieldCount)
            if (parts.size <= maxOf(startIdx, endIdx, textIdx)) continue

            val startMs = parseAssTimeMs(parts[startIdx]) ?: continue
            val endMs = parseAssTimeMs(parts[endIdx]) ?: continue
            if (endMs <= startMs) continue

            val cleaned = sanitizeCueText(parts[textIdx]) ?: continue
            cues += SubtitleCue(startMs = startMs, endMs = endMs, text = cleaned)
        }

        // Fansubs often stack identical Dialogue records for glow/shadow/outline layers.
        return cues
            .sortedWith(compareBy<SubtitleCue> { it.startMs }.thenBy { it.endMs })
            .distinct()
    }

    private fun parseAssTimeMs(raw: String): Long? {
        val m = ASS_TIME.matchEntire(raw.trim()) ?: return null
        val h = m.groupValues[1].toLongOrNull() ?: return null
        val min = m.groupValues[2].toLongOrNull() ?: return null
        val sec = m.groupValues[3].toLongOrNull() ?: return null
        val ms = m.groupValues[4].padEnd(3, '0').take(3).toLongOrNull() ?: return null
        return ((h * 60 + min) * 60 + sec) * 1_000 + ms
    }

    private fun stripAssDrawingSpans(text: String): String {
        if ("\\p" !in text) return text
        val out = StringBuilder(text.length)
        var cursor = 0
        while (cursor < text.length) {
            val startMatch = ASS_DRAWING_START.find(text, cursor)
            if (startMatch == null) {
                out.append(text, cursor, text.length)
                break
            }
            out.append(text, cursor, startMatch.range.first)
            val afterStart = startMatch.range.last + 1
            val endMatch = ASS_DRAWING_END.find(text, afterStart)
            cursor = if (endMatch != null) endMatch.range.last + 1 else text.length
        }
        return out.toString()
    }

    private fun isAssDrawingLine(line: String): Boolean =
        BARE_ASS_DRAWING_LINE_ANY.matches(line) || BARE_ASS_DRAWING_LINE.matches(line)

    private fun MatchResult.startMs(): Long = timeMs(1, 2, 3, 4)

    private fun MatchResult.endMs(): Long = timeMs(5, 6, 7, 8)

    private fun MatchResult.timeMs(hour: Int, min: Int, sec: Int, frac: Int): Long {
        val h = groupValues[hour].toLongOrNull() ?: 0L
        val m = groupValues[min].toLongOrNull() ?: 0L
        val s = groupValues[sec].toLongOrNull() ?: 0L
        // Two-digit fractions are centiseconds, one digit is deciseconds.
        val rawFrac = groupValues[frac]
        val ms = rawFrac.padEnd(3, '0').take(3).toLongOrNull() ?: 0L
        return ((h * 60 + m) * 60 + s) * 1_000 + ms
    }
}

/**
 * The cues showing at [positionMs] once [offsetMs] is applied.
 *
 * A positive offset delays the subtitles - use it when a line appears before the actor
 * speaks. Shifting the *lookup* rather than the cues themselves keeps the parsed list
 * immutable, so repeated adjustments never accumulate rounding error.
 */
fun List<SubtitleCue>.activeAt(positionMs: Long, offsetMs: Long): List<String> {
    if (isEmpty()) return emptyList()
    val lookup = positionMs - offsetMs
    return filter { it.contains(lookup) }.map { it.text }.distinct()
}
