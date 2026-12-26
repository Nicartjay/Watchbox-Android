package space.nicart.watchbox.ui.player

import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi

/**
 * Cinema loudness normalizer attached directly to an ExoPlayer audio session.
 *
 * - On Android 9+ (API 28+), uses [DynamicsProcessing] with a gentle multi-band compressor and
 *   peak limiter: quiet dialogue is lifted (+5.5 dB input gain + 3.5:1 compression) while loud
 *   explosions and shouting are cleanly capped at -1.5 dB without clipping.
 * - On Android 7–8 (API 24–27) or devices that reject [DynamicsProcessing], falls back to
 *   [LoudnessEnhancer] (+6 dB gentle lift).
 *
 * Every native AudioEffect call is guarded in [runCatching] because some OEM audio HALs and
 * emulators refuse effect attachment on specific codecs or output routes.
 */
internal class PlayerAudioNormalizer {

    private var boundSessionId: Int = 0
    private var enabled: Boolean = false
    private var dynamics: Any? = null
    private var enhancer: LoudnessEnhancer? = null

    fun apply(audioSessionId: Int, enabled: Boolean) {
        this.enabled = enabled
        if (audioSessionId <= 0) {
            if (!enabled) releaseEffects()
            return
        }

        if (boundSessionId != audioSessionId) {
            releaseEffects()
            boundSessionId = audioSessionId
        }

        if (!enabled) {
            setActive(false)
            return
        }

        if (dynamics == null && enhancer == null) {
            attach(audioSessionId)
        }
        setActive(true)
    }

    fun release() {
        releaseEffects()
        boundSessionId = 0
        enabled = false
    }

    private fun attach(sessionId: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val created = runCatching { buildDynamicsProcessing(sessionId) }
                .onFailure { Log.w(TAG, "DynamicsProcessing unavailable, falling back to LoudnessEnhancer", it) }
                .getOrNull()
            if (created != null) {
                dynamics = created
                return
            }
        }
        enhancer = runCatching {
            LoudnessEnhancer(sessionId).apply {
                setTargetGain(FALLBACK_GAIN_MB)
            }
        }.onFailure {
            Log.w(TAG, "LoudnessEnhancer unavailable for session $sessionId", it)
        }.getOrNull()
    }

    private fun setActive(active: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (dynamics as? DynamicsProcessing)?.let { dp ->
                runCatching { dp.enabled = active }
            }
        }
        enhancer?.let { le ->
            runCatching { le.enabled = active }
        }
    }

    private fun releaseEffects() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            (dynamics as? DynamicsProcessing)?.let { dp ->
                runCatching {
                    dp.enabled = false
                    dp.release()
                }
            }
        }
        dynamics = null
        enhancer?.let { le ->
            runCatching {
                le.enabled = false
                le.release()
            }
        }
        enhancer = null
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildDynamicsProcessing(sessionId: Int): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            /* channelCount = */ 2,
            /* preEqInUse = */ false,
            /* preEqBandCount = */ 0,
            /* mbcInUse = */ true,
            /* mbcBandCount = */ 1,
            /* postEqInUse = */ false,
            /* postEqBandCount = */ 0,
            /* limiterInUse = */ true,
        ).build()

        return DynamicsProcessing(/* priority = */ 0, sessionId, config).apply {
            setInputGainAllChannelsTo(INPUT_GAIN_DB)

            val mbcBand = DynamicsProcessing.MbcBand(
                /* enabled = */ true,
                /* cutoffFrequency = */ 20_000f,
                /* attackTime = */ 15f,
                /* releaseTime = */ 180f,
                /* ratio = */ 3.5f,
                /* threshold = */ -20f,
                /* kneeWidth = */ 6f,
                /* noiseGateThreshold = */ -60f,
                /* expanderRatio = */ 1f,
                /* preGain = */ 0f,
                /* postGain = */ 2.0f,
            )
            setMbcBandAllChannelsTo(0, mbcBand)

            val limiter = DynamicsProcessing.Limiter(
                /* inUse = */ true,
                /* enabled = */ true,
                /* linkGroup = */ 0,
                /* attackTime = */ 2f,
                /* releaseTime = */ 60f,
                /* ratio = */ 10f,
                /* threshold = */ -1.5f,
                /* postGain = */ 0f,
            )
            setLimiterAllChannelsTo(limiter)
        }
    }

    private companion object {
        private const val TAG = "WbAudioNormalizer"
        private const val INPUT_GAIN_DB = 5.5f
        private const val FALLBACK_GAIN_MB = 600 // +6 dB
    }
}
