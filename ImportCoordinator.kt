package dev.nextclass.app.data

import dev.nextclass.app.domain.Timetable

/** Provider-neutral entry points for LMS and school-specific adapters. */
class ImportCoordinator(private val importers: Map<String, TimetableImporter>) {
    fun import(kind: String, text: String): TimetableImportResult =
        requireNotNull(importers[kind]) { "未配置课表导入器：$kind" }.import(text)

    fun detectChanges(previous: Timetable, current: Timetable) = TimetableDiff.compare(previous, current)

    fun archive(id: String, label: String, timetable: Timetable, archivedAt: String) =
        SemesterArchive(id, label, timetable, archivedAt)
}
