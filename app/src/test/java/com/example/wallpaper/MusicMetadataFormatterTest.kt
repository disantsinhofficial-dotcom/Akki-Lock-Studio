package com.example.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicMetadataFormatterTest {
    @Test fun statusDistinguishesUnavailablePlayingAndPaused() {
        assertEquals("♫  No active media session", MusicMetadataFormatter.statusLabel(false, false))
        assertEquals("♫  Now playing", MusicMetadataFormatter.statusLabel(true, true))
        assertEquals("♫  Playback paused", MusicMetadataFormatter.statusLabel(true, false))
    }

    @Test fun editorLabelsUseSafeFallbacksAndIncludeAlbum() {
        assertEquals("Unknown track", MusicMetadataFormatter.titleLabel(""))
        assertEquals("Artist • Album", MusicMetadataFormatter.subtitleLabel("Artist", "Album"))
        assertEquals("Unknown artist", MusicMetadataFormatter.subtitleLabel("", ""))
    }

    @Test fun wallpaperLabelHandlesMetadataAndMissingFields() {
        assertEquals("Song — Artist", MusicMetadataFormatter.wallpaperLabel("Song", "Artist", true, true))
        assertEquals("Song", MusicMetadataFormatter.wallpaperLabel("Song", "", false, true))
        assertEquals("♫ Playing", MusicMetadataFormatter.wallpaperLabel("", "", true, true))
        assertEquals("♫ No media session", MusicMetadataFormatter.wallpaperLabel("", "", false, false))
    }
}
