package space.nicart.watchbox.ui.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.BaseRenderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleParser as Media3SubtitleParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A single Matroska-style ASS event chunk decoded by [LibassEmbeddedTextRenderer] and queued
 * for `AssTrack.readChunk(startMs, durationMs, bytes)`.
 */
class EmbeddedAssChunk(
    val startMs: Long,
    val durationMs: Long,
    val bytes: ByteArray,
)

/** Snapshot of the currently active embedded ASS/SSA track observed by [LibassSubtitleView]. */
data class EmbeddedAssTrackState(
    val trackId: Int = 0,
    val headerBytes: ByteArray? = null,
    val chunkVersion: Int = 0,
) {
    val isActive: Boolean get() = headerBytes != null

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EmbeddedAssTrackState) return false
        return trackId == other.trackId &&
            chunkVersion == other.chunkVersion &&
            ((headerBytes == null) == (other.headerBytes == null))
    }

    override fun hashCode(): Int {
        var result = trackId
        result = 31 * result + chunkVersion
        result = 31 * result + (if (headerBytes != null) 1 else 0)
        return result
    }
}

/**
 * Thread-safe bridge connecting ExoPlayer's [LibassEmbeddedTextRenderer] (playback thread) to
 * Compose's [LibassSubtitleView] (libass render dispatcher).
 */
class LibassEmbeddedBridge {
    private val lock = Any()
    private var currentTrackId = 0
    private val chunks = ArrayList<EmbeddedAssChunk>()

    private val _state = MutableStateFlow(EmbeddedAssTrackState())
    val state: StateFlow<EmbeddedAssTrackState> = _state.asStateFlow()

    fun onTrackSelected(headerBytes: ByteArray) {
        val nextId: Int
        synchronized(lock) {
            currentTrackId++
            nextId = currentTrackId
            chunks.clear()
        }
        android.util.Log.i(TAG, "Embedded ASS track selected (id=$nextId, header=${headerBytes.size}B)")
        _state.value = EmbeddedAssTrackState(
            trackId = nextId,
            headerBytes = headerBytes,
            chunkVersion = 0,
        )
    }

    fun onSample(startMs: Long, durationMs: Long, chunkBytes: ByteArray) {
        val trackId: Int
        val version: Int
        synchronized(lock) {
            trackId = currentTrackId
            if (_state.value.headerBytes == null) return
            chunks.add(EmbeddedAssChunk(startMs = startMs, durationMs = durationMs, bytes = chunkBytes))
            version = chunks.size
        }
        val current = _state.value
        if (current.trackId == trackId) {
            _state.value = current.copy(chunkVersion = version)
        }
    }

    fun drainChunksSince(trackId: Int, fromIndex: Int): List<EmbeddedAssChunk> = synchronized(lock) {
        if (trackId != currentTrackId || fromIndex >= chunks.size) return emptyList()
        chunks.subList(fromIndex.coerceAtLeast(0), chunks.size).toList()
    }

    fun onTrackCleared() {
        val nextId: Int
        synchronized(lock) {
            currentTrackId++
            nextId = currentTrackId
            chunks.clear()
        }
        if (_state.value.headerBytes != null) {
            android.util.Log.i(TAG, "Embedded ASS track cleared (id=$nextId)")
            _state.value = EmbeddedAssTrackState(trackId = nextId, headerBytes = null, chunkVersion = 0)
        }
    }

    private companion object {
        const val TAG = "LibassEmbedded"
    }
}

/**
 * Custom Media3 [Media3SubtitleParser.Factory] that leaves `text/x-ssa` (ASS/SSA) tracks
 * untranscoded during extraction so [LibassEmbeddedTextRenderer] receives the raw Matroska
 * headers and event samples directly for native `libass` rendering.
 *
 * Every other subtitle format (WebVTT, SubRip, TTML, CEA-608/708, PGS) delegates unchanged
 * to [DefaultSubtitleParserFactory].
 */
@UnstableApi
internal object LibassSubtitleParserFactory : Media3SubtitleParser.Factory {
    private val delegate = DefaultSubtitleParserFactory()

    override fun supportsFormat(format: Format): Boolean {
        if (format.sampleMimeType == MimeTypes.TEXT_SSA) return false
        return delegate.supportsFormat(format)
    }

    override fun getCueReplacementBehavior(format: Format): Int =
        delegate.getCueReplacementBehavior(format)

    override fun create(format: Format): Media3SubtitleParser =
        delegate.create(format)
}

