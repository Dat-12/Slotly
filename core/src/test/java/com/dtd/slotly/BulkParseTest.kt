package com.dtd.slotly.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class BulkParseTest {
    @Test
    fun parse_singleDayMultipleSubjects() {
        val r = parseBulk("T2: Toán 7:00-7:45; Văn 08:00-08:45")
        assertTrue(r.isClean)
        assertEquals(2, r.periods.size)
        assertEquals(DayOfWeek.MONDAY, r.periods[0].day)
        assertEquals("Toán", r.periods[0].subject)
        assertEquals(7 * 60, minutesOfDay(r.periods[0].start))
        assertEquals("Văn", r.periods[1].subject)
        assertEquals(8 * 60 + 45, minutesOfDay(r.periods[1].end))
    }

    @Test
    fun parse_multipleDays() {
        val r = parseBulk("T2: Toán 7:00-7:45\nT3: Anh 7:00-8:30\nCN: Chủ nhật 20:00-21:00")
        assertTrue(r.isClean)
        assertEquals(3, r.periods.size)
        assertEquals(DayOfWeek.TUESDAY, r.periods[1].day)
        assertEquals(DayOfWeek.SUNDAY, r.periods[2].day)
    }

    @Test
    fun parse_freeDuration_notForced45() {
        val r = parseBulk("T4: Lý 7:00-9:30")
        assertTrue(r.isClean)
        assertEquals(150, minutesOfDay(r.periods[0].end) - minutesOfDay(r.periods[0].start))
    }

    @Test
    fun parse_error_missingDayPrefix() {
        val r = parseBulk("Toán 7:00-7:45")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("Thứ:"))
    }

    @Test
    fun parse_error_badDayToken() {
        val r = parseBulk("T9: Toán 7:00-7:45")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("không phải thứ"))
    }

    @Test
    fun parse_error_badSubjectFormat() {
        val r = parseBulk("T2: Toán 7h45")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("sai mẫu"))
    }

    @Test
    fun parse_error_invalidMinutes() {
        val r = parseBulk("T2: Toán 7:60-8:45")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("giờ không hợp lệ"))
    }

    @Test
    fun parse_error_zeroDuration_P3() {
        val r = parseBulk("T2: Toán 9:00-9:00")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("kết thúc phải sau"))
    }

    @Test
    fun parse_error_backwardsTime_notOvernight() {
        val r = parseBulk("T2: Toán 10:00-9:00")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("kết thúc phải sau"))
    }

    @Test
    fun parse_error_tooLong_P2() {
        val r = parseBulk("T2: Cả ngày 8:00-17:00")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("quá 8 giờ"))
    }

    @Test
    fun parse_error_overlap_withinInput() {
        val r = parseBulk("T2: Toán 7:00-7:45; Văn 7:30-8:15")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("trùng giờ"))
    }

    @Test
    fun parse_error_overlap_crossDay_overnight() {
        // CN 23:00-00:30 đè T2 00:00-00:45 (BUG-1)
        val r = parseBulk("CN: Ca tối 23:00-00:30\nT2: Sớm 00:00-00:45")
        assertFalse(r.isClean)
        assertTrue(r.errors[0].contains("trùng giờ"))
    }

    @Test
    fun parse_overnight_ok() {
        val r = parseBulk("T2: Ca đêm 22:00-01:00")
        assertTrue(r.isClean)
        assertEquals(DayOfWeek.MONDAY, r.periods[0].day)
    }

    @Test
    fun parse_emptyAndBlankLinesIgnored() {
        val r = parseBulk("\n  \nT5: Sử 8:00-8:45\n")
        assertTrue(r.isClean)
        assertEquals(1, r.periods.size)
    }

    @Test
    fun parseDay_t8AndCnAreSunday() {
        assertEquals(DayOfWeek.SUNDAY, parseDay("T8"))
        assertEquals(DayOfWeek.SUNDAY, parseDay("cn"))
        assertNull(parseDay("T9"))
    }
}
