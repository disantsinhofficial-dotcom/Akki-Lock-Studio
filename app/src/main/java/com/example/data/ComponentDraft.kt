package com.example.data

/**
 * Temporary edits made in the component preview before insertion.
 * Null values preserve the saved component's original properties.
 */
data class ComponentDraftOverrides(
    val textContent: String? = null,
    val colorHex: String? = null,
    val fontSize: Float? = null,
    val width: Float? = null,
    val height: Float? = null
) {
    init {
        require(fontSize == null || fontSize > 0f)
        require(width == null || width > 0f)
        require(height == null || height > 0f)
        require(colorHex == null || colorHex.matches(Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")))
    }

    /** Applies the draft only to a new component value; the saved source remains untouched. */
    fun applyTo(component: SavedComponent): SavedComponent {
        var textApplied = false
        var colorApplied = false
        var sizeApplied = false
        val edited = component.layers.map { layer ->
            var result = layer
            if (!textApplied && textContent != null && layer.type in setOf(LayerType.TEXT, LayerType.MORPHING_TEXT)) {
                result = result.copy(textContent = textContent)
                textApplied = true
            }
            if (!colorApplied && colorHex != null) {
                result = result.copy(colorHex = colorHex)
                colorApplied = true
            }
            if (!sizeApplied && (fontSize != null || width != null || height != null) &&
                layer.type in setOf(LayerType.TEXT, LayerType.MORPHING_TEXT)) {
                result = result.copy(
                    fontSize = fontSize ?: result.fontSize,
                    width = width ?: result.width,
                    height = height ?: result.height
                )
                sizeApplied = true
            }
            result
        }
        return component.copy(layers = edited)
    }
}

/** Small, renderer-independent summary used by the component preview panel. */
data class ComponentPreviewSummary(
    val layerCount: Int,
    val textSamples: List<String>,
    val colorSamples: List<String>,
    val canvasFootprint: Pair<Float, Float>
) {
    companion object {
        fun from(component: SavedComponent): ComponentPreviewSummary = ComponentPreviewSummary(
            layerCount = component.layers.size,
            textSamples = component.layers
                .filter { it.type == LayerType.TEXT || it.type == LayerType.MORPHING_TEXT }
                .map { it.textContent }
                .filter { it.isNotBlank() }
                .take(3),
            colorSamples = component.layers.map { it.colorHex }.distinct().take(5),
            canvasFootprint = Pair(
                component.layers.maxOfOrNull { it.x + it.width } ?: 0f,
                component.layers.maxOfOrNull { it.y + it.height } ?: 0f
            )
        )
    }
}
