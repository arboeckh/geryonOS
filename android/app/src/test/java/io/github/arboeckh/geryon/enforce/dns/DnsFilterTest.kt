package io.github.arboeckh.geryon.enforce.dns

import io.github.arboeckh.geryon.block.Actions
import io.github.arboeckh.geryon.block.BlockConfig
import io.github.arboeckh.geryon.block.BlockState
import io.github.arboeckh.geryon.block.Catalog
import io.github.arboeckh.geryon.block.CatalogIndex
import io.github.arboeckh.geryon.block.Category
import io.github.arboeckh.geryon.block.Effect
import io.github.arboeckh.geryon.block.Policy
import io.github.arboeckh.geryon.block.Profile
import io.github.arboeckh.geryon.block.Rule
import io.github.arboeckh.geryon.block.Selector
import io.github.arboeckh.geryon.block.Target
import io.github.arboeckh.geryon.enforce.dns.DnsTestUtil.query
import io.github.arboeckh.geryon.lists.DomainSet
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer

class DnsFilterTest {

    private val catalog = Catalog(
        targets = listOf(
            Target("youtube", "YouTube", domains = setOf("youtube.com", "googlevideo.com")),
            Target("wiki", "Wikipedia", domains = setOf("wikipedia.org")),
        ),
        categories = listOf(
            Category("video", "Video", targets = setOf("youtube")),
            Category("reference", "Reference", targets = setOf("wiki")),
            Category("gambling", "Gambling", domains = setOf("bet365.com"), hard = true),
        ),
    )
    private val index = CatalogIndex(catalog, mapOf("gambling" to DomainSet.of("casino.example", "slots.test")))
    private val config = BlockConfig(
        baseProfileId = "base",
        profiles = listOf(Profile("base", "Base", listOf(Rule(Effect.Block, Selector.OfCategory("video"))))),
    )
    private val now = 1_000_000L

    private fun policy(state: BlockState = BlockState()) = Policy(index, config, state)

    private fun answerTtl(r: ByteArray) = ByteBuffer.wrap(r, r.size - 4 - 2 - 4, 4).int

    @Test fun `profile-blocked domain gets 0_0_0_0 with a short TTL`() {
        val v = DnsFilter.handle(query("www.youtube.com", DnsMessage.TYPE_A), policy(), now) as DnsVerdict.Reply
        assertArrayEquals(ByteArray(4), v.message.copyOfRange(v.message.size - 4, v.message.size))
        assertEquals(DnsFilter.BLOCK_TTL, answerTtl(v.message))
    }

    @Test fun `the phone's own Private DNS server is never blocked, even when a hard list names it`() {
        val host = "abc123.casino.example"
        val v = DnsFilter.handle(query(host, DnsMessage.TYPE_A), policy(), now, systemHost = host)
        assertTrue(v is DnsVerdict.Forward)
        assertNull((v as DnsVerdict.Forward).maxTtl)
        assertTrue(DnsFilter.handle(query("x.$host", DnsMessage.TYPE_A), policy(), now, systemHost = "$host.") is DnsVerdict.Forward)
        // Its parent domain and siblings stay blocked.
        assertTrue(DnsFilter.handle(query("casino.example", DnsMessage.TYPE_A), policy(), now, systemHost = host) is DnsVerdict.Reply)
        assertTrue(DnsFilter.handle(query("other.casino.example", DnsMessage.TYPE_A), policy(), now, systemHost = host) is DnsVerdict.Reply)
    }

    @Test fun `hard-blocked domain from an external list gets a long TTL`() {
        val v = DnsFilter.handle(query("www.casino.example", DnsMessage.TYPE_A), policy(), now) as DnsVerdict.Reply
        assertEquals(DnsFilter.HARD_BLOCK_TTL, answerTtl(v.message))
        assertTrue(DnsFilter.handle(query("slots.test", DnsMessage.TYPE_A), policy(), now) is DnsVerdict.Reply)
        assertTrue(DnsFilter.handle(query("bet365.com", DnsMessage.TYPE_A), policy(), now) is DnsVerdict.Reply)
    }

    @Test fun `unrelated domains are forwarded with upstream TTLs`() {
        val v = DnsFilter.handle(query("example.org", DnsMessage.TYPE_A), policy(), now) as DnsVerdict.Forward
        assertNull(v.maxTtl)
        assertEquals("example.org", v.query.name)
    }

    @Test fun `allowed catalogue domains are forwarded with capped TTLs`() {
        val v = DnsFilter.handle(query("en.wikipedia.org", DnsMessage.TYPE_A), policy(), now) as DnsVerdict.Forward
        assertEquals(DnsFilter.POLICY_TTL, v.maxTtl)
    }

    @Test fun `granted domains are forwarded with TTLs that end with the grant`() {
        val state = Actions.grant(BlockState(), index, "youtube", 1, now).getOrThrow()
        val early = DnsFilter.handle(query("youtube.com", DnsMessage.TYPE_A), policy(state), now) as DnsVerdict.Forward
        assertEquals(DnsFilter.POLICY_TTL, early.maxTtl)
        val late = DnsFilter.handle(query("youtube.com", DnsMessage.TYPE_A), policy(state), now + 57_000) as DnsVerdict.Forward
        assertEquals(3, late.maxTtl)
        // Once it runs out, the next query is blocked again.
        assertTrue(DnsFilter.handle(query("youtube.com", DnsMessage.TYPE_A), policy(state), now + 60_000) is DnsVerdict.Reply)
    }