/**
 * Media3 text [BaseRenderer] that claims embedded `text/x-ssa` (ASS/SSA) tracks and forwards
 * their Matroska CodecPrivate headers and Dialogue samples into [LibassEmbeddedBridge].
 *
 * Registered ahead of Media3's standard `TextRenderer`: non-ASS tracks return
 * [C.FORMAT_UNSUPPORTED_TYPE] and continue flowing to `TextRenderer` untouched.
 */
@UnstableApi
internal class LibassEmbeddedTextRenderer(
    private val bridge: LibassEmbeddedBridge,
) : BaseRenderer(C.TRACK_TYPE_TEXT) {

    private val inputBuffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL)
    private var streamOffsetUs: Long = 0L
    private var inputStreamEnded: Boolean = false

    override fun getName(): String = "LibassEmbeddedTextRenderer"

    override fun supportsFormat(format: Format): Int {
        if (format.sampleMimeType != MimeTypes.TEXT_SSA && format.codecs != MimeTypes.TEXT_SSA) {
            return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
        }
        return if (format.cryptoType == C.CRYPTO_TYPE_NONE) {
            RendererCapabilities.create(C.FORMAT_HANDLED)
        } else {
            RendererCapabilities.create(C.FORMAT_UNSUPPORTED_DRM)
        }
    }

    override fun onStreamChanged(
        formats: Array<Format>,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        streamOffsetUs = offsetUs
        inputStreamEnded = false
        val format = formats.firstOrNull()
        val header = buildEmbeddedAssHeader(format?.initializationData.orEmpty())
        bridge.onTrackSelected(header)
    }

    override fun onPositionReset(positionUs: Long, joining: Boolean) {
        inputStreamEnded = false
    }

    override fun onDisabled() {
        inputStreamEnded = false
        bridge.onTrackCleared()
    }

    override fun isReady(): Boolean = true

    override fun isEnded(): Boolean = inputStreamEnded

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        if (inputStreamEnded) return

        while (true) {
            inputBuffer.clear()
            val holder = formatHolder
            holder.clear()
            when (readSource(holder, inputBuffer, /* readFlags = */ 0)) {
                C.RESULT_FORMAT_READ -> {
                    holder.format?.let { fmt ->
                        bridge.onTrackSelected(buildEmbeddedAssHeader(fmt.initializationData))
                    }
                }

                C.RESULT_BUFFER_READ -> {
                    if (inputBuffer.isEndOfStream) {
                        inputStreamEnded = true
                        return
                    }
                    inputBuffer.flip()
                    val data = inputBuffer.data ?: continue
                    val size = data.remaining()
                    if (size <= 0) continue

                    val rawBytes = ByteArray(size)
                    data.get(rawBytes)

                    val mediaStartMs = ((inputBuffer.timeUs - streamOffsetUs) / 1_000L)
                        .coerceAtLeast(0L)
                    val parsed = parseMatroskaSsaSample(rawBytes) ?: continue
                    bridge.onSample(
                        startMs = mediaStartMs,
                        durationMs = parsed.durationMs,
                        chunkBytes = parsed.chunkBytes,
                    )
                }

                else -> return
            }
        }
    }
}

internal data class ParsedMatroskaAssSample(
    val durationMs: Long,
    val chunkBytes: ByteArray,
)

/**
 * Extracts and normalizes the ASS/SSA header from Media3's `Format.initializationData`.
 *
 * Media3's `MatroskaExtractor` packs `[0] = Format: Start, End, ReadOrder, ...` and
 * `[1] = CodecPrivate` (`[Script Info] ... [V4+ Styles] ... [Events] Format: ...`).
 * Guarantees a trailing newline and a valid `[Events] Format:` declaration so libass's
 * `ass_process_data` + `ass_process_chunk` always parses subsequent chunks cleanly.
 */
internal fun buildEmbeddedAssHeader(initializationData: List<ByteArray>): ByteArray {
    val rawBytes = when {
        initializationData.size >= 2 && initializationData[1].isNotEmpty() -> initializationData[1]
        initializationData.size == 1 && initializationData[0].isNotEmpty() -> initializationData[0]
        else -> ByteArray(0)
    }
    // Matroska CodecPrivate often carries a trailing NUL byte (`0x00`), which truncates
    // C-side `ass_process_data` parsing if left inside the buffer.
    var effectiveLen = rawBytes.size
    while (effectiveLen > 0 && rawBytes[effectiveLen - 1] == 0.toByte()) {
        effectiveLen--
    }
    val rawHeader = if (effectiveLen > 0) {
        String(rawBytes, 0, effectiveLen, Charsets.UTF_8).removePrefix("\uFEFF")
    } else {
        ""
    }

    val builder = StringBuilder(rawHeader.length + 128)
    if (rawHeader.isBlank()) {
        builder.append(MINIMAL_ASS_HEADER)
    } else {
        builder.append(rawHeader)
        if (!rawHeader.endsWith('\n')) builder.append('\n')
        if (!rawHeader.contains("[Events]", ignoreCase = true)) {
            builder.append("\n[Events]\n")
            builder.append("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n")
        }
    }
    return builder.toString().toByteArray(Charsets.UTF_8)
}

