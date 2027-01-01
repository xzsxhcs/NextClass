package dev.nextclass.app

import dev.nextclass.app.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class StudyPlannerTest {
    @Test fun gradeTargetCalculatesRequiredRemainingScore() {
        val target = GradeTarget("math", 90.0, 80.0, 40.0)
        assertEquals(false, target.isReachable())
        assertEquals(105.0, target.requiredRemainingScore()!!, 0.001)
    }

    @Test fun reversePlanAllocatesBlocksBeforeExam() {
        val exam = Exam("e", "math", "期末", LocalDateTime.of(2026, 6, 10, 9, 0))
        val assignment = Assignment("a", "math", "章节复习", LocalDateTime.of(2026, 6, 8, 18, 0), 100)
        val windows = listOf(FreeWindow(LocalDate.of(2026, 6, 8), LocalTime.of(14, 0), LocalTime.of(17, 0)))
        val plan = StudyPlanner.reversePlan(exam, listOf(assignment), windows, 50)
        assertEquals(2, plan.size)
        assertTrue(plan.all { it.examId == "e" })
    }

    @Test fun distinguishesPerfectScoreFromUnreachableTarget() {
        val target = GradeTarget("math", 90.0, 60.0, 50.0)
        assertEquals(120.0, target.requiredRemainingScore()!!, 0.001)
        assertEquals(false, target.isReachable())
        val perfect = target.copy(targetScore = 80.0)
        assertEquals(100.0, perfect.requiredRemainingScore()!!, 0.001)
        assertEquals(true, perfect.isReachable())
    }

    @Test fun separateWindowsKeepTheirOwnCapacity() {
        val date = LocalDate.of(2026, 6, 8)
        val exam = Exam("e", "math", "期末", date.plusDays(2).atTime(9, 0))
        val task = Assignment("a", "math", "复习", date.plusDays(1).atStartOfDay(), 100)
        val windows = listOf(9, 15).map { FreeWindow(date, LocalTime.of(it, 0), LocalTime.of(it + 1, 0)) }
        val plan = StudyPlanner.reversePlan(exam, listOf(task), windows, 50)
        assertEquals(listOf(LocalTime.of(9, 10), LocalTime.of(15, 10)), plan.map { it.start })
        assertEquals(windows.map { it.end }, plan.map { it.end })
    }
}
