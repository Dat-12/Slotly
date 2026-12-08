package com.dtd.slotly.app.backup

import android.content.Context
import android.os.Environment
import com.dtd.slotly.app.data.PeriodEntity
import com.dtd.slotly.core.Period
import com.dtd.slotly.core.minutesOfDay
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup/restore TKB ra file JSON trong /storage/emulated/0/Slotly/Backup/.
 * Định dạng:
 *   {"app":"Slotly","version":1,"cutoffMinute":1020,"firstPeriodMinute":420,
 *    "periods":[{"day":0,"start":420,"end":465,"subject":"Toán","note":"","extra":false}]}
 * org.json có sẵn trong Android runtime, không thêm dependency.
 */
object ScheduleBackup {
    const val FOLDER = "Slotly/Backup"

    fun buildJson(periods: List<PeriodEntity>, cutoffMinute: Int, firstPeriodMinute: Int): String {
        val arr = JSONArray()
        for (p in periods) {
            arr.put(
                JSONObject()
                    .put("day", p.day)
                    .put("start", p.startMinute)
                    .put("end", p.endMinute)
                    .put("subject", p.subject)
                    .put("note", p.note)
                    .put("extra", p.extra),
            )
        }
        return JSONObject()
            .put("app", "Slotly")
            .put("version", 1)
            .put("cutoffMinute", cutoffMinute)
            .put("firstPeriodMinute", firstPeriodMinute)
            .put("periods", arr)
            .toString(2)
    }

    /** Đọc file backup về danh sách tiết; ném JSONException nếu file sai định dạng. */
    fun parseJson(text: String): List<Period> {
        val obj = JSONObject(text)
        val arr = obj.optJSONArray("periods") ?: throw IllegalArgumentException("Thiếu mảng periods")
        val out = mutableListOf<Period>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                Period(
                    day = DayOfWeek.of(o.getInt("day") + 1),
                    start = LocalTime.ofSecondOfDay(o.getInt("start") * 60L),
                    end = LocalTime.ofSecondOfDay(o.getInt("end") * 60L),
                    subject = o.getString("subject"),
                    note = o.optString("note", ""),
                    extra = o.optBoolean("extra", false),
                ),
            )
        }
        return out
    }

    fun parseSettings(text: String): Pair<Int, Int> {
        val obj = JSONObject(text)
        return obj.optInt("cutoffMinute", 1020) to obj.optInt("firstPeriodMinute", 420)
    }

    fun backupDir(): File = File(Environment.getExternalStorageDirectory(), FOLDER)

    fun writeFile(json: String): File {
        val dir = backupDir()
        if (!dir.exists()) dir.mkdirs()
        val name = "slotly-backup-" +
            java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) +
            ".json"
        val f = File(dir, name)
        f.writeText(json)
        return f
    }

    fun readFile(context: Context, uri: android.net.Uri): String =
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalArgumentException("Không đọc được file")

    /** Số tiết + tóm tắt nội dung cho màn xem trước khi nhập. */
    fun preview(periods: List<Period>): String {
        val lines = com.dtd.slotly.core.toBulkText(periods)
        val cut = if (lines.length > 600) lines.take(600) + "…" else lines
        return "Tìm thấy ${periods.size} tiết:\n\n$cut\n\nNội dung TKB hiện tại sẽ bị THAY THẾ."
    }
}
