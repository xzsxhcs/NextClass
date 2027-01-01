package dev.nextclass.app

import dev.nextclass.app.data.*
import dev.nextclass.app.domain.Book
import dev.nextclass.app.domain.Event
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncPlannerTest {
    @Test fun detectsRemoteConflictInsteadOfOverwriting() {
        val local = SyncEnvelope("a", 2, 10, Book())
        val remote = SyncEnvelope("b", 2, 20, Book(events = listOf(Event("远端日程", LocalDate.of(2026, 1, 1), LocalTime.NOON, LocalTime.of(13, 0)))))
        assertTrue(SyncPlanner.decide(local, remote) is SyncDecision.Conflict)
    }
}
