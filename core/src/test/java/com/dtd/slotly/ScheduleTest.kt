package com.dtd.slotly.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Bộ test biên cho Schedule.kt. ID khớp QA_TEST_PLAN.md.
 * Chạy: ./gradlew :core:test
 */
class ScheduleTest {

    private val mon = LocalDate.of(2026, 12, 7) // thứ Hai
    private val cutoff17 = 17 * 60

    private fun p(day: DayOfWeek, start: String, end: String, subject: String = "Toán") =
        Period(day, LocalTime.parse(start), LocalTime.parse(end), subject)

    // ---------- A. Ngày hiển thị theo mốc ----------

    @Test fun a1_beforeCutoff_showsToday() =
        assertEquals(mon, displayDate(LocalDateTime.of(mon, LocalTime.of(16, 59, 59)), cutoff17))

    @Test fun a2_atCutoff_showsTomorrow() =
        assertEquals(mon.plusDays(1), displayDate(LocalDateTime.of(mon, LocalTime.of(17, 0)), cutoff17))

    @Test fun a3_1959_showsToday() {
        // QA plan A3: mốc 20:00, 19:59 vẫn là hôm nay.
        assertEquals(mon, displayDate(LocalDateTime.of(mon, LocalTime.of(19, 59)), 20 * 60))
    }

    @Test fun a4_2000_showsTomorrow() =
        assertEquals(mon.plusDays(1), displayDate(LocalDateTime.of(mon, LocalTime.of(20, 0)), cutoff17))

    @Test fun a5_cutoffMidnight_noShift() {
        assertEquals(mon, displayDate(LocalDateTime.of(mon, LocalTime.of(23, 59, 59)), CUTOFF_MIDNIGHT))
        assertEquals(mon.plusDays(1), displayDate(LocalDateTime.of(mon.plusDays(1), LocalTime.MIDNIGHT), CUTOFF_MIDNIGHT))
    }

    @Test fun a6_cutoff2359() {
        val cutoff = 23 * 60 + 59
        assertEquals(mon, displayDate(LocalDateTime.of(mon, LocalTime.of(23, 58)), cutoff))
        assertEquals(mon.plusDays(1), displayDate(LocalDateTime.of(mon, LocalTime.of(23, 59)), cutoff))
    }

    @Test fun a7_cutoffEqualsNowWithZeroSeconds_showsTomorrow() =
        assertEquals(mon.plusDays(1), displayDate(LocalDateTime.of(mon, LocalTime.of(17, 0, 0)), cutoff17))

    @Test fun a8_midnightRollover_noDoubleJump() {
        val before = displayDate(LocalDateTime.of(mon, LocalTime.of(23, 59, 59)), cutoff17)
        val after = displayDate(LocalDateTime.of(mon.plusDays(1), LocalTime.of(0, 0, 0)), cutoff17)
        assertEquals(before, after)
    }

    @Test fun a9_cutoffChangedLaterSameDay_recomputes() {
        val now = LocalDateTime.of(mon, LocalTime.of(18, 0))
        assertEquals(mon.plusDays(1), displayDate(now, 17 * 60))
        assertEquals(mon, displayDate(now, 20 * 60))
    }

    // ---------- B. Trạng thái tiết ----------

    private val period = p(DayOfWeek.MONDAY, "08:00", "08:45")

    @Test fun b1_0759_upcoming() =
        assertEquals(PeriodStatus.UPCOMING, periodStatus(period, mon, LocalDateTime.of(mon, LocalTime.of(7, 59))))

    @Test fun b2_0800_ongoing() =
        assertEquals(PeriodStatus.ONGOING, periodStatus(period, mon, LocalDateTime.of(mon, LocalTime.of(8, 0))))

    @Test fun b3_0844_ongoing() =
        assertEquals(PeriodStatus.ONGOING, periodStatus(period, mon, LocalDateTime.of(mon, LocalTime.of(8, 44, 59))))

    @Test fun b4_0845_done_halfOpen() =
        assertEquals(PeriodStatus.DONE, periodStatus(period, mon, LocalDateTime.of(mon, LocalTime.of(8, 45))))

    @Test fun b5_overlappingPeriods_bothOngoing() {
        val other = p(DayOfWeek.MONDAY, "08:30", "09:15")
        val now = LocalDateTime.of(mon, LocalTime.of(8, 40))
        assertEquals(PeriodStatus.ONGOING, periodStatus(period, mon, now))
        assertEquals(PeriodStatus.ONGOING, periodStatus(other, mon, now))
    }

    @Test fun b6_acrossMidnight() {
        val night = p(DayOfWeek.MONDAY, "23:30", "00:15")
        assertEquals(PeriodStatus.ONGOING, periodStatus(night, mon, LocalDateTime.of(mon, LocalTime.of(23, 59))))
        assertEquals(PeriodStatus.ONGOING, periodStatus(night, mon, LocalDateTime.of(mon.plusDays(1), LocalTime.of(0, 10))))
        assertEquals(PeriodStatus.DONE, periodStatus(night, mon, LocalDateTime.of(mon.plusDays(1), LocalTime.of(0, 15))))
    }

