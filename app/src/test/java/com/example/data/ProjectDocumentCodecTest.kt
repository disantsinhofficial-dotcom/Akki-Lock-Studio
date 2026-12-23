package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ProjectDocumentCodecTest {
    @Test
    fun roundTripsLayersAssetsGlobalsAndCanvas() {
        val document = ProjectDocument(
            layers = listOf(LayerModel(id = "clock", name = "Clock", type = LayerType.CLOCK, gradientStart = "#FFFF0000", gradientEnd = "#FF0000FF", gradientAngle = 135f, textStrokeColor = "#FFFFFFFF", textStrokeWidth = 2.5f, glowColor = "#FF00FFFF", glowRadius = 12f, shadowColor = "#FF111111", shadowRadius = 8f, shadowDx = 3f, shadowDy = 4f, paragraphSpacing = 18f, textDecoration = "UNDERLINE_STRIKETHROUGH")),
            assets = listOf(ProjectAsset("bg", "Background", "assets/background.webp", "image/webp")),
            globals = listOf(ProjectGlobal("accent", "#FF00FF00")),
            canvas = ProjectCanvas(720, 1600, "#FF101010")
        )

        val decoded = ProjectDocumentCodec.decode(ProjectDocumentCodec.encode(document))

        assertEquals(document, decoded)
    }

    @Test
    fun migratesLegacyLayerListsWithoutDroppingLayers() {
        val layers = listOf(LayerModel(id = "text", name = "Title", type = LayerType.TEXT))

        assertEquals(layers, ProjectDocumentCodec.fromLegacyLayers(layers).layers)
    }

    @Test
    fun rejectsAssetPathsThatEscapeProjectBundle() {
        val unsafe = ProjectDocument(
            assets = listOf(ProjectAsset("bad", "Outside", "../private/file.png"))
        )

        assertThrows(IllegalArgumentException::class.java) {
            ProjectDocumentCodec.encode(unsafe)
        }
    }

    @Test
    fun rejectsDuplicateLayerIds() {
        val duplicate = LayerModel(id = "same", name = "One", type = LayerType.TEXT)
        val document = ProjectDocument(layers = listOf(duplicate, duplicate.copy(name = "Two")))

        assertThrows(IllegalArgumentException::class.java) {
            ProjectDocumentCodec.encode(document)
        }
    }

    @Test
    fun roundTripsAutomationFlowsAndTheirActions() {
        val document = ProjectDocument(
            flows = listOf(
                ProjectFlow(
                    id = "night-mode",
                    name = "Night mode",
                    enabled = true,
                    trigger = FlowTriggerType.CRON,
                    triggerValue = "0 22 * * *",
                    actions = listOf(
                        ProjectFlowAction("hide-clock", FlowActionType.SET_LAYER_VISIBILITY, "clock", "false"),
                        ProjectFlowAction("wait", FlowActionType.DELAY, delayMs = 500L),
                        ProjectFlowAction("set-mode", FlowActionType.SET_GLOBAL, "theme", "night"),
                        ProjectFlowAction("rss", FlowActionType.RSS_GET, "feed_items", "https://example.com/feed.xml"),
                        ProjectFlowAction("xpath", FlowActionType.XML_XPATH, "temperature", "https://example.com/weather.xml", selector = "/weather/temperature")
                    )
                )
            )
        )

        assertEquals(document, ProjectDocumentCodec.decode(ProjectDocumentCodec.encode(document)))
    }

    @Test
    fun decodesLegacyProjectPayloadWithoutFlows() {
        val decoded = ProjectDocumentCodec.decode(
            """{"schemaVersion":1,"layers":[],"assets":[],"globals":[],"canvas":{"width":1080,"height":1920,"backgroundColor":"#FF000000","backgroundAssetPath":""}}"""
        )

        assertEquals(emptyList<ProjectFlow>(), decoded.flows)
    }

    @Test
    fun rejectsInvalidFlowActionConfigurationDuringEncoding() {
        val invalidFlows = listOf(
            ProjectFlow(
                id = "bad-http", name = "Insecure request",
                actions = listOf(ProjectFlowAction("request", FlowActionType.HTTP_GET, value = "http://example.com"))
            ),
            ProjectFlow(
                id = "bad-delay", name = "Excessive delay",
                actions = listOf(ProjectFlowAction("wait", FlowActionType.DELAY, delayMs = 600_000L))
            ),
            ProjectFlow(
                id = "bad-global", name = "Invalid global name",
                actions = listOf(ProjectFlowAction("write", FlowActionType.SET_GLOBAL, target = "not valid", value = "1"))
            )
        )

        invalidFlows.forEach { flow ->
            assertThrows(IllegalArgumentException::class.java) {
                ProjectDocumentCodec.encode(ProjectDocument(flows = listOf(flow)))
            }
        }
    }

    @Test
    fun rejectsDuplicateFlowActionIds() {
        val duplicateActions = ProjectFlow(
            id = "flow",
            name = "Duplicate actions",
            actions = listOf(
                ProjectFlowAction("same", FlowActionType.SET_GLOBAL, "state", "one"),
                ProjectFlowAction("same", FlowActionType.SET_GLOBAL, "state", "two")
            )
        )

        assertThrows(IllegalArgumentException::class.java) {
            ProjectDocumentCodec.encode(ProjectDocument(flows = listOf(duplicateActions)))
        }
    }
}
