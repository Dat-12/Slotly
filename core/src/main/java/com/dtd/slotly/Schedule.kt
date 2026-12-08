package com.dtd.slotly.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Logic lõi thời khóa biểu — thuần Kotlin, không phụ thuộc Android.
 * Map với QA_TEST_PLAN.md của DeepSeek: A*, B5, B6, C2, C3.
 *
 * Quy ước đã chốt:
 *  - Mốc chuyển ngày: [mốc, 24h) hiển thị ngày mai. Mốc 00:00 = không dịch ngày (đổi tự nhiên lúc nửa đêm).
 *  - Tiết: nửa mở [start, end) — đúng giờ kết thúc là ĐÃ HỌC.
 *  - Tiết chồng lấn cùng thứ: chặn lúc nhập (xem [validateNoOverlap]).
 */

/** Mốc chuyển ngày tính bằng phút trong ngày, 0..1439 (ví dụ 17:00 = 1020). */
const val CUTOFF_MIDNIGHT: Int = 0

fun minutesOfDay(time: LocalTime): Int = time.hour * 60 + time.minute

/** Số ngày cộng vào [today] để ra ngày hiển thị theo mốc. Case A1–A8. */
fun displayDateOffset(now: LocalTime, cutoffMinute: Int): Int {
    require(isValidCutoff(cutoffMinute)) { "cutoffMinute ngoài 0..1439 (BUG-4)" }
    if (cutoffMinute <= CUTOFF_MIDNIGHT) return 0
    return if (minutesOfDay(now) >= cutoffMinute) 1 else 0
}

/** Mốc hợp lệ để lưu DataStore (BUG-4). */
fun isValidCutoff(minute: Int): Boolean = minute in 0..1439

/** Ngày hiển thị tại thời điểm [now] với mốc [cutoffMinute]. */
fun displayDate(now: LocalDateTime, cutoffMinute: Int): LocalDate =
    now.toLocalDate().plusDays(displayDateOffset(now.toLocalTime(), cutoffMinute).toLong())

enum class PeriodStatus { UPCOMING, ONGOING, DONE }

data class Period(
    val day: DayOfWeek,
    val start: LocalTime,
    val end: LocalTime,
    val subject: String,
    val note: String = "",
    val extra: Boolean = false, // Học thêm: nhóm riêng, hiển thị riêng trên widget
)

/** Tiết qua nửa đêm: end <= start, chỉ hợp lệ khi bắt đầu từ trưa trở đi (chặn gõ ngược 10:00–09:00). */
fun isOvernight(period: Period): Boolean = period.end <= period.start

/** Tiết hợp lệ để lưu: end != start; gõ ngược chỉ được coi là qua nửa đêm nếu start >= 12:00 (BUG-2). */
fun isValidPeriod(period: Period): Boolean {
    if (period.end == period.start) return false
    if (isOvernight(period) && period.start.hour < 12) return false
    return true
}

/**
 * Trạng thái tiết tại [now]; [scheduleDate] là ngày tiết BẮT ĐẦU. Case B1–B7.
 * Hợp đồng với Repository (BUG-3): với tiết thường, `period.day` phải khớp
 * `scheduleDate.dayOfWeek` — Repository lọc theo thứ trước khi gọi. Riêng tiết
 * qua nửa đêm cho phép truyền ngày hôm sau để tính phần đuôi (case B6).
 */
fun periodStatus(period: Period, scheduleDate: LocalDate, now: LocalDateTime): PeriodStatus {
    if (!isOvernight(period) && period.day != scheduleDate.dayOfWeek) {
        throw IllegalArgumentException("period.day ${period.day} != scheduleDate ${scheduleDate.dayOfWeek}: Repository phải lọc theo thứ")
    }
    val start = LocalDateTime.of(scheduleDate, period.start)
    // Tiết qua nửa đêm: end rơi vào ngày hôm sau (case B6).
    val end = LocalDateTime.of(scheduleDate, period.end).let { if (!it.isAfter(start)) it.plusDays(1) else it }
    return when {
        now.isBefore(start) -> PeriodStatus.UPCOMING
        now.isBefore(end) -> PeriodStatus.ONGOING
        else -> PeriodStatus.DONE
    }
}

/** Tách tiết thành các đoạn (thứ, phútBắtĐầu, phútKếtThúc) trong ngày; tiết qua nửa đêm tách làm 2 đoạn. */
private fun segments(p: Period): List<Triple<DayOfWeek, Int, Int>> {
    val s = p.start.toSecondOfDay() / 60
    val e = p.end.toSecondOfDay() / 60
    return if (e > s) listOf(Triple(p.day, s, e))
    else listOf(Triple(p.day, s, 1440), Triple(p.day.plus(1), 0, e))
}

/**
 * Chặn tiết chồng lấn trước khi lưu. Trả về true nếu hợp lệ.
 * So từng đoạn nên bắt được cả chồng lấn qua nửa đêm giữa hai thứ kề nhau (BUG-1).
 */
fun validateNoOverlap(existing: List<Period>, candidate: Period): Boolean {
    if (!isValidPeriod(candidate)) return false
    val cand = segments(candidate)
    return existing.none { p ->
        if (!isValidPeriod(p)) return@none false
        val segs = segments(p)
        cand.any { c -> segs.any { s -> c.first == s.first && c.second < s.third && s.second < c.third } }
    }
}

/** Dịch ngày bằng nút mũi tên: không giới hạn, LocalDate tự xử lý tháng/năm nhuận (case C2–C4). */
fun shiftDate(date: LocalDate, days: Long): LocalDate = date.plusDays(days)
