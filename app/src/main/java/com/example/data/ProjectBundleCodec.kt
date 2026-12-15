package com.example.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Portable project archive: versioned project.json plus project-owned assets. */
object ProjectBundleCodec {
    private const val MANIFEST = "project.json"
    private const val ASSET_PREFIX = "assets/"
    private const val MAX_ENTRIES = 256
    private const val MAX_ENTRY_BYTES = 32L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 128L * 1024L * 1024L

    fun write(document: ProjectDocument, appFilesDirectory: File, output: OutputStream) {
        val root = appFilesDirectory.canonicalFile
        val bundleAssets = linkedMapOf<String, ByteArray>()
        val assetRecords = mutableListOf<ProjectAsset>()
        var totalAssetBytes = 0L
        fun addBundledAsset(sourcePath: String, displayName: String, animated: Boolean = false): String {
            val source = File(sourcePath).canonicalFile
            require(source.isFile && source.path.startsWith(root.path + File.separator)) {
                "Project asset must be an existing file inside app storage"
            }
            val assetId = "asset_" + sha256(source.path).take(16)
            val extension = source.extension.lowercase(Locale.ROOT)
                .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "bin"
            val relativePath = ASSET_PREFIX + assetId + "." + extension
            if (!bundleAssets.containsKey(relativePath)) {
                val sourceLength = source.length()
                require(sourceLength <= MAX_ENTRY_BYTES) { "Project asset is too large: ${source.name}" }
                totalAssetBytes += sourceLength
                require(totalAssetBytes <= MAX_TOTAL_BYTES) { "Project assets exceed the project archive size limit" }
                val bytes = source.readBytes()
                require(bytes.size.toLong() == sourceLength) { "Project asset changed while being exported: ${source.name}" }
                bundleAssets[relativePath] = bytes
                assetRecords += ProjectAsset(
                    id = assetId,
                    displayName = displayName.ifBlank { source.name },
                    relativePath = relativePath,
                    mimeType = mimeType(extension),
                    isAnimated = animated
                )
            }
            return relativePath
        }
        val rewrittenLayers = document.layers.map { layer ->
            val assetPath = layer.assetPath.takeIf(String::isNotBlank)?.let {
                addBundledAsset(it, File(it).name, layer.type == LayerType.GIF)
            } ?: ""
            val fontAssetPath = layer.fontAssetPath.takeIf(String::isNotBlank)?.let {
                val extension = File(it).extension.lowercase(Locale.ROOT)
                require(extension == "ttf" || extension == "otf") { "Custom fonts must be TTF or OTF files" }
                addBundledAsset(it, File(it).name)
            } ?: ""
            layer.copy(assetPath = assetPath, fontAssetPath = fontAssetPath)
        }
        var rewrittenCanvas = document.canvas
        if (document.canvas.backgroundAssetPath.isNotBlank()) {
            val source = File(document.canvas.backgroundAssetPath).canonicalFile
            require(source.isFile && source.path.startsWith(root.path + File.separator)) {
                "Background asset must be an existing file inside app storage"
            }
            val assetId = "asset_" + sha256(source.path).take(16)
            val extension = source.extension.lowercase(Locale.ROOT)
                .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "bin"
            val relativePath = ASSET_PREFIX + assetId + "." + extension
            if (!bundleAssets.containsKey(relativePath)) {
                val sourceLength = source.length()
                require(sourceLength <= MAX_ENTRY_BYTES) { "Background asset is too large: ${source.name}" }
                totalAssetBytes += sourceLength
                require(totalAssetBytes <= MAX_TOTAL_BYTES) { "Project assets exceed the project archive size limit" }
                val bytes = source.readBytes()
                require(bytes.size.toLong() == sourceLength) { "Background asset changed while being exported: ${source.name}" }
                bundleAssets[relativePath] = bytes
                assetRecords += ProjectAsset(
                    id = assetId,
                    displayName = source.name,
                    relativePath = relativePath,
                    mimeType = mimeType(extension),
                    isAnimated = extension == "gif"
                )
            }
            rewrittenCanvas = rewrittenCanvas.copy(backgroundAssetPath = relativePath)
        }
        val fontReport = FontCompatibilityManager.checkExportCompatibility(document.layers)
        require(fontReport.isCompatible) {
            "Project has missing or invalid custom fonts: ${(fontReport.missingFonts + fontReport.invalidFonts).joinToString { it.fontName }}"
        }
        val portable = document.copy(layers = rewrittenLayers, assets = assetRecords, canvas = rewrittenCanvas)
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(ProjectDocumentCodec.encode(portable).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            bundleAssets.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
            zip.finish()
        }
    }

