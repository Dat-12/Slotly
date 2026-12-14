package com.dtd.slotly.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dtd.slotly.core.OneTimeEvent
import java.time.LocalDate
import java.time.LocalTime

/** Row của 1 sự kiện một lần. Ngày/giờ lưu dạng ISO cho dễ đọc DB và sắp xếp. */
@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val dateIso: String,   // yyyy-MM-dd
    val timeIso: String?,  // HH:mm, null = cả ngày
) {
    fun toEvent(): OneTimeEvent = OneTimeEvent(
        title = title,
        date = LocalDate.parse(dateIso),
        start = timeIso?.let { LocalTime.parse(it) },
    )

    companion object {
        fun from(event: OneTimeEvent): EventEntity = EventEntity(
            title = event.title.trim(),
            dateIso = event.date.toString(),
            timeIso = event.start?.toString(),
        )
    }
}
