package space.nicart.watchbox.ui.player

import space.nicart.watchbox.domain.StreamOption

/**
 * Splits a stream's label into the three things a viewer actually chooses
 * between: which server, which resolution, and which audio track.
 *
 * A source hands back one flat list, which for a well-served film runs to
 * thirty-odd entries that differ in only one of those three ways. Grouping them
 * turns that into three short lists.
 *
 * The input is a display string, because that is all the source API exposes -
 * `Video.quality` is free text. Every extension in practice builds it by joining
 * parts with a middle dot, so that is what this splits on:
 *
 *     Art/4k-Hub · 2160p · BluRay · HEVC · 66.39 GB · MKV
 *     Art/MbPly · 1080p · Hindi dub · MP4
 *     Yoru · 1080p · HLS · Original audio · 12 subs
 *
 * Being a display string, the format can change without warning, so nothing here
 * is allowed to fail: an unrecognised label still yields a [StreamFacets] whose
 * server is the whole label and whose other axes are null. A stream is never
 * hidden because it could not be parsed.
 */
internal data class StreamFacets(
    /** Server name, always present - the whole label if nothing else could be read. */
    val server: String,
    /** Resolution as shown, e.g. `2160p`, or null when the label carries none. */
    val quality: String?,
    /** Audio descriptor, e.g. `Hindi dub`, or null when the server offers one track. */
    val dub: String?,
    /**
     * What is left of the label once server, resolution and audio are taken out.
     *
     * This is what separates releases that agree on all three - `BluRay · HEVC ·
     * 66.39 GB · MKV` against the same at 41.84 GB - so it is kept rather than
     * discarded, and shown under a row whose title would otherwise be a
     * duplicate.
     */
    val detail: String?,
) {
    companion object {
        private const val SEPARATOR = '·'

        /**
         * `1080p`, `2160p`, or a bare `4K`, with anything the source appended.
         *
         * Deliberately not anchored at the end. An HLS master expanded by the
         * extension names its variants from the manifest, which yields
         * `1080p (1920x1080) - 4.50 MB/s` rather than a bare height, and an
         * exactly-anchored match read that as no resolution at all: every such
         * stream was filtered out of the quality panel, which then saw one
         * distinct quality and hid its own button. A server offering four
         * heights looked like it offered none, and only the audio pill appeared.
         *
         * Still anchored at the start, so a size or bitrate elsewhere in the
         * label cannot be mistaken for a resolution.
         */
        private val RESOLUTION = Regex("""^(?:(\d{3,4})p|4k)\b""", RegexOption.IGNORE_CASE)

        /** The `1080p` or `4K` at the front of a resolution part, without its trailing detail. */
        private val RESOLUTION_HEAD = Regex("""^(?:\d{3,4}p|4k)""", RegexOption.IGNORE_CASE)

        /**
         * Audio descriptors, as the sources word them.
         *
         * `sub` is included because some servers distinguish entries only by
         * subtitle language ("Arabic sub"), which is the same kind of choice from
         * the viewer's side even though it is not really audio.
         */
        private val AUDIO = Regex("""\b(dub|dubbed|sub|subbed|audio)\b""", RegexOption.IGNORE_CASE)

        /**
         * A subtitle *count*, not an audio track.
         *
         * "12 subs" is a property of the stream, not something to choose between,
         * and it matches [AUDIO] on `sub`, so it has to be excluded explicitly.
         */
        private val SUBTITLE_COUNT = Regex("""^\d+\s+subs?$""", RegexOption.IGNORE_CASE)

        /** Container and release tags, never an audio choice. */
        private val NOT_AUDIO = setOf(
            "hls", "dash", "mkv", "mp4", "webm", "avi", "ts",
            "hevc", "x265", "x264", "avc", "bluray", "web-dl", "webrip", "hdrip",
        )

        fun parse(label: String): StreamFacets {
            val parts = label.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) return StreamFacets(label.trim(), null, null, null)

            val server = parts.first()
            val rest = parts.drop(1)

            val qualityPart = rest.firstOrNull { RESOLUTION.containsMatchIn(it) }

            // Reduced to the height alone. The part may carry the manifest's own
            // trailing detail - `1080p (1920x1080) - 4.50 MB/s` - which is useful
            // for telling two rows apart but not as a pill label, and grouping on
            // the full string would make every bitrate its own "resolution".
            //
            // Lowercased so `1080P` and `1080p` are one choice rather than two,
            // with 4K special-cased because it reads wrong in lower case.
            val quality = qualityPart
                ?.let { RESOLUTION_HEAD.find(it)?.value }
                ?.lowercase()
                ?.let { if (it == "4k") "4K" else it }

            val dub = rest.firstOrNull { part ->
                part != qualityPart &&
                    part.lowercase() !in NOT_AUDIO &&
                    !SUBTITLE_COUNT.matches(part) &&
                    AUDIO.containsMatchIn(part)
            }

            // Whatever is left tells two same-resolution releases apart. The
            // resolution part contributes whatever followed the height, kept in
            // its original position, so a server listing one height at several
            // bitrates still has something to distinguish its rows by.
            val qualityRemainder = qualityPart
                ?.let { RESOLUTION_HEAD.replaceFirst(it, "") }
                // Only the separator the source used to attach it is removed. A
                // blanket trim of brackets unbalanced "(1920x1080)" into
                // "1920x1080)", because the opening one is adjacent to the height
                // and the closing one is not.
                ?.trim()
                ?.removePrefix("-")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

            val detail = rest
                .flatMap { part ->
                    when (part) {
                        qualityPart -> listOfNotNull(qualityRemainder)
                        dub -> emptyList()
                        else -> listOf(part)
                    }
                }
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }

            return StreamFacets(server, quality, dub, detail)
        }
    }
}

