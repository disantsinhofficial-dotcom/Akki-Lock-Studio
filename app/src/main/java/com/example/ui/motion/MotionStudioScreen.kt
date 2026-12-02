package com.example.ui.motion

import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AnimationKeyframe
import com.example.data.LayerModel
import com.example.data.ProjectRuntime
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple

private val animatedProperties = listOf("X", "Y", "WIDTH", "HEIGHT", "ROTATION", "SCALE", "ALPHA")
private val easingOptions = listOf("LINEAR", "EASE_IN", "EASE_OUT", "EASE_IN_OUT")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MotionStudioScreen(
    layers: List<LayerModel>,
    onUpdateLayer: (LayerModel) -> Unit,
    onBack: () -> Unit
) {
    var selectedLayerId by remember(layers) {
        mutableStateOf(layers.firstOrNull()?.id)
    }
    var selectedProperty by remember { mutableStateOf("X") }
    var timelinePosition by remember { mutableFloatStateOf(0f) }
    var durationMs by remember { mutableLongStateOf(5000L) }
    var easing by remember { mutableStateOf("LINEAR") }
    var valueInput by remember { mutableStateOf("") }
    var layerMenuExpanded by remember { mutableStateOf(false) }
    var propertyMenuExpanded by remember { mutableStateOf(false) }

    val selectedLayer = layers.firstOrNull { it.id == selectedLayerId }
    val playheadMs = (timelinePosition * durationMs).toLong()
    val currentValue = selectedLayer?.let { layerValue(it, selectedProperty) }
    val keyframes = selectedLayer?.keyframes.orEmpty()
        .filter { it.property.equals(selectedProperty, true) }
        .sortedBy { it.timeMs }
    val evaluatedValue = selectedLayer?.let {
        ProjectRuntime.keyframeValue(it.keyframes, selectedProperty, playheadMs)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Motion Studio & Timeline", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
                .background(MaterialTheme.colorScheme.background).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (layers.isEmpty()) {
                Text("Add an object in the editor before creating animation tracks.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Box {
                    OutlinedButton(onClick = { layerMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Object: ${selectedLayer?.name ?: "Select object"}")
                    }
                    DropdownMenu(expanded = layerMenuExpanded, onDismissRequest = { layerMenuExpanded = false }) {
                        layers.forEach { layer ->
                            DropdownMenuItem(text = { Text(layer.name) }, onClick = {
                                selectedLayerId = layer.id
                                layerMenuExpanded = false
                            })
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { propertyMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Track: $selectedProperty")
                        }
                        DropdownMenu(expanded = propertyMenuExpanded, onDismissRequest = { propertyMenuExpanded = false }) {
                            animatedProperties.forEach { property ->
                                DropdownMenuItem(text = { Text(property) }, onClick = {
                                    selectedProperty = property
                                    propertyMenuExpanded = false
                                    valueInput = selectedLayer?.let { layerValue(it, property).toString() }.orEmpty()
                                })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = durationMs.toString(),
                        onValueChange = { it.toLongOrNull()?.let { value -> durationMs = value.coerceIn(250L, 60000L) } },
                        label = { Text("Duration ms") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }

                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0F1018))) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("KEYFRAME TIMELINE", color = NeonCyan, fontWeight = FontWeight.Bold)
                        Text("Playhead: ${playheadMs} ms / ${durationMs} ms", color = Color.White)
                        Slider(value = timelinePosition, onValueChange = { timelinePosition = it })
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("0 ms", color = Color.LightGray, fontSize = 11.sp)
                            Text("${durationMs / 2} ms", color = Color.LightGray, fontSize = 11.sp)
                            Text("${durationMs} ms", color = Color.LightGray, fontSize = 11.sp)
                        }
                        Text(
                            "Evaluated $selectedProperty: ${evaluatedValue?.let { "%.2f".format(it) } ?: "No keyframes yet"}",
                            color = NeonPurple
                        )
                    }
                }

                OutlinedTextField(
                    value = valueInput.ifEmpty { currentValue?.toString().orEmpty() },
                    onValueChange = { valueInput = it },
                    label = { Text("Keyframe value for $selectedProperty") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    var easingMenuExpanded by remember { mutableStateOf(false) }
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { easingMenuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(easing)
                        }
                        DropdownMenu(expanded = easingMenuExpanded, onDismissRequest = { easingMenuExpanded = false }) {
                            easingOptions.forEach { option ->
                                DropdownMenuItem(text = { Text(option) }, onClick = {
                                    easing = option
                                    easingMenuExpanded = false
                                })
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val value = valueInput.toFloatOrNull() ?: currentValue ?: return@Button
                            selectedLayer?.let { layer ->
                                val frame = AnimationKeyframe(playheadMs, selectedProperty, value, easing)
                                val updatedFrames = (layer.keyframes.filterNot {
                                    it.property.equals(selectedProperty, true) && it.timeMs == playheadMs
                                } + frame).sortedWith(compareBy<AnimationKeyframe> { it.timeMs }.thenBy { it.property })
                                onUpdateLayer(layer.copy(keyframes = updatedFrames))
                                valueInput = value.toString()
                            }
                        },
                        enabled = selectedLayer != null
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(4.dp))
                        Text("Add keyframe")
                    }
                }

                Text("Track keyframes (${keyframes.size})", fontWeight = FontWeight.Bold)
                if (keyframes.isEmpty()) {
                    Text("No $selectedProperty keyframes yet. Move the playhead, enter a value and add one.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
                        items(keyframes, key = { "${it.property}-${it.timeMs}" }) { frame ->
                            Card {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${frame.timeMs} ms  •  ${frame.value}", fontWeight = FontWeight.Medium)
                                        Text(frame.easing, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                                    }
                                    IconButton(onClick = { timelinePosition = (frame.timeMs.toFloat() / durationMs).coerceIn(0f, 1f) }) {
                                        Icon(Icons.Default.LocationOn, contentDescription = "Move playhead to keyframe")
                                    }
                                    IconButton(onClick = {
                                        selectedLayer?.let { layer ->
                                            onUpdateLayer(layer.copy(keyframes = layer.keyframes.filterNot {
                                                it.property.equals(frame.property, true) && it.timeMs == frame.timeMs
                                            }))
                                        }
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete keyframe")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun layerValue(layer: LayerModel, property: String): Float = when (property.uppercase()) {
    "X" -> layer.x
    "Y" -> layer.y
    "WIDTH" -> layer.width
    "HEIGHT" -> layer.height
    "ROTATION" -> layer.rotation
    "SCALE" -> layer.scale
    "ALPHA" -> layer.alpha
    else -> 0f
}
