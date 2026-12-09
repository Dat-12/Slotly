package com.dtd.slotly.app.widget

/**
 * Chia các dòng theo chiều cao ước lượng vào từng trang, sao cho mỗi trang không vượt
 * quá [availablePx]. Mỗi trang luôn có ít nhất 1 dòng (dòng cao hơn chỗ trống vẫn phải
 * hiện, phần dư bị widget cắt bớt).
 */
internal fun pageRanges(heights: List<Int>, availablePx: Int): List<IntRange> {
    if (heights.isEmpty()) return emptyList()
    val avail = availablePx.coerceAtLeast(1)
    val pages = mutableListOf<IntRange>()
    var start = 0
    while (start < heights.size) {
        var end = start
        var used = 0
        while (end < heights.size) {
            val h = heights[end]
            if (end > start && used + h > avail) break
            used += h
            end++
        }
        pages += start until end
        start = end
    }
    return pages
}