    @Test fun `paused base forwards with a capped TTL`() {
        val v = DnsFilter.handle(query("youtube.com", DnsMessage.TYPE_A), policy(BlockState(basePaused = true)), now) as DnsVerdict.Forward
        assertEquals(DnsFilter.POLICY_TTL, v.maxTtl)
    }

    @Test fun `unreadable queries get FORMERR, responses are dropped`() {
        val junk = byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01)
        val v = DnsFilter.handle(junk, policy(), now) as DnsVerdict.Reply
        assertEquals(DnsMessage.RCODE_FORMERR, v.message[3].toInt() and 0xf)
        val response = query("example.com", 1).also { it[2] = 0x81.toByte() }
        assertSame(DnsVerdict.Drop, DnsFilter.handle(response, policy(), now))
    }

    @Test fun `Brave Search address lookups are rewritten to its SafeSearch host`() {
        for (type in listOf(DnsMessage.TYPE_A, DnsMessage.TYPE_AAAA)) {
            val v = DnsFilter.handle(query("Search.Brave.com", type), policy(), now) as DnsVerdict.Rewrite
            assertEquals("forcesafe.search.brave.com", v.target)
            assertEquals(type, v.query.type)
        }
        // Other record types (HTTPS) get an empty answer, so no real address leaks through.
        val https = DnsFilter.handle(query("search.brave.com", 65), policy(), now) as DnsVerdict.Reply
        assertEquals(DnsMessage.RCODE_NOERROR, https.message[3].toInt() and 0xf)
        assertEquals(0, ByteBuffer.wrap(https.message, 6, 2).short.toInt())
        // Only the exact name.
        assertTrue(DnsFilter.handle(query("imgs.search.brave.com", DnsMessage.TYPE_A), policy(), now) is DnsVerdict.Forward)
        assertTrue(DnsFilter.handle(query("brave.com", DnsMessage.TYPE_A), policy(), now) is DnsVerdict.Forward)
    }

    @Test fun `rewrite reply answers the original name with the target's addresses`() {
        val q = DnsMessage.parseQuery(query("search.brave.com", DnsMessage.TYPE_A, id = 0x4242))!!
        val upstreamQuery = DnsMessage.query(q.id, "forcesafe.search.brave.com", q.type)
        assertEquals("forcesafe.search.brave.com", DnsMessage.parseQuery(upstreamQuery)!!.name)

        val reply = DnsFilter.rewriteReply(q, upstreamAnswer(upstreamQuery, rcode = 0, ttl = 3600))
        val parsed = DnsMessage.answerAddresses(reply, DnsMessage.TYPE_A)!!
        assertEquals(0x4242, ByteBuffer.wrap(reply, 0, 2).short.toInt() and 0xffff)
        assertEquals("search.brave.com", DnsMessage.parseQuery(reply.copyOf().also { it[2] = 0x01; it[3] = 0; it[7] = 0 })?.name)
        assertEquals(listOf(listOf(3, 33, 205, 124), listOf(15, 197, 160, 66)), parsed.map { a -> a.bytes.map { it.toInt() and 0xff } })
        assertTrue(parsed.all { it.ttl == DnsFilter.SAFE_SEARCH_TTL })
    }

    @Test fun `rewrite fails closed when the target can't be looked up`() {
        val q = DnsMessage.parseQuery(query("search.brave.com", DnsMessage.TYPE_A))!!
        assertEquals(DnsMessage.RCODE_SERVFAIL, DnsFilter.rewriteReply(q, null)[3].toInt() and 0xf)
        val nx = upstreamAnswer(DnsMessage.query(q.id, "forcesafe.search.brave.com", q.type), rcode = DnsMessage.RCODE_NXDOMAIN, ttl = 60)
        assertEquals(DnsMessage.RCODE_SERVFAIL, DnsFilter.rewriteReply(q, nx)[3].toInt() and 0xf)
    }

    /** [upstreamQuery] answered with a CNAME hop and two A records, as a resolver might. */
    private fun upstreamAnswer(upstreamQuery: ByteArray, rcode: Int, ttl: Int): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).apply {
            write(upstreamQuery, 0, 2)
            writeShort(0x8180 or rcode)
            writeShort(1); writeShort(if (rcode == 0) 3 else 0); writeShort(0); writeShort(0)
            write(upstreamQuery, 12, upstreamQuery.size - 12)
            if (rcode == 0) {
                writeShort(0xc00c); writeShort(5); writeShort(1); writeInt(ttl)
                writeShort(5); writeByte(3); write("edg".toByteArray()); writeByte(0)
                for (ip in listOf(byteArrayOf(3, 33, 205.toByte(), 124), byteArrayOf(15, 197.toByte(), 160.toByte(), 66))) {
                    writeShort(0xc00c); writeShort(DnsMessage.TYPE_A); writeShort(1); writeInt(ttl)
                    writeShort(4); write(ip)
                }
            }
        }
        return bytes.toByteArray()
    }
}
