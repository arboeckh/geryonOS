package io.github.arboeckh.geryon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlacesTest {
    @Test fun nothingInstalledMeansTheSite() = assertNull(Places.Bible.chosen { false })

    @Test fun theBestInstalledAppWins() {
        val phone = setOf("com.sirma.mobile.bible.android", "com.logos.androidverbum")
        assertEquals("com.logos.androidverbum", Places.Bible.chosen { it in phone })
    }

    @Test fun magisteriumOpensTheFathersWhenCatenaIsMissing() =
        assertEquals("com.magisterium.app", Places.ChurchFathers.chosen { it == "com.magisterium.app" })

    @Test fun everyPlaceHasASecureSite() = Places.All.forEach { assert(it.site.startsWith("https://")) { it.name } }
}
