package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val type: String,
    val jsonLayers: String,
    @ColumnInfo(defaultValue = "'{}'")
    val jsonDocument: String = "{}",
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
    val colorHex: String = "#FFFFFFFF",
    val textContent: String = "Akki Studio",
    /** Numeric expression rendered as text; blank uses textContent template. */
    val textFormula: String = "",
    /** Conditional color rules: condition => #RRGGBB; default => #RRGGBB. */
    val colorFormula: String = "",
    val fontSize: Float = 24f,
    val fontName: String = "sans-serif",
    /** Stable ID of an imported project font; blank means use the system font family. */
    val fontAssetId: String = "",
    /** Absolute app-private path to an imported TTF/OTF font; rewritten inside project bundles. */
    val fontAssetPath: String = "",
    /** Previous custom-font reference retained so a replacement can be reverted. */
    val originalFontName: String = "",
    val originalFontAssetId: String = "",
    val originalFontAssetPath: String = "",
    val fontWeight: Int = 400,
    val letterSpacing: Float = 0f,
    val lineSpacing: Float = 1f,
    /** Extra vertical gap added after blank lines to separate text paragraphs. */
    val paragraphSpacing: Float = 0f,
    /** NONE, UNDERLINE, STRIKETHROUGH, or UNDERLINE_STRIKETHROUGH. */
    val textDecoration: String = "NONE",
    /** WRAP, SHRINK, or CLIP text overflow handling. */
    val textOverflowMode: String = "WRAP",
    /** 0 means unlimited lines. */
    val textMaxLines: Int = 0,
    /** Lower font-size bound used by SHRINK overflow mode. */
    val textMinFontSize: Float = 8f,
    /** NONE, CHARACTER, WORD, TYPEWRITER, or STAGGER. */
    val textAnimationMode: String = "NONE",
    /** FADE, BOUNCE, or SLIDE entrance treatment for animated text units. */
    val textAnimationStyle: String = "FADE",
    /** UP, DOWN, LEFT, or RIGHT; used by SLIDE text entrance. */
    val textAnimationDirection: String = "UP",
    /** Delay between successive character/word entrances, in milliseconds. */
    val textAnimationStaggerMs: Long = 35L,
    val assetPath: String = "",
    /** Image fitting mode: STRETCH, FIT_CENTER, or CENTER_CROP. */
    val imageContentMode: String = "STRETCH",
    /** Playback rate for GIF layers; 1.0 is original speed. */
    val gifPlaybackSpeed: Float = 1f,
    val blurRadius: Float = 0f,
    val glowRadius: Float = 0f,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val animationType: AnimationType = AnimationType.NONE,
    val animationDuration: Long = 2000L,
    val touchAction: TouchAction = TouchAction.NONE,
    val touchValue: String = "",
    val groupId: String = "",
    val animationLoop: Boolean = true,
    val animationDelay: Long = 0L,
    val textAlign: String = "LEFT",
    val gravity: String = "CENTER",
    val fontStyle: String = "NORMAL",
    val gradientStart: String = "",
    val gradientEnd: String = "",
    val gradientAngle: Float = 45f,
    val textStrokeColor: String = "",
    val textStrokeWidth: Float = 0f,
    val glowColor: String = "",
    val borderColor: String = "#00000000",
    val borderWidth: Float = 0f,
    val cornerRadius: Float = 0f,
    val shadowColor: String = "#00000000",
    val shadowRadius: Float = 0f,
    val shadowDx: Float = 0f,
    val shadowDy: Float = 0f,
    val padding: Float = 0f,
    val progressValue: Float = 65f,
    val progressMax: Float = 100f,
    val progressColor: String = "#FFBDBDBD",
    val progressShowPercentage: Boolean = false,
    /** PERCENT displays 0–100%; VALUE displays the resolved value against progressMax. */
    val progressDisplayMode: String = "PERCENT",
    val progressPrefix: String = "",
    val progressSuffix: String = "",
    /** Decimal places used by VALUE display; percentages remain whole numbers by default. */
    val progressPrecision: Int = 0,
    val progressStyle: String = "LINEAR",
    val progressSource: String = "MANUAL",
    val progressStartAngle: Float = -90f,
    val progressSweepAngle: Float = 360f,
    val progressClockwise: Boolean = true,
    val groupOrientation: String = "OVERLAP",
    val groupSpacing: Float = 8f,
    val animationReverse: Boolean = false,
    val animationTrigger: String = "ALWAYS",
    val animationIntervalMs: Long = 60_000L,
    /** Number of additional cycles; 0 means unlimited when looping is enabled. */
    val animationRepeatCount: Int = 0,
    val animationAutoReverse: Boolean = false,
    val keyframes: List<AnimationKeyframe> = emptyList(),
    val globalName: String = "",
    val formula: String = "",
    /** Boolean formula controlling runtime visibility; blank keeps the layer visible. */
    val visibilityFormula: String = "",
    val morphingCurveDegrees: Float = 0f,
    val morphingFlip: Boolean = false,
    val seriesSource: String = "DATE",
    val seriesFormat: String = "dd MMM yyyy",
    /** Manual coordinates for weather lookup; avoids requiring device location permission. */
    val weatherLatitude: Float = 0f,
    val weatherLongitude: Float = 0f,
    /** Display temperature as C or F; cached source values remain Celsius. */
    val weatherTemperatureUnit: String = "C",
    /** Display wind speed as KMH or MPH; cached source values remain km/h. */
    val weatherWindUnit: String = "KMH",
    /** Upcoming calendar range and visible event count. */
    val calendarDaysAhead: Int = 30,
    val calendarMaxEvents: Int = 5,
    val calendarShowTime: Boolean = true,
    val componentKind: String = "BATTERY",
    /** SVG path commands in the KLCK-compatible 100x100 shape viewport. */
    val svgPathData: String = "",
    /** Enables device tilt motion for this layer in the live wallpaper. */
    val motionEnabled: Boolean = false,
    /** Bounded parallax strength in design-space pixels. */
    val motionSensitivity: Float = 12f
)

data class AnimationKeyframe(
    val timeMs: Long,
    val property: String,
    val value: Float,
    val easing: String = "LINEAR",
    val bezierX1: Float = 0.25f,
    val bezierY1: Float = 0.1f,
    val bezierX2: Float = 0.25f,
    val bezierY2: Float = 1f
)

enum class LayerType {
    TEXT, SHAPE_RECT, SHAPE_CIRCLE, IMAGE, GIF, LOTTIE, CLOCK, WEATHER, CALENDAR, BATTERY, MUSIC,
    PROGRESS, GROUP_OVERLAP, GROUP_STACK, ICON, MORPHING_TEXT, SERIES, COMPONENT, SHAPE_PATH
}

enum class AnimationType {
    NONE, PULSE, ROTATE, FLOAT, FADE, GLOW
}

enum class TouchAction {
    NONE, OPEN_APP, OPEN_URL, TOGGLE_VISIBILITY,
    /** Legacy serialized value; treated as NEXT_TRACK for existing projects. */
    NEXT_PROJECT,
    PLAY_PAUSE, NEXT_TRACK, PREVIOUS_TRACK;

    val displayLabel: String
        get() = when (this) {
            NEXT_PROJECT, NEXT_TRACK -> "Next Track"
            PREVIOUS_TRACK -> "Previous Track"
            PLAY_PAUSE -> "Play / Pause"
            else -> name.replace('_', ' ')
        }
}
