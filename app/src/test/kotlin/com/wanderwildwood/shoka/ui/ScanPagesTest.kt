package com.wanderwildwood.shoka.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ScanPagesTest {
    @Test fun aScanIsKeptAsItWas() {
        for (e in listOf(Event.Added(7), Event.Place(8), Event.Place(9, copyAdded = true), Event.NotIsbn)) {
            assertEquals(e, eventFrom(eventText(e)))
        }
        assertNull(eventFrom("added:"))
        assertNull(eventFrom(""))
    }

    @Test fun todayStartsAtMidnightWhereThePhoneIs() {
        val zone = ZoneId.of("America/New_York")
        fun at(day: Int, hour: Int) = ZonedDateTime.of(2026, 3, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(2, countToday(listOf(at(7, 23), at(8, 0), at(8, 9)), at(8, 12), zone))
        assertEquals(0, countToday(emptyList(), at(8, 12), zone))
    }
}
