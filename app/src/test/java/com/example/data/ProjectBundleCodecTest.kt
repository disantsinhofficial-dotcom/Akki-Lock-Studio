package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ProjectBundleCodecTest {
    @Test
    fun exportsAndRestoresImageAndGifAssetsWithLayers() {
        val root = createTempDir(prefix = "akki-bundle-source")
        val destination = createTempDir(prefix = "akki-bundle-import")
        try {
            val image = File(root, "wallpaper.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val gif = File(root, "motion.gif").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
            val document = ProjectDocument(
                layers = listOf(
                    LayerModel(id = "image", name = "Image", type = LayerType.IMAGE, assetPath = image.absolutePath),
                    LayerModel(id = "gif", name = "GIF", type = LayerType.GIF, assetPath = gif.absolutePath),
                    LayerModel(id = "clock", name = "Clock", type = LayerType.CLOCK)
                ),
                globals = listOf(ProjectGlobal("accent", "#FFFFFFFF"))
            )
            val archive = ByteArrayOutputStream()

            ProjectBundleCodec.write(document, root, archive)
            val restored = ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)

            assertEquals(document.layers.map { it.id }, restored.layers.map { it.id })
            assertEquals(document.globals, restored.globals)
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
        val destination = createTempDir(prefix = "akki-bundle-unsafe")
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
        val destination = createTempDir(prefix = "akki-bundle-manifest")
        try {
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
                ProjectBundleCodec.read(ByteArrayInputStream(archive.toByteArray()), destination)
            }
        } finally {
            destination.deleteRecursively()
        }
    }
}
