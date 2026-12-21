package com.example.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Versioned, portable project format. The Room row remains the lightweight project index;
 * this document is the canonical payload for layers, imported assets, globals and editor state.
 */
data class ProjectDocument(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val layers: List<LayerModel> = emptyList(),
    val assets: List<ProjectAsset> = emptyList(),
    val globals: List<ProjectGlobal> = emptyList(),
    val canvas: ProjectCanvas = ProjectCanvas(),
    /** User-authored automation flows; absent in older project files. */
    val flows: List<ProjectFlow> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class ProjectFlow(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val trigger: FlowTriggerType = FlowTriggerType.MANUAL,
    /** Trigger-specific value, such as interval milliseconds or a formula expression. */
    val triggerValue: String = "",
    val actions: List<ProjectFlowAction> = emptyList()
)

enum class FlowTriggerType { MANUAL, TOUCH, INTERVAL, CRON, FORMULA }

enum class FlowActionType { SET_GLOBAL, INCREMENT_GLOBAL, DELAY, HTTP_GET, RSS_GET, XML_XPATH, SET_LAYER_VISIBILITY, START_ANIMATION }

data class ProjectFlowAction(
    val id: String,
    val type: FlowActionType,
    val target: String = "",
    val value: String = "",
    val delayMs: Long = 0L,
    /** XPath expression for XML_XPATH actions; ignored by other action types. */
    val selector: String = ""
)

data class ProjectAsset(
    val id: String,
    val displayName: String,
    val relativePath: String,
    val mimeType: String = "application/octet-stream",
    val isAnimated: Boolean = false
)

data class ProjectGlobal(
    val name: String,
    val value: String = "",
    val formula: String = ""
)

data class ProjectCanvas(
    val width: Int = 1080,
    val height: Int = 1920,
    val backgroundColor: String = "#FF000000",
    /** Absolute app-private path at runtime; rewritten to a bundle-relative path on export. */
    val backgroundAssetPath: String = ""
)

/** Centralized JSON codec with safe legacy-layer migration helpers. */
object ProjectDocumentCodec {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val adapter = moshi.adapter(ProjectDocument::class.java)

    fun encode(document: ProjectDocument): String {
        require(document.schemaVersion in 1..ProjectDocument.CURRENT_SCHEMA_VERSION) {
            "Unsupported project schema version: ${document.schemaVersion}"
        }
        validate(document)
        return adapter.toJson(document)
    }

    fun decode(json: String): ProjectDocument {
        val document = requireNotNull(adapter.fromJson(json)) { "Project document is empty" }
        require(document.schemaVersion in 1..ProjectDocument.CURRENT_SCHEMA_VERSION) {
            "Unsupported project schema version: ${document.schemaVersion}"
        }
        validate(document)
        return document
    }

    fun fromLegacyLayers(layers: List<LayerModel>): ProjectDocument =
        ProjectDocument(layers = layers)

    private fun validate(document: ProjectDocument) {
        require(document.canvas.width > 0 && document.canvas.height > 0) {
            "Canvas dimensions must be positive"
        }
        require(document.layers.map { it.id }.distinct().size == document.layers.size) {
            "Layer IDs must be unique"
        }
        require(document.assets.map { it.id }.distinct().size == document.assets.size) {
            "Asset IDs must be unique"
        }
        require(document.globals.map { it.name }.distinct().size == document.globals.size) {
            "Global names must be unique"
        }
        require(document.flows.map { it.id }.distinct().size == document.flows.size) {
            "Flow IDs must be unique"
        }
        document.flows.forEach { flow ->
            require(flow.id.isNotBlank() && flow.name.isNotBlank()) { "Flow ID and name are required" }
            require(flow.actions.map { it.id }.distinct().size == flow.actions.size) {
                "Flow action IDs must be unique within a flow"
            }
            flow.actions.forEach { action ->
                require(action.id.isNotBlank()) { "Flow action IDs are required" }
                require(action.delayMs >= 0L) { "Flow action delays cannot be negative" }
            }
            require(ProjectFlowRuntime.validateActions(flow.actions)) {
                "Flow contains invalid action configuration"
            }
            if (flow.trigger == FlowTriggerType.INTERVAL) {
                require(flow.triggerValue.toLongOrNull()?.let { it >= 1_000L } == true) {
                    "Interval triggers must be at least 1000 milliseconds"
                }
            }
            if (flow.trigger == FlowTriggerType.FORMULA) {
                require(flow.triggerValue.isNotBlank()) { "Formula triggers need an expression" }
            }
        }
        require(document.assets.none { it.relativePath.startsWith("/") || it.relativePath.split('/').any { part -> part == ".." } }) {
            "Asset paths must stay inside the project bundle"
        }
    }
}
