package com.dtd.slotly.core

import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTextTest {

    private fun p(day: DayOfWeek, s: String, e: String, subject: String, extra: Boolean = false) =
        Period(day, LocalTime.parse(s), LocalTime.parse(e), subject, extra = extra)

    @Test
    fun `roundtrip qua parseBulk giữ nguyên môn và giờ`() {
        val src = listOf(
            p(DayOfWeek.MONDAY, "07:00", "07:45", "Toán"),
            p(DayOfWeek.MONDAY, "08:00", "08:45", "Hoạt động trải nghiệm, hướng nghiệp"),
            p(DayOfWeek.FRIDAY, "13:00", "14:30", "Anh", extra = true),
        )
        val text = toBulkText(src)
        val parsed = parseBulk(text)
        assertTrue("lỗi parse: ${parsed.errors}", parsed.isClean)
        assertEquals(src.size, parsed.periods.size)
        assertEquals("Hoạt động trải nghiệm, hướng nghiệp", parsed.periods[1].subject)
        assertEquals(LocalTime.parse("13:00"), parsed.periods[2].start)
        assertTrue(parsed.periods[2].extra)
    }

    @Test
    fun `sai khác thứ tự giờ vẫn sắp đúng theo thứ và giờ bắt đầu`() {
        val text = toBulkText(
            listOf(
                p(DayOfWeek.TUESDAY, "10:00", "10:45", "Sử"),
                p(DayOfWeek.TUESDAY, "07:00", "07:45", "Toán"),
            ),
        )
        assertEquals("T3: Toán 7:00-7:45; Sử 10:00-10:45", text)
    }

    @Test
    fun `tiết qua nửa đêm vẫn roundtrip`() {
        val src = listOf(p(DayOfWeek.SATURDAY, "20:00", "00:30", "Học thêm"))
        val parsed = parseBulk(toBulkText(src))
        assertTrue("lỗi parse: ${parsed.errors}", parsed.isClean)
        assertEquals("Học thêm", parsed.periods.single().subject)
    }

    @Test
    fun `danh sách rỗng ra chuỗi rỗng`() {
        assertEquals("", toBulkText(emptyList()))
    }
}
