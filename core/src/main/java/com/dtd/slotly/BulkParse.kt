package com.dtd.slotly.core

import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Parser nhập lịch hàng loạt — thuần Kotlin để unit test được.
 *
 * Định dạng: mỗi dòng là một thứ, mỗi mục một môn:
 *   T2: Toán 7:00-7:45; Văn 08:00-08:45
 *   T3: Anh 7:00-8:30
 * Ngày: T2..T8, CN (không phân biệt hoa/thường).
 * Thời lượng tự do (không ép 45 phút), chặn tiết 0 phút/gõ ngược và tiết dài quá 8 giờ.
 *
 * Chế độ tự chia giờ: mục chỉ toàn chữ (không có số) là tên môn không giờ,
 * ví dụ "T2: Toán, Văn, Anh" — bắt đầu từ [firstPeriodMinute], mỗi tiết 45 phút + nghỉ 10 phút.
 * Mục có giờ tự do vẫn giữ nguyên giờ của nó.
 */

const val AUTO_PERIOD_MINUTES: Int = 45 // tiết tự chia giờ
const val AUTO_BREAK_MINUTES: Int = 5   // nghỉ giữa 2 tiết tự chia (mặc định, +N để đổi)

const val MAX_PERIOD_MINUTES: Int = 8 * 60 // P2: chặn tiết "12:00-11:00" thành 23 giờ

data class BulkParseResult(
    val periods: List<Period>,
    val errors: List<String>,
) {
    val isClean: Boolean get() = errors.isEmpty()
}

fun parseDay(token: String): DayOfWeek? = when (token.trim().uppercase()) {
    "T2" -> DayOfWeek.MONDAY
    "T3" -> DayOfWeek.TUESDAY
    "T4" -> DayOfWeek.WEDNESDAY
    "T5" -> DayOfWeek.THURSDAY
    "T6" -> DayOfWeek.FRIDAY
    "T7" -> DayOfWeek.SATURDAY
    "T8" -> DayOfWeek.SUNDAY
    "CN" -> DayOfWeek.SUNDAY
    else -> null
}

fun parseBulk(text: String, firstPeriodMinute: Int = 420): BulkParseResult {
    val periods = mutableListOf<Period>()
    val errors = mutableListOf<String>()

    text.lines().forEachIndexed { idx, rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty()) return@forEachIndexed
        val lineNo = idx + 1
        val sep = line.indexOf(':')
        if (sep <= 0) {
            errors.add("Dòng $lineNo: thiếu 'Thứ:' ở đầu (vd: T2: Toán 7:00-745 hoặc T2: Toán; Văn)")
            return@forEachIndexed
        }
        val dayToken = line.substring(0, sep)
        // Prefix chứa khoảng trắng là dấu hai chấm trong giờ (vd "Toán 7:00-7:45") — không phải ngày.
        if (dayToken.any { it.isWhitespace() }) {
            errors.add("Dòng $lineNo: thiếu 'Thứ:' ở đầu (vd: T2: Toán; Văn)")
            return@forEachIndexed
        }
        val day = parseDay(dayToken)
            ?: run { errors.add("Dòng $lineNo: '$dayToken' không phải thứ (T2..T8, CN)"); return@forEachIndexed }

        // Con trỏ thời gian cho các tiết tự chia giờ; mục có giờ cũng đẩy con trỏ để tránh đè.
        var autoCursor = firstPeriodMinute
        // Chỉ ';' là bộ chia tiết — ',' giữ nguyên trong tên môn (vd "Hoạt động trải nghiệm, hướng nghiệp").
        line.substring(sep + 1).split(';').forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@forEach
            // '*' đầu mục = Học thêm (đánh dấu riêng, hiển thị riêng trên widget).
            val isExtra = trimmed.startsWith("*")
            var body = if (isExtra) trimmed.drop(1).trim() else trimmed
            // '+N' cuối mục = nghỉ N phút sau tiết đó (vd "Toán +5, Văn +15, Anh"); mặc định 5.
            var breakMin = AUTO_BREAK_MINUTES
            Regex("^(.+?)\\s*\\+(\\d{1,3})$").find(body)?.let { bm ->
                breakMin = bm.groupValues[2].toInt().coerceAtMost(120)
                body = bm.groupValues[1].trim()
            }

            val m = Regex("^(.+?)\\s+(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})$").find(body)
            val (start, end, subject) = if (m != null) {
                val g = m.groupValues
                val t = timeOrNull(g[2], g[3], g[4], g[5])
                    ?: run { errors.add("Dòng $lineNo: giờ không hợp lệ trong '$trimmed'"); return@forEach }
                Triple(t.first, t.second, g[1].trim())
            } else if (!body.any { it.isDigit() }) {
                // Tự chia giờ: 45 phút + nghỉ tùy chọn sau tiết (mặc định 5 phút).
                if (autoCursor >= 1440) {
                    errors.add("Dòng $lineNo: hết giờ trong ngày (sau 23:59) trước '$body'")
                    return@forEach
                }
                val s = LocalTime.of(autoCursor / 60, autoCursor % 60)
                val e = LocalTime.of((autoCursor + AUTO_PERIOD_MINUTES) / 60 % 24, (autoCursor + AUTO_PERIOD_MINUTES) % 60)
                autoCursor += AUTO_PERIOD_MINUTES + breakMin
                Triple(s, e, body)
            } else {
                errors.add("Dòng $lineNo: '$trimmed' sai mẫu (Môn HH:MM-HH:MM hoặc chỉ tên môn)")
                return@forEach
            }

            val p = Period(day, start, end, subject, extra = isExtra)
            if (!isValidPeriod(p)) {
                errors.add("Dòng $lineNo: '$trimmed' — giờ kết thúc phải sau giờ bắt đầu (P3)")
                return@forEach
            }
            val durationMin = (minutesOfDay(end) - minutesOfDay(start) + 1440) % 1440 // tiết qua nửa đêm cộng thêm 1440
            if (durationMin > MAX_PERIOD_MINUTES) {
                errors.add("Dòng $lineNo: '$trimmed' — tiết dài quá 8 giờ (P2)")
                return@forEach
            }
            if (!validateNoOverlap(periods, p)) {
                errors.add("Dòng $lineNo: '$trimmed' — trùng giờ với tiết đã nhập")
                return@forEach
            }
            autoCursor = maxOf(autoCursor, minutesOfDay(end) + breakMin)
            periods.add(p)
        }
    }
    return BulkParseResult(periods, errors)
}

private fun timeOrNull(sh: String, sm: String, eh: String, em: String): Pair<LocalTime, LocalTime>? {
    val (h1, m1, h2, m2) = listOf(sh.toInt(), sm.toInt(), eh.toInt(), em.toInt())
    if (h1 !in 0..23 || h2 !in 0..23 || m1 !in 0..59 || m2 !in 0..59) return null
    return LocalTime.of(h1, m1) to LocalTime.of(h2, m2)
}
