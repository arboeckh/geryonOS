package io.github.arboeckh.geryon.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ToneTest {
    @Test fun blackGoesToTheShadow() = assertEquals(0xFF4A3412.toInt(), tone(0xFF000000.toInt()))

    @Test fun whiteGoesToThePage() = assertEquals(0xFFFCF5E4.toInt(), tone(0xFFFFFFFF.toInt()))

    @Test fun transparencyIsKept() {
        assertEquals(0, tone(0x00FF0000))
        assertEquals(0x80, tone(0x80FFFFFF.toInt()) ushr 24)
    }

    @Test fun aBrightColourLandsBetweenGoldAndPage() {
        val toned = tone(0xFF25D366.toInt()) // a messenger's green
        val red = (toned shr 16) and 0xFF
        assert(red in 0xB8..0xFC) { "red ${red.toString(16)}" }
    }
}
