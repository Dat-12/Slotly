package com.dtd.slotly.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

/** Tự chia giờ: "T2: Toán; Văn; Anh" không cần gõ giờ tay. Chỉ ';' chia tiết, ',' trong tên môn. */
class AutoSplitTest {

    @Test
    fun autoSplit_noTimeDefaultsTo45plus10() {
        val r = parseBulk("T2: Toán; Văn; Anh", firstPeriodMinute = 420)
        assertTrue(r.errors.joinToString(), r.isClean)
        assertEquals(
            listOf(
                Period(DayOfWeek.MONDAY, LocalTime.of(7, 0), LocalTime.of(7, 45), "Toán"),
                Period(DayOfWeek.MONDAY, LocalTime.of(7, 50), LocalTime.of(8, 35), "Văn"),
                Period(DayOfWeek.MONDAY, LocalTime.of(8, 40), LocalTime.of(9, 25), "Anh"),
            ),
            r.periods,
        )
    }

    @Test
    fun customBreakAfterEachPeriod() {
        val r = parseBulk("T2: Toán +5; Văn +15; Anh", firstPeriodMinute = 420)
        assertTrue(r.errors.joinToString(), r.isClean)
        assertEquals(LocalTime.of(7, 50), r.periods[1].start)  // nghỉ 5p sau tiết 1
        assertEquals(LocalTime.of(8, 50), r.periods[2].start)  // 7:50+45p + nghỉ 15p = 8:50
    }

    @Test
    fun timedItemKeepsTimeAndAutoContinuesAfter() {
        val r = parseBulk("T3: Sính 7:00-8:30; Văn", firstPeriodMinute = 420)
        assertTrue(r.errors.joinToString(), r.isClean)
        assertEquals(2, r.periods.size)
        assertEquals(LocalTime.of(7, 0), r.periods[0].start)
        assertEquals(LocalTime.of(8, 35), r.periods[1].start)
    }

    @Test
    fun extraMarkedWithStar() {
        val r = parseBulk("T7: *Toán thêm 19:00-20:30", firstPeriodMinute = 420)
        assertTrue(r.errors.joinToString(), r.isClean)
        assertEquals(1, r.periods.size)
        assertTrue(r.periods[0].extra)
        assertEquals("Toán thêm", r.periods[0].subject)
    }

    @Test
    fun autoSplit_pastMidnightReportsErrorInsteadOfCrash() {
        // 22 tiết × 50 phút từ 7:00 → mục 22 bắt đầu 24:30: phải là lỗi, không phải crash (DateTimeException).
        val line = "T2: " + List(22) { "Môn" }.joinToString("; ")
        val r = parseBulk(line, firstPeriodMinute = 420)
        assertEquals(21, r.periods.size)
        assertTrue(r.errors.joinToString().contains("hết giờ"))
    }

    @Test
    fun oldFormatWithSemicolonStillWorks() {
        val r = parseBulk("T4: Toán 7:00-7:45; Văn 8:00-8:45", firstPeriodMinute = 420)
        assertTrue(r.errors.joinToString(), r.isClean)
        assertEquals(2, r.periods.size)
    }

    @Test
    fun commaInsideSubjectNameDoesNotSplit() {
        // Sếp bị thật: môn có dấu phẩy trong tên không được tách thành 2 tiết.
        val r = parseBulk("T6: Hoạt động trải nghiệm, hướng nghiệp", firstPeriodMinute = 420)
        assertTrue(r.errors.joinToString(), r.isClean)
        assertEquals(1, r.periods.size)
        assertEquals("Hoạt động trải nghiệm, hướng nghiệp", r.periods[0].subject)
    }
}
