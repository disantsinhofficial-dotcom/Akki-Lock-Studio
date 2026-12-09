package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Reusable user-authored component made from one or more editor layers. */
data class SavedComponent(
    val name: String,
    val layers: List<LayerModel>
) {
    companion object {
        fun capture(name: String, layers: List<LayerModel>): SavedComponent {
            val cleanName = name.trim()
            require(cleanName.isNotEmpty()) { "Component name cannot be empty" }
            require(layers.isNotEmpty()) { "Select at least one layer to save as a component" }
            require(layers.size <= 100) { "A component can contain at most 100 layers" }
            require(layers.map { it.id }.distinct().size == layers.size) { "Component layers must have unique IDs" }
            return SavedComponent(cleanName, layers.toList())
        }
    }

    /** Adds a fresh copy to a project while preserving relationships inside the component. */
    fun instantiate(existingLayers: List<LayerModel>, offset: Float = 24f): List<LayerModel> {
        require(layers.isNotEmpty()) { "This component has no layers" }
        val token = UUID.randomUUID().toString().replace("-", "")
        val groupIds = layers.map { it.groupId }.filter { it.isNotBlank() }.distinct()
            .associateWith { "component_group_${token}_${it.hashCode().toUInt().toString(16)}" }
        val clones = layers.mapIndexed { index, layer ->
            layer.copy(
                id = "component_${token}_${index}",
                name = layer.name,
                x = (layer.x + offset).coerceAtMost((320f - layer.width).coerceAtLeast(0f)),
                y = (layer.y + offset).coerceAtMost((640f - layer.height).coerceAtLeast(0f)),
                groupId = groupIds[layer.groupId] ?: ""
            )
        }
        val existingIds = existingLayers.map { it.id }.toSet()
        require(clones.none { it.id in existingIds }) { "Could not create unique component layer IDs" }
        return clones
    }
}

/** Versioned JSON persistence for the reusable component library. */
object SavedComponentCodec {
    private const val VERSION = 1

    fun encode(components: List<SavedComponent>): String = JSONArray().apply {
        components.forEach { component ->
            val clean = SavedComponent.capture(component.name, component.layers)
            val layerArray = JSONObject(ProjectDocumentCodec.encode(ProjectDocument(layers = clean.layers)))
                .getJSONArray("layers")
            put(JSONObject().apply {
                put("version", VERSION)
                put("name", clean.name)
                put("layers", layerArray)
            })
        }
    }.toString()

    fun decode(json: String): List<SavedComponent> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            if (item.optInt("version", VERSION) != VERSION) return@mapNotNull null
            val name = item.optString("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            val layers = ProjectDocumentCodec.decode(
                JSONObject().put("schemaVersion", ProjectDocument.CURRENT_SCHEMA_VERSION)
                    .put("layers", item.optJSONArray("layers") ?: JSONArray())
                    .toString()
            ).layers
            if (layers.isEmpty()) null else SavedComponent.capture(name, layers)
        }
    }.getOrDefault(emptyList())
}
