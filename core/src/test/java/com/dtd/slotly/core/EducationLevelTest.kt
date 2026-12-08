package com.dtd.slotly.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EducationLevelTest {
    @Test
    fun counts_match_curriculum() {
        assertEquals(15, EducationLevel.CAP_1.subjects.size)
        assertEquals(17, EducationLevel.CAP_2.subjects.size)
        assertEquals(18, EducationLevel.CAP_3.subjects.size)
    }

    @Test
    fun fromNumber_falls_back_on_bad_value() {
        assertEquals(EducationLevel.CAP_2, EducationLevel.fromNumber(2))
        assertEquals(EducationLevel.CAP_3, EducationLevel.fromNumber(99))
        assertEquals(EducationLevel.CAP_3, EducationLevel.fromNumber(0))
    }

    @Test
    fun no_duplicate_subjects_within_level() {
        EducationLevel.entries.forEach { lvl ->
            assertEquals(lvl.name, lvl.subjects.toSet().size.toLong(), lvl.subjects.size.toLong())
            assertTrue(lvl.name, lvl.subjects.all { it.isNotBlank() })
        }
    }
}
