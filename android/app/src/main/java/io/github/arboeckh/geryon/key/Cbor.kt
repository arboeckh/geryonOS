package io.github.arboeckh.geryon.key

import java.io.ByteArrayOutputStream

/**
 * The little of CBOR that FIDO2 needs: integers, byte and text strings, arrays, maps, booleans and
 * null. Integers decode as [Long]. Maps are written in CTAP2's canonical order (shorter encoded key
 * first, then byte by byte), which security keys insist on.
 */
internal object Cbor {
    fun encode(value: Any?): ByteArray = ByteArrayOutputStream().also { write(it, value) }.toByteArray()

    /** Decodes the first item in [bytes] (anything after it, such as authenticator data extensions, is left). */
    fun decode(bytes: ByteArray, offset: Int = 0): Any? = Reader(bytes, offset).read()

    /** Decodes the first item at [offset] and says where it ended. */
    fun decodeWithEnd(bytes: ByteArray, offset: Int): Pair<Any?, Int> = Reader(bytes, offset).let { it.read() to it.at }

    private fun write(out: ByteArrayOutputStream, value: Any?) {
        when (value) {
            null -> out.write(0xF6)
            true -> out.write(0xF5)
            false -> out.write(0xF4)
            is Int -> writeInt(out, value.toLong())
            is Long -> writeInt(out, value)
            is ByteArray -> {
                head(out, 2, value.size.toLong())
                out.write(value)
            }
            is String -> {
                val utf8 = value.encodeToByteArray()
                head(out, 3, utf8.size.toLong())
                out.write(utf8)
            }
            is List<*> -> {
                head(out, 4, value.size.toLong())
                value.forEach { write(out, it) }
            }
            is Map<*, *> -> {
                head(out, 5, value.size.toLong())
                value.entries
                    .map { encode(it.key) to it.value }
                    .sortedWith { a, b -> compareCanonical(a.first, b.first) }
                    .forEach { (key, v) ->
                        out.write(key)
                        write(out, v)
                    }
            }
            else -> throw IllegalArgumentException("Can't write ${value::class.simpleName} as CBOR")
        }
    }

    private fun compareCanonical(a: ByteArray, b: ByteArray): Int {
        if (a.size != b.size) return a.size - b.size
        for (i in a.indices) {
            val d = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
            if (d != 0) return d
        }
        return 0
    }

    private fun writeInt(out: ByteArrayOutputStream, n: Long) =
        if (n >= 0) head(out, 0, n) else head(out, 1, -1 - n)

    private fun head(out: ByteArrayOutputStream, major: Int, n: Long) {
        val m = major shl 5
        when {
            n < 24 -> out.write(m or n.toInt())
            n < 0x100 -> { out.write(m or 24); out.write(n.toInt()) }
            n < 0x10000 -> { out.write(m or 25); repeat(2) { out.write((n shr (8 * (1 - it))).toInt() and 0xFF) } }
            n < 0x100000000 -> { out.write(m or 26); repeat(4) { out.write((n shr (8 * (3 - it))).toInt() and 0xFF) } }
            else -> { out.write(m or 27); repeat(8) { out.write((n shr (8 * (7 - it))).toInt() and 0xFF) } }
        }
    }

    private class Reader(val bytes: ByteArray, var at: Int) {
        private fun byte(): Int {
            check(at < bytes.size) { "CBOR cut short" }
            return bytes[at++].toInt() and 0xFF
        }

        private fun length(info: Int): Long = when {
            info < 24 -> info.toLong()
            info == 24 -> byte().toLong()
            info == 25 -> (byte().toLong() shl 8) or byte().toLong()
            info == 26 -> (0 until 4).fold(0L) { n, _ -> (n shl 8) or byte().toLong() }
            info == 27 -> (0 until 8).fold(0L) { n, _ -> (n shl 8) or byte().toLong() }
            else -> error("Unsupported CBOR length $info")
        }

        private fun take(n: Long): ByteArray {
            check(n >= 0 && at + n <= bytes.size) { "CBOR cut short" }
            return bytes.copyOfRange(at, (at + n).toInt()).also { at += n.toInt() }
        }

        fun read(): Any? {
            val first = byte()
            val info = first and 0x1F
            return when (first shr 5) {
                0 -> length(info)
                1 -> -1 - length(info)
                2 -> take(length(info))
                3 -> take(length(info)).decodeToString()
                4 -> List(length(info).toInt()) { read() }
                5 -> {
                    val n = length(info).toInt()
                    LinkedHashMap<Any?, Any?>(n).also { map -> repeat(n) { map[read()] = read() } }
                }
                6 -> { length(info); read() } // a tag: keep what it tags
                else -> when (first) {
                    0xF4 -> false
                    0xF5 -> true
                    0xF6, 0xF7 -> null
                    else -> error("Unsupported CBOR item 0x%02X".format(first))
                }
            }
        }
    }
}
