package dev.nextclass.app.data

import dev.nextclass.app.domain.Book

/** Provider-neutral sync payload. A server adapter can add transport later. */
data class SyncEnvelope(val deviceId: String, val revision: Long, val updatedAt: Long, val book: Book)

sealed class SyncDecision {
    data object NoChanges : SyncDecision()
    data class Upload(val payload: SyncEnvelope) : SyncDecision()
    data class Conflict(val local: SyncEnvelope, val remote: SyncEnvelope) : SyncDecision()
}

object SyncPlanner {
    fun decide(local: SyncEnvelope, remote: SyncEnvelope?): SyncDecision = when {
        remote == null -> SyncDecision.Upload(local)
        remote.revision == local.revision && remote.book == local.book -> SyncDecision.NoChanges
        remote.updatedAt > local.updatedAt && remote.book != local.book -> SyncDecision.Conflict(local, remote)
        else -> SyncDecision.Upload(local.copy(revision = maxOf(local.revision, remote.revision) + 1))
    }
}
