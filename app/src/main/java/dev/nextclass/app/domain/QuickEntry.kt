package dev.nextclass.app.domain

import java.time.LocalDate
import java.time.LocalTime

data class QuickEntryResult(val title: String, val date: LocalDate, val start: LocalTime?, val end: LocalTime?, val category: String, val task: Boolean)

/** Parses common Chinese quick-entry phrases without requiring the AI service. */
object QuickEntryParser {
    private val time = Regex("(\\d{1,2})(?::(\\d{2})|点(半|\\d{1,2})?)")
    private val duration = Regex("(半|\\d+)\\s*(小时|分钟)")

    fun parse(text: String, today: LocalDate = LocalDate.now()): QuickEntryResult? {
        return try {
            parseChecked(text.trim(), today)
        } catch (_: java.time.DateTimeException) {
            null
        } catch (_: NumberFormatException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    private fun parseChecked(input: String, today: LocalDate): QuickEntryResult? {
        if (input.isEmpty()) return null
        val date = when {
            input.contains("后天") -> today.plusDays(2)
            input.contains("明天") -> today.plusDays(1)
            input.contains("今天") -> today
            else -> Regex("(\\d{4})[-年](\\d{1,2})[-月](\\d{1,2})").find(input)?.let {
                LocalDate.of(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt())
            } ?: today
        }
        val times = time.findAll(input).map {
            val minute = when {
                it.groupValues[2].isNotEmpty() -> it.groupValues[2].toInt()
                it.groupValues[3] == "半" -> 30
                it.groupValues[3].isNotEmpty() -> it.groupValues[3].toInt()
                else -> 0
            }
            val rawHour = it.groupValues[1].toInt()
            val hour = if ((input.contains("晚上") || input.contains("今晚")) && rawHour < 12) rawHour + 12 else rawHour
            LocalTime.of(hour, minute)
        }.toList()
        val start = times.firstOrNull()
        val end = times.getOrNull(1) ?: start?.let { duration.find(input)?.let { d ->
            val amount = if (d.groupValues[1] == "半") 30L else Math.multiplyExact(d.groupValues[1].toLong(), if (d.groupValues[2] == "小时") 60L else 1L)
            it.plusMinutes(amount)
        } }
        val cleaned = input.replace(Regex("今天|明天|后天|\\d{4}[-年]\\d{1,2}[-月]\\d{1,2}日?|\\d{1,2}(?::\\d{2}|点(?:半|\\d{1,2})?)|(?:半|\\d+)\\s*(小时|分钟)"), " ")
            .replace(Regex("安排|计划|提醒我|帮我|在|从|到"), " ").trim().replace(Regex("\\s+"), " ")
        val task = input.contains("待办") || input.contains("完成") || input.contains("截止")
        val category = when { input.contains("复习") || input.contains("学习") -> "学习"; input.contains("运动") -> "运动"; else -> "生活" }
        return QuickEntryResult(cleaned.ifBlank { "新日程" }, date, start, end, category, task)
    }
}
