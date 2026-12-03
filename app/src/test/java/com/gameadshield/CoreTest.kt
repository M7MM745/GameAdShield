package com.gameadshield

import com.gameadshield.dns.BlocklistEngine
import com.gameadshield.dns.Dns
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private fun query(name: String): ByteArray {
        val b = java.io.ByteArrayOutputStream()
        b.write(byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        name.split('.').forEach { b.write(it.length); b.write(it.toByteArray()) }
        b.write(0); b.write(byteArrayOf(0, 1, 0, 1)); return b.toByteArray()
    }
    @Test fun parsesFormats() {
        assertEquals("ads.example.com", BlocklistEngine.parse("0.0.0.0 ads.example.com"))
        assertEquals("tracker.net", BlocklistEngine.parse("||tracker.net^\$third-party"))
        assertNull(BlocklistEngine.parse("# comment")); assertNull(BlocklistEngine.parse("@@||ok.com^"))
    }
    @Test fun suffixAndAllowlist() {
        val e = BlocklistEngine(); e.setLists(setOf("ads.com")); e.setCustom(emptySet(), setOf("good.ads.com"))
        assertTrue(e.isBlocked("x.ads.com.")); assertFalse(e.isBlocked("good.ads.com")); assertFalse(e.isBlocked("example.com"))
    }
    @Test fun dnsRoundTrip() {
        val q = query("Ads.Example.com"); assertEquals("ads.example.com", Dns.qname(q))
        val r = Dns.nxdomain(q); assertEquals(0x83, r[3].toInt() and 0xFF); assertEquals(0x12, r[0].toInt())
    }
}
