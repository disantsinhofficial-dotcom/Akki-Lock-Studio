package com.example.wallpaper

/** Shared, deterministic labels for the Music component in the editor and wallpaper. */
internal object MusicMetadataFormatter {
    fun statusLabel(available: Boolean, playing: Boolean): String = when {
        !available -> "♫  No active media session"
        playing -> "♫  Now playing"
        else -> "♫  Playback paused"
    }

    fun titleLabel(title: String): String = title.ifBlank { "Unknown track" }

    fun subtitleLabel(artist: String, album: String): String =
        listOf(artist, album).filter { it.isNotBlank() }.joinToString(" • ")
            .ifBlank { "Unknown artist" }

    fun wallpaperLabel(title: String, artist: String, playing: Boolean, available: Boolean): String =
        when {
            !available -> "♫ No media session"
            title.isNotBlank() && artist.isNotBlank() -> "$title — $artist"
            title.isNotBlank() -> title
            artist.isNotBlank() -> artist
            playing -> "♫ Playing"
            else -> "♫ Paused"
        }
}
