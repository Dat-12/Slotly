package com.dtd.slotly.core

import java.time.DayOfWeek

/**
 * Xuất TKB về đúng cú pháp của nhập hàng loạt ([parseBulk]) để dán ngược lại:
 *   T2: Toán 7:00-7:45; Văn 8:00-8:45
 * Ghi chú không đi kèm (parser bulk không có chỗ cho ghi chú) — chỉ còn lại
 * khi xem/sửa trực tiếp trong app.
 */
fun dayToken(day: DayOfWeek): String = when (day) {
    DayOfWeek.SUNDAY -> "CN"
    else -> "T${day.value + 1}"
}

fun toBulkText(periods: List<Period>): String =
    DayOfWeek.entries.mapNotNull { day ->
        val inDay = periods.filter { it.day == day }.sortedBy { minutesOfDay(it.start) }
        if (inDay.isEmpty()) return@mapNotNull null
        val items = inDay.joinToString("; ") { p ->
            val star = if (p.extra) "*" else ""
            val time = "%d:%02d-%d:%02d".format(
                p.start.hour, p.start.minute, p.end.hour, p.end.minute,
            )
            "$star${p.subject} $time"
        }
        "${dayToken(day)}: $items"
    }.joinToString("\n")