/** Parsed facets for this stream. */
internal val StreamOption.facets: StreamFacets get() = StreamFacets.parse(label)

/**
 * Picks the stream that best matches a requested server, quality and audio.
 *
 * Used when the viewer changes one axis: the other two are carried over where the
 * new server supports them, so switching server does not silently reset a chosen
 * resolution. Where it cannot be honoured - a server topping out at 1080p when
 * 2160p was selected - the nearest lower resolution is taken, falling back to the
 * highest on offer, because dropping to the next best is closer to the intent
 * than jumping to the top.
 *
 * Returns null only when [streams] is empty.
 */
internal fun pickStream(
    streams: List<StreamOption>,
    server: String?,
    quality: String?,
    dub: String?,
): StreamOption? {
    if (streams.isEmpty()) return null

    val onServer = streams.filter { server == null || it.facets.server == server }
        .ifEmpty { streams }

    // Exact audio match first, since a viewer who chose a dub cares more about
    // hearing the right language than about resolution.
    val onAudio = onServer.filter { dub == null || it.facets.dub == dub }
        .ifEmpty { onServer }

    val exact = onAudio.firstOrNull { it.facets.quality == quality }
    if (exact != null) return exact

    val wanted = quality?.let { resolutionOf(it) }
    if (wanted == null) return onAudio.maxByOrNull { it.resolution }

    // Nearest at or below the request, else the best available.
    return onAudio.filter { it.resolution in 1..wanted }.maxByOrNull { it.resolution }
        ?: onAudio.maxByOrNull { it.resolution }
}

/**
 * Picks the highest-resolution stream available on [server], keeping [dub] when offered.
 *
 * Used when the viewer explicitly switches servers (always lands on the best quality that server
 * offers) and when carrying the same server across to the next episode. Returns `null` when
 * [server] is not present in [streams].
 */
internal fun pickHighestOnServer(
    streams: List<StreamOption>,
    server: String,
    dub: String? = null,
): StreamOption? {
    val target = server.trim()
    if (target.isEmpty() || streams.isEmpty()) return null
    val onServer = streams.filter { it.facets.server.equals(target, ignoreCase = true) }
    if (onServer.isEmpty()) return null

    val onAudio = if (dub.isNullOrBlank()) {
        onServer
    } else {
        onServer.filter { it.facets.dub.equals(dub, ignoreCase = true) }.ifEmpty { onServer }
    }

    return onAudio.maxByOrNull { effectiveResolution(it) } ?: onAudio.firstOrNull()
}

/**
 * Picks the initial stream for an episode: if the viewer already chose [preferredServer] on a
 * previous episode and that server is available here, picks the highest resolution on that server;
 * otherwise falls back to [defaultStream].
 */
internal fun pickInitialStream(
    streams: List<StreamOption>,
    preferredServer: String?,
    preferredDub: String?,
    preferredHeight: Int?,
): StreamOption? {
    if (streams.isEmpty()) return null
    if (!preferredServer.isNullOrBlank()) {
        pickHighestOnServer(streams, preferredServer, preferredDub)?.let { return it }
    }
    return defaultStream(streams, preferredHeight)
}

/** Numeric resolution height for sorting highest-first, parsing facet quality when [StreamOption.resolution] is 0. */
internal fun effectiveResolution(stream: StreamOption): Int {
    if (stream.resolution > 0) return stream.resolution
    return stream.facets.quality?.let(::resolutionOf) ?: 0
}

/**
 * True when playback is close enough to the end of an episode to silently preload the next
 * episode's streams (within the last 90 seconds or past 85% of a >= 60 s episode).
 */
internal fun shouldPreloadNextEpisode(positionMs: Long, durationMs: Long): Boolean {
    if (durationMs < 60_000L || positionMs <= 0L) return false
    val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
    return remainingMs <= 90_000L || positionMs * 100L >= durationMs * 85L
}

/** Height in pixels for a shown resolution, or null when it is not one. */
private fun resolutionOf(quality: String): Int? = when {
    quality.equals("4k", ignoreCase = true) -> 2160
    else -> quality.removeSuffix("p").removeSuffix("P").toIntOrNull()
}

/** Servers in the order the source listed them, without duplicates. */
internal fun List<StreamOption>.serverOptions(): List<String> =
    map { it.facets.server }.distinct()

