package com.example.savepass.data.icon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Domain guessing for favicon lookups. */
class IconDomainTest {

    @Test
    fun `full url gives the host`() {
        assertEquals("github.com", IconDomain.guessDomain("GitHub", "https://github.com/alex"))
        assertEquals("mail.google.com", IconDomain.guessDomain("Gmail", "http://mail.google.com/u/0"))
    }

    @Test
    fun `url without scheme is completed`() {
        assertEquals("netflix.com", IconDomain.guessDomain("Netflix", "netflix.com"))
        assertEquals("spotify.com", IconDomain.guessDomain("Spotify", "  spotify.com/profile "))
    }

    @Test
    fun `latin titles fall back to name-based guess`() {
        assertEquals("github.com", IconDomain.guessDomain("GitHub", null))
        assertEquals("spotify.com", IconDomain.guessDomain("  Spotify  ", ""))
        assertEquals("yandexmail.com", IconDomain.guessDomain("Yandex Mail", null))
    }

    @Test
    fun `url wins over the title`() {
        assertEquals("apple.com", IconDomain.guessDomain("Google", "apple.com"))
    }

    @Test
    fun `non-latin titles without url give null`() {
        assertNull(IconDomain.guessDomain("Сбербанк", null))
        assertNull(IconDomain.guessDomain("", null))
        assertNull(IconDomain.guessDomain("аб", null))
    }
}
