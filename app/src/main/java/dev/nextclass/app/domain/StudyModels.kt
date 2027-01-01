package dev.nextclass.app.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Academic work that belongs to a course and has a deadline. */
data class Assignment(
    val id: String,
    val courseId: String,
    val title: String,
    val dueAt: LocalDateTime,
    val estimatedMinutes: Int,
    val completed: Boolean = false,
    val url: String? = null,
    val notes: String = "",
) {
    init {
        require(id.isNotBlank() && courseId.isNotBlank() && title.isNotBlank())
        require(estimatedMinutes in 1..10080)
    }
}

data class Exam(
    val id: String,
    val courseId: String,
    val title: String,
    val startsAt: LocalDateTime,
    val durationMinutes: Int = 120,
    val syllabus: String = "",
) {
    init {
        require(id.isNotBlank() && courseId.isNotBlank() && title.isNotBlank())
        require(durationMinutes in 1..1440)
    }
}

data class CourseProgress(
    val courseId: String,
    val completedTopics: Set<String> = emptySet(),
    val totalTopics: Int = 0,
    val completedAssignments: Int = 0,
    val totalAssignments: Int = 0,
    val studyMinutes: Int = 0,
) {
    val completionPercent: Int
        get() = when {
            totalTopics > 0 -> (completedTopics.size * 100 / totalTopics).coerceIn(0, 100)
            totalAssignments > 0 -> (completedAssignments * 100 / totalAssignments).coerceIn(0, 100)
            else -> 0
        }
}

data class GradeTarget(
    val courseId: String,
    val targetScore: Double,
    val currentScore: Double? = null,
    val weightRemainingPercent: Double = 100.0,
) {
    init {
        require(targetScore in 0.0..100.0)
        require(currentScore == null || currentScore in 0.0..100.0)
        require(weightRemainingPercent in 0.0..100.0)
    }

    /** Uncapped points required. A value above 100 is unattainable. */
    fun requiredRemainingScore(): Double? {
        val current = currentScore ?: return null
        if (weightRemainingPercent == 0.0) return null
        return ((targetScore - current * (100.0 - weightRemainingPercent) / 100.0) /
            (weightRemainingPercent / 100.0)).coerceAtLeast(0.0)
    }

    fun isReachable(): Boolean? {
        val score = currentScore ?: return null
        val best = score * (100.0 - weightRemainingPercent) + 100.0 * weightRemainingPercent
        return targetScore * 100.0 <= best + 1e-9
    }
}

data class FocusSession(
    val id: String,
    val courseId: String?,
    val startedAt: LocalDateTime,
    val endedAt: LocalDateTime,
    val interrupted: Boolean = false,
) {
    val minutes: Int get() = Duration.between(startedAt, endedAt).toMinutes().toInt().coerceAtLeast(0)
}

data class StudyBlock(
    val courseId: String,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val reason: String,
    val assignmentId: String? = null,
    val examId: String? = null,
) {
    val minutes: Int get() = Duration.between(start, end).toMinutes().toInt()
}

data class ScheduleConflict(
    val date: LocalDate,
    val firstLabel: String,
    val secondLabel: String,
    val reason: String,
)

object StudyPlanner {
    fun conflicts(
        events: List<AgendaSlot>,
        assignments: List<Assignment>,
        exams: List<Exam>,
    ): List<ScheduleConflict> {
        val rows = events.map { TimedItem(it.date, it.start, it.end, it.label) } +
            assignments.map { TimedItem(it.dueAt.toLocalDate(), it.dueAt.toLocalTime(), it.dueAt.toLocalTime(), "作业：${it.title}") } +
            exams.map { TimedItem(it.startsAt.toLocalDate(), it.startsAt.toLocalTime(), it.startsAt.toLocalTime().plusMinutes(it.durationMinutes.toLong()), "考试：${it.title}") }
        return rows.indices.flatMap { i ->
            (i + 1 until rows.size).mapNotNull { j ->
                val a = rows[i]; val b = rows[j]
                if (a.date == b.date && overlaps(a.start, a.end, b.start, b.end))
                    ScheduleConflict(a.date, a.label, b.label, "时间重叠") else null
            }
        }
    }

    fun reversePlan(
        exam: Exam,
        assignments: List<Assignment>,
        available: List<FreeWindow>,
        minutesPerBlock: Int = 50,
    ): List<StudyBlock> {
        require(minutesPerBlock in 15..180)
        val relevant = assignments.filter { it.courseId == exam.courseId && !it.completed }
        val total = relevant.sumOf { it.estimatedMinutes }.coerceAtLeast(minutesPerBlock)
        val windows = available.filter { it.date < exam.startsAt.toLocalDate() }.sortedWith(compareByDescending<FreeWindow> { it.date }.thenByDescending { it.start })
        val result = mutableListOf<StudyBlock>()
        var remaining = total
        for (window in windows) {
            val next = result.lastOrNull()?.takeIf { it.date == window.date }
            var end = minOf(window.end, next?.start ?: window.end)
            while (remaining > 0 && Duration.between(window.start, end).toMinutes() >= minutesPerBlock) {
                val start = end.minusMinutes(minutesPerBlock.toLong())
                result += StudyBlock(exam.courseId, window.date, start, end, "考试倒排复习", relevant.firstOrNull()?.id, exam.id)
                end = start
                remaining -= minutesPerBlock
                if (result.size >= 60) return result.reversed()
            }
            if (remaining <= 0) break
        }
        return result.reversed()
    }

    private fun overlaps(aStart: LocalTime, aEnd: LocalTime, bStart: LocalTime, bEnd: LocalTime): Boolean =
        aStart < bEnd && bStart < aEnd
}

data class AgendaSlot(val date: LocalDate, val start: LocalTime, val end: LocalTime, val label: String)
data class FreeWindow(val date: LocalDate, val start: LocalTime, val end: LocalTime) {
    val minutes get() = Duration.between(start, end).toMinutes().toInt().coerceAtLeast(0)
}

private data class TimedItem(val date: LocalDate, val start: LocalTime, val end: LocalTime, val label: String)
