package com.dtd.slotly.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Test biên bổ sung cho BulkParse — phần Worker4 chưa phủ. */
class BulkParseEdgeTest {

    @Test fun overnightUnder8h_accepted() {
        val r = parseBulk("T2: Học thêm 23:00-00:30")
        assertTrue(r.errors.toString(), r.isClean)
    }

    @Test fun overnight9h_rejected() {
        // 23:00-08:00 = 9 giờ, phải bị MAX_PERIOD_MINUTES chặn.
        val r = parseBulk("T2: Học thêm 23:00-08:00")
        assertFalse("Tiết qua nửa đêm 9 giờ phải bị chặn", r.isClean)
    }

    @Test fun overnight23h_rejected() {
        // 23:00-22:00 = 23 giờ, hiện lọt vì hiệu phút âm.
        val r = parseBulk("T2: Học thêm 23:00-22:00")
        assertFalse("Tiết qua nửa đêm 23 giờ phải bị chặn", r.isClean)
    }
}
