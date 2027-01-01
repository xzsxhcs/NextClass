package dev.nextclass.app.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Reusable templates for life schedules outside the timetable. */
enum class ScheduleArea { LIFE, WORK, EXERCISE, COMMUTE, APPOINTMENT, CLUB, FAMILY, REST }

data class ScheduleTemplate(
    val name: String,
    val area: ScheduleArea,
    val start: LocalTime,
    val end: LocalTime,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val location: String = "",
    val alerts: List<Int> = emptyList(),
    val notes: String = "",
) {
    init {
        require(name.isNotBlank())
        require(start != end)
        require(alerts.all { it in 0..10080 })
    }

    fun create(firstDate: LocalDate, until: LocalDate? = null): Event {
        val days = weekdays.map { it.value }.toSet()
        val rule = when {
            days.isEmpty() -> Rule()
            else -> Rule(Freq.WEEKLY, weekdays = days, until = until)
        }
        return Event(name, firstDate, start, end, category = areaLabel(area), location = location,
            notes = notes, alerts = alerts, rule = rule)
    }
}

fun areaLabel(area: ScheduleArea): String = when (area) {
    ScheduleArea.LIFE -> "生活"
    ScheduleArea.WORK -> "工作"
    ScheduleArea.EXERCISE -> "运动"
    ScheduleArea.COMMUTE -> "通勤"
    ScheduleArea.APPOINTMENT -> "预约"
    ScheduleArea.CLUB -> "社团"
    ScheduleArea.FAMILY -> "家庭"
    ScheduleArea.REST -> "休息"
}

object BuiltInScheduleTemplates {
    fun defaults() = listOf(
        ScheduleTemplate("睡眠", ScheduleArea.REST, LocalTime.of(23, 0), LocalTime.of(7, 0),
            DayOfWeek.values().toSet()),
        ScheduleTemplate("运动", ScheduleArea.EXERCISE, LocalTime.of(18, 0), LocalTime.of(19, 0)),
        ScheduleTemplate("通勤", ScheduleArea.COMMUTE, LocalTime.of(8, 0), LocalTime.of(8, 30)),
        ScheduleTemplate("社团活动", ScheduleArea.CLUB, LocalTime.of(19, 0), LocalTime.of(21, 0)),
    )
}
