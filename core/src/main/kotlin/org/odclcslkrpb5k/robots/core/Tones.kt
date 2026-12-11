package org.odclcslkrpb5k.robots.core

import kotlin.math.PI
import kotlin.math.sin

/** A game sound, as 16-bit mono samples at [Tones.RATE]. */
class Tone(val name: String, val samples: ShortArray)

/** What a note sounds like. */
enum class Wave {
    /** A pure tone. */
    SINE,

    /** A buzz: odd harmonics, square-ish but soft-edged, so it never clicks. */
    BUZZ,
}

/**
 * The game's sounds, made from waves when the game starts: no recordings, so they are original,
 * tiny, and the same on every device. Each note fades in and out over a few milliseconds and stays
 * well below full scale. A note can slide from one pitch to another and wobble around it.
 */
object Tones {
    const val RATE: Int = 22_050

    /** Loudest sample, as a share of full scale. */
    const val PEAK: Double = 0.35

    /** Zapped: a wobbling electric buzz, then a buzz that sags away. Funny, not frightening. */
    val ZAP: Tone =
        Tone(
            "zap",
            notes(
                listOf(
                    Note(140.0, 0.45, wave = Wave.BUZZ, wobble = 50.0),
                    Note(320.0, 0.35, to = 70.0, wave = Wave.BUZZ, wobble = 20.0),
                )
            ),
        )

    /** A robot pops like a balloon: a sharp pok, then a quick squeak up (bwiop). */
    val POP: Tone =
        Tone("pop", notes(listOf(Note(1100.0, 0.03, to = 350.0), Note(700.0, 0.07, to = 1300.0))))

    /** Her shot: a pew, sliding down. */
    val SHOT: Tone = Tone("shot", notes(listOf(Note(1300.0, 0.09, to = 600.0))))

    /** A robot's shot: a lower, buzzier pew. */
    val ROBOT_SHOT: Tone =
        Tone("robot shot", notes(listOf(Note(520.0, 0.1, to = 260.0, wave = Wave.BUZZ))))

    /** A robot has seen her: two quick buzzy beeps. */
    val WOKE: Tone =
        Tone(
            "woke",
            notes(
                listOf(
                    Note(660.0, 0.05, wave = Wave.BUZZ),
                    Note(0.0, 0.03),
                    Note(880.0, 0.06, wave = Wave.BUZZ),
                )
            ),
        )

    /** Into a new room: three notes up. */
    val ENTER: Tone =
        Tone("enter", notes(listOf(Note(523.0, 0.06), Note(659.0, 0.06), Note(784.0, 0.1))))

    /** Something picked up: a quick bright run up. */
    val PICKUP: Tone =
        Tone(
            "pickup",
            notes(listOf(Note(784.0, 0.05), Note(988.0, 0.05), Note(1319.0, 0.12))),
        )

    /** The shield takes a hit: a wobbling electric bong, short of a zap. */
    val SHIELD: Tone =
        Tone(
            "shield",
            notes(listOf(Note(440.0, 0.22, to = 330.0, wave = Wave.BUZZ, wobble = 30.0))),
        )

    val ALL: List<Tone> = listOf(ZAP, POP, SHOT, ROBOT_SHOT, WOKE, ENTER, PICKUP, SHIELD)

    /**
     * How many of [tone] may sound at once. A sound is never cut short (stopping a wave mid-cycle
     * clicks); one asked for while all its copies sound is skipped. Shots and pops can come close
     * together, so they have three; the rest two.
     */
    fun voices(tone: Tone): Int = if (tone == SHOT || tone == POP || tone == ROBOT_SHOT) BUSY else 2

    /**
     * A note of [seconds], sliding from [hertz] to [to], [wobble] hertz up and down around that
     * [WOBBLE_HERTZ] times a second; [hertz] 0 with a sine is a rest.
     */
    private class Note(
        val hertz: Double,
        val seconds: Double,
        val to: Double = hertz,
        val wave: Wave = Wave.SINE,
        val wobble: Double = 0.0,
    )

    private fun notes(notes: List<Note>): ShortArray {
        val out = ShortArray(notes.sumOf { (it.seconds * RATE).toInt() })
        var at = 0
        for (note in notes) {
            val n = (note.seconds * RATE).toInt()
            val fade = minOf((FADE_SECONDS * RATE).toInt(), n / 2)
            var phase = 0.0
            for (i in 0 until n) {
                val envelope = minOf(1.0, i.toDouble() / fade, (n - 1 - i).toDouble() / fade)
                val t = i.toDouble() / RATE
                val hertz =
                    note.hertz +
                        (note.to - note.hertz) * i / n +
                        note.wobble * sin(2 * PI * WOBBLE_HERTZ * t)
                phase += 2 * PI * hertz / RATE
                val value =
                    when (note.wave) {
                        Wave.SINE -> sin(phase)
                        Wave.BUZZ -> buzz(phase, hertz)
                    }
                out[at + i] = (value * envelope * PEAK * Short.MAX_VALUE).toInt().toShort()
            }
            at += n
        }
        return out
    }

    /**
     * Odd harmonics to the seventh, each weaker, scaled to stay within -1..1; none above [BUZZ_TOP]
     * hertz, so a high buzz stays smooth.
     */
    private fun buzz(phase: Double, hertz: Double): Double {
        var sum = 0.0
        for (k in 1..BUZZ_LAST step 2) if (k == 1 || k * hertz < BUZZ_TOP) sum += sin(k * phase) / k
        return sum / BUZZ_SCALE
    }

    private const val FADE_SECONDS = 0.006
    private const val BUSY = 3
    private const val WOBBLE_HERTZ = 12.0
    private const val BUZZ_SCALE = 1.2
    private const val BUZZ_TOP = 2_000.0
    private const val BUZZ_LAST = 7
}
