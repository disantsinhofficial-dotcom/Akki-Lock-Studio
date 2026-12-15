package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconGlyphCatalogTest {
    @Test fun catalogContainsUniqueLabelsAndGlyphs() {
        val entries = IconGlyphCatalog.entries
        assertTrue(entries.size >= 25)
        assertEquals(entries.size, entries.map { it.label }.distinct().size)
        assertEquals(entries.size, entries.map { it.glyph }.distinct().size)
    }

    @Test fun everyGlyphCanBeResolvedAndIncludesCommonLockScreenSymbols() {
        IconGlyphCatalog.entries.forEach { entry ->
            assertNotNull(IconGlyphCatalog.resolve(entry.glyph))
        }
        assertNotNull(IconGlyphCatalog.entries.firstOrNull { it.label == "Battery" })
        assertNotNull(IconGlyphCatalog.entries.firstOrNull { it.label == "Lock" })
        assertNotNull(IconGlyphCatalog.entries.firstOrNull { it.label == "Clock" })
    }
}
