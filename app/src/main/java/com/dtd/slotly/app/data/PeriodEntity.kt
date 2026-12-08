package com.dtd.slotly.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dtd.slotly.core.Period
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Row của 1 tiết học. Giờ lưu dạng phút trong ngày (0..1439) cho gọn và dễ so sánh.
 * Tiết qua nửa đêm (end <= start) vẫn lưu 1 dòng với day = thứ BẮT ĐẦU.
 */
@Entity(tableName = "periods")
data class PeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Int,          // DayOfWeek.ordinal (0 = Monday)
    val startMinute: Int,  // phút trong ngày
    val endMinute: Int,
    val subject: String,
    val note: String = "",
    val extra: Boolean = false, // Học thêm: nhóm riêng trên widget
) {
    fun toPeriod(): Period = Period(
        day = DayOfWeek.of(day + 1),
        start = LocalTime.ofSecondOfDay(startMinute * 60L),
        end = LocalTime.ofSecondOfDay(endMinute * 60L),
        subject = subject,
        note = note,
        extra = extra,
    )

    companion object {
        fun from(period: Period): PeriodEntity = PeriodEntity(
            day = period.day.value - 1,
            startMinute = period.start.hour * 60 + period.start.minute,
            endMinute = period.end.hour * 60 + period.end.minute,
            subject = period.subject,
            note = period.note,
            extra = period.extra,
        )
    }
}
