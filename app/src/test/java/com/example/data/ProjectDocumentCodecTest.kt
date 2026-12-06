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
}
