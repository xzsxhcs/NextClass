package dev.nextclass.app.data

import android.content.Context
import dev.nextclass.app.domain.Timetable
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Only loaded on explicit request. */
object SemesterPreset {
    const val ASSET_NAME = "example.json"

    fun load(context: Context): Timetable {
        try {
            val bytes = context.applicationContext.assets.open(ASSET_NAME).use { input ->
                val output = ByteArrayOutputStream()
                val block = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(block)
                    if (count < 0) break
                    total += count
                    require(total <= TimetableJson.MAX_JSON_BYTES) { "内置课表超过2MB。" }
                    output.write(block, 0, count)
                }
                output.toByteArray()
            }
            val text = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
            val table = TimetableJson.decode(text)
            val monday = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY)
            return table.copy(semester = table.semester.copy(startDate = monday))
        } catch (error: Exception) {
            throw IllegalStateException(
                "内置学期课表无法读取，现有课表未被替换。${error.message.orEmpty()}",
                error
            )
        }
    }
}
