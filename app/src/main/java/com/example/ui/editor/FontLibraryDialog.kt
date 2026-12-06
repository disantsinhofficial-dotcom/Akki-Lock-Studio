package com.example.ui.editor

import android.graphics.Typeface
import android.widget.TextView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.LayerModel
import com.example.data.FontAssetValidator
import java.io.File

@Composable
fun FontLibraryDialog(
    fontDirectory: File,
    layers: List<LayerModel>,
    selectedLayer: LayerModel?,
    onApply: (File) -> Unit,
    onDismiss: () -> Unit
) {
    var refreshKey by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    val fonts = remember(fontDirectory, refreshKey) {
        fontDirectory.listFiles()
            ?.filter { it.extension.lowercase() in setOf("ttf", "otf") && FontAssetValidator.isValid(it) }
            ?.sortedBy { it.name.lowercase() }
            .orEmpty()
    }
    val filtered = fonts.filter { it.nameWithoutExtension.contains(query, ignoreCase = true) }
    val referencedPaths = remember(layers) { layers.map { it.fontAssetPath }.filter(String::isNotBlank).toSet() }

    pendingDelete?.let { font ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete font?") },
            text = { Text("Delete ${font.nameWithoutExtension} from this device? This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    if (font.absolutePath !in referencedPaths && font.delete()) refreshKey++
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
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.86f).padding(16.dp),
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
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Search fonts") }
                )
                Spacer(Modifier.height(10.dp))
                if (selectedLayer == null) {
                    Text("Select a text layer first to apply a font.", color = Color(0xFFFFCC80), fontSize = 12.sp)
                }
                if (filtered.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(if (fonts.isEmpty()) "No imported fonts yet. Import a TTF or OTF font first." else "No matching fonts.", color = Color.LightGray)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filtered, key = { it.absolutePath }) { font ->
                            val inUse = font.absolutePath in referencedPaths
                            val typeface = remember(font.absolutePath) {
                                runCatching { Typeface.createFromFile(font) }.getOrDefault(Typeface.DEFAULT)
                            }
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF252B3D))) {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text(font.nameWithoutExtension, color = Color.White, style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    AndroidView(
                                        factory = { context -> TextView(context).apply { text = "Aa Bb Cc 123"; textSize = 23f; setTextColor(android.graphics.Color.WHITE); this.typeface = typeface } },
                                        update = { it.typeface = typeface },
                                        modifier = Modifier.fillMaxWidth().height(42.dp)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (inUse) "In use" else "Unused", color = Color.LightGray, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                        TextButton(
                                            enabled = selectedLayer != null,
                                            onClick = { onApply(font); onDismiss() }
                                        ) { Text("Apply") }
                                        IconButton(
                                            enabled = !inUse,
                                            onClick = { pendingDelete = font }
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete unused font", tint = if (inUse) Color.DarkGray else Color(0xFFFF8A80))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Text("Fonts used by project layers are protected from deletion.", color = Color.Gray, fontSize = 11.sp)
            }
        }
    }
}
