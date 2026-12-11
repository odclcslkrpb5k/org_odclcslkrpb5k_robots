package org.odclcslkrpb5k.robots.adapters

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import org.odclcslkrpb5k.robots.core.Tone
import org.odclcslkrpb5k.robots.core.Tones

/**
 * Plays the game's [Tones], each from static tracks loaded once ([Tones.voices] of them), on a
 * thread of its own so the game never waits for a sound. A track still sounding is never stopped
 * (cutting a wave mid-cycle clicks); a sound asked for while every copy of it is sounding is
 * skipped. A sound that cannot be set up is logged and stays silent: the game never stops for its
 * sounds. Made on the main thread.
 */
class Speaker {
    /** A track and its length: a static track's state stays "playing" after its last sample. */
    private class Voice(val track: AudioTrack, val frames: Int) {
        val sounding: Boolean
            get() =
                track.playState == AudioTrack.PLAYSTATE_PLAYING &&
                    track.playbackHeadPosition < frames
    }

    private val voices: Map<Tone, List<Voice>> =
        Tones.ALL.associateWith { t ->
            List(Tones.voices(t)) { load(t) }.filterNotNull().map { Voice(it, t.samples.size) }
        }

    /**
     * Starting a track can block for a moment, and the game loop must not wait on it (a shot's pop
     * was drawn late, the robot still standing): every play happens on this thread of its own.
     */
    private val thread = HandlerThread("sounds").apply { start() }
    private val sounds = Handler(thread.looper)

    /** Plays [tone] soon, on the sounds thread; returns at once. */
    fun play(tone: Tone) {
        sounds.post { start(tone) }
    }

    private fun start(tone: Tone) {
        val voice = voices[tone]?.firstOrNull { !it.sounding } ?: return
        val track = voice.track
        try {
            // Finished, not sounding: stopping it now cuts nothing.
            if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            track.playbackHeadPosition = 0
            track.play()
        } catch (e: IllegalStateException) {
            Log.w(TAG, "${tone.name} not played: ${e.javaClass.simpleName}")
        }
    }

    /** Lets every track go, after any play still waiting, then ends the sounds thread. */
    fun release() {
        sounds.post {
            voices.values.flatten().forEach { it.track.release() }
            thread.quitSafely()
        }
    }

    private fun load(tone: Tone): AudioTrack? =
        try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(Tones.RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(tone.samples.size * 2)
                .build()
                .let { track ->
                    val written = track.write(tone.samples, 0, tone.samples.size)
                    if (written == tone.samples.size) {
                        track
                    } else {
                        // A track that is not whole is let go at once, not kept half loaded.
                        track.release()
                        Log.w(
                            TAG,
                            "${tone.name} not loaded: wrote $written of ${tone.samples.size}",
                        )
                        null
                    }
                }
        } catch (e: IllegalStateException) {
            Log.w(TAG, "${tone.name} not loaded: ${e.javaClass.simpleName}")
            null
        } catch (e: UnsupportedOperationException) {
            Log.w(TAG, "${tone.name} not loaded: ${e.javaClass.simpleName}")
            null
        }

    private companion object {
        const val TAG = "Speaker"
    }
}
