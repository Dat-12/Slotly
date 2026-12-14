package com.dtd.slotly.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Test biên cho sự kiện một lần: chỉ hiện đúng ngày, tên rỗng bị bỏ, thứ tự giờ. */
class OneTimeEventTest {

    private val today = LocalDate.of(2026, 12, 14) // thứ Hai

    @Test
    fun boSuKienNgayKhac() {
        val list = listOf(
            OneTimeEvent("Hôm qua", today.minusDays(1)),
            OneTimeEvent("Hôm nay", today),
            OneTimeEvent("Mai", today.plusDays(1)),
        )
        assertEquals(listOf("Hôm nay"), visibleEvents(list, today).map { it.title })
    }

    @Test
    fun boTenRong() {
        val list = listOf(OneTimeEvent("", today), OneTimeEvent("  ", today), OneTimeEvent("Trực lớp", today))
        assertEquals(listOf("Trực lớp"), visibleEvents(list, today).map { it.title })
    }

    @Test
    fun khongGioXepTruocRoiTheoGio() {
        val list = listOf(
            OneTimeEvent("Chiều", today, LocalTime.of(14, 0)),
            OneTimeEvent("Cả ngày", today, null),
            OneTimeEvent("Sáng", today, LocalTime.of(7, 30)),
        )
        assertEquals(listOf("Cả ngày", "Sáng", "Chiều"), visibleEvents(list, today).map { it.title })
    }

    @Test
    fun danhSachRongTraVeRong() {
        assertTrue(visibleEvents(emptyList(), today).isEmpty())
    }

    @Test
    fun giuNguyenThuTuKhiCungGio() {
        val list = listOf(
            OneTimeEvent("A", today, LocalTime.of(8, 0)),
            OneTimeEvent("B", today, LocalTime.of(8, 0)),
        )
        assertEquals(listOf("A", "B"), visibleEvents(list, today).map { it.title })
    }
}
