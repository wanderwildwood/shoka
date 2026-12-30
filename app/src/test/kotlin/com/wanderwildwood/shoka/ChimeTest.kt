package com.wanderwildwood.shoka

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ChimeTest {
    @Test fun everySoundBeginsAndEndsInSilenceAndNeverClips() {
        for (notes in listOf(Chime.GOOD, Chime.AGAIN, Chime.BAD)) {
            val s = Chime.samples(notes)
            assertEquals(0, s.first().toInt())
            assertEquals(0, s.last().toInt())
            val loudest = s.maxOf { abs(it.toInt()) }
            assertTrue("$loudest", loudest in 6_000..24_000)
            // No jump from one sample to the next that would be heard as a click.
            assertTrue((1 until s.size).all { abs(s[it] - s[it - 1]) < 4_000 })
        }
    }

    @Test fun aKnownBookSoundsLongerThanANewOne() {
        assertTrue(Chime.samples(Chime.AGAIN).size > Chime.samples(Chime.GOOD).size)
    }
}