/**
 * Chooses the stream to open with, given the viewer's saved height.
 *
 * Nearest at or below [preferredHeight], because an exact match fell back to
 * "whatever the source listed first" whenever the chosen height was absent - on a
 * list led by a 2160p remux that meant asking for 1080p and being handed 4K.
 * Where every stream is above the request the smallest is taken instead, since
 * overshooting a deliberate 480p by an order of magnitude is the worse failure.
 *
 * A null [preferredHeight] keeps the source's own order: extensions sort their
 * configured preference to the front, and that is the best available signal when
 * the viewer has expressed none.
 *
 * Streams whose labels carry no height are only fallen back to, never preferred,
 * so an unparseable "Auto" entry cannot displace a known 1080p.
 */
internal fun defaultStream(
    streams: List<StreamOption>,
    preferredHeight: Int?,
): StreamOption? {
    if (preferredHeight == null) return streams.firstOrNull()

    return streams.filter { it.resolution in 1..preferredHeight }.maxByOrNull { it.resolution }
        ?: streams.filter { it.resolution > 0 }.minByOrNull { it.resolution }
        ?: streams.firstOrNull()
}

/**
 * Best resolution each server offers, keyed by server name.
 *
 * Shown beside the server so the choice can be made on what a server actually
 * carries: the names are opaque, and picking one only to find it tops out at
 * 360p is a wasted trip through two panels.
 *
 * A server whose labels carry no resolution is absent rather than zero, so the
 * caller can leave the line off instead of printing a meaningless height.
 */
internal fun List<StreamOption>.serverBestQuality(): Map<String, String> =
    groupBy { it.facets.server }
        .mapNotNull { (server, streams) ->
            streams
                .filter { it.facets.quality != null }
                .maxByOrNull { it.resolution }
                ?.facets?.quality
                ?.let { server to it }
        }
        .toMap()

/**
 * A row in the quality panel: one stream, titled by its resolution.
 *
 * Carries the [stream] rather than just a height, because a resolution is not a
 * unique key - a server routinely offers the same one several times over, as
 * different releases or as mirrors of one file - and picking by height alone made
 * every copy but the first unreachable.
 *
 * [requiresDub] names the audio track a row would move to, or is null when the
 * row plays on the current one.
 */
internal data class QualityChoice(
    val stream: StreamOption,
    /** Row title: the resolution, suffixed `-1`, `-2` … where it repeats. */
    val label: String,
    /** What distinguishes this row from others at the same resolution. */
    val detail: String?,
    val requiresDub: String?,
)

/**
 * Every stream on [server], as rows titled by resolution, highest first.
 *
 * Nothing is collapsed. Streams sharing a resolution are numbered `1080p-1`,
 * `1080p-2` and carry their remaining label detail - size, source, codec - so the
 * rows can be told apart. Deduplicating by height previously hid real
 * alternatives: a server offering four different 2160p releases showed one row,
 * and because that left a single distinct quality the panel's own button was
 * hidden too, making all four unreachable.
 *
 * Rows only playable by changing audio track are marked rather than dropped.
 */
internal fun List<StreamOption>.qualityChoices(
    server: String?,
    dub: String?,
): List<QualityChoice> {
    val onServer = filter { server == null || it.facets.server == server }
        .filter { it.facets.quality != null }

    // Which resolutions repeat, so only those are numbered.
    val counts = onServer.groupingBy { it.facets.quality }.eachCount()
    val seen = mutableMapOf<String, Int>()

    // Grouped so a row is marked only when its resolution is genuinely absent
    // from the current audio track.
    val availableOnCurrent = onServer
        .filter { dub == null || it.facets.dub == dub }
        .mapNotNull { it.facets.quality }
        .toSet()

    return onServer
        .sortedByDescending { it.resolution }
        .map { stream ->
            val quality = stream.facets.quality!!
            val nth = seen.merge(quality, 1, Int::plus)!!
            QualityChoice(
                stream = stream,
                label = if ((counts[quality] ?: 0) > 1) "$quality-$nth" else quality,
                detail = stream.facets.detail,
                requiresDub = stream.facets.dub
                    ?.takeIf { dub != null && it != dub && quality !in availableOnCurrent },
            )
        }
}

/** Match the quality panel, including its flat-list fallback, and ignore duplicate files. */
internal fun List<StreamOption>.hasMultipleQualityChoices(selected: StreamOption?): Boolean {
    val current = selected?.facets
    val choices = qualityChoices(current?.server, current?.dub)
    return if (choices.isEmpty()) distinctBy { it.url }.size > 1
    else choices.distinctBy { it.stream.url }.size > 1
}

/**
 * Audio tracks available on [server], in source order.
 *
 * Empty when the server labels no audio, which is the signal to leave the dub
 * button out rather than show a list of one.
 */
internal fun List<StreamOption>.dubOptions(server: String?): List<String> =
    filter { server == null || it.facets.server == server }
        .mapNotNull { it.facets.dub }
        .distinct()
