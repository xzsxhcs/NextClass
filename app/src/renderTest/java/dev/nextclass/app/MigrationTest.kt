package dev.nextclass.app

import dev.nextclass.app.domain.*
import dev.nextclass.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class MigrationTest {
 @Test fun customizedV2WithExceptions(){
    val app=RuntimeEnvironment.getApplication()
    val d=java.time.LocalDate.parse("2026-12-29")
    val e=Event("原有自习",d,java.time.LocalTime.of(9,45),java.time.LocalTime.of(11,15),
        category="学习",notes="自定义备注",alerts=listOf(10,0),rule=Rule(Freq.DAILY),skip=setOf(d.plusDays(2)))
    val old=Book(SemesterPreset.load(app),listOf(e),Pref(home=2,theme=2))
    val file=File(app.filesDir,"agenda-v2.json")
    val encoded=org.json.JSONObject(AgendaJson.encode(old)).put("version",2).toString()
    file.writeText(encoded)
    val store=AgendaStore(app)
    assertEquals(old,store.load())
    assertEquals(encoded,file.readText())
    val changed=old.copy(events=listOf(e.copy(task=true)))
    store.save(changed,old)
    assertEquals(changed,AgendaStore(app).load())
    assertEquals(old,store.prior())
    assertEquals(3,org.json.JSONObject(file.readText()).getInt("version"))
    assertFalse(file.readText().contains("assistant-v3"))
 }
 @Test fun customizedV1File(){
    val app=RuntimeEnvironment.getApplication()
    val original=SemesterPreset.load(app)
    val customized=original.copy(courses=listOf(original.courses.first().copy(room="迁移测试教室")))
    val file=File(app.filesDir,"timetable-v1.json")
    val before=TimetableJson.encode(customized)
    file.writeText(before)
    val migrated=AgendaStore(app).load()
    assertEquals(customized,migrated.table)
    assertEquals(before,file.readText())
    val cleared=migrated.copy(table=customized.copy(courses=emptyList()))
    AgendaStore(app).save(cleared,migrated)
    assertTrue(AgendaStore(app).load().table.courses.isEmpty())
    assertEquals(migrated,AgendaStore(app).prior())
    assertEquals(before,file.readText())
 }

 @Test fun interruptedWritePreservesCommittedAgenda(){
    val app=RuntimeEnvironment.getApplication()
    val store=AgendaStore(app)
    val committed=Book(p=Pref(home=2,theme=2))
    store.save(committed,null)
    val file=File(app.filesDir,"agenda-v2.json")
    // Simulate an interrupted replacement with a legacy AtomicFile backup.
    assertTrue(file.renameTo(File(file.path+".bak")))
    file.writeText("{")
    assertEquals(committed,AgendaStore(app).load())
    assertEquals(committed,AgendaJson.decode(file.readText()).book)
 }
}
