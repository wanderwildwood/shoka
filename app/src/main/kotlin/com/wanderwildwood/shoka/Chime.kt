package com.wanderwildwood.shoka

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** The sounds of a scan, worked out rather than recorded: soft notes that rise quickly and ring away. */
object Chime {
    const val RATE = 44_100

    /** A note: its pitch, when it starts and how long it has to ring away. */
    data class Note(val hertz: Double, val atMs: Int, val lengthMs: Int)

    val GOOD = listOf(Note(880.0, 0, 260))
    val AGAIN = listOf(Note(880.0, 0, 200), Note(1174.7, 150, 260))
    val BAD = listOf(Note(330.0, 0, 320))

    fun samples(notes: List<Note>): ShortArray {
        val out = DoubleArray(notes.maxOf { at(it.atMs) + at(it.lengthMs) })
        for (n in notes) {
            val from = at(n.atMs)
            val length = at(n.lengthMs)
            for (i in 0 until length) {
                val t = i.toDouble() / RATE
                // In over eight thousandths of a second and out to nothing at the end, so neither clicks.
                val shape = min(1.0, t / 0.008) * exp(-5.0 * i / length) * min(1.0, (length - 1 - i) / (0.02 * RATE))
                out[from + i] += shape * (sin(2 * PI * n.hertz * t) + 0.2 * sin(4 * PI * n.hertz * t))
            }
        }
        return ShortArray(out.size) { (out[it] * LOUDNESS * Short.MAX_VALUE).toInt().toShort() }
    }

    private fun at(ms: Int) = RATE * ms / 1000

    /** Well short of full, and low enough that two notes ringing together never clip. */
    private const val LOUDNESS = 0.4
}
