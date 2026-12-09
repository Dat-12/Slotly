package com.dtd.slotly.app.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetPagingTest {

    @Test
    fun emptyListHasNoPages() {
        assertEquals(emptyList<IntRange>(), pageRanges(emptyList(), 100))
    }

    @Test
    fun everythingFitsInOnePage() {
        assertEquals(listOf(0 until 3), pageRanges(listOf(30, 30, 30), 100))
    }

    @Test
    fun exactFitDoesNotCreateExtraPage() {
        assertEquals(listOf(0 until 2), pageRanges(listOf(50, 50), 100))
    }

    @Test
    fun splitsWhenOverflowing() {
        assertEquals(
            listOf(0 until 2, 2 until 4, 4 until 5),
            pageRanges(listOf(40, 40, 40, 40, 40), 90),
        )
    }

    @Test
    fun rowTallerThanPageStillGetsOwnPage() {
        assertEquals(listOf(0 until 1, 1 until 2), pageRanges(listOf(500, 10), 100))
    }

    @Test
    fun nonPositiveAvailableStillMakesOneItemPages() {
        assertEquals(listOf(0 until 1, 1 until 2), pageRanges(listOf(10, 10), 0))
    }
}
