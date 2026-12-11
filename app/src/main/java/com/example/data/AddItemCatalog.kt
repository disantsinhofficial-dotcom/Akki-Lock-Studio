package com.example.data

/**
 * Canonical catalogue for the Add Item picker. Keeping defaults here makes
 * the editor picker deterministic and independently testable.
 */
data class AddItemDefinition(
    val title: String,
    val description: String,
    val type: LayerType,
    val width: Float = 200f,
    val height: Float = 64f,
    val textContent: String = title,
    val componentKind: String = "BATTERY",
    val seriesSource: String = "DATE",
    val requiresAssetPicker: Boolean = false
) {
    fun createLayer(id: String): LayerModel = LayerModel(
        id = id,
        name = title,
        type = type,
        x = 60f,
        y = 100f,
        width = width,
        height = height,
        textContent = textContent,
        componentKind = componentKind,
        seriesSource = seriesSource
    )
}

object AddItemCatalog {
    val definitions: List<AddItemDefinition> = listOf(
        AddItemDefinition("Component", "Live system component", LayerType.COMPONENT, componentKind = "BATTERY"),
        AddItemDefinition("Clock Component", "Live digital clock component", LayerType.COMPONENT, componentKind = "CLOCK"),
        AddItemDefinition("Battery Component", "Live battery level component", LayerType.COMPONENT, componentKind = "BATTERY"),
        AddItemDefinition("Music Component", "Live music playback status component", LayerType.COMPONENT, componentKind = "MUSIC"),
        AddItemDefinition("Weather", "Current temperature and weather condition (set coordinates in properties)", LayerType.WEATHER, width = 220f, height = 72f),
        AddItemDefinition("Calendar & Events", "Upcoming calendar events with dates and times (calendar permission required)", LayerType.CALENDAR, width = 240f, height = 160f),
        AddItemDefinition("Text", "Editable text layer", LayerType.TEXT, textContent = "Edit text"),
        AddItemDefinition("Rectangle", "Rectangle shape with styling controls", LayerType.SHAPE_RECT, width = 200f, height = 100f),
        AddItemDefinition("Circle", "Circular shape with styling controls", LayerType.SHAPE_CIRCLE, width = 100f, height = 100f),
        AddItemDefinition("Path", "Custom SVG path shape (100 × 100 viewBox)", LayerType.SHAPE_PATH, width = 160f, height = 160f),
        AddItemDefinition("Image", "Static image asset", LayerType.IMAGE, width = 200f, height = 180f, requiresAssetPicker = true),
        AddItemDefinition("Icon", "Scalable vector icon layer", LayerType.ICON),
        AddItemDefinition("Progress", "Configurable progress layer", LayerType.PROGRESS),
        AddItemDefinition("Morphing Text", "Text with curve and flip controls", LayerType.MORPHING_TEXT, textContent = "Edit text"),
        AddItemDefinition("Series", "Live date, time or battery series", LayerType.SERIES, seriesSource = "DATE"),
        AddItemDefinition("Overlap Group", "Overlap group container", LayerType.GROUP_OVERLAP),
        AddItemDefinition("Stack Group", "Horizontal or vertical stack container", LayerType.GROUP_STACK),
        AddItemDefinition("Animated Image", "Animated GIF asset", LayerType.GIF, width = 200f, height = 180f, requiresAssetPicker = true)
    )
}
