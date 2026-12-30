package com.wanderwildwood.shoka.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import com.wanderwildwood.shoka.Chime

/**
 * What a scan sounds and feels like, so the screen needn't be watched: one soft note for a new
 * book, two for one already here, a low one and a longer buzz for a barcode that isn't a book's.
 * The notes are media, not a notification: they are heard with the ringer off, the volume keys
 * set how loud they are, and they ask nothing else that is playing to stop.
 */
class Feedback(context: Context) {
    private val vibrator = ContextCompat.getSystemService(context, Vibrator::class.java)
    private val good = track(Chime.GOOD)
    private val again = track(Chime.AGAIN)
    private val bad = track(Chime.BAD)

    fun good() {
        buzz(longArrayOf(0, 40))
        play(good)
    }

    fun again() {
        buzz(longArrayOf(0, 40, 90, 40))
        play(again)
    }

    fun bad() {
        buzz(longArrayOf(0, 300))
        play(bad)
    }

    private fun track(notes: List<Chime.Note>): AudioTrack? = runCatching {
        val sound = Chime.samples(notes)
        AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(Chime.RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(sound.size * 2)
            .build()
            .also { it.write(sound, 0, sound.size) }
    }.getOrNull()

    /** From its start, also when the last one has not finished. */
    private fun play(track: AudioTrack?) {
        runCatching {
            track?.stop()
            track?.reloadStaticData()
            track?.play()
        }
    }

    private fun buzz(pattern: LongArray) {
        vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
    }

    fun release() {
        listOf(good, again, bad).forEach { it?.release() }
    }
}
