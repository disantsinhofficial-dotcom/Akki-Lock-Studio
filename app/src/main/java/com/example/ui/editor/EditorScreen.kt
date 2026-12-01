package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AnimationType
import com.example.data.LayerModel
import com.example.data.LayerType
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import kotlin.math.roundToInt

private enum class EditorTab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    ITEMS("Items", Icons.Default.Layers),
    BACKGROUND("Background", Icons.Default.Wallpaper),
    TOUCH("Touch", Icons.Default.TouchApp),
    GLOBALS("Globals", Icons.Default.Tune),
    ANIMATIONS("Animations", Icons.Default.Animation)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    projectName: String,
    layers: List<LayerModel>,
    onAddLayer: (LayerModel) -> Unit,
    onUpdateLayer: (LayerModel) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onBack: () -> Unit
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    var activeTab by remember { mutableStateOf(EditorTab.ITEMS) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var background by remember { mutableStateOf(Color(0xFF10131D)) }
    val selected = layers.firstOrNull { it.id == selectedId }

    Scaffold(
        containerColor = Color(0xFF090B12),
        topBar = {
            TopAppBar(
                title = { Column { Text(projectName, fontSize = 16.sp, fontWeight = FontWeight.Bold); Text("LOCK SCREEN EDITOR", fontSize = 9.sp, color = NeonCyan, letterSpacing = 1.4.sp) } },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { zoom = (zoom - 0.1f).coerceAtLeast(0.5f) }) { Icon(Icons.Default.ZoomOut, "Zoom out") }
                    Text((zoom * 100).roundToInt().toString() + "%", color = NeonCyan, fontSize = 10.sp)
                    IconButton(onClick = { zoom = (zoom + 0.1f).coerceAtMost(1.5f) }) { Icon(Icons.Default.ZoomIn, "Zoom in") }
                    IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Default.Add, "Add item", tint = NeonCyan) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF111522))
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF111522)) {
                EditorTab.values().forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = { Icon(tab.icon, tab.label) },
                        label = { Text(tab.label, fontSize = 9.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = NeonCyan, selectedTextColor = NeonCyan, indicatorColor = NeonCyan.copy(alpha = 0.12f))
                    )
                }
            }
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).background(Color(0xFF090B12))) {
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().background(Color(0xFF080A10)),
                contentAlignment = Alignment.Center
            ) {
                val frameWidth = minOf(maxWidth - 24.dp, (maxHeight - 16.dp) / 2f).coerceAtLeast(120.dp)
                val scale = (frameWidth / 320.dp) * zoom
                Box(Modifier.width(frameWidth).height(frameWidth * 2f).clip(RoundedCornerShape(22.dp)).background(background).border(1.dp, NeonCyan.copy(alpha = 0.35f), RoundedCornerShape(22.dp))) {
                    Box(Modifier.width(320.dp).height(640.dp).graphicsLayer(scaleX = scale, scaleY = scale, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f))) {
                        layers.forEach { layer ->
                            if (!layer.isHidden) {
                                val isSelected = layer.id == selectedId
                                Box(
                                    Modifier.offset { IntOffset(layer.x.roundToInt(), layer.y.roundToInt()) }
                                        .size(layer.width.dp, layer.height.dp)
                                        .graphicsLayer(rotationZ = layer.rotation, scaleX = layer.scale, scaleY = layer.scale, alpha = layer.alpha.coerceIn(0f, 1f))
                                        .background(if (layer.type == LayerType.SHAPE_RECT || layer.type == LayerType.SHAPE_CIRCLE) layerColor(layer.colorHex) else Color.Transparent, RoundedCornerShape(if (layer.type == LayerType.SHAPE_CIRCLE) 100.dp else 6.dp))
                                        .then(if (isSelected) Modifier.border(1.5.dp, NeonCyan, RoundedCornerShape(6.dp)) else Modifier)
                                        .clickable { selectedId = layer.id }
                                        .pointerInput(layer.id, layer.x, layer.y, layer.isLocked) {
                                            detectDragGestures { change, drag ->
                                                change.consume()
                                                selectedId = layer.id
                                                if (!layer.isLocked) onUpdateLayer(layer.copy(x = (layer.x + drag.x).coerceIn(0f, 300f), y = (layer.y + drag.y).coerceIn(0f, 620f)))
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (layer.type) {
                                        LayerType.TEXT -> Text(layer.textContent, color = layerColor(layer.colorHex), fontSize = layer.fontSize.sp, fontWeight = FontWeight.Bold)
                                        LayerType.CLOCK -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date()), color = Color.White, fontSize = layer.fontSize.sp)
                                            Text(java.text.SimpleDateFormat("EEE, dd MMM", java.util.Locale.getDefault()).format(java.util.Date()), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                                        }
                                        LayerType.WEATHER -> Text("Weather widget", color = Color.White, fontSize = 13.sp)
                                        LayerType.BATTERY -> Text("Battery widget", color = NeonCyan, fontSize = 13.sp)
                                        LayerType.MUSIC -> Text("♫  Now Playing", color = Color.White, fontSize = 13.sp)
                                        else -> if (layer.type != LayerType.SHAPE_RECT && layer.type != LayerType.SHAPE_CIRCLE) Text(layer.name, color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Surface(color = Color(0xFF111522), tonalElevation = 4.dp) {
                Column(Modifier.fillMaxWidth().heightIn(min = 112.dp, max = 225.dp).padding(horizontal = 12.dp, vertical = 7.dp)) {
                    when (activeTab) {
                        EditorTab.ITEMS -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("ITEMS", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text(layers.size.toString() + " objects", color = Color.Gray, fontSize = 10.sp)
                                IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.AddCircle, "Add", tint = NeonCyan) }
                                IconButton(onClick = { showLayers = !showLayers }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.List, "Layers", tint = Color.White) }
                            }
                            if (showLayers) {
                                LazyColumn(Modifier.heightIn(max = 135.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    items(layers, key = { it.id }) { layer ->
                                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(if (layer.id == selectedId) NeonPurple.copy(alpha = 0.2f) else Color(0xFF1A2030)).clickable { selectedId = layer.id }.padding(horizontal = 5.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.DragIndicator, null, tint = Color.Gray, modifier = Modifier.size(17.dp))
                                            Text(layer.name, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                            IconButton(onClick = { onUpdateLayer(layer.copy(isHidden = !layer.isHidden)) }, modifier = Modifier.size(27.dp)) { Icon(if (layer.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Visibility", modifier = Modifier.size(15.dp)) }
                                            IconButton(onClick = { onUpdateLayer(layer.copy(isLocked = !layer.isLocked)) }, modifier = Modifier.size(27.dp)) { Icon(if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen, "Lock", modifier = Modifier.size(15.dp)) }
                                            IconButton(onClick = { onAddLayer(layer.copy(id = System.nanoTime().toString(), name = layer.name + " copy", x = layer.x + 18f, y = layer.y + 18f)) }, modifier = Modifier.size(27.dp)) { Icon(Icons.Default.ContentCopy, "Duplicate", modifier = Modifier.size(15.dp)) }
                                            IconButton(onClick = { onDeleteLayer(layer.id); if (selectedId == layer.id) selectedId = null }, modifier = Modifier.size(27.dp)) { Icon(Icons.Default.DeleteOutline, "Delete", tint = Color(0xFFFF6B75), modifier = Modifier.size(15.dp)) }
                                        }
                                    }
                                }
                            }
                            if (selected != null) {
                                HorizontalDivider(color = Color.DarkGray)
                                Text("SELECTED · " + selected.name, color = NeonPurple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Scale", color = Color.Gray, fontSize = 10.sp)
                                    Slider(value = selected.scale.coerceIn(0.25f, 3f), onValueChange = { onUpdateLayer(selected.copy(scale = it)) }, valueRange = 0.25f..3f, modifier = Modifier.weight(1f))
                                    Text((selected.scale * 100).roundToInt().toString() + "%", color = NeonCyan, fontSize = 10.sp)
                                }
                            }
                        }
                        EditorTab.BACKGROUND -> {
                            Text("BACKGROUND", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
                                listOf(Color(0xFF10131D), Color(0xFF18243A), Color(0xFF251333), Color(0xFF202020), Color.Black).forEach { swatch ->
                                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(swatch).border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(8.dp)).clickable { background = swatch })
                                }
                            }
                            Text("Preview background color selector. Image/video asset backgrounds need the asset picker integration.", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                        EditorTab.TOUCH -> {
                            Text("TOUCH ACTIONS", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(if (selected == null) "Select an item to configure its touch action." else "Selected: " + selected.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                            Text("Action binding is not connected yet.", color = Color.Gray, fontSize = 10.sp)
                        }
                        EditorTab.GLOBALS -> {
                            Text("GLOBALS", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("Project variables and reusable values", color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                            Text("Formula and variable bindings are a future engine task.", color = Color.Gray, fontSize = 10.sp)
                        }
                        EditorTab.ANIMATIONS -> {
                            Text("ANIMATIONS", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(if (selected == null) "Select an item to assign an animation." else "Selected: " + selected.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 5.dp)) {
                                listOf("None", "Pulse", "Rotate", "Float", "Fade", "Glow").forEach { label ->
                                    FilterChip(selected = selected?.animationType?.name == label.uppercase(), onClick = {
                                        selected?.let { layer ->
                                            val type = when (label) {
                                                "Pulse" -> AnimationType.PULSE
                                                "Rotate" -> AnimationType.ROTATE
                                                "Float" -> AnimationType.FLOAT
                                                "Fade" -> AnimationType.FADE
                                                "Glow" -> AnimationType.GLOW
                                                else -> AnimationType.NONE
                                            }
                                            onUpdateLayer(layer.copy(animationType = type))
                                        }
                                    }, label = { Text(label, fontSize = 9.sp) })
                                }
                            }
                            Text("Preset selection is saved to the layer; a real keyframe playback engine is still to be built.", color = Color.Gray, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        val options = listOf(
            Triple("Text", "Text object", LayerType.TEXT),
            Triple("Clock", "System clock and date", LayerType.CLOCK),
            Triple("Rectangle", "Rectangle shape", LayerType.SHAPE_RECT),
            Triple("Circle", "Circle shape", LayerType.SHAPE_CIRCLE),
            Triple("Image", "Image layer", LayerType.IMAGE),
            Triple("Animated image (GIF)", "Animated image layer", LayerType.GIF),
            Triple("Weather", "Weather widget", LayerType.WEATHER),
            Triple("Battery", "Battery widget", LayerType.BATTERY),
            Triple("Music", "Now playing widget", LayerType.MUSIC)
        )
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = Color(0xFF151B29),
            title = { Text("Add Item", color = NeonCyan, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(Modifier.heightIn(max = 410.dp)) {
                    items(options) { option ->
                        Row(Modifier.fillMaxWidth().clickable {
                            val type = option.third
                            onAddLayer(LayerModel(id = System.nanoTime().toString(), name = option.first, type = type, x = 60f, y = 100f, width = if (type == LayerType.SHAPE_CIRCLE) 100f else 200f, height = if (type == LayerType.SHAPE_CIRCLE) 100f else 64f, textContent = if (type == LayerType.TEXT) "Edit text" else option.first))
                            showAddDialog = false
                        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AddCircleOutline, null, tint = NeonCyan)
                            Spacer(Modifier.width(12.dp))
                            Column { Text(option.first, color = Color.White, fontSize = 13.sp); Text(option.second, color = Color.Gray, fontSize = 10.sp) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAddDialog = false }) { Text("Close", color = NeonPurple) } }
        )
    }
}

private fun layerColor(hex: String): Color = try { Color(android.graphics.Color.parseColor(hex)) } catch (_: Exception) { NeonCyan }
