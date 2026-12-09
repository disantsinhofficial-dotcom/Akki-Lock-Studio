package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SavedComponentArchiveTest {
    private fun component(name: String) = SavedComponent.capture(name, listOf(
        LayerModel(id = "text", name = name, type = LayerType.TEXT, textContent = "Reusable")
    ))

    @Test fun zipRoundTripsOnlyTheProvidedComponents() {
        val output = ByteArrayOutputStream()
        assertEquals(1, SavedComponentArchive.export(listOf(component("Clock")), output))
        val imported = SavedComponentArchive.import(ByteArrayInputStream(output.toByteArray()))
        assertEquals(listOf(component("Clock")), imported)
    }

    @Test fun importRejectsUnrelatedOrMalformedZip() {
        assertTrue(runCatching { SavedComponentArchive.import(ByteArrayInputStream(byteArrayOf(1, 2, 3))) }.isFailure)
        val output = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip ->
            zip.putNextEntry(java.util.zip.ZipEntry("../unsafe.txt"))
            zip.write("nope".toByteArray())
            zip.closeEntry()
        }
        assertTrue(runCatching { SavedComponentArchive.import(ByteArrayInputStream(output.toByteArray())) }.isFailure)
    }
}