/**
 * Unwraps Media3's `MatroskaExtractor` SSA sample prefix:
 * `Dialogue: 0:00:00:00,0:00:04:12,ReadOrder,Layer,Style,Name,MarginL,MarginR,MarginV,Effect,Text`
 * into `(durationMs = 4120, chunkBytes = "ReadOrder,Layer,...")` for `ass_process_chunk`.
 *
 * Slices raw UTF-8 bytes directly after the second comma so non-ASCII characters (Japanese,
 * accents, symbols) are preserved byte-for-byte.
 */
internal fun parseMatroskaSsaSample(sampleBytes: ByteArray): ParsedMatroskaAssSample? {
    if (sampleBytes.isEmpty()) return null

    // Inspect ASCII prefix to check for Media3's "Dialogue: <start>,<end>," wrapper.
    val prefixLen = minOf(sampleBytes.size, 64)
    val prefix = String(sampleBytes, 0, prefixLen, Charsets.UTF_8)
    if (!prefix.startsWith("Dialogue:", ignoreCase = true)) {
        // Already a raw Matroska S_TEXT/ASS chunk (`ReadOrder,Layer,...`).
        return ParsedMatroskaAssSample(
            durationMs = DEFAULT_ASS_CHUNK_DURATION_MS,
            chunkBytes = sampleBytes,
        )
    }

    val colonIdx = sampleBytes.indexOf(':'.code.toByte())
    if (colonIdx < 0) return null
    val firstComma = indexOfByte(sampleBytes, ','.code.toByte(), colonIdx + 1)
    if (firstComma < 0) return null
    val secondComma = indexOfByte(sampleBytes, ','.code.toByte(), firstComma + 1)
    if (secondComma < 0 || secondComma + 1 >= sampleBytes.size) return null

    val startStr = String(sampleBytes, colonIdx + 1, firstComma - colonIdx - 1, Charsets.UTF_8).trim()
    val endStr = String(sampleBytes, firstComma + 1, secondComma - firstComma - 1, Charsets.UTF_8).trim()

    val startMs = parseSsaClockMs(startStr) ?: 0L
    val endMs = parseSsaClockMs(endStr) ?: 0L
    val durationMs = if (endMs > startMs) {
        endMs - startMs
    } else {
        DEFAULT_ASS_CHUNK_DURATION_MS
    }

    val chunkBytes = sampleBytes.copyOfRange(secondComma + 1, sampleBytes.size)
    if (chunkBytes.isEmpty()) return null
    return ParsedMatroskaAssSample(durationMs = durationMs, chunkBytes = chunkBytes)
}

private fun indexOfByte(bytes: ByteArray, target: Byte, startIndex: Int): Int {
    for (i in startIndex until bytes.size) {
        if (bytes[i] == target) return i
    }
    return -1
}

private val SSA_CLOCK_REGEX = Regex("""^\s*(\d{1,3}):(\d{1,2}):(\d{1,2})[.,:](\d{1,3})\s*$""")

private fun parseSsaClockMs(raw: String): Long? {
    val match = SSA_CLOCK_REGEX.matchEntire(raw) ?: return null
    val h = match.groupValues[1].toLongOrNull() ?: return null
    val m = match.groupValues[2].toLongOrNull() ?: return null
    val s = match.groupValues[3].toLongOrNull() ?: return null
    val ms = match.groupValues[4].padEnd(3, '0').take(3).toLongOrNull() ?: return null
    return ((h * 60 + m) * 60 + s) * 1_000 + ms
}

private const val DEFAULT_ASS_CHUNK_DURATION_MS = 5_000L

private const val MINIMAL_ASS_HEADER = """[Script Info]
ScriptType: v4.00+
PlayResX: 1280
PlayResY: 720

[V4+ Styles]
Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
Style: Default,Roboto,42,&H00FFFFFF,&H000000FF,&H00000000,&H80000000,0,0,0,0,100,100,0,0,1,2,1,2,20,20,28,1

[Events]
Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
"""
