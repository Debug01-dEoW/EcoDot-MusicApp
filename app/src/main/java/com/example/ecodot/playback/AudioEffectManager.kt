package com.example.ecodot.playback

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import com.example.ecodot.domain.model.EQ_10_BAND_FREQS_HZ
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DeviceEqSpec(
    val bandCount: Int = 10,
    val centerFreqsHz: List<Int> = EQ_10_BAND_FREQS_HZ,
    val minLevelMb: Int = -1200,
    val maxLevelMb: Int = 1200
)

/**
 * Coordinates EcoDot's built-in 10-band 64-bit PCM Studio DSP (AutoEq-compliant
 * Q=1.41 peaking EQ, Preamp, Sub-Bass Boost, Mid-Side Spatial Surround, and
 * Dynamic ReplayGain Volume Normalization) across both ExoPlayer crossfade decks,
 * while broadcasting audio session lifecycle intents so OEM System Equalizers
 * (MusicFX / Dolby Atmos / SoundAlive / Wavelet) also detect EcoDot cleanly.
 */
@OptIn(UnstableApi::class)
class AudioEffectManager(
    private val context: Context,
    private var audioSessionId: Int
) {
    private val dspProcessors = mutableListOf<StudioAudioDspProcessor>()

    private var isEnabled = false
    private var isNormalizeEnabled = false
    private var preampDb = 0f
    private val bandLevels = mutableMapOf<Int, Int>()
    private val bandQs = mutableMapOf<Int, Double>()
    private var vStrength = 0
    private var bbStrength = 0

    companion object {
        private val STUDIO_SPEC = DeviceEqSpec(
            bandCount = 10,
            centerFreqsHz = EQ_10_BAND_FREQS_HZ,
            minLevelMb = -1200,
            maxLevelMb = 1200
        )

        private val _deviceEqSpec = MutableStateFlow(STUDIO_SPEC)
        val deviceEqSpec: StateFlow<DeviceEqSpec> = _deviceEqSpec.asStateFlow()

        @Volatile
        var activeAudioSessionId: Int = 0
            private set

        fun broadcastOpenSession(context: Context, sessionId: Int = activeAudioSessionId) {
            if (sessionId == 0) return
            runCatching {
                val intent = Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
                context.sendBroadcast(intent)
            }
        }
    }

    init {
        activeAudioSessionId = audioSessionId
        _deviceEqSpec.value = STUDIO_SPEC
        broadcastSessionId(true)
    }

    fun attachDspProcessors(processors: List<StudioAudioDspProcessor>) {
        dspProcessors.clear()
        dspProcessors.addAll(processors)
        pushSettingsToDsp()
    }

    private fun pushSettingsToDsp() {
        val spec = _deviceEqSpec.value
        val levels = (0 until spec.bandCount).map { idx ->
            (bandLevels[idx] ?: 0).coerceIn(spec.minLevelMb, spec.maxLevelMb)
        }
        val qs = (0 until spec.bandCount).map { idx ->
            (bandQs[idx] ?: 1.41).coerceIn(0.4, 4.0)
        }
        val snapshot = StudioDspSettings(
            eqEnabled = isEnabled,
            centerFreqsHz = spec.centerFreqsHz,
            bandLevelsMb = levels,
            bandQs = qs,
            preampDb = preampDb.coerceIn(-12f, 12f),
            bassBoostStrength = bbStrength.coerceIn(0, 1000),
            virtualizerStrength = vStrength.coerceIn(0, 1000),
            normalizeVolume = isNormalizeEnabled
        )
        for (dsp in dspProcessors) {
            dsp.updateSettings(snapshot)
        }
    }

    fun updateAudioSessionId(newSessionId: Int) {
        if (this.audioSessionId == newSessionId) return
        if (this.audioSessionId != 0) {
            broadcastSessionId(false)
        }
        this.audioSessionId = newSessionId
        activeAudioSessionId = newSessionId
        broadcastSessionId(true)
        Log.d("AudioEffectManager", "Active audio session ID updated to $newSessionId")
    }

    fun setBandLevel(band: Short, level: Short) {
        val spec = _deviceEqSpec.value
        bandLevels[band.toInt()] = level.toInt().coerceIn(spec.minLevelMb, spec.maxLevelMb)
        pushSettingsToDsp()
    }

    fun setBandQ(band: Int, q: Double) {
        bandQs[band] = q.coerceIn(0.4, 4.0)
        pushSettingsToDsp()
    }

    fun setPreampDb(db: Float) {
        preampDb = db.coerceIn(-12f, 12f)
        pushSettingsToDsp()
    }

    fun getBandLevel(band: Short): Short = (bandLevels[band.toInt()] ?: 0).toShort()

    fun getNumberOfBands(): Short = _deviceEqSpec.value.bandCount.toShort()

    fun getCenterFreq(band: Short): Int =
        (_deviceEqSpec.value.centerFreqsHz.getOrElse(band.toInt()) { 1000 }) * 1000

    fun getBandLevelRange(): ShortArray = shortArrayOf(
        _deviceEqSpec.value.minLevelMb.toShort(),
        _deviceEqSpec.value.maxLevelMb.toShort()
    )

    fun setVirtualizerStrength(strength: Short) {
        vStrength = strength.toInt().coerceIn(0, 1000)
        pushSettingsToDsp()
    }

    fun setBassBoostStrength(strength: Short) {
        bbStrength = strength.toInt().coerceIn(0, 1000)
        pushSettingsToDsp()
    }

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        pushSettingsToDsp()
    }

    fun setNormalizeVolume(enabled: Boolean) {
        isNormalizeEnabled = enabled
        pushSettingsToDsp()
    }

    private fun broadcastSessionId(enabled: Boolean) {
        if (audioSessionId == 0) return
        runCatching {
            val action = if (enabled) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
            } else {
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
            }
            val intent = Intent(action).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            }
            context.sendBroadcast(intent)
        }
    }

    fun release() {
        broadcastSessionId(false)
        dspProcessors.clear()
        if (activeAudioSessionId == audioSessionId) {
            activeAudioSessionId = 0
        }
    }
}
