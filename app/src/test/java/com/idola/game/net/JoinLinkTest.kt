package com.idola.game.net

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JoinLinkTest {
    @Test
    fun roundTrip() {
        val link = JoinLink("192.168.43.1", 8765, "K7QM2", true)
        assertEquals(link, JoinLink.parse(link.encode()))
    }

    @Test
    fun rejectsMalformedLinks() {
        assertNull(JoinLink.parse("https://example.com"))
        assertNull(JoinLink.parse("idola://join?ip=999.x&port=8765&code=ABCDE"))
        assertNull(JoinLink.parse("idola://join?ip=192.168.1.2&port=80&code=ABCDE"))
        assertNull(JoinLink.parse("idola://join?ip=192.168.1.2&port=8765&code=A"))
    }
}
