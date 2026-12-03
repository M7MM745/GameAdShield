package com.gameadshield.dns

/** Minimal DNS / IPv4-UDP helpers. */
object Dns {
    fun qname(d: ByteArray): String? {
        if (d.size < 17 || (((d[4].toInt() and 255) shl 8) or (d[5].toInt() and 255)) != 1) return null
        var i = 12
        val sb = StringBuilder()
        while (true) {
            if (i >= d.size) return null
            val l = d[i].toInt() and 255
            if (l == 0) break
            if ((l and 0xC0) != 0 || i + 1 + l > d.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..l) sb.append((d[i + k].toInt() and 255).toChar())
            i += l + 1
        }
        return sb.toString().lowercase()
    }

    private fun questionEnd(d: ByteArray): Int {
        var i = 12
        while (d[i].toInt() != 0) i += (d[i].toInt() and 255) + 1
        return i + 1 + 4
    }

    /** NXDOMAIN reply for the query in [d]. */
    fun nxdomain(d: ByteArray): ByteArray {
        val r = d.copyOf(minOf(questionEnd(d), d.size))
        r[2] = 0x81.toByte(); r[3] = 0x83.toByte()   // QR, RD, RA, RCODE=3
        r[4] = 0; r[5] = 1
        for (k in 6..11) r[k] = 0
        return r
    }

    /** Wraps a DNS reply into an IPv4/UDP packet answering the request packet [req]. */
    fun wrap(req: ByteArray, ihl: Int, dns: ByteArray): ByteArray {
        val total = ihl + 8 + dns.size
        val o = ByteArray(total)
        System.arraycopy(req, 0, o, 0, ihl)
        System.arraycopy(req, 16, o, 12, 4); System.arraycopy(req, 12, o, 16, 4)
        o[2] = (total shr 8).toByte(); o[3] = total.toByte()
        o[6] = 0; o[7] = 0; o[8] = 64; o[10] = 0; o[11] = 0
        var sum = 0
        for (i in 0 until ihl step 2) sum += ((o[i].toInt() and 255) shl 8) or (o[i + 1].toInt() and 255)
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        sum = sum.inv() and 0xFFFF
        o[10] = (sum shr 8).toByte(); o[11] = sum.toByte()
        o[ihl] = req[ihl + 2]; o[ihl + 1] = req[ihl + 3]
        o[ihl + 2] = req[ihl]; o[ihl + 3] = req[ihl + 1]
        val ul = 8 + dns.size
        o[ihl + 4] = (ul shr 8).toByte(); o[ihl + 5] = ul.toByte()
        System.arraycopy(dns, 0, o, ihl + 8, dns.size)
        return o
    }
}
