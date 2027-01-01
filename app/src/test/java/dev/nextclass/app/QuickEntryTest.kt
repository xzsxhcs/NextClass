package dev.nextclass.app

import dev.nextclass.app.domain.QuickEntryParser
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class QuickEntryTest {
    @Test fun parsesNaturalChineseEntry() {
        val r = QuickEntryParser.parse("明天 20:00 复习高数 2小时", LocalDate.of(2026, 1, 1))!!
        assertEquals(LocalDate.of(2026, 1, 2), r.date)
        assertEquals("复习高数", r.title)
        assertEquals(22, r.end!!.hour)
        assertEquals("学习", r.category)
    }

    @Test fun parsesChineseClockAndHalfHour() {
        val r = QuickEntryParser.parse("明天晚上8点半跑步半小时", LocalDate.of(2026, 1, 1))!!
        val start = requireNotNull(r.start)
        val end = requireNotNull(r.end)
        assertEquals(20, start.hour)
        assertEquals(30, start.minute)
        assertEquals(21, end.hour)
    }

    @Test fun invalidDatesAndTimesDoNotThrow() {
        for (text in listOf("明天 25:00 复习", "8点60分", "2027-02-29 读书", "20:00 999999999999999999999小时")) {
            org.junit.Assert.assertNull(text, QuickEntryParser.parse(text))
        }
    }
}
