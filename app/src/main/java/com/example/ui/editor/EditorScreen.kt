package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LayerModel
import com.example.data.LayerType
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple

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
    var selectedLayerId by remember { mutableStateOf<String?>(null) }
    var showLayerInspector by remember { mutableStateOf(true) }
    var showAddDialog by remember { mutableStateOf(false) }

    val selectedLayer = layers.find { it.id == selectedLayerId }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(projectName, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.AddBox, contentDescription = "Add Layer", tint = NeonCyan)
                    }
                    IconButton(onClick = { showLayerInspector = !showLayerInspector }) {
                        Icon(Icons.Default.Layers, contentDescription = "Layers")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Canvas Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(Color(0xFF05060A))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                // Mock device frame / canvas
                Box(
                    modifier = Modifier
                        .width(320.dp)
                        .height(640.dp)
                        .background(Color(0xFF10121D), RoundedCornerShape(24.dp))
                        .border(2.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                ) {
                    // Render layers
                    layers.forEach { layer ->
                        if (!layer.isHidden) {
                            Box(
                                modifier = Modifier
                                    .offset(layer.x.dp, layer.y.dp)
                                    .size(layer.width.dp, layer.height.dp)
                                    .background(
                                        if (layer.type == LayerType.SHAPE_RECT) Color.parseHex(layer.colorHex)
                                        else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .border(
                                        width = if (layer.id == selectedLayerId) 2.dp else 0.dp,
                                        color = NeonCyan
                                    )
                                    .pointerInput(layer.id) {
                                        detectTransformGestures { _, pan, zoom, _ ->
                                            selectedLayerId = layer.id
                                            onUpdateLayer(
                                                layer.copy(
                                                    x = layer.x + pan.x / 3f,
                                                    y = layer.y + pan.y / 3f,
                                                    scale = layer.scale * zoom
                                                )
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                when (layer.type) {
                                    LayerType.TEXT, LayerType.CLOCK -> {
                                        Text(
                                            text = if (layer.type == LayerType.CLOCK) "10:42" else layer.textContent,
                                            color = Color.White,
                                            fontSize = layer.fontSize.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    LayerType.WEATHER -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.WbSunny, contentDescription = null, tint = Color.Yellow)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("24°C Sunny", color = Color.White, fontSize = 16.sp)
                                        }
                                    }
                                    LayerType.BATTERY -> {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.BatteryChargingFull, contentDescription = null, tint = NeonCyan)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("88%", color = Color.White, fontSize = 16.sp)
                                        }
                                    }
                                    else -> {
                                        Text(layer.name, color = Color.Gray, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Layer Inspector / Properties Sidebar
            if (showLayerInspector) {
                Surface(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        Text("Layers (${layers.size})", fontWeight = FontWeight.Bold, color = NeonCyan)
                        Spacer(modifier = Modifier.height(8.dp))

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(layers) { layer ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedLayerId = layer.id },
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (layer.id == selectedLayerId) NeonPurple.copy(alpha = 0.3f)
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(layer.name, color = Color.White, fontSize = 14.sp)
                                        Row {
                                            IconButton(
                                                onClick = { onUpdateLayer(layer.copy(isHidden = !layer.isHidden)) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    if (layer.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { onDeleteLayer(layer.id) },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = null, tint = Color.Red, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Selected Layer Properties
                        if (selectedLayer != null) {
                            Divider(color = Color.DarkGray)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Properties: ${selectedLayer.name}", fontWeight = FontWeight.Bold, color = NeonPurple, fontSize = 12.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = selectedLayer.textContent,
                                onValueChange = { onUpdateLayer(selectedLayer.copy(textContent = it)) },
                                label = { Text("Text Content") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        if (showAddDialog) {
            AlertDialog(
                onDismissRequest = { showAddDialog = false },
                title = { Text("Add Element (KLCK Style)", fontWeight = FontWeight.Bold, color = NeonCyan) },
                text = {
                    androidx.compose.foundation.lazy.LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(450.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val itemsList = listOf(
                            Triple("Komponent", "Add a prebuilt reusable component or create your own", LayerType.TEXT),
                            Triple("Text", "Enter any text or choose from available functions", LayerType.TEXT),
                            Triple("Shape", "Create a rectangle, circle and fill with colors/gradients", LayerType.SHAPE_RECT),
                            Triple("Image", "A simple object holding a static picture", LayerType.IMAGE),
                            Triple("Icon", "Scalable, vector based, icons from packs", LayerType.TEXT),
                            Triple("Progress", "Create progress bars with different styles and shapes", LayerType.BATTERY),
                            Triple("Morphing Text", "Single line text with curving and flipping", LayerType.TEXT),
                            Triple("Series", "Customizable series for dates, time, battery", LayerType.CLOCK),
                            Triple("Overlap Group", "A container for other objects supporting transformations", LayerType.TEXT),
                            Triple("Stack Group", "A container for items stacked horizontally/vertically", LayerType.TEXT),
                            Triple("Animated Image", "A simple object holding an animated picture (GIFs)", LayerType.GIF)
                        )

                        items(itemsList) { (title, desc, type) ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddLayer(
                                            LayerModel(
                                                id = System.currentTimeMillis().toString(),
                                                name = title,
                                                type = type,
                                                textContent = if (title == "Clock") "10:42" else title
                                            )
                                        )
                                        showAddDialog = false
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(title, color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(desc, color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddDialog = false }) {
                        Text("Cancel", color = NeonPurple)
                    }
                }
            )
        }
    }
}

// Helper for parsing hex color
fun Color.Companion.parseHex(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (e: Exception) {
        Color.Cyan
    }
}
