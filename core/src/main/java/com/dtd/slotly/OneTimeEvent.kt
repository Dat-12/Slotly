package com.dtd.slotly.core

import java.time.LocalDate
import java.time.LocalTime

/** Sự kiện một lần: chỉ hiện đúng ngày [date] ở đầu widget rồi tự mất khi qua ngày. */
data class OneTimeEvent(
    val title: String,
    val date: LocalDate,
    val start: LocalTime? = null, // null = cả ngày, không có giờ
)

/**
 * Sự kiện cần hiện trên widget cho ngày [today].
 * Bỏ tên rỗng và khác ngày; sự kiện không giờ xếp trước, phần còn lại theo giờ tăng dần.
 */
fun visibleEvents(events: List<OneTimeEvent>, today: LocalDate): List<OneTimeEvent> =
    events
        .filter { it.title.isNotBlank() && it.date == today }
        .sortedWith(compareBy<OneTimeEvent>({ it.start != null }, { it.start }))
