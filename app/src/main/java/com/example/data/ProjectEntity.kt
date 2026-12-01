package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val type: String, // "LOCKSCREEN", "LIVEWALLPAPER", "WIDGET"
    val jsonLayers: String, // JSON serialization of layers & animations
    val updatedAt: Long = System.currentTimeMillis()
)

data class LayerModel(
    val id: String,
    val name: String,
    val type: LayerType,
    val x: Float = 100f,
    val y: Float = 100f,
    val width: Float = 200f,
    val height: Float = 100f,
    val rotation: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val colorHex: String = "#FF00FFFF", // Neon cyan/pink
    val textContent: String = "Akki Studio",
    val fontSize: Float = 24f,
    val fontName: String = "Default",
    val assetPath: String = "",
    val blurRadius: Float = 0f,
    val glowRadius: Float = 10f,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val animationType: AnimationType = AnimationType.NONE,
    val animationDuration: Long = 2000L
)

enum class LayerType {
    TEXT, SHAPE_RECT, SHAPE_CIRCLE, IMAGE, GIF, LOTTIE, CLOCK, WEATHER, BATTERY, MUSIC
}

enum class AnimationType {
    NONE, PULSE, ROTATE, FLOAT, FADE, GLOW
}
