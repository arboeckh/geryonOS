package io.github.arboeckh.geryon.lists

import io.github.arboeckh.geryon.block.Catalog
import io.github.arboeckh.geryon.block.GeryonJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BlocklistSourcesTest {

    @Test fun `source ids are unique and every category exists in the catalogue`() {
        val ids = BlocklistSync.SOURCES.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        val catalog = GeryonJson.decodeFromString(Catalog.serializer(), File("src/main/assets/catalog.json").readText())
        val categories = catalog.categories.map { it.id }.toSet()
        for (s in BlocklistSync.SOURCES) assertTrue(s.categoryId, s.categoryId in categories)
    }

    @Test fun `lists of one category are searched together without merging`() {
        val hagezi = DomainSet.of("a.example")
        val oisd = DomainSet.of("b.example")
        val gambling = DomainSet.of("bet.example")
        val byCategory = BlocklistSync.byCategory(mapOf("adult" to hagezi, "adult-oisd" to oisd, "gambling" to gambling))

        assertSame(gambling, byCategory["gambling"])
        val adult = byCategory.getValue("adult")
        assertTrue("a.example" in adult)
        assertTrue("b.example" in adult)
        assertFalse("bet.example" in adult)
        assertEquals(setOf("a.example", "b.example"), adult.toSet())
    }

    @Test fun `a category with no list loaded is left out`() {
        assertEquals(setOf("adult"), BlocklistSync.byCategory(mapOf("adult-oisd" to DomainSet.of("b.example"))).keys)
    }
}
