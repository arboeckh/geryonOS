package io.github.arboeckh.geryon.enforce.dns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class DnsConfigTest {

    @Test fun `public resolvers are unique IP literals and never the upstream`() {
        val all = DnsConfig.PUBLIC_RESOLVERS
        assertEquals(all.size, all.toSet().size)
        // Literals only: InetAddress would otherwise do a lookup.
        for (ip in all) assertTrue(ip, ip.all { it.isDigit() || it in "abcdef.:" })
        val routed = all.map { InetAddress.getByName(it) }.toSet()
        for (u in DnsConfig.UPSTREAM) assertTrue("$u is routed into the tunnel", InetAddress.getByName(u) !in routed)
    }
}
