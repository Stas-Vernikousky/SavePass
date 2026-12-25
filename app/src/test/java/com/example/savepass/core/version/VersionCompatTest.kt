package com.example.savepass.core.version

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version parsing / comparison for the in-app updater. */
class VersionCompatTest {

    @Test
    fun `parse handles v-prefix and missing segments`() {
        assertEquals(listOf(1, 2, 0), VersionCompat.parse("v1.2.0"))
        assertEquals(listOf(1, 2), VersionCompat.parse("1.2"))
        assertEquals(listOf(1, 2, 3), VersionCompat.parse("1.2.3-beta"))
        assertEquals(listOf(0), VersionCompat.parse(""))
        assertEquals(listOf(0), VersionCompat.parse("abc"))
    }

    @Test
    fun `newer remote versions are detected`() {
        assertTrue(VersionCompat.isNewer("v1.2.0", "1.1.0"))
        assertTrue(VersionCompat.isNewer("v1.0.1", "1.0"))
        assertTrue(VersionCompat.isNewer("v2.0.0", "1.9.9"))
        assertTrue(VersionCompat.isNewer("v1.2.0", "1.0"))
    }

    @Test
    fun `same or older remote versions are rejected`() {
        assertFalse(VersionCompat.isNewer("v1.1.0", "1.1.0"))
        assertFalse(VersionCompat.isNewer("v1.0.9", "1.1.0"))
        assertFalse(VersionCompat.isNewer("v1.1.0", "1.2"))
        assertFalse(VersionCompat.isNewer("", "1.0.0"))
    }
}