    fun read(input: InputStream, destinationDirectory: File): ProjectDocument {
        val entries = linkedMapOf<String, ByteArray>()
        var totalBytes = 0L
        ZipInputStream(input).use { zip ->
            var count = 0
            while (true) {
                val entry = zip.nextEntry ?: break
                count++
                require(count <= MAX_ENTRIES) { "Project archive contains too many entries" }
                val rawName = if (entry.isDirectory) entry.name.removeSuffix("/") else entry.name
                val name = validateEntryName(rawName)
                require(name == MANIFEST || name == "assets" || name.startsWith(ASSET_PREFIX)) {
                    "Unexpected project archive entry"
                }
                if (!entry.isDirectory) {
                    require(!entries.containsKey(name)) { "Duplicate project archive entry" }
                    val bytes = readLimited(zip, MAX_ENTRY_BYTES)
                    totalBytes += bytes.size
                    require(totalBytes <= MAX_TOTAL_BYTES) { "Project archive is too large" }
                    entries[name] = bytes
                }
                zip.closeEntry()
            }
        }

        val manifest = requireNotNull(entries[MANIFEST]) { "Project archive is missing project.json" }
        val document = ProjectDocumentCodec.decode(manifest.toString(Charsets.UTF_8))
        val destination = destinationDirectory.canonicalFile.apply { mkdirs() }
        require(destination.isDirectory) { "Could not create project asset directory" }
        // Validate the complete manifest and every reference before writing any files.
        val normalizedAssets = document.assets.map { asset ->
            val relative = validateEntryName(asset.relativePath)
            require(relative.startsWith(ASSET_PREFIX) && relative.count { it == '/' } == 1) {
                "Project asset path is invalid"
            }
            require(asset.id.matches(Regex("[A-Za-z0-9_-]{1,80}"))) {
                "Project asset ID is invalid"
            }
            relative to asset
        }
        require(normalizedAssets.map { it.first }.distinct().size == normalizedAssets.size) {
            "Project archive contains duplicate asset paths"
        }
        val declaredPaths = normalizedAssets.map { it.first }.toSet()
        val bundledPaths = entries.keys.filter { it.startsWith(ASSET_PREFIX) }.toSet()
        require(bundledPaths == declaredPaths) { "Project archive contains missing or undeclared assets" }
        val reservedNames = mutableSetOf<String>()
        val assetTargets = normalizedAssets.associate { (relative, asset) ->
            val extension = File(relative).extension.lowercase(Locale.ROOT)
                .takeIf { it.matches(Regex("[a-z0-9]{1,8}")) } ?: "bin"
            val baseName = asset.id
            var candidate = File(destination, "${baseName}.${extension}")
            var suffix = 2
            while (candidate.exists() || !reservedNames.add(candidate.name.lowercase(Locale.ROOT))) {
                candidate = File(destination, "${baseName}_${suffix}.${extension}")
                suffix++
            }
            val target = candidate.canonicalFile
            require(target.parentFile == destination) { "Project asset destination is invalid" }
            relative to target
        }
        val referencedPaths = document.layers.flatMap { layer ->
            listOfNotNull(
                layer.assetPath.takeIf(String::isNotBlank),
                layer.fontAssetPath.takeIf(String::isNotBlank)
            )
        } + listOfNotNull(document.canvas.backgroundAssetPath.takeIf(String::isNotBlank))
        require(referencedPaths.all { it in assetTargets }) {
            "Project layer or background references an asset missing from the archive"
        }
        val extractedPaths = mutableMapOf<String, String>()
        val stagingDirectory = File(destination, ".project_import_${System.nanoTime()}")
        require(stagingDirectory.mkdir()) { "Could not create project import staging folder" }
        val committedFiles = mutableListOf<File>()
        try {
            val stagedFiles = normalizedAssets.mapIndexed { index, (relative, _) ->
                val staged = File(stagingDirectory, "asset_$index.part")
                staged.writeBytes(requireNotNull(entries[relative]))
                relative to staged
            }
            stagedFiles.forEach { (relative, staged) ->
                val target = requireNotNull(assetTargets[relative])
                check(staged.renameTo(target)) { "Could not install imported project asset" }
                committedFiles += target
                extractedPaths[relative] = target.absolutePath
            }
        } catch (failure: Exception) {
            committedFiles.forEach { it.delete() }
            throw failure
        } finally {
            stagingDirectory.deleteRecursively()
        }
        val layers = document.layers.map { layer ->
            layer.copy(
                assetPath = layer.assetPath.takeIf(String::isNotBlank)?.let { requireNotNull(extractedPaths[it]) } ?: "",
                fontAssetPath = layer.fontAssetPath.takeIf(String::isNotBlank)?.let { requireNotNull(extractedPaths[it]) } ?: ""
            )
        }
        val restoredBackground = document.canvas.backgroundAssetPath.takeIf(String::isNotBlank)?.let {
            requireNotNull(extractedPaths[it])
        } ?: ""
        // Preserve invalid custom-font references so the editor's Font Scanner can repair them.
        // Structural archive/path validation above remains strict; only font compatibility is repairable.
        return document.copy(
            layers = layers,
            canvas = document.canvas.copy(backgroundAssetPath = restoredBackground)
        )
    }

    private fun validateEntryName(name: String): String {
        require(name.isNotBlank() && !name.startsWith("/") && !name.contains('\\')) { "Unsafe project archive path" }
        val parts = name.split('/')
        require(parts.none { it.isBlank() || it == "." || it == ".." }) { "Unsafe project archive path" }
        return parts.joinToString("/")
    }

    private fun readLimited(input: InputStream, limit: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= limit) { "Project archive entry is too large" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun mimeType(extension: String): String = when (extension) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "ttf" -> "font/ttf"
        "otf" -> "font/otf"
        else -> "application/octet-stream"
    }
}
