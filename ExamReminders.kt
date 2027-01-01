package dev.nextclass.app.domain

import java.time.Duration
import java.time.LocalDateTime

data class ExamReminder(val label: String, val at: LocalDateTime, val minutesBefore: Long)

/** Produces useful countdown points without contacting a server. */
fun examReminders(exam: Exam, now: LocalDateTime, offsets: List<Long> = listOf(30L, 1440L, 10080L)): List<ExamReminder> =
    offsets.distinct().filter { it >= 0 && exam.startsAt.minusMinutes(it).isAfter(now) }
        .map { ExamReminder(if (it == 0L) "考试开始" else "考试还有 ${formatCountdown(it)}", exam.startsAt.minusMinutes(it), it) }

private fun formatCountdown(minutes: Long): String = when {
    minutes % 10080L == 0L -> "${minutes / 10080L} 周"
    minutes % 1440L == 0L -> "${minutes / 1440L} 天"
    minutes % 60L == 0L -> "${minutes / 60L} 小时"
    else -> "$minutes 分钟"
}
