package com.example.data

/** Curated text glyphs for the KLCK-style Icon layer; glyphs serialize through textContent. */
data class IconGlyph(val label: String, val glyph: String)

object IconGlyphCatalog {
    val entries = listOf(
        IconGlyph("Star", "★"),
        IconGlyph("Heart", "♥"),
        IconGlyph("Home", "⌂"),
        IconGlyph("Location", "⌖"),
        IconGlyph("Bell", "♧"),
        IconGlyph("Music", "♫"),
        IconGlyph("Sun", "☀"),
        IconGlyph("Moon", "☾"),
        IconGlyph("Cloud", "☁"),
        IconGlyph("Check", "✓"),
        IconGlyph("Close", "✕"),
        IconGlyph("Plus", "+"),
        IconGlyph("Minus", "−"),
        IconGlyph("Info", "ⓘ"),
        IconGlyph("Warning", "⚠"),
        IconGlyph("Phone", "☎"),
        IconGlyph("Mail", "✉"),
        IconGlyph("Lock", "▣"),
        IconGlyph("Key", "⚿"),
        IconGlyph("Play", "▶"),
        IconGlyph("Pause", "Ⅱ"),
        IconGlyph("Next", "»"),
        IconGlyph("Previous", "«"),
        IconGlyph("Battery", "▰"),
        IconGlyph("Clock", "◷"),
        IconGlyph("Wi-Fi", "⌁"),
        IconGlyph("Bluetooth", "ᛒ"),
        IconGlyph("Camera", "▧"),
        IconGlyph("Image", "▨"),
        IconGlyph("Settings", "⚙"),
        IconGlyph("Search", "⌕")
    )

    fun resolve(glyph: String): IconGlyph? = entries.firstOrNull { it.glyph == glyph }
}
