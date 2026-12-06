package com.example.ui.editor

import android.graphics.Typeface
import android.widget.TextView
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.LayerModel
import com.example.data.FontAssetValidator
import com.example.data.FontCompatibilityManager
import java.io.File

private enum class FontCategory(val label: String) {
    ALL("All"), SANS("Sans"), SERIF("Serif"), DISPLAY("Display"),
    HANDWRITING("Handwriting"), OTHER("Other"), FAVORITES("★ Favorites")
}

private fun fontCategory(file: File): FontCategory {
    val name = file.nameWithoutExtension.lowercase()
    return when {
        listOf("hand", "script", "cursive", "calligraphy", "brush", "signature").any(name::contains) -> FontCategory.HANDWRITING
        listOf("serif", "times", "garamond", "georgia", "bodoni", "baskerville").any(name::contains) -> FontCategory.SERIF
        listOf("display", "poster", "impact", "headline", "black", "stencil").any(name::contains) -> FontCategory.DISPLAY
        listOf("sans", "roboto", "arial", "inter", "montserrat", "poppins", "lato", "open_sans").any(name::contains) -> FontCategory.SANS
        else -> FontCategory.OTHER
    }
}

@Composable
fun FontLibraryDialog(
    fontDirectory: File,
    layers: List<LayerModel>,
    selectedLayer: LayerModel?,
    onApply: (File) -> Unit,
    onReplaceLayers: (List<LayerModel>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("font_library", android.content.Context.MODE_PRIVATE) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FontCategory.ALL) }
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    var expandedDetails by remember { mutableStateOf<Set<String>>(emptySet()) }
    var fallbackFontPath by remember { mutableStateOf("") }
    var expandedMappingKey by remember { mutableStateOf<String?>(null) }
    var fontMappings by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var favorites by remember {
        mutableStateOf(preferences.getStringSet("favorites", emptySet())?.toSet().orEmpty())
    }

    val fonts = remember(fontDirectory, refreshKey) {
        fontDirectory.listFiles()
            ?.filter { it.extension.lowercase() in setOf("ttf", "otf") && FontAssetValidator.isValid(it) }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
    }
    val filtered = fonts.filter { font ->
        val matchesQuery = font.nameWithoutExtension.contains(query, ignoreCase = true)
        val matchesCategory = when (category) {
            FontCategory.ALL -> true
            FontCategory.FAVORITES -> font.absolutePath in favorites
            else -> fontCategory(font) == category
        }
        matchesQuery && matchesCategory
    }
    val referencedPaths = remember(layers) { layers.map { it.fontAssetPath }.filter(String::isNotBlank).toSet() }
    val compatibility = remember(layers) { FontCompatibilityManager.scan(layers) }
    val fontsByPath = remember(fonts) { fonts.associateBy { it.absolutePath } }
    val restorableLayers = remember(layers) { layers.filter { it.originalFontAssetPath.isNotBlank() } }

    fun toggleFavorite(font: File) {
        val next = favorites.toMutableSet().apply {
            if (!add(font.absolutePath)) remove(font.absolutePath)
        }
        favorites = next
        preferences.edit().putStringSet("favorites", next).apply()
    }

    pendingDelete?.let { font ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete font?") },
            text = { Text("Delete ${font.nameWithoutExtension} from this device? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    if (font.absolutePath !in referencedPaths && font.delete()) {
                        favorites = favorites - font.absolutePath
                        preferences.edit().putStringSet("favorites", favorites).apply()
                        refreshKey++
                    }
                    pendingDelete = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f).padding(16.dp),
            color = Color(0xFF171B29),
            shape = MaterialTheme.shapes.large
        ) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FontDownload, null, tint = Color(0xFFB388FF))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("My Font Library", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Text("${fonts.size} imported font(s)", color = Color.LightGray, fontSize = 12.sp)
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search fonts") }
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    FontCategory.values().forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item.label, maxLines = 1) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (selectedLayer == null) {
                    Text("Select a text layer first to apply a font.", color = Color(0xFFFFCC80), fontSize = 12.sp)
                }
                val repairableFonts = compatibility.missingFonts + compatibility.invalidFonts
                if (repairableFonts.isNotEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF3A2932))) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text("Project Font Scanner", color = Color.White, style = MaterialTheme.typography.titleMedium)
                            Text("${compatibility.missingFonts.size} missing font(s), ${compatibility.invalidFonts.size} invalid font(s)", color = Color(0xFFFFCC80), fontSize = 12.sp)
                            Text("Choose a separate replacement for each font, then apply all mappings together.", color = Color.LightGray, fontSize = 12.sp)
                            repairableFonts.forEach { issue ->
                                Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                    Text("${issue.fontName} • ${issue.layerIds.size} layer(s)${if (issue in compatibility.invalidFonts) " • invalid" else " • missing"}", color = Color.White, fontSize = 12.sp)
                                    Box {
                                        OutlinedButton(
                                            onClick = { expandedMappingKey = issue.fontKey },
                                            enabled = fonts.isNotEmpty()
                                        ) {
                                            Text(fontMappings[issue.fontKey]?.let { fontsByPath[it]?.nameWithoutExtension } ?: "Choose replacement")
                                        }
                                        DropdownMenu(
                                            expanded = expandedMappingKey == issue.fontKey,
                                            onDismissRequest = { expandedMappingKey = null }
                                        ) {
                                            fonts.forEach { candidate ->
                                                DropdownMenuItem(
                                                    text = { Text(candidate.nameWithoutExtension) },
                                                    onClick = {
                                                        fontMappings = fontMappings + (issue.fontKey to candidate.absolutePath)
                                                        expandedMappingKey = null
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Button(
                                enabled = repairableFonts.isNotEmpty() && repairableFonts.all { fontMappings[it.fontKey] in fontsByPath },
                                onClick = {
                                    val mapping = repairableFonts.associate { issue ->
                                        issue.fontKey to fontsByPath.getValue(fontMappings.getValue(issue.fontKey))
                                    }
                                    runCatching { onReplaceLayers(FontCompatibilityManager.mapFonts(layers, mapping)) }
                                }
                            ) { Text("Apply all font mappings") }
                        }
                    }
                } else {
                    Text("Project Font Scanner: All custom fonts are available.", color = Color(0xFF9BE7B0), fontSize = 12.sp)
                }
                if (restorableLayers.isNotEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF263746))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            Text("Original font backups", color = Color.White, style = MaterialTheme.typography.titleSmall)
                            restorableLayers.forEach { layer ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("${layer.name}: ${layer.originalFontName}", color = Color.LightGray, modifier = Modifier.weight(1f), fontSize = 11.sp)
                                    TextButton(onClick = { onReplaceLayers(FontCompatibilityManager.restoreOriginalFont(layers, layer.id)) }) {
                                        Text("Restore")
                                    }
                                }
                            }
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            when {
                                fonts.isEmpty() -> "No imported fonts yet. Import a TTF or OTF font first."
                                category == FontCategory.FAVORITES -> "No favorite fonts yet. Tap the heart on a font to save it."
                                else -> "No fonts match this filter."
                            },
                            color = Color.LightGray
                        )
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.absolutePath }) { font ->
                            val inUse = font.absolutePath in referencedPaths
                            val isFavorite = font.absolutePath in favorites
                            val detailsOpen = font.absolutePath in expandedDetails
                            val typeface = remember(font.absolutePath) {
                                runCatching { Typeface.createFromFile(font) }.getOrDefault(Typeface.DEFAULT)
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF252B3D))) {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(font.nameWithoutExtension, color = Color.White, style = MaterialTheme.typography.titleMedium)
                                            Text(fontCategory(font).label, color = Color(0xFFB8A2E8), fontSize = 11.sp)
                                        }
                                        IconButton(onClick = { toggleFavorite(font) }) {
                                            Icon(
                                                if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                                                tint = if (isFavorite) Color(0xFFFF80AB) else Color.LightGray
                                            )
                                        }
                                    }
                                    AndroidView(
                                        factory = { ctx -> TextView(ctx).apply {
                                            text = "Aa Bb Cc 123  •  The quick brown fox"
                                            textSize = 21f
                                            setTextColor(android.graphics.Color.WHITE)
                                            this.typeface = typeface
                                        } },
                                        update = { it.typeface = typeface },
                                        modifier = Modifier.fillMaxWidth().height(42.dp)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (inUse) "In use" else "Unused", color = Color.LightGray, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                        TextButton(onClick = {
                                            expandedDetails = if (detailsOpen) expandedDetails - font.absolutePath else expandedDetails + font.absolutePath
                                        }) { Text(if (detailsOpen) "Hide details" else "Details") }
                                        TextButton(enabled = selectedLayer != null, onClick = { onApply(font); onDismiss() }) { Text("Apply") }
                                        IconButton(enabled = !inUse, onClick = { pendingDelete = font }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete unused font", tint = if (inUse) Color.DarkGray else Color(0xFFFF8A80))
                                        }
                                    }
                                    if (detailsOpen) {
                                        HorizontalDivider(color = Color(0xFF41495F))
                                        Spacer(Modifier.height(6.dp))
                                        Text("File: ${font.name}", color = Color.LightGray, fontSize = 11.sp)
                                        Text("Format: ${font.extension.uppercase()}  •  Size: ${"%.1f".format(font.length() / 1024f)} KB", color = Color.LightGray, fontSize = 11.sp)
                                        Text("Modified: ${java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(font.lastModified()))}", color = Color.LightGray, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                Text("Favorites are saved on this device. Fonts used by project layers are protected from deletion.", color = Color.Gray, fontSize = 11.sp)
            }
        }
    }
}