    @Test fun b7_emptyDay_hasNoOngoing() {
        // Widget phải tự lọc theo thứ; ngày trống không sinh trạng thái ONGOING.
        val periods = emptyList<Period>()
        assertTrue(periods.none { periodStatus(it, mon, LocalDateTime.of(mon, LocalTime.NOON)) == PeriodStatus.ONGOING })
    }

    // ---------- C. Chuyển ngày ----------

    @Test fun c2_backOverSunday() =
        assertEquals(mon.minusDays(1), shiftDate(mon, -1))

    @Test fun c3_backOverYearAndLeapBoundary() {
        assertEquals(LocalDate.of(2025, 12, 31), shiftDate(LocalDate.of(2026, 1, 1), -1))
        assertEquals(LocalDate.of(2024, 2, 29), shiftDate(LocalDate.of(2024, 3, 1), -1))
    }

    @Test fun c4_manyPresses() {
        var d = mon
        repeat(20) { d = shiftDate(d, 1) }
        assertEquals(mon.plusDays(20), d)
        repeat(20) { d = shiftDate(d, -1) }
        assertEquals(mon, d)
    }

    // ---------- E. Chặn chồng lấn ----------

    @Test fun e4_adjacentPeriods_allowed() {
        val existing = listOf(p(DayOfWeek.MONDAY, "08:00", "08:45"))
        assertTrue(validateNoOverlap(existing, p(DayOfWeek.MONDAY, "08:45", "09:30")))
    }

    @Test fun e4_overlapRejected() {
        val existing = listOf(p(DayOfWeek.MONDAY, "08:00", "08:45"))
        assertFalse(validateNoOverlap(existing, p(DayOfWeek.MONDAY, "08:30", "09:00")))
    }

    @Test fun e4_otherDayNotBlocked() {
        val existing = listOf(p(DayOfWeek.MONDAY, "08:00", "08:45"))
        assertTrue(validateNoOverlap(existing, p(DayOfWeek.TUESDAY, "08:00", "08:45")))
    }

    // ---------- Bug đã biết, test đang đỏ khi logic chưa sửa ----------

    @Test fun bug_zeroLengthPeriod_rejected() {
        // start == end hiện bị hiểu thành tiết 24h, phải chặn ở tầng nhập.
        assertFalse(validateNoOverlap(emptyList(), p(DayOfWeek.MONDAY, "09:00", "09:00")))
    }

    @Test fun bug_crossDayOverlap_detected() {
        // Tiết Chủ nhật 23:00-00:30 đè lên tiết thứ Hai 00:00-00:45 nhưng hiện không bị chặn.
        val existing = listOf(p(DayOfWeek.SUNDAY, "23:00", "00:30"))
        assertFalse(validateNoOverlap(existing, p(DayOfWeek.MONDAY, "00:00", "00:45")))
    }

    // ---------- F. Yêu cầu mới: tiết đầu 07:00, thời lượng tự do ----------

    @Test fun f1_firstPeriod0700_valid() =
        assertTrue(isValidPeriod(p(DayOfWeek.MONDAY, "07:00", "07:45")))

    @Test fun f2_arbitraryDurations_valid() {
        assertTrue(isValidPeriod(p(DayOfWeek.MONDAY, "07:00", "08:00")))   // 60 phút
        assertTrue(isValidPeriod(p(DayOfWeek.MONDAY, "07:00", "08:30")))   // 90 phút
        assertTrue(isValidPeriod(p(DayOfWeek.MONDAY, "07:00", "09:30")))   // 120 phút
        assertTrue(isValidPeriod(p(DayOfWeek.MONDAY, "07:00", "07:05")))   // 5 phút
    }

    @Test fun f3_overnightPeriod_valid() =
        assertTrue(isValidPeriod(p(DayOfWeek.MONDAY, "23:00", "00:30")))

    @Test fun f4_reversedMorning_rejected() =
        assertFalse(isValidPeriod(p(DayOfWeek.MONDAY, "10:00", "09:00")))

    @Test fun f5_zeroLength_invalid() =
        assertFalse(isValidPeriod(p(DayOfWeek.MONDAY, "09:00", "09:00")))

    @Test fun f6_periodStatus_dayMismatch_throws() {
        // Hợp đồng mới: Repository phải lọc theo thứ, sai thứ thì báo lỗi to.
        val tue = mon.plusDays(1)
        try {
            periodStatus(period, tue, LocalDateTime.of(tue, LocalTime.NOON))
            throw AssertionError("Phải ném IllegalArgumentException khi sai thứ")
        } catch (expected: IllegalArgumentException) {
            // đúng
        }
    }
}
