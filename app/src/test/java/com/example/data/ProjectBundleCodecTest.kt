package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ProjectBundleCodecTest {
    @Test
    fun exportsAndRestoresImageAndGifAssetsWithLayers() {
        val root = Files.createTempDirectory("akki-bundle-source").toFile()
        val destination = Files.createTempDirectory("akki-bundle-import").toFile()
        try {
            val image = File(root, "wallpaper.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val gif = File(root, "motion.gif").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
            val document = ProjectDocument(
                layers = listOf(
                    LayerModel(id = "image", name = "Image", type = LayerType.IMAGE, assetPath = image.absolutePath),
                    LayerModel(id = "gif", name = "GIF", type = LayerType.GIF, assetPath = gif.absolutePath),
                    LayerModel(id = "clock", name = "Clock", type = LayerType.CLOCK, letterSpacing = 2.5f, lineSpacing = 1.4f, paragraphSpacing = 16f, textDecoration = "UNDERLINE_STRIKETHROUGH", textOverflowMode = "SHRINK", textMaxLines = 3, textMinFontSize = 11.5f)
                ),
                globals = listOf(ProjectGlobal("accent", "#FFFFFFFF")),
                flows = listOf(
                    ProjectFlow(
                        "weather-feed", "Weather feed",
                        trigger = FlowTriggerType.INTERVAL,
                        triggerValue = "60000",
                        actions = listOf(
                            ProjectFlowAction("rss", FlowActionType.RSS_GET, "feed_items", "https://example.com/feed.xml"),
                            ProjectFlowAction("xpath", FlowActionType.XML_XPATH, "temperature", "https://example.com/weather.xml", selector = "/weather/temperature")
                        )
                    )
                )
            )
            val archive = ByteArrayOutputStream()

            ProjectBundleCodec.write(document, root, archive)
            val restored = ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)

            assertEquals(document.layers.map { it.id }, restored.layers.map { it.id })
            assertEquals(document.globals, restored.globals)
            assertEquals(document.flows, restored.flows)
            assertEquals(document.layers[2].letterSpacing, restored.layers[2].letterSpacing)
            assertEquals(document.layers[2].lineSpacing, restored.layers[2].lineSpacing)
            assertEquals(document.layers[2].paragraphSpacing, restored.layers[2].paragraphSpacing)
            assertEquals(document.layers[2].textDecoration, restored.layers[2].textDecoration)
            assertEquals(document.layers[2].textOverflowMode, restored.layers[2].textOverflowMode)
            assertEquals(document.layers[2].textMaxLines, restored.layers[2].textMaxLines)
            assertEquals(document.layers[2].textMinFontSize, restored.layers[2].textMinFontSize, 0.001f)
            assertEquals(image.readBytes().toList(), File(restored.layers[0].assetPath).readBytes().toList())
            assertEquals(gif.readBytes().toList(), File(restored.layers[1].assetPath).readBytes().toList())
            assertTrue(restored.layers[0].assetPath.startsWith(destination.canonicalPath))
        } finally {
            root.deleteRecursively()
            destination.deleteRecursively()
        }
    }

    @Test
    fun rejectsZipSlipEntries() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("../outside.txt"))
            zip.write("unsafe".toByteArray())
            zip.closeEntry()
        }
        val destination = Files.createTempDirectory("akki-bundle-unsafe").toFile()
        try {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            }
        } finally {
            destination.deleteRecursively()
        }
    }

    @Test
    fun rejectsArchivesWithoutManifest() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("assets/unused.png"))
            zip.write(byteArrayOf(1))
            zip.closeEntry()
        }
        val destination = Files.createTempDirectory("akki-bundle-manifest").toFile()
        try {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            }
        } finally {
            destination.deleteRecursively()
        }
    }
    @Test
    fun rejectsUnsafeDirectoryEntries() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("../outside/"))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(ProjectDocumentCodec.encode(ProjectDocument()).toByteArray())
            zip.closeEntry()
        }
        val destination = Files.createTempDirectory("akki-bundle-directory").toFile()
        try {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            }
        } finally {
            destination.deleteRecursively()
        }
    }

    @Test
    fun rejectsUndeclaredAssetEntriesBeforeExtraction() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(ProjectDocumentCodec.encode(ProjectDocument()).toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/unlisted.png"))
            zip.write(byteArrayOf(9, 8, 7))
            zip.closeEntry()
        }
        val destination = Files.createTempDirectory("akki-bundle-undeclared").toFile()
        try {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            }
            assertTrue(destination.listFiles().isNullOrEmpty())
        } finally {
            destination.deleteRecursively()
        }
    }

    @Test
    fun rejectsManifestWithMissingAssetBeforeExtraction() {
        val document = ProjectDocument(
            layers = listOf(
                LayerModel(
                    id = "image",
                    name = "Missing image",
                    type = LayerType.IMAGE,
                    assetPath = "assets/missing.png"
                )
            ),
            assets = listOf(
                ProjectAsset(
                    id = "missing",
                    displayName = "missing.png",
                    relativePath = "assets/missing.png",
                    mimeType = "image/png"
                )
            )
        )
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(ProjectDocumentCodec.encode(document).toByteArray())
            zip.closeEntry()
        }
        val destination = Files.createTempDirectory("akki-bundle-missing").toFile()
        try {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            }
            assertTrue(destination.listFiles().isNullOrEmpty())
        } finally {
            destination.deleteRecursively()
        }
    }


    @Test
    fun importsProjectWithInvalidCustomFontForEditorRepair() {
        val document = ProjectDocument(
            layers = listOf(
                LayerModel(
                    id = "text",
                    name = "Text",
                    type = LayerType.TEXT,
                    fontName = "Unavailable Font",
                    fontAssetId = "font-missing",
                    fontAssetPath = "assets/font.ttf"
                )
            ),
            assets = listOf(
                ProjectAsset(
                    id = "font-missing",
                    displayName = "font.ttf",
                    relativePath = "assets/font.ttf",
                    mimeType = "font/ttf"
                )
            )
        )
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(ProjectDocumentCodec.encode(document).toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("assets/font.ttf"))
            zip.write(byteArrayOf(1, 2, 3, 4))
            zip.closeEntry()
        }
        val destination = Files.createTempDirectory("akki-bundle-invalid-font").toFile()
        try {
            val restored = ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            assertEquals("text", restored.layers.single().id)
            val report = FontCompatibilityManager.checkImportCompatibility(restored.layers)
            assertEquals(1, report.invalidFonts.size)
            assertTrue(File(restored.layers.single().fontAssetPath).isFile)
        } finally {
            destination.deleteRecursively()
        }
    }


    @Test
    fun importPreservesExistingAssetFilesAndUsesCollisionSafePaths() {
        val root = Files.createTempDirectory("akki-bundle-collision-source").toFile()
        val destination = Files.createTempDirectory("akki-bundle-collision-import").toFile()
        try {
            val source = File(root, "wall.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val document = ProjectDocument(
                layers = listOf(LayerModel(id = "image", name = "Image", type = LayerType.IMAGE, assetPath = source.absolutePath))
            )
            val archive = ByteArrayOutputStream()
            ProjectBundleCodec.write(document, root, archive)

            val assetId = "asset_" + java.security.MessageDigest.getInstance("SHA-256")
                .digest(source.canonicalPath.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }.take(16)
            val existing = File(destination, "${assetId}.png").apply { writeBytes(byteArrayOf(9, 9, 9)) }

            val restored = ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            val imported = File(restored.layers.single().assetPath)

            assertTrue(existing.readBytes().contentEquals(byteArrayOf(9, 9, 9)))
            assertTrue(imported.isFile)
            assertTrue(imported.canonicalFile != existing.canonicalFile)
            assertTrue(imported.readBytes().contentEquals(source.readBytes()))
        } finally {
            root.deleteRecursively()
            destination.deleteRecursively()
        }
    }

}
