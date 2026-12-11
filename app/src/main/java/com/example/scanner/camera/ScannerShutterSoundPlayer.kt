package com.example.scanner.camera

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Low-latency mechanical camera shutter click synthesizer backed by a static [AudioTrack].
 * Works reliably across physical devices and emulators even when system UI camera OGG assets
 * are absent, while remaining clean, non-blocking, and safe to release on dispose.
 */
class ScannerShutterSoundPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val sampleRate = 44_100
    private val pcmSamples: ShortArray = buildMechanicalShutterClickSamples(sampleRate)
    private val audioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PaperlyShutterSound").apply { isDaemon = true }
    }

    @Volatile
    private var released = false
    private var audioTrack: AudioTrack? = null

    init {
        audioExecutor.execute {
            if (!released) {
                prepareTrackLocked()
            }
        }
    }

    fun play() {
        if (released) return
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT) {
            return
        }
        audioExecutor.execute {
            if (released) return@execute
            runCatching {
                val track = prepareTrackLocked() ?: return@runCatching
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.reloadStaticData()
                track.setVolume(0.92f)
                track.play()
            }
        }
    }

    fun release() {
        released = true
        audioExecutor.execute {
            runCatching {
                audioTrack?.stop()
                audioTrack?.release()
            }
            audioTrack = null
            audioExecutor.shutdown()
        }
    }

    private fun prepareTrackLocked(): AudioTrack? {
        audioTrack?.let { existing ->
            if (existing.state == AudioTrack.STATE_INITIALIZED) {
                return existing
            }
            runCatching { existing.release() }
            audioTrack = null
        }

        val bufferBytes = pcmSamples.size * 2
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(bufferBytes)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return null
        }
        track.write(pcmSamples, 0, pcmSamples.size)
        audioTrack = track
        return track
    }

    companion object {
        /**
         * Builds a ~48 ms two-curtain mechanical shutter sound:
         * 1) Sharp initial latch transient at 0 ms
         * 2) Subtle damped body resonance + crisp closing leaf snap at 19 ms
         */
        internal fun buildMechanicalShutterClickSamples(sampleRate: Int = 44_100): ShortArray {
            val totalSamples = (sampleRate * 0.048).toInt().coerceAtLeast(1)
            val samples = ShortArray(totalSamples)
            val rng = Random(42)

            for (i in 0 until totalSamples) {
                val t = i.toDouble() / sampleRate.toDouble()

                // First curtain release click (0..12ms)
                val attack1 = (t / 0.0005).coerceIn(0.0, 1.0)
                val decay1 = exp(-t * 360.0)
                val click1 = attack1 * decay1 * (
                    0.58 * sin(2.0 * PI * 2450.0 * t) +
                        0.34 * sin(2.0 * PI * 4900.0 * t) +
                        0.42 * (rng.nextDouble() * 2.0 - 1.0) * exp(-t * 520.0)
                    )

                // Body thump across gap
                val body = exp(-t * 140.0) * 0.16 * sin(2.0 * PI * 230.0 * t)

                // Second curtain closing snap (~19ms)
                val t2 = t - 0.019
                val click2 = if (t2 >= 0.0) {
                    val attack2 = (t2 / 0.0005).coerceIn(0.0, 1.0)
                    val decay2 = exp(-t2 * 390.0)
                    attack2 * decay2 * (
                        0.50 * sin(2.0 * PI * 1820.0 * t2) +
                            0.30 * sin(2.0 * PI * 3750.0 * t2) +
                            0.34 * (rng.nextDouble() * 2.0 - 1.0) * exp(-t2 * 560.0)
                        )
                } else {
                    0.0
                }

                // Soft fade-out at end to avoid any tail pop
                val tailWindow = ((totalSamples - 1 - i) / (sampleRate * 0.004)).coerceIn(0.0, 1.0)
                val mixed = ((click1 + body + click2) * tailWindow * 0.85).coerceIn(-0.98, 0.98)
                samples[i] = (mixed * Short.MAX_VALUE).toInt().toShort()
            }
            return samples
        }
    }
}
