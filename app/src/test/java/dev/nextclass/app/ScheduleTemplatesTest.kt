package dev.nextclass.app

import dev.nextclass.app.domain.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class ScheduleTemplatesTest {
    @Test fun createsWeeklyLifeSchedule() {
        val template = ScheduleTemplate("兼职", ScheduleArea.WORK, LocalTime.of(18, 0), LocalTime.of(21, 0), setOf(DayOfWeek.MONDAY))
        val event = template.create(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 2, 1))
        assertEquals("工作", event.category)
        assertEquals(Freq.WEEKLY, event.rule.freq)
        assertEquals(4, event.dates(event.date, event.rule.until!!).count())
    }
}
