package com.dtd.slotly

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {

    @Test fun newerMajor() = assertTrue(isNewerVersion("v2.0.0", "1.9.9"))

    @Test fun newerMinor() = assertTrue(isNewerVersion("v1.3.0", "1.2.9"))

    @Test fun newerPatch() = assertTrue(isNewerVersion("v1.2.4", "1.2.3"))

    @Test fun sameVersion_notNewer() = assertFalse(isNewerVersion("v1.2.3", "1.2.3"))

    @Test fun olderVersion_notNewer() = assertFalse(isNewerVersion("v1.2.2", "1.2.3"))

    @Test fun missingPartsTreatedAsZero() = assertFalse(isNewerVersion("v1.2", "1.2.0"))

    @Test fun tagWithoutPrefix() = assertTrue(isNewerVersion("1.1.0", "1.0.9"))

    @Test fun suffixIgnored() = assertTrue(isNewerVersion("v1.2.0-beta", "1.1.5"))

    @Test fun numericNotLexicographic() = assertTrue(isNewerVersion("v1.10.0", "1.9.0"))
}
