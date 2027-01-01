package dev.nextclass.app

import dev.nextclass.app.domain.Exam
import dev.nextclass.app.domain.examReminders
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class ExamRemindersTest {
    @Test fun createsCountdownRemindersBeforeExam() {
        val exam = Exam("e", "math", "期末", LocalDateTime.of(2026, 6, 10, 9, 0))
        val result = examReminders(exam, LocalDateTime.of(2026, 6, 1, 9, 0))
        assertEquals(listOf("考试还有 30 分钟", "考试还有 1 天", "考试还有 1 周"), result.map { it.label })
    }
}
