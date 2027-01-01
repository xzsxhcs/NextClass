package dev.nextclass.app

import dev.nextclass.app.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class TimetableImportersTest {
    @Test fun csvImportAndDiffWork() {
        val csv = "name,room,weekday,start,end,startWeek,endWeek,pattern\n数学,A101,1,08:00,09:40,1,16,ALL"
        val old = CsvTimetableImporter().import(csv).timetable
        val changed = old.copy(courses = old.courses.map { it.copy(room = "B202") })
        assertEquals(1, TimetableDiff.compare(old, changed).size)
        assertEquals(TimetableChange.Kind.UPDATED, TimetableDiff.compare(old, changed).single().kind)
    }

    @Test fun webTextImportStripsHtml() {
        val html = "<table>数学|A101|1|08:00|09:40|1|16|ALL</table>"
        val result = WebTextTimetableImporter().import(html)
        assertEquals(DayOfWeek.MONDAY, result.timetable.courses.single().dayOfWeek)
        assertTrue(result.source.contains("网页"))
    }

    @Test fun webRowsStaySeparate() {
        val rows = listOf("数学|A|1|08:00|09:40|1|16|ALL", "英语|B|2|10:00|11:40|1|16|ODD")
        val table = WebTextTimetableImporter().import(rows.joinToString("\n")).timetable
        assertEquals(listOf("数学", "英语"), table.courses.map { it.name })
    }
}
