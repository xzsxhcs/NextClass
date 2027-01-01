package dev.nextclass.app.data

import dev.nextclass.app.domain.Course
import dev.nextclass.app.domain.Semester
import dev.nextclass.app.domain.Timetable
import dev.nextclass.app.domain.WeekPattern
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Import sources share a normalized result so UI and storage stay independent of providers. */
data class ImportWarning(val message: String)
data class TimetableImportResult(val timetable: Timetable, val warnings: List<ImportWarning> = emptyList(), val source: String)

interface TimetableImporter {
    fun import(text: String): TimetableImportResult
}

/** Parses a conservative CSV format: name,room,weekday,start,end,startWeek,endWeek,pattern. */
class CsvTimetableImporter : TimetableImporter {
    override fun import(text: String): TimetableImportResult {
        val rows = text.lineSequence().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        require(rows.isNotEmpty()) { "课表文件为空" }
        val start = rows.first().split(',').map { it.trim().lowercase() }
        val body = if (start.firstOrNull() == "name") rows.drop(1) else rows
        val courses = body.mapIndexed { index, row ->
            val p = row.split(',').map(String::trim)
            require(p.size >= 8) { "第 ${index + 1} 行字段不足" }
            Course("csv-${index + 1}", p[0], p[1], DayOfWeek.of(p[2].toInt()), LocalTime.parse(p[3]), LocalTime.parse(p[4]), p[5].toInt(), p[6].toInt(), WeekPattern.valueOf(p[7].uppercase()))
        }
        return TimetableImportResult(Timetable(Semester(), courses), source = "CSV")
    }
}

/** Extracts common text table rows from copied school web pages. */
class WebTextTimetableImporter : TimetableImporter {
    private val csv = CsvTimetableImporter()
    override fun import(text: String): TimetableImportResult {
        val normalized = text.replace(Regex("<[^>]+>"), " ").replace("&nbsp;", " ")
        val rows = normalized.lineSequence().map { it.trim() }.filter { it.count { c -> c == '\t' || c == '|' } >= 4 }
            .map { it.replace('|', ',').replace('\t', ',') }.toList()
        require(rows.isNotEmpty()) { "网页中没有识别到课表行" }
        return csv.import(rows.joinToString("`n")).copy(source = "网页课表")
    }
}

/** OCR and LMS providers plug into this interface. The app does not hard-code a vendor SDK. */
interface TimetableTextRecognizer { fun recognize(imageBytes: ByteArray): String }
interface LmsTimetableClient { suspend fun fetchTimetable(): TimetableImportResult }

/** A versioned semester snapshot used for archive and change detection. */
data class SemesterArchive(val id: String, val label: String, val timetable: Timetable, val archivedAt: String)
data class TimetableChange(val courseId: String, val kind: Kind, val before: Course?, val after: Course?) {
    enum class Kind { ADDED, REMOVED, UPDATED }
}

object TimetableDiff {
    fun compare(before: Timetable, after: Timetable): List<TimetableChange> {
        val old = before.courses.associateBy { it.id }
        val next = after.courses.associateBy { it.id }
        return (old.keys + next.keys).distinct().sorted().mapNotNull { id ->
            val a = old[id]; val b = next[id]
            when {
                a == null -> TimetableChange(id, TimetableChange.Kind.ADDED, null, b)
                b == null -> TimetableChange(id, TimetableChange.Kind.REMOVED, a, null)
                a != b -> TimetableChange(id, TimetableChange.Kind.UPDATED, a, b)
                else -> null
            }
        }
    }
}



