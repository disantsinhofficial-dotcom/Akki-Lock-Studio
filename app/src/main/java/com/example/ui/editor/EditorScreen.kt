package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.BatteryManager
import android.media.AudioManager
import android.net.Uri
import android.graphics.Movie
import android.view.View
import android.view.MotionEvent
import android.content.Context
import android.graphics.Canvas
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import java.io.File
import com.example.data.AddItemCatalog
import com.example.data.TouchAction
import com.example.data.ProjectGlobal
import com.example.data.ProjectFlow
import com.example.data.ProjectDocument
import com.example.data.ProjectCanvas
import com.example.data.ProjectBundleCodec
import com.example.data.AnimationKeyframe
import com.example.data.ProjectRuntime
import com.example.data.FontAssetValidator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AnimationType
import com.example.data.GroupLayout
import com.example.data.SnapLayout
import com.example.data.SnapGuides
import com.example.data.LayerModel
import com.example.data.LayerType
import com.example.wallpaper.WeatherDataRepository
import android.os.Handler
import android.os.Looper
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext


/**
 * Mirrors the live source sampling used by the wallpaper renderer so the editor preview
 * reflects battery, storage and memory progress instead of always showing the manual value.
 */
@Composable
private fun ProgressLayerPreviewValue(layer: LayerModel): Float {
    val context = LocalContext.current
    var value by remember(layer.id, layer.progressSource, layer.progressValue, layer.progressMax) {
        mutableStateOf(
            com.example.data.ProgressLayerStyle.resolveValue(
                "MANUAL", layer.progressValue, null, layer.progressMax
            )
        )
    }
    LaunchedEffect(layer.id, layer.progressSource, layer.progressValue, layer.progressMax) {
        while (true) {
            val batteryLevel = if (layer.progressSource == "BATTERY") runCatching {
                val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
                if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) else null
            }.getOrNull() else null
            val storageUsage = if (layer.progressSource == "STORAGE") runCatching {
                val stat = android.os.StatFs(context.filesDir.absolutePath)
                val total = stat.totalBytes
                if (total > 0L) (((total - stat.availableBytes).toDouble() / total) * 100.0).toInt().coerceIn(0, 100) else null
            }.getOrNull() else null
            val memoryUsage = if (layer.progressSource == "MEMORY") runCatching {
                val info = android.app.ActivityManager.MemoryInfo()
                (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(info)
                if (info.totalMem > 0L) (((info.totalMem - info.availMem).toDouble() / info.totalMem) * 100.0).toInt().coerceIn(0, 100) else null
            }.getOrNull() else null
            value = com.example.data.ProgressLayerStyle.resolveValue(
                layer.progressSource,
                layer.progressValue,
                batteryLevel,
                layer.progressMax,
                storageUsage,
                memoryUsage
            )
            delay(1_000)
        }
    }
    return value
}

@Composable
private fun CalendarLayerPreview(layer: LayerModel) {
    val context = LocalContext.current
    var events by remember(layer.id, layer.calendarDaysAhead, layer.calendarMaxEvents) {
        mutableStateOf<List<com.example.wallpaper.CalendarEvent>>(emptyList())
    }
    var permissionGranted by remember { mutableStateOf(com.example.wallpaper.CalendarEventRepository.hasReadPermission(context)) }
    LaunchedEffect(layer.id, layer.calendarDaysAhead, layer.calendarMaxEvents, permissionGranted) {
        permissionGranted = com.example.wallpaper.CalendarEventRepository.hasReadPermission(context)
        if (permissionGranted) {
            events = withContext(Dispatchers.IO) {
                com.example.wallpaper.CalendarEventRepository.read(context, layer.calendarDaysAhead, layer.calendarMaxEvents, forceRefresh = true)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("Upcoming events", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        when {
            !permissionGranted -> Text("Allow calendar access in layer settings", color = Color.LightGray, fontSize = 10.sp)
            events.isEmpty() -> Text("No upcoming events", color = Color.LightGray, fontSize = 10.sp)
            else -> events.forEach { event ->
                Text(com.example.wallpaper.CalendarEventFormatter.line(event), color = Color(0xFFE6E6E6), fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun BatteryLayerPreview() {
    val context = LocalContext.current
    var batteryStatus by remember {
        mutableStateOf(context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent != null) batteryStatus = intent
            }
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 0) ?: 0
    val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        ?: BatteryManager.BATTERY_STATUS_UNKNOWN
    val reading = com.example.wallpaper.BatteryStatus.from(level, scale, status)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(reading.percentage?.let { "Battery $it%" } ?: "Battery unavailable", color = Color.White, fontSize = 13.sp)
        Text(reading.stateLabel, color = Color.LightGray, fontSize = 10.sp)
    }
}

@Composable
private fun ClockComponentPreview(layer: LayerModel) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    Text(
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(now)),
        color = layerColor(layer.colorHex),
        fontSize = layer.fontSize.sp,
        maxLines = 1
    )
}

@Composable
private fun ComponentLayerPreview(layer: LayerModel) {
    when (layer.componentKind.uppercase()) {
        "CLOCK" -> ClockComponentPreview(layer)
        "MUSIC" -> MusicLayerPreview()
        else -> BatteryLayerPreview()
    }
}

@Composable
private fun MusicLayerPreview() {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var isPlaying by remember { mutableStateOf(false) }
    var hasSession by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        val preferences = context.getSharedPreferences(
            com.example.wallpaper.AkkiWallpaperService.PREFS,
            Context.MODE_PRIVATE
        )
        while (true) {
            title = preferences.getString(com.example.wallpaper.AkkiWallpaperService.KEY_MUSIC_TITLE, "").orEmpty()
            artist = preferences.getString(com.example.wallpaper.AkkiWallpaperService.KEY_MUSIC_ARTIST, "").orEmpty()
            album = preferences.getString(com.example.wallpaper.AkkiWallpaperService.KEY_MUSIC_ALBUM, "").orEmpty()
            isPlaying = preferences.getBoolean(com.example.wallpaper.AkkiWallpaperService.KEY_MUSIC_PLAYING, false)
            hasSession = preferences.getBoolean(com.example.wallpaper.AkkiWallpaperService.KEY_MUSIC_AVAILABLE, false)
            delay(1000)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            com.example.wallpaper.MusicMetadataFormatter.statusLabel(hasSession, isPlaying),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (hasSession) {
            Text(com.example.wallpaper.MusicMetadataFormatter.titleLabel(title), color = Color.White, fontSize = 12.sp, maxLines = 1)
            Text(
                com.example.wallpaper.MusicMetadataFormatter.subtitleLabel(artist, album),
                color = Color.LightGray,
                fontSize = 10.sp,
                maxLines = 1
            )
        } else {
            Text("Enable Akki media access in Android Settings to show track details", color = Color.LightGray, fontSize = 10.sp)
        }
    }
}

@Composable
private fun WeatherLayerPreview(layer: LayerModel) {
    val context = LocalContext.current
    val latitude = layer.weatherLatitude
    val longitude = layer.weatherLongitude
    var snapshot by remember(layer.id, latitude, longitude) {
        mutableStateOf(WeatherDataRepository.read(context, latitude, longitude))
    }
    LaunchedEffect(layer.id, latitude, longitude) {
        snapshot = WeatherDataRepository.read(context, latitude, longitude)
        WeatherDataRepository.refresh(context, latitude, longitude) {
            Handler(Looper.getMainLooper()).post {
                snapshot = WeatherDataRepository.read(context, latitude, longitude)
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            snapshot?.summaryFor(layer.weatherTemperatureUnit) ?: if (latitude == 0f && longitude == 0f) "Set weather location" else "Loading weather…",
            color = Color.White,
            fontSize = 13.sp
        )
        Text(
            snapshot?.detailsFor(layer.weatherTemperatureUnit, layer.weatherWindUnit) ?: "Current conditions",
            color = Color.LightGray,
            fontSize = 10.sp
        )
    }
}

private data class EditorHistorySnapshot(
    val layers: List<LayerModel>,
    val globals: List<ProjectGlobal>,
    val flows: List<ProjectFlow>,
    val canvas: ProjectCanvas
)

private enum class EditorTab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    ITEMS("Items", Icons.Default.Layers),
    BACKGROUND("Background", Icons.Default.Wallpaper),
    TOUCH("Touch", Icons.Default.TouchApp),
    GLOBALS("Globals", Icons.Default.Tune),
    FLOWS("Flows", Icons.Default.Sync),
    ANIMATIONS("Animations", Icons.Default.Animation),
    ASSETS("Assets", Icons.Default.Collections)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    projectName: String,
    layers: List<LayerModel>,
    onAddLayer: (LayerModel) -> Unit,
    onUpdateLayer: (LayerModel) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onReplaceLayers: (List<LayerModel>) -> Unit,
    globals: List<ProjectGlobal>,
    onUpdateGlobals: (List<ProjectGlobal>) -> Unit,
    flows: List<ProjectFlow>,
    onUpdateFlows: (List<ProjectFlow>) -> Unit,
    canvas: ProjectCanvas,
    onUpdateCanvas: (ProjectCanvas) -> Unit,
    onBack: () -> Unit
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf(listOf<EditorHistorySnapshot>()) }
    var historyCursor by remember { mutableIntStateOf(-1) }
    var skipHistoryCapture by remember { mutableStateOf(false) }

    LaunchedEffect(layers, globals, flows, canvas) {
        delay(300)
        val snapshot = EditorHistorySnapshot(layers.toList(), globals.toList(), flows.toList(), canvas)
        if (skipHistoryCapture) {
            skipHistoryCapture = false
        } else if (history.getOrNull(historyCursor) != snapshot) {
            val next = (history.take(historyCursor + 1) + snapshot).takeLast(80)
            history = next
            historyCursor = next.lastIndex
        }
    }

    fun restoreHistory(snapshot: EditorHistorySnapshot) {
        skipHistoryCapture = true
        onReplaceLayers(snapshot.layers)
        onUpdateGlobals(snapshot.globals)
        onUpdateFlows(snapshot.flows)
        onUpdateCanvas(snapshot.canvas)
        selectedId = snapshot.layers.firstOrNull()?.id
    }

    fun undo() {
        if (historyCursor > 0) {
            val target = historyCursor - 1
            val snapshot = history[target]
            historyCursor = target
            restoreHistory(snapshot)
        }
    }

    fun redo() {
        if (historyCursor < history.lastIndex) {
            val target = historyCursor + 1
            val snapshot = history[target]
            historyCursor = target
            restoreHistory(snapshot)
        }
    }

    var activeTab by remember { mutableStateOf(EditorTab.ITEMS) }
    var assetSearch by remember { mutableStateOf("") }
    var assetFilter by remember { mutableStateOf(com.example.data.AssetLibraryFilter.ALL) }
    var assetSort by remember { mutableStateOf(com.example.data.AssetLibrarySort.NAME) }
    var assetQuickFilter by remember { mutableStateOf("ALL") }
    var showAssetSortMenu by remember { mutableStateOf(false) }
    var selectedAssetPath by remember { mutableStateOf<String?>(null) }
    var selectedAssetPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var duplicateAssetGroups by remember { mutableStateOf<List<List<File>>>(emptyList()) }
    var showDuplicateAssets by remember { mutableStateOf(false) }
    var showSaveComponentDialog by remember { mutableStateOf(false) }
    var showComponentsDialog by remember { mutableStateOf(false) }
    var componentName by remember { mutableStateOf("") }
    var renameComponentIndex by remember { mutableIntStateOf(-1) }
    var renameComponentName by remember { mutableStateOf("") }
    var previewComponentIndex by remember { mutableIntStateOf(-1) }
    var draftComponentText by remember { mutableStateOf("") }
    var draftComponentColor by remember { mutableStateOf("") }
    var draftComponentFontSize by remember { mutableStateOf("") }
    var draftComponentWidth by remember { mutableStateOf("") }
    var draftComponentHeight by remember { mutableStateOf("") }
    var assetRefresh by remember { mutableIntStateOf(0) }
    var renameAsset by remember { mutableStateOf<File?>(null) }
    var renameAssetName by remember { mutableStateOf("") }
    var replaceAsset by remember { mutableStateOf<File?>(null) }
    var repairMissingAsset by remember { mutableStateOf<File?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showIconGlyphPicker by remember { mutableStateOf(false) }
    var pendingIconLayer by remember { mutableStateOf<LayerModel?>(null) }
    var showFontLibrary by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var background by remember { mutableStateOf(Color(0xFF303030)) }
    var showProperties by remember { mutableStateOf(false) }
    var groupSelection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var gridSnapEnabled by remember { mutableStateOf(true) }
    var alignmentGuidesEnabled by remember { mutableStateOf(true) }
    var gridSize by remember { mutableIntStateOf(10) }
    var activeSnapGuides by remember { mutableStateOf(SnapGuides()) }
    var copiedLayers by remember { mutableStateOf<List<LayerModel>>(emptyList()) }
    var keyframeProperty by remember { mutableStateOf("alpha") }
    var animationPlayheadMs by remember { mutableLongStateOf(0L) }
    var selectedKeyframeTimeMs by remember { mutableStateOf<Long?>(null) }
    var backgroundAssetPath by remember(canvas.backgroundAssetPath) { mutableStateOf(canvas.backgroundAssetPath) }
    background = remember(canvas.backgroundColor) { runCatching { Color(android.graphics.Color.parseColor(canvas.backgroundColor)) }.getOrDefault(Color(0xFF303030)) }
    var previewSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val context = LocalContext.current
    var pendingCalendarLayer by remember { mutableStateOf<LayerModel?>(null) }
    val calendarPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = pendingCalendarLayer
        if (granted && pending != null) onAddLayer(pending)
        else if (!granted) android.widget.Toast.makeText(context, "Calendar access is needed to show upcoming events.", android.widget.Toast.LENGTH_LONG).show()
        pendingCalendarLayer = null
    }
    var showRenameTextPresetDialog by remember { mutableStateOf(false) }
    var renameTextPresetIndex by remember { mutableIntStateOf(-1) }
    var renameTextPresetName by remember { mutableStateOf("") }
    var showSaveTextPresetDialog by remember { mutableStateOf(false) }
    var savedComponents by remember {
        mutableStateOf(com.example.data.SavedComponentCodec.decode(
            context.getSharedPreferences("akki_components", Context.MODE_PRIVATE)
                .getString("saved_components", "[]") ?: "[]"
        ))
    }
    fun persistComponents(updated: List<com.example.data.SavedComponent>) {
        savedComponents = updated
        context.getSharedPreferences("akki_components", Context.MODE_PRIVATE)
            .edit().putString("saved_components", com.example.data.SavedComponentCodec.encode(updated)).apply()
    }
    var textPresetName by remember { mutableStateOf("") }
    var textPresetSearchQuery by remember { mutableStateOf("") }
    var savedTextPresets by remember {
        mutableStateOf(com.example.data.SavedTextEffectPresetCodec.decode(
            context.getSharedPreferences("akki_text_effect_presets", Context.MODE_PRIVATE)
                .getString("saved_presets", "[]") ?: "[]"
        ))
    }
    fun persistTextPresets(updated: List<com.example.data.SavedTextEffectPreset>) {
        savedTextPresets = updated
        context.getSharedPreferences("akki_text_effect_presets", Context.MODE_PRIVATE)
            .edit().putString("saved_presets", com.example.data.SavedTextEffectPresetCodec.encode(updated)).apply()
    }
    var showSaveAnimationPresetDialog by remember { mutableStateOf(false) }
    var animationPresetName by remember { mutableStateOf("") }
    var previewingAnimationPreset by remember { mutableStateOf<com.example.data.SavedTextAnimationPreset?>(null) }
    var presetPreviewPlayheadMs by remember { mutableLongStateOf(0L) }
    var presetPreviewReplayNonce by remember { mutableIntStateOf(0) }
    val presetPreviewText = layers.firstOrNull { it.id == selectedId }?.textContent.orEmpty()
    LaunchedEffect(previewingAnimationPreset, presetPreviewText, presetPreviewReplayNonce) {
        val preset = previewingAnimationPreset ?: return@LaunchedEffect
        presetPreviewPlayheadMs = 0L
        val unitCount = if (preset.mode == "WORD") {
            Regex("\\S+").findAll(presetPreviewText).count()
        } else {
            presetPreviewText.codePointCount(0, presetPreviewText.length)
        }
        val totalMs = (preset.startDelayMs + preset.durationMs +
            preset.staggerMs * (unitCount - 1).coerceAtLeast(0)).coerceAtMost(60_000L)
        while (presetPreviewPlayheadMs < totalMs) {
            kotlinx.coroutines.delay(16L)
            presetPreviewPlayheadMs = (presetPreviewPlayheadMs + 16L).coerceAtMost(totalMs)
        }
    }
    var showRenameAnimationPresetDialog by remember { mutableStateOf(false) }
    var renameAnimationPresetIndex by remember { mutableIntStateOf(-1) }
    var renameAnimationPresetName by remember { mutableStateOf("") }
    var savedAnimationPresets by remember {
        mutableStateOf(com.example.data.SavedTextAnimationPresetCodec.decode(
            context.getSharedPreferences("akki_text_animation_presets", Context.MODE_PRIVATE)
                .getString("saved_presets", "[]") ?: "[]"
        ))
    }
    fun persistAnimationPresets(updated: List<com.example.data.SavedTextAnimationPreset>) {
        savedAnimationPresets = updated
        context.getSharedPreferences("akki_text_animation_presets", Context.MODE_PRIVATE)
            .edit().putString("saved_presets", com.example.data.SavedTextAnimationPresetCodec.encode(updated)).apply()
    }
    val densityScale = androidx.compose.ui.platform.LocalDensity.current.density
    val wallpaperPrefs = remember { context.getSharedPreferences(com.example.wallpaper.AkkiWallpaperService.PREFS, android.content.Context.MODE_PRIVATE) }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val target = importValidatedImageAsset(context, uri, "background")
            backgroundAssetPath = target.absolutePath
            onUpdateCanvas(canvas.copy(backgroundAssetPath = backgroundAssetPath))
            wallpaperPrefs.edit().putString("background_asset", backgroundAssetPath).apply()
            android.widget.Toast.makeText(context, "Background image imported", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure {
            android.widget.Toast.makeText(context, it.message ?: "Image import failed", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    val componentExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) runCatching {
            val count = context.contentResolver.openOutputStream(uri)?.use { output ->
                com.example.data.SavedComponentArchive.export(savedComponents, output)
            } ?: error("Could not create component ZIP")
            android.widget.Toast.makeText(context, "Exported $count component(s)", android.widget.Toast.LENGTH_LONG).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Component export failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    val componentImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val imported = context.contentResolver.openInputStream(uri)?.use { com.example.data.SavedComponentArchive.import(it) }
                ?: error("Could not read component ZIP")
            val merged = savedComponents.toMutableList()
            imported.forEach { item ->
                var name = item.name
                var suffix = 2
                while (merged.any { it.name.equals(name, ignoreCase = true) }) {
                    name = "${item.name} (${suffix++})"
                }
                merged.add(item.copy(name = name))
            }
            persistComponents(merged)
            android.widget.Toast.makeText(context, "Imported ${imported.size} component(s)", android.widget.Toast.LENGTH_LONG).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Component import failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    val assetBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) runCatching {
            val count = context.contentResolver.openOutputStream(uri)?.use { output ->
                com.example.data.AssetLibraryBackup.writeBackup(File(context.filesDir, "project_assets"), output)
            } ?: error("Could not create backup file")
            android.widget.Toast.makeText(context, "$count asset(s) backed up", android.widget.Toast.LENGTH_LONG).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Backup failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    val selectedAssetsExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) runCatching {
            val selectedFiles = selectedAssetPaths.map { File(it) }
            val count = context.contentResolver.openOutputStream(uri)?.use { output ->
                com.example.data.AssetLibraryBackup.writeSelectedAssets(selectedFiles, output)
            } ?: error("Could not create selected-assets ZIP")
            android.widget.Toast.makeText(context, "Exported $count selected asset(s)", android.widget.Toast.LENGTH_LONG).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Selected export failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    val assetRestorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val result = context.contentResolver.openInputStream(uri)?.use { input ->
                com.example.data.AssetLibraryBackup.restoreBackup(input, File(context.filesDir, "project_assets"))
            } ?: error("Could not read backup file")
            assetRefresh++
            selectedAssetPaths = emptySet()
            android.widget.Toast.makeText(context, "Restored ${result.restored}; skipped ${result.skipped}", android.widget.Toast.LENGTH_LONG).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Restore failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    var favoriteAssetPaths by remember {
        mutableStateOf(context.getSharedPreferences("akki_asset_library", Context.MODE_PRIVATE)
            .getStringSet("favorites", emptySet())?.toSet() ?: emptySet())
    }
    var showFavoritesOnly by remember { mutableStateOf(false) }
    val assetLibraryPrefs = remember { context.getSharedPreferences("akki_asset_library", Context.MODE_PRIVATE) }
    var assetCollections by remember {
        mutableStateOf(assetLibraryPrefs.getStringSet("collections", emptySet())?.toSet()?.sorted() ?: emptyList())
    }
    var activeAssetCollection by remember { mutableStateOf("All assets") }
    var showCreateAssetCollection by remember { mutableStateOf(false) }
    var assetCollectionName by remember { mutableStateOf("") }
    var showManageAssetCollections by remember { mutableStateOf(false) }
    var renameAssetCollection by remember { mutableStateOf<String?>(null) }
    var renameAssetCollectionName by remember { mutableStateOf("") }
    var deleteAssetCollection by remember { mutableStateOf<String?>(null) }
    var showMoveAssetCollectionMenu by remember { mutableStateOf(false) }
    fun collectionMembers(name: String): Set<String> =
        assetLibraryPrefs.getStringSet("collection_${name}", emptySet())?.toSet() ?: emptySet()
    fun persistAssetCollections(updated: List<String>) {
        assetCollections = updated.distinct().sorted()
        assetLibraryPrefs.edit().putStringSet("collections", assetCollections.toSet()).apply()
    }
    fun persistAssetFavorites(updated: Set<String>) {
        favoriteAssetPaths = updated
        context.getSharedPreferences("akki_asset_library", Context.MODE_PRIVATE)
            .edit().putStringSet("favorites", updated).apply()
    }
    val multiAssetImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        var imported = 0
        uris.forEach { uri ->
            runCatching { importValidatedImageAsset(context, uri, "asset"); imported++ }
        }
        if (imported > 0) assetRefresh++
        android.widget.Toast.makeText(context, "Imported $imported of ${uris.size} asset(s)", android.widget.Toast.LENGTH_LONG).show()
    }
    val libraryImportPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            importValidatedImageAsset(context, uri, "asset")
            assetRefresh++
            android.widget.Toast.makeText(context, "Added to Asset Library", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Asset import failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    val replaceAssetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val current = replaceAsset
        if (uri != null && current != null) runCatching {
            val imported = importValidatedImageAsset(context, uri, "replacement")
            val result = com.example.data.AssetLibraryRepository.replace(current, imported, layers, backgroundAssetPath)
            onReplaceLayers(result.layers)
            if (result.backgroundAssetPath != backgroundAssetPath) {
                backgroundAssetPath = result.backgroundAssetPath
                onUpdateCanvas(canvas.copy(backgroundAssetPath = backgroundAssetPath))
                wallpaperPrefs.edit().putString("background_asset", backgroundAssetPath).apply()
            }
            assetRefresh++
            android.widget.Toast.makeText(context, "Asset replaced", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Replace failed", android.widget.Toast.LENGTH_LONG).show() }
        replaceAsset = null
    }
    val repairMissingAssetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val missing = repairMissingAsset
        if (uri != null && missing != null) runCatching {
            val imported = importValidatedImageAsset(context, uri, "repaired")
            val result = com.example.data.AssetLibraryRepository.repairMissing(missing, imported, layers, backgroundAssetPath)
            onReplaceLayers(result.layers)
            if (result.backgroundAssetPath != backgroundAssetPath) {
                backgroundAssetPath = result.backgroundAssetPath
                onUpdateCanvas(canvas.copy(backgroundAssetPath = backgroundAssetPath))
                wallpaperPrefs.edit().putString("background_asset", backgroundAssetPath).apply()
            }
            assetRefresh++
            selectedAssetPath = null
            android.widget.Toast.makeText(context, "Missing asset references repaired", android.widget.Toast.LENGTH_LONG).show()
        }.onFailure {
            android.widget.Toast.makeText(context, it.message ?: "Asset repair failed", android.widget.Toast.LENGTH_LONG).show()
        }
        repairMissingAsset = null
    }
    val assetPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val target = importValidatedImageAsset(context, uri, "asset")
            val format = com.example.data.ImageAssetValidator.detectFormat(target)
                ?: error("Unsupported or invalid image file")
            val isGif = format.animated
            onAddLayer(LayerModel(id = System.nanoTime().toString(), name = if (isGif) "Animated Image" else "Image", type = if (isGif) LayerType.GIF else LayerType.IMAGE, x = 60f, y = 100f, width = 200f, height = 180f, assetPath = target.absolutePath))
            android.widget.Toast.makeText(context, if (isGif) "Animated GIF imported" else "Image imported", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure {
            android.widget.Toast.makeText(context, it.message ?: "Image import failed", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    val exportAnimationPresets = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                output.write(com.example.data.SavedTextAnimationPresetCodec.encode(savedAnimationPresets).toByteArray(Charsets.UTF_8))
            } ?: error("Unable to write preset file")
            android.widget.Toast.makeText(context, "Animation presets exported", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Export failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    val importAnimationPresets = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val json = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Unable to read preset file")
            val imported = com.example.data.SavedTextAnimationPresetCodec.decode(json)
            require(imported.isNotEmpty()) { "No valid animation presets found in this file" }
            val beforeCount = savedAnimationPresets.size
            val merged = (savedAnimationPresets + imported).distinctBy { it.name.lowercase() }
            val addedCount = merged.size - beforeCount
            persistAnimationPresets(merged)
            android.widget.Toast.makeText(context, "Imported $addedCount new preset(s)", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Import failed", android.widget.Toast.LENGTH_LONG).show() }
    }

    val exportTextPresets = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                output.write(com.example.data.SavedTextEffectPresetCodec.encode(savedTextPresets).toByteArray(Charsets.UTF_8))
            } ?: error("Unable to write preset file")
            android.widget.Toast.makeText(context, "Text effect presets exported", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Export failed", android.widget.Toast.LENGTH_LONG).show() }
    }
    val importTextPresets = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val json = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Unable to read preset file")
            val imported = com.example.data.SavedTextEffectPresetCodec.decode(json)
            require(imported.isNotEmpty()) { "No valid text effect presets found in this file" }
            val beforeCount = savedTextPresets.size
            val merged = com.example.data.mergeTextEffectPresets(savedTextPresets, imported)
            val addedCount = merged.size - beforeCount
            persistTextPresets(merged)
            android.widget.Toast.makeText(context, "Imported $addedCount new text preset(s)", android.widget.Toast.LENGTH_SHORT).show()
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Import failed", android.widget.Toast.LENGTH_LONG).show() }
    }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val targetLayer = layers.firstOrNull { it.id == selectedId }
        if (uri != null && targetLayer != null) runCatching {
            val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex) else null
            } ?: "Imported Font"
            val extension = displayName.substringAfterLast('.', "").lowercase()
            require(extension == "ttf" || extension == "otf") { "Please choose a TTF or OTF font file" }
            val directory = File(context.filesDir, "project_assets/fonts").apply { mkdirs() }
            val destination = File(directory, "font_" + java.util.UUID.randomUUID().toString().replace("-", "") + "." + extension)
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var totalBytes = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            require(totalBytes <= FontAssetValidator.MAX_FONT_BYTES) {
                                "Font file exceeds 32 MB"
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                } ?: error("Unable to read selected font")
                require(FontAssetValidator.isValid(destination)) { "Invalid TTF/OTF font file" }
                onUpdateLayer(targetLayer.copy(fontAssetPath = destination.absolutePath, fontAssetId = destination.nameWithoutExtension, fontName = displayName.substringBeforeLast('.')))
            } catch (error: Exception) {
                destination.delete()
                throw error
            }
        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Could not import font", android.widget.Toast.LENGTH_LONG).show() }
    }

    val selected = layers.firstOrNull { it.id == selectedId }

    fun duplicateSelection(source: List<LayerModel>) {
        if (source.isEmpty()) return
        val clones = source.mapIndexed { index, layer ->
            layer.copy(
                id = "copy_${System.nanoTime()}_${index}",
                name = layer.name + " copy",
                x = (layer.x + 18f).coerceAtMost((320f - layer.width).coerceAtLeast(0f)),
                y = (layer.y + 18f).coerceAtMost((640f - layer.height).coerceAtLeast(0f)),
                groupId = ""
            )
        }
        onReplaceLayers(layers + clones)
        groupSelection = clones.map { it.id }.toSet()
        selectedId = clones.lastOrNull()?.id
    }

    fun distributeSelection(horizontal: Boolean) {
        val targets = layers.filter { it.id in groupSelection }
        val positions = GroupLayout.distributePositions(targets, horizontal)
        if (positions.isEmpty()) return
        onReplaceLayers(layers.map { layer ->
            positions[layer.id]?.let { (x, y) -> layer.copy(
                x = x.coerceIn(0f, (320f - layer.width).coerceAtLeast(0f)),
                y = y.coerceIn(0f, (640f - layer.height).coerceAtLeast(0f))
            ) } ?: layer
        })
    }

    fun alignGroupSelection(mode: String) {
        val targets = layers.filter { it.id in groupSelection }
        if (targets.size < 2) return
        val left = targets.minOf { it.x }
        val top = targets.minOf { it.y }
        val right = targets.maxOf { it.x + it.width }
        val bottom = targets.maxOf { it.y + it.height }
        val centerX = (left + right) / 2f
        val centerY = (top + bottom) / 2f
        targets.filterNot { it.isLocked }.forEach { layer ->
            val next = when (mode) {
                "LEFT" -> layer.copy(x = left)
                "CENTER_X" -> layer.copy(x = centerX - layer.width / 2f)
                "RIGHT" -> layer.copy(x = right - layer.width)
                "TOP" -> layer.copy(y = top)
                "CENTER_Y" -> layer.copy(y = centerY - layer.height / 2f)
                "BOTTOM" -> layer.copy(y = bottom - layer.height)
                else -> layer
            }
            onUpdateLayer(next.copy(
                x = next.x.coerceIn(0f, (320f - next.width).coerceAtLeast(0f)),
                y = next.y.coerceIn(0f, (640f - next.height).coerceAtLeast(0f))
            ))
        }
    }
    var isAnimationPlaying by remember { mutableStateOf(false) }
    var animationReversePlayback by remember { mutableStateOf(false) }

    LaunchedEffect(isAnimationPlaying, animationReversePlayback, activeTab, selected?.id, selected?.animationDuration, selected?.animationLoop, selected?.animationRepeatCount, selected?.animationAutoReverse, selected?.animationDelay) {
        if (isAnimationPlaying && activeTab == EditorTab.ANIMATIONS) {
            val layer = selected
            val duration = (layer?.animationDuration ?: 3000L).coerceAtLeast(1L)
            val repeatLimit = (layer?.animationRepeatCount ?: 0).coerceAtLeast(0)
            val loopEnabled = layer?.animationLoop == true
            val autoReverse = layer?.animationAutoReverse == true
            val delayMs = (layer?.animationDelay ?: 0L).coerceAtLeast(0L)
            var completedCycles = 0
            var reverse = animationReversePlayback
            if (delayMs > 0L) delay(delayMs.coerceAtMost(60_000L))
            while (isAnimationPlaying) {
                delay(16L)
                val next = if (reverse) animationPlayheadMs - 16L else animationPlayheadMs + 16L
                when {
                    next < 0L || next >= duration -> {
                        completedCycles++
                        if (ProjectRuntime.shouldStopAnimation(loopEnabled, repeatLimit, completedCycles)) {
                            animationPlayheadMs = if (reverse) 0L else duration
                            isAnimationPlaying = false
                        } else {
                            if (autoReverse) reverse = !reverse
                            animationPlayheadMs = if (reverse) duration else 0L
                        }
                    }
                    else -> animationPlayheadMs = next
                }
            }
        }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runCatching {
            val document = ProjectDocument(layers = layers, globals = globals, flows = flows, canvas = canvas)
            context.contentResolver.openOutputStream(uri)?.let { output ->
                ProjectBundleCodec.write(document, context.filesDir, output)
            }
        }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val destination = File(context.filesDir, "project_assets/imported").apply { mkdirs() }
            val imported = context.contentResolver.openInputStream(uri)?.use { input ->
                ProjectBundleCodec.read(input, destination)
            } ?: error("Could not read project archive")
            onReplaceLayers(imported.layers)
            onUpdateGlobals(imported.globals)
            onUpdateFlows(imported.flows)
            onUpdateCanvas(imported.canvas)
            backgroundAssetPath = imported.canvas.backgroundAssetPath
            wallpaperPrefs.edit().putString("background_asset", imported.canvas.backgroundAssetPath).apply()
            selectedId = imported.layers.firstOrNull()?.id
        }
    }

    Scaffold(
        containerColor = Color(0xFF303030),
        topBar = {
            TopAppBar(
                title = { Column { Text(projectName, fontSize = 16.sp, fontWeight = FontWeight.Bold); Text("LOCK SCREEN EDITOR", fontSize = 9.sp, color = Color(0xFFE6E6E6), letterSpacing = 1.4.sp) } },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { undo() }, enabled = historyCursor > 0) { Icon(Icons.Default.Undo, "Undo", tint = if (historyCursor > 0) Color(0xFFE6E6E6) else Color.Gray) }
                    IconButton(onClick = { redo() }, enabled = historyCursor < history.lastIndex) { Icon(Icons.Default.Redo, "Redo", tint = if (historyCursor < history.lastIndex) Color(0xFFE6E6E6) else Color.Gray) }
                    IconButton(onClick = { zoom = (zoom - 0.1f).coerceAtLeast(0.5f) }) { Icon(Icons.Default.ZoomOut, "Zoom out") }
                    Text((zoom * 100).roundToInt().toString() + "%", color = Color(0xFFE6E6E6), fontSize = 10.sp)
                    IconButton(onClick = { zoom = (zoom + 0.1f).coerceAtMost(1.5f) }) { Icon(Icons.Default.ZoomIn, "Zoom in") }
                    IconButton(onClick = { importPicker.launch(arrayOf("application/zip", "application/octet-stream")) }) { Icon(Icons.Default.FileOpen, "Import project", tint = Color(0xFFE6E6E6)) }
                    IconButton(onClick = { exportPicker.launch(projectName + ".akki.zip") }) { Icon(Icons.Default.FileDownload, "Export project", tint = Color(0xFFE6E6E6)) }
                    IconButton(onClick = { showAddDialog = true }) { Icon(Icons.Default.Add, "Add item", tint = Color(0xFFE6E6E6)) }
                    IconButton(onClick = { assetPicker.launch(arrayOf("image/*")) }) { Icon(Icons.Default.Image, "Import image/GIF", tint = Color(0xFFE6E6E6)) }
                    IconButton(onClick = { if (selected != null && selected.type in setOf(LayerType.TEXT, LayerType.MORPHING_TEXT, LayerType.SERIES, LayerType.COMPONENT, LayerType.CLOCK)) fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/octet-stream", "*/*")) }) { Icon(Icons.Default.FontDownload, "Import TTF/OTF font", tint = if (selected?.fontAssetPath?.isNotBlank() == true) Color(0xFFB388FF) else Color(0xFFE6E6E6)) }
                    IconButton(onClick = { showFontLibrary = true }) { Icon(Icons.Default.CollectionsBookmark, "My Font Library", tint = Color(0xFFE6E6E6)) }
                    IconButton(onClick = { if (selected != null) showProperties = true }) { Icon(Icons.Default.Tune, "Object properties", tint = Color(0xFFE6E6E6)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF424242))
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
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Color(0xFFE6E6E6), selectedTextColor = Color(0xFFE6E6E6), indicatorColor = Color(0xFFE6E6E6).copy(alpha = 0.12f))
                    )
                }
            }
        }
    ) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).background(Color(0xFF090B12))) {
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().background(Color(0xFF303030)),
                contentAlignment = Alignment.Center
            ) {
                val frameWidth = minOf(maxWidth - 24.dp, (maxHeight - 16.dp) / 2f).coerceAtLeast(120.dp)
                val scale = (frameWidth / 320.dp) * zoom
                val stackPositions = remember(layers) { GroupLayout.stackPositions(layers) }
                Box(Modifier.width(frameWidth).height(frameWidth * 2f).clip(RoundedCornerShape(2.dp)).background(background).border(1.dp, Color(0xFFE6E6E6).copy(alpha = 0.35f), RoundedCornerShape(22.dp))) {
                    Box(Modifier.width(320.dp).height(640.dp).graphicsLayer(scaleX = scale, scaleY = scale, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f))) {
                        if (backgroundAssetPath.isNotBlank()) {
                            AsyncImage(
                                model = File(backgroundAssetPath),
                                contentDescription = "Project background",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop
                            )
                        }
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                            if (gridSnapEnabled) {
                                val step = gridSize.coerceAtLeast(2).toFloat()
                                var x = 0f
                                while (x <= size.width) {
                                    drawLine(Color.White.copy(alpha = 0.10f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), 0.5f)
                                    x += step
                                }
                                var y = 0f
                                while (y <= size.height) {
                                    drawLine(Color.White.copy(alpha = 0.10f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 0.5f)
                                    y += step
                                }
                            }
                            activeSnapGuides.vertical.forEach { guide ->
                                val px = guide / 320f * size.width
                                drawLine(Color(0xFF80CBC4), androidx.compose.ui.geometry.Offset(px, 0f), androidx.compose.ui.geometry.Offset(px, size.height), 2f)
                            }
                            activeSnapGuides.horizontal.forEach { guide ->
                                val py = guide / 640f * size.height
                                drawLine(Color(0xFF80CBC4), androidx.compose.ui.geometry.Offset(0f, py), androidx.compose.ui.geometry.Offset(size.width, py), 2f)
                            }
                        }
                        layers.forEach { layer ->
                            if (!layer.isHidden) {
                                val isSelected = layer.id == selectedId
                                val layoutPosition = stackPositions[layer.id]
                                val displayX = layoutPosition?.first ?: layer.x
                                val displayY = layoutPosition?.second ?: layer.y
                                val previewX = ProjectRuntime.keyframeValue(layer.keyframes, "x", animationPlayheadMs) ?: displayX
                                val previewY = ProjectRuntime.keyframeValue(layer.keyframes, "y", animationPlayheadMs) ?: displayY
                                val previewScale = (ProjectRuntime.keyframeValue(layer.keyframes, "scale", animationPlayheadMs) ?: layer.scale).coerceIn(0.01f, 10f)
                                val previewAlpha = (ProjectRuntime.keyframeValue(layer.keyframes, "alpha", animationPlayheadMs) ?: layer.alpha).coerceIn(0f, 1f)
                                val previewRotation = ProjectRuntime.keyframeValue(layer.keyframes, "rotation", animationPlayheadMs) ?: layer.rotation
                                Box(
                                    Modifier.offset { IntOffset(previewX.roundToInt(), previewY.roundToInt()) }
                                        .size(layer.width.dp, layer.height.dp)
                                        .graphicsLayer(rotationZ = previewRotation, scaleX = previewScale, scaleY = previewScale, alpha = previewAlpha)
                                        .background(if (layer.type == LayerType.SHAPE_RECT || layer.type == LayerType.SHAPE_CIRCLE) layerColor(layer.colorHex) else Color.Transparent, RoundedCornerShape(if (layer.type == LayerType.SHAPE_CIRCLE) 100.dp else 6.dp))
                                        .then(if (isSelected) Modifier.border(1.5.dp, Color(0xFFE6E6E6), RoundedCornerShape(6.dp)) else Modifier)
                                         .clickable {
                                            // In edit mode taps select objects; configured actions run only on the applied wallpaper.
                                            selectedId = layer.id
                                        }
                                        .pointerInput(layer.id, layer.x, layer.y, layer.isLocked) {
                                            detectDragGestures(
                                                onDragEnd = { activeSnapGuides = SnapGuides() },
                                                onDragCancel = { activeSnapGuides = SnapGuides() }
                                            ) { change, drag ->
                                                change.consume()
                                                selectedId = layer.id
                                                if (!layer.isLocked) {
                                                    val canvasScale = scale.coerceAtLeast(0.01f)
                                                    val dx = drag.x / densityScale / canvasScale
                                                    val dy = drag.y / densityScale / canvasScale
                                                    val moving = when {
                                                        layer.id in groupSelection && groupSelection.size > 1 -> layers.filter { it.id in groupSelection && !it.isLocked }
                                                        layer.groupId.isNotBlank() -> layers.filter { it.groupId == layer.groupId && !it.isLocked }
                                                        else -> listOf(layer)
                                                    }
                                                    val movingIds = moving.map { it.id }.toSet()
                                                    val snap = SnapLayout.snapTranslation(
                                                        moving = moving,
                                                        deltaX = dx,
                                                        deltaY = dy,
                                                        others = layers.filter { it.id !in movingIds && !it.isHidden },
                                                        gridSize = gridSize.toFloat(),
                                                        threshold = 6f,
                                                        snapToGrid = gridSnapEnabled,
                                                        snapToObjects = alignmentGuidesEnabled
                                                    )
                                                    activeSnapGuides = snap.guides
                                                    moving.forEach { member ->
                                                        onUpdateLayer(member.copy(
                                                            x = (member.x + snap.deltaX).coerceIn(0f, (320f - member.width).coerceAtLeast(0f)),
                                                            y = (member.y + snap.deltaY).coerceIn(0f, (640f - member.height).coerceAtLeast(0f))
                                                        ))
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected && !layer.isLocked) {
                                        // Corner grips resize from the opposite anchored corner.
                                        @Composable
                                        fun resizeGrip(alignment: Alignment, horizontalSign: Float, verticalSign: Float) {
                                            Box(
                                                Modifier.align(alignment).size(18.dp)
                                                    .background(Color(0xFFE6E6E6), RoundedCornerShape(5.dp))
                                                    .border(1.dp, Color(0xFF202020), RoundedCornerShape(5.dp))
                                                    .pointerInput(layer.id, layer.width, layer.height, layer.x, layer.y) {
                                                        detectDragGestures { change, amount ->
                                                            change.consume()
                                                            val factor = scale.coerceAtLeast(0.01f) * densityScale
                                                            val dw = amount.x / factor * horizontalSign
                                                            val dh = amount.y / factor * verticalSign
                                                            val newWidth = (layer.width + dw).coerceIn(12f, 320f)
                                                            val newHeight = (layer.height + dh).coerceIn(12f, 640f)
                                                            val nextX = if (horizontalSign < 0f) layer.x + layer.width - newWidth else layer.x
                                                            val nextY = if (verticalSign < 0f) layer.y + layer.height - newHeight else layer.y
                                                            onUpdateLayer(layer.copy(x = nextX, y = nextY, width = newWidth, height = newHeight))
                                                        }
                                                    }
                                            )
                                        }
                                        resizeGrip(Alignment.TopStart, -1f, -1f)
                                        resizeGrip(Alignment.TopEnd, 1f, -1f)
                                        resizeGrip(Alignment.BottomStart, -1f, 1f)
                                        resizeGrip(Alignment.BottomEnd, 1f, 1f)
                                        Box(
                                            Modifier.align(Alignment.TopCenter).offset(y = (-25).dp)
                                                .size(18.dp).background(Color(0xFF80CBC4), RoundedCornerShape(50))
                                                .border(1.dp, Color(0xFF202020), RoundedCornerShape(50))
                                                .pointerInput(layer.id, layer.rotation) {
                                                    detectDragGestures { change, amount ->
                                                        change.consume()
                                                        onUpdateLayer(layer.copy(rotation = (layer.rotation + amount.x / densityScale / scale.coerceAtLeast(0.01f) * 1.2f) % 360f))
                                                    }
                                                }
                                        )
                                    }
                                    when (layer.type) {
                                        LayerType.TEXT, LayerType.MORPHING_TEXT, LayerType.SERIES -> AndroidView(
                                            factory = { StyledTextPreviewView(it) },
                                            update = { it.setLayer(layer, animationPlayheadMs) },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        LayerType.COMPONENT -> ComponentLayerPreview(layer)
                                        LayerType.CLOCK -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date()), color = Color.White, fontSize = layer.fontSize.sp)
                                            Text(java.text.SimpleDateFormat("EEE, dd MMM", java.util.Locale.getDefault()).format(java.util.Date()), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                                        }
                                        LayerType.IMAGE -> AsyncImage(
                                            model = File(layer.assetPath),
                                            contentDescription = layer.name,
                                            contentScale = when (layer.imageContentMode) { "FIT_CENTER" -> androidx.compose.ui.layout.ContentScale.Fit; "CENTER_CROP" -> androidx.compose.ui.layout.ContentScale.Crop; else -> androidx.compose.ui.layout.ContentScale.FillBounds },
                                            modifier = Modifier.fillMaxSize()
                                                .clip(RoundedCornerShape(layer.cornerRadius.coerceAtLeast(0f).dp))
                                                .then(if (layer.borderWidth > 0f && layer.borderColor.isNotBlank() && layer.borderColor != "#00000000") Modifier.border(layer.borderWidth.dp, layerColor(layer.borderColor), RoundedCornerShape(layer.cornerRadius.coerceAtLeast(0f).dp)) else Modifier)
                                        )
                                        LayerType.GIF -> if (layer.assetPath.isNotBlank()) AndroidView(
                                            factory = { GifPreviewView(it, layer) },
                                            update = { it.setLayer(layer) },
                                            modifier = Modifier.fillMaxSize()
                                                .clip(RoundedCornerShape(layer.cornerRadius.coerceAtLeast(0f).dp))
                                                .then(if (layer.borderWidth > 0f && layer.borderColor.isNotBlank() && layer.borderColor != "#00000000") Modifier.border(layer.borderWidth.dp, layerColor(layer.borderColor), RoundedCornerShape(layer.cornerRadius.coerceAtLeast(0f).dp)) else Modifier)
                                        )
                                        LayerType.SHAPE_RECT -> Box(Modifier.fillMaxSize().background(layerColor(layer.colorHex)))
                                        LayerType.SHAPE_CIRCLE -> Box(Modifier.fillMaxSize().clip(RoundedCornerShape(100)).background(layerColor(layer.colorHex)))
                                        LayerType.SHAPE_PATH -> AndroidView(factory = { SvgPathPreviewView(it, layer) }, update = { it.setLayer(layer) }, modifier = Modifier.fillMaxSize())
                                        LayerType.PROGRESS -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            val previewValue = ProgressLayerPreviewValue(layer)
                                            val fraction = com.example.data.ProgressLayerStyle.fraction(previewValue, layer.progressMax)
                                            if (layer.progressStyle == "RADIAL") {
                                                Canvas(Modifier.fillMaxSize()) {
                                                    val stroke = layer.borderWidth.coerceIn(1f, 30f).dp.toPx()
                                                    val diameter = size.minDimension - stroke
                                                    val topLeft = androidx.compose.ui.geometry.Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                                                    val arcSize = androidx.compose.ui.geometry.Size(diameter, diameter)
                                                    drawArc(layerColor(layer.borderColor), -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                                                    drawArc(layerColor(layer.progressColor), -90f, 360f * fraction, false, topLeft, arcSize, style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                                                }
                                                if (layer.progressShowPercentage) Text(com.example.data.ProgressLayerStyle.displayLabel(previewValue, layer.progressMax, layer.progressDisplayMode, layer.progressPrefix, layer.progressSuffix, layer.progressPrecision), color = layerColor(layer.progressColor), fontSize = 12.sp)
                                            } else {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                                    Box(Modifier.fillMaxWidth().height(layer.borderWidth.coerceIn(1f, 30f).dp).background(layerColor(layer.borderColor), RoundedCornerShape(100.dp))) {
                                                        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(layerColor(layer.progressColor), RoundedCornerShape(100.dp)))
                                                    }
                                                    if (layer.progressShowPercentage) Text(com.example.data.ProgressLayerStyle.displayLabel(previewValue, layer.progressMax, layer.progressDisplayMode, layer.progressPrefix, layer.progressSuffix, layer.progressPrecision), color = layerColor(layer.progressColor), fontSize = 12.sp)
                                                }
                                            }
                                        }
                                        LayerType.ICON -> Text(layer.textContent.ifBlank { "★" }, color = layerColor(layer.colorHex), fontSize = layer.fontSize.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxSize())
                                        LayerType.GROUP_OVERLAP -> Box(Modifier.fillMaxSize().border(1.dp, Color.LightGray, RoundedCornerShape(4.dp)))
                                        LayerType.GROUP_STACK -> Column(Modifier.fillMaxSize()) { Text("Stack group", color = Color.White, fontSize = 10.sp) }
                                        LayerType.WEATHER -> WeatherLayerPreview(layer)
                                        LayerType.CALENDAR -> CalendarLayerPreview(layer)
                                        LayerType.BATTERY -> BatteryLayerPreview()
                                        LayerType.MUSIC -> MusicLayerPreview()
                                        else -> Text(layer.name, color = Color.White, fontSize = 12.sp)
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
                        EditorTab.ASSETS -> {
                            val assetItems = remember(assetRefresh, layers, backgroundAssetPath, assetSearch, assetFilter, assetSort) {
                                com.example.data.AssetLibraryRepository.list(
                                    File(context.filesDir, "project_assets"), layers, backgroundAssetPath,
                                    assetSearch, assetFilter, assetSort
                                )
                            }
                            val assetStorageStats = remember(assetRefresh) {
                                com.example.data.AssetLibraryRepository.storageStats(File(context.filesDir, "project_assets"))
                            }
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF202632)).padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Storage ${assetStorageStats.formattedSize}", color = Color.White, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                Text("${assetStorageStats.validImages} valid", color = Color.LightGray, fontSize = 9.sp)
                                Text("${assetStorageStats.totalFiles} files", color = Color.LightGray, fontSize = 9.sp)
                                Text("${assetStorageStats.animatedGifs} GIFs", color = Color(0xFF80CBC4), fontSize = 9.sp)
                                if (assetStorageStats.invalidFiles > 0) {
                                    Text("${assetStorageStats.invalidFiles} invalid", color = Color(0xFFFF8A80), fontSize = 9.sp)
                                }
                            }
                            val collectionPaths = if (activeAssetCollection == "All assets") null else collectionMembers(activeAssetCollection)
                            val collectionFilteredItems = if (collectionPaths == null) assetItems else assetItems.filter { it.file.absolutePath in collectionPaths }
                            val favoriteFilteredItems = collectionFilteredItems.filter { !showFavoritesOnly || it.file.absolutePath in favoriteAssetPaths }
                            val displayedAssetItems = when (assetQuickFilter) {
                                "USED" -> favoriteFilteredItems.filter { it.usageCount > 0 }
                                "UNUSED" -> favoriteFilteredItems.filter { !it.isMissing && it.format != null && it.usageCount == 0 }
                                "RECENT" -> favoriteFilteredItems.filter { !it.isMissing && it.format != null }
                                    .sortedByDescending { it.modifiedAt }.take(10)
                                else -> favoriteFilteredItems
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = assetSearch, onValueChange = { assetSearch = it },
                                    modifier = Modifier.weight(1f), singleLine = true,
                                    placeholder = { Text("Search assets") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                                IconButton(onClick = { multiAssetImportPicker.launch(arrayOf("image/*")) }) {
                                    Icon(Icons.Default.AddPhotoAlternate, "Import multiple assets", tint = Color.White)
                                }
                                IconButton(onClick = { assetRefresh++ }) {
                                    Icon(Icons.Default.Refresh, "Refresh assets", tint = Color.White)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                var collectionMenuExpanded by remember { mutableStateOf(false) }
                                Box {
                                    OutlinedButton(onClick = { collectionMenuExpanded = true }) {
                                        Icon(Icons.Default.FolderOpen, null)
                                        Text(activeAssetCollection, maxLines = 1, fontSize = 10.sp)
                                    }
                                    DropdownMenu(expanded = collectionMenuExpanded, onDismissRequest = { collectionMenuExpanded = false }) {
                                        DropdownMenuItem(text = { Text("All assets") }, onClick = {
                                            activeAssetCollection = "All assets"; collectionMenuExpanded = false
                                        })
                                        assetCollections.forEach { collection ->
                                            DropdownMenuItem(text = { Text(collection) }, onClick = {
                                                activeAssetCollection = collection; collectionMenuExpanded = false
                                            })
                                        }
                                    }
                                }
                                TextButton(onClick = { assetCollectionName = ""; showCreateAssetCollection = true }) {
                                    Icon(Icons.Default.CreateNewFolder, null)
                                    Text("New collection", fontSize = 10.sp)
                                }
                                TextButton(enabled = assetCollections.isNotEmpty(), onClick = { showManageAssetCollections = true }) {
                                    Icon(Icons.Default.Settings, null)
                                    Text("Manage", fontSize = 10.sp)
                                }
                                if (selectedAssetPaths.isNotEmpty()) {
                                    TextButton(onClick = {
                                        selectedAssetsExportPicker.launch("akki-selected-assets.zip")
                                    }) {
                                        Icon(Icons.Default.FileDownload, null, tint = Color(0xFF80CBC4))
                                        Text("Export selected", color = Color(0xFF80CBC4), fontSize = 10.sp)
                                    }
                                    Box {
                                        TextButton(onClick = { showMoveAssetCollectionMenu = true }) {
                                            Icon(Icons.Default.Folder, null)
                                            Text("Move to", fontSize = 10.sp)
                                        }
                                        DropdownMenu(expanded = showMoveAssetCollectionMenu, onDismissRequest = { showMoveAssetCollectionMenu = false }) {
                                            assetCollections.forEach { collection ->
                                                DropdownMenuItem(text = { Text(collection) }, onClick = {
                                                    val editor = assetLibraryPrefs.edit()
                                                    assetCollections.forEach { existingCollection ->
                                                        if (existingCollection != collection) {
                                                            val remaining = collectionMembers(existingCollection) - selectedAssetPaths
                                                            editor.putStringSet("collection_${existingCollection}", remaining)
                                                        }
                                                    }
                                                    val updated = collectionMembers(collection) + selectedAssetPaths
                                                    editor.putStringSet("collection_${collection}", updated).apply()
                                                    selectedAssetPaths = emptySet()
                                                    showMoveAssetCollectionMenu = false
                                                    assetRefresh++
                                                })
                                            }
                                            if (assetCollections.isEmpty()) DropdownMenuItem(text = { Text("Create a collection first") }, onClick = { showMoveAssetCollectionMenu = false })
                                        }
                                    }
                                }
                            }
                            if (showCreateAssetCollection) {
                                AlertDialog(
                                    onDismissRequest = { showCreateAssetCollection = false },
                                    title = { Text("New asset collection") },
                                    text = {
                                        OutlinedTextField(value = assetCollectionName, onValueChange = { assetCollectionName = it },
                                            label = { Text("Collection name") }, singleLine = true)
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            val name = assetCollectionName.trim()
                                            if (name.isNotBlank() && name !in assetCollections && name != "All assets") {
                                                persistAssetCollections(assetCollections + name)
                                                activeAssetCollection = name
                                            }
                                            showCreateAssetCollection = false
                                        }) { Text("Create") }
                                    },
                                    dismissButton = { TextButton(onClick = { showCreateAssetCollection = false }) { Text("Cancel") } }
                                )
                            }
                            if (showManageAssetCollections) {
                                AlertDialog(
                                    onDismissRequest = { showManageAssetCollections = false },
                                    title = { Text("Manage collections") },
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            assetCollections.forEach { collection ->
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(collection, modifier = Modifier.weight(1f), maxLines = 1)
                                                    TextButton(onClick = {
                                                        renameAssetCollection = collection
                                                        renameAssetCollectionName = collection
                                                    }) { Text("Rename") }
                                                    TextButton(onClick = {
                                                        deleteAssetCollection = collection
                                                        showManageAssetCollections = false
                                                    }) { Text("Delete", color = Color(0xFFFF8A80)) }
                                                }
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(onClick = { showManageAssetCollections = false }) { Text("Done") }
                                    }
                                )
                            }
                            val collectionToRename = renameAssetCollection
                            if (collectionToRename != null) {
                                AlertDialog(
                                    onDismissRequest = { renameAssetCollection = null },
                                    title = { Text("Rename collection") },
                                    text = {
                                        OutlinedTextField(
                                            value = renameAssetCollectionName,
                                            onValueChange = { renameAssetCollectionName = it },
                                            label = { Text("Collection name") },
                                            singleLine = true
                                        )
                                    },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            val newName = renameAssetCollectionName.trim()
                                            if (newName.isNotBlank() && newName != "All assets" &&
                                                (newName == collectionToRename || newName !in assetCollections)
                                            ) {
                                                val members = collectionMembers(collectionToRename)
                                                assetLibraryPrefs.edit()
                                                    .remove("collection_" + collectionToRename)
                                                    .putStringSet("collection_" + newName, members)
                                                    .apply()
                                                persistAssetCollections(assetCollections.map {
                                                    if (it == collectionToRename) newName else it
                                                })
                                                if (activeAssetCollection == collectionToRename) activeAssetCollection = newName
                                            }
                                            renameAssetCollection = null
                                        }) { Text("Save") }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { renameAssetCollection = null }) { Text("Cancel") }
                                    }
                                )
                            }
                            val collectionToDelete = deleteAssetCollection
                            if (collectionToDelete != null) {
                                AlertDialog(
                                    onDismissRequest = { deleteAssetCollection = null },
                                    title = { Text("Delete collection?") },
                                    text = { Text("Assets will remain in your library. Only the collection and its grouping will be removed.") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            assetLibraryPrefs.edit().remove("collection_" + collectionToDelete).apply()
                                            persistAssetCollections(assetCollections - collectionToDelete)
                                            if (activeAssetCollection == collectionToDelete) activeAssetCollection = "All assets"
                                            deleteAssetCollection = null
                                        }) { Text("Delete", color = Color(0xFFFF8A80)) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { deleteAssetCollection = null }) { Text("Cancel") }
                                    }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                                FilterChip(selected = showFavoritesOnly, onClick = { showFavoritesOnly = !showFavoritesOnly },
                                    label = { Text("Favorites", fontSize = 9.sp) })
                                listOf(
                                    com.example.data.AssetLibraryFilter.ALL to "All",
                                    com.example.data.AssetLibraryFilter.IMAGES to "Images",
                                    com.example.data.AssetLibraryFilter.GIFS to "GIFs",
                                    com.example.data.AssetLibraryFilter.INVALID to "Invalid"
                                ).forEach { (filter, label) ->
                                    FilterChip(selected = assetFilter == filter, onClick = { assetFilter = filter },
                                        label = { Text(label, fontSize = 9.sp) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                                listOf("ALL" to "All assets", "RECENT" to "Recent 10", "USED" to "Used", "UNUSED" to "Unused").forEach { (key, label) ->
                                    FilterChip(selected = assetQuickFilter == key, onClick = { assetQuickFilter = key },
                                        label = { Text(label, fontSize = 9.sp) })
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val selectedAssetItems = displayedAssetItems.filter { it.file.absolutePath in selectedAssetPaths }
                                val selectedAssetBytes = selectedAssetItems.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                                Text(
                                    if (selectedAssetItems.isEmpty()) "${displayedAssetItems.size} asset(s) · ${favoriteAssetPaths.size} favorite(s)"
                                    else "${selectedAssetItems.size} selected · " + android.text.format.Formatter.formatShortFileSize(context, selectedAssetBytes),
                                    color = if (selectedAssetItems.isEmpty()) Color.LightGray else Color(0xFF80CBC4),
                                    fontSize = 10.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { assetBackupPicker.launch("Akki-Assets-Backup.zip") }) {
                                    Text("Backup", color = Color(0xFF80CBC4), fontSize = 9.sp)
                                }
                                TextButton(onClick = { assetRestorePicker.launch(arrayOf("application/zip", "application/octet-stream")) }) {
                                    Text("Restore", color = Color(0xFF80CBC4), fontSize = 9.sp)
                                }
                                TextButton(onClick = {
                                    duplicateAssetGroups = com.example.data.AssetLibraryRepository.findDuplicates(File(context.filesDir, "project_assets"))
                                    showDuplicateAssets = true
                                }) { Text("Find duplicates", color = Color(0xFF80CBC4), fontSize = 9.sp) }
                                TextButton(onClick = {
                                    val visibleValidPaths = displayedAssetItems.filter { !it.isMissing && it.format != null }.map { it.file.absolutePath }.toSet()
                                    selectedAssetPaths = if (visibleValidPaths.isNotEmpty() && visibleValidPaths.all { it in selectedAssetPaths }) {
                                        selectedAssetPaths - visibleValidPaths
                                    } else {
                                        selectedAssetPaths + visibleValidPaths
                                    }
                                }) {
                                    Text(
                                        if (displayedAssetItems.filter { !it.isMissing && it.format != null }.isNotEmpty() &&
                                            displayedAssetItems.filter { !it.isMissing && it.format != null }.all { it.file.absolutePath in selectedAssetPaths }
                                        ) "Deselect visible" else "Select visible",
                                        color = Color(0xFF80CBC4), fontSize = 9.sp
                                    )
                                }
                                TextButton(onClick = {
                                    selectedAssetPaths = if (selectedAssetPaths.isNotEmpty()) emptySet()
                                    else displayedAssetItems.filter { !it.isMissing && it.format != null && it.usageCount == 0 }.map { it.file.absolutePath }.toSet()
                                }) { Text(if (selectedAssetPaths.isEmpty()) "Select unused" else "Clear", color = Color(0xFF80CBC4), fontSize = 9.sp) }
                                TextButton(enabled = selectedAssetPaths.isNotEmpty() && displayedAssetItems.filter { it.file.absolutePath in selectedAssetPaths }.all { !it.isMissing && it.format != null && it.usageCount == 0 }, onClick = {
                                    val targets = assetItems.filter { it.file.absolutePath in selectedAssetPaths }
                                    val deleted = targets.count { asset -> runCatching { com.example.data.AssetLibraryRepository.deleteUnused(asset.file, layers, backgroundAssetPath) }.getOrDefault(false) }
                                    selectedAssetPaths = emptySet()
                                    assetRefresh++
                                    android.widget.Toast.makeText(context, "$deleted asset(s) deleted", android.widget.Toast.LENGTH_SHORT).show()
                                }) { Text("Delete", color = Color(0xFFFF8A80), fontSize = 9.sp) }
                                Box {
                                    TextButton(onClick = { showAssetSortMenu = true }) {
                                        Icon(Icons.Default.Sort, null, tint = Color.White)
                                        Text("Sort", color = Color.White, fontSize = 10.sp)
                                    }
                                    DropdownMenu(expanded = showAssetSortMenu, onDismissRequest = { showAssetSortMenu = false }) {
                                        listOf(
                                            com.example.data.AssetLibrarySort.NAME to "Name",
                                            com.example.data.AssetLibrarySort.RECENT to "Recently modified",
                                            com.example.data.AssetLibrarySort.LARGEST to "Largest first",
                                            com.example.data.AssetLibrarySort.MOST_USED to "Most used"
                                        ).forEach { (sort, label) ->
                                            DropdownMenuItem(text = { Text(label) }, onClick = {
                                                assetSort = sort
                                                showAssetSortMenu = false
                                            })
                                        }
                                    }
                                }
                            }
                            LazyColumn(Modifier.heightIn(max = 125.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(displayedAssetItems, key = { it.file.absolutePath }) { asset ->
                                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF252B38)).padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(checked = asset.file.absolutePath in selectedAssetPaths,
                                            enabled = !asset.isMissing && asset.format != null,
                                            onCheckedChange = { checked -> selectedAssetPaths = if (checked) selectedAssetPaths + asset.file.absolutePath else selectedAssetPaths - asset.file.absolutePath })
                                        if (asset.format != null) {
                                            AsyncImage(model = asset.file, contentDescription = asset.displayName,
                                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(5.dp)))
                                        } else Icon(Icons.Default.BrokenImage, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(38.dp))
                                        Column(Modifier.weight(1f).padding(start = 7.dp)) {
                                            Text(asset.displayName, color = Color.White, fontSize = 11.sp, maxLines = 1)
                                            Text(when {
                                                asset.isMissing -> "Missing · referenced by ${asset.usageCount}"
                                                asset.format == null -> "Invalid file · ${asset.sizeBytes} bytes"
                                                else -> "${asset.extension.uppercase()} · ${asset.sizeBytes / 1024} KB · Used ${asset.usageCount}×"
                                            }, color = Color.LightGray, fontSize = 9.sp, maxLines = 1)
                                        }
                                        IconButton(onClick = {
                                            val path = asset.file.absolutePath
                                            persistAssetFavorites(if (path in favoriteAssetPaths) favoriteAssetPaths - path else favoriteAssetPaths + path)
                                        }) {
                                            Icon(if (asset.file.absolutePath in favoriteAssetPaths) Icons.Default.Star else Icons.Default.StarBorder,
                                                "Toggle favorite", tint = Color(0xFFFFD166))
                                        }
                                        if (asset.isMissing) {
                                            IconButton(onClick = {
                                                repairMissingAsset = asset.file
                                                repairMissingAssetPicker.launch(arrayOf("image/*"))
                                            }) { Icon(Icons.Default.Build, "Repair missing asset", tint = Color(0xFFFFD166)) }
                                        }
                                        IconButton(onClick = { selectedAssetPath = asset.file.absolutePath }) {
                                            Icon(Icons.Default.Info, "Asset details", tint = Color(0xFF80CBC4))
                                        }
                                        IconButton(enabled = !asset.isMissing && asset.format != null, onClick = {
                                            renameAsset = asset.file; renameAssetName = asset.displayName
                                        }) { Icon(Icons.Default.Edit, "Rename asset", tint = Color.White) }
                                        IconButton(enabled = !asset.isMissing && asset.format != null, onClick = {
                                            replaceAsset = asset.file
                                            replaceAssetPicker.launch(arrayOf("image/*"))
                                        }) { Icon(Icons.Default.Sync, "Replace asset", tint = Color.White) }
                                        IconButton(enabled = !asset.isMissing && asset.usageCount == 0, onClick = {
                                            runCatching {
                                                check(com.example.data.AssetLibraryRepository.deleteUnused(asset.file, layers, backgroundAssetPath)) {
                                                    "Unable to delete asset"
                                                }
                                                assetRefresh++
                                            }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Delete failed", android.widget.Toast.LENGTH_LONG).show() }
                                        }) { Icon(Icons.Default.Delete, "Delete unused asset", tint = if (asset.usageCount == 0) Color(0xFFFF8A80) else Color.Gray) }
                                    }
                                }
                            }
                            val selectedAsset = displayedAssetItems.firstOrNull { it.file.absolutePath == selectedAssetPath }
                            if (selectedAsset != null) {
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFF202938)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (selectedAsset.format != null) {
                                        AsyncImage(model = selectedAsset.file, contentDescription = "Asset preview", modifier = Modifier.size(76.dp).clip(RoundedCornerShape(7.dp)))
                                    } else {
                                        Icon(Icons.Default.BrokenImage, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(76.dp))
                                    }
                                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                        Text(selectedAsset.file.name, color = Color.White, fontSize = 11.sp, maxLines = 1)
                                        Text("Format: " + selectedAsset.extension.uppercase().ifBlank { "unknown" }, color = Color.LightGray, fontSize = 9.sp)
                                        Text("Size: " + (selectedAsset.sizeBytes / 1024) + " KB", color = Color.LightGray, fontSize = 9.sp)
                                        Text("Used in: " + selectedAsset.usageCount + " reference(s)", color = Color.LightGray, fontSize = 9.sp)
                                        if (selectedAsset.isAnimated) Text("Animated GIF", color = Color(0xFF80CBC4), fontSize = 9.sp)
                                    }
                                    IconButton(onClick = { selectedAssetPath = null }) { Icon(Icons.Default.Close, "Close details", tint = Color.White) }
                                }
                            }
                            if (displayedAssetItems.isEmpty()) Text(if (showFavoritesOnly) "No favorite assets yet." else "No assets found. Import an image or GIF to start your library.", color = Color.Gray, fontSize = 10.sp)
                        }
                        EditorTab.ITEMS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Grid", color = Color(0xFFE6E6E6), fontSize = 10.sp)
                                Switch(checked = gridSnapEnabled, onCheckedChange = { gridSnapEnabled = it }, modifier = Modifier.height(28.dp))
                                Text("Guides", color = Color(0xFFE6E6E6), fontSize = 10.sp)
                                Switch(checked = alignmentGuidesEnabled, onCheckedChange = { alignmentGuidesEnabled = it }, modifier = Modifier.height(28.dp))
                                Text(gridSize.toString() + "px", color = Color.Gray, fontSize = 9.sp)
                                Slider(
                                    value = gridSize.toFloat(),
                                    onValueChange = { gridSize = it.roundToInt().coerceIn(4, 32) },
                                    valueRange = 4f..32f,
                                    steps = 6,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("ITEMS", color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text(layers.size.toString() + " objects", color = Color.Gray, fontSize = 10.sp)
                                TextButton(onClick = { showComponentsDialog = true }) {
                                    Icon(Icons.Default.Inventory2, null, tint = Color(0xFF80CBC4))
                                    Text("Components", color = Color(0xFF80CBC4), fontSize = 9.sp)
                                }
                                TextButton(
                                    enabled = groupSelection.isNotEmpty() || selectedId != null,
                                    onClick = {
                                        componentName = ""
                                        showSaveComponentDialog = true
                                    }
                                ) { Text("Save component", color = Color.White, fontSize = 9.sp) }
                                IconButton(onClick = {
                                    if (groupSelection.size > 1) {
                                        val group = "group_" + System.nanoTime()
                                        layers.filter { it.id in groupSelection }.forEach { onUpdateLayer(it.copy(groupId = group, groupOrientation = "OVERLAP")) }
                                        groupSelection = emptySet()
                                    }
                                }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.GroupAdd, "Group selected", tint = Color.White) }
                                IconButton(onClick = {
                                    layers.filter { it.id in groupSelection }.forEach { onUpdateLayer(it.copy(groupId = "")) }
                                    groupSelection = emptySet()
                                }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.GroupRemove, "Ungroup selected", tint = Color.White) }
                                IconButton(onClick = {
                                    if (groupSelection.size > 1) {
                                        val group = "stack_v_" + System.nanoTime()
                                        layers.filter { it.id in groupSelection }.forEach { onUpdateLayer(it.copy(groupId = group, groupOrientation = "VERTICAL")) }
                                        groupSelection = emptySet()
                                    }
                                }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.VerticalAlignCenter, "Stack selected vertically", tint = Color.White) }
                                IconButton(onClick = {
                                    if (groupSelection.size > 1) {
                                        val group = "stack_h_" + System.nanoTime()
                                        layers.filter { it.id in groupSelection }.forEach { onUpdateLayer(it.copy(groupId = group, groupOrientation = "HORIZONTAL")) }
                                        groupSelection = emptySet()
                                    }
                                }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.HorizontalDistribute, "Stack selected horizontally", tint = Color.White) }
                                IconButton(onClick = { showAddDialog = true }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.AddCircle, "Add", tint = Color(0xFFE6E6E6)) }
                                IconButton(onClick = { showLayers = !showLayers }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.List, "Layers", tint = Color.White) }
                            }
                            if (groupSelection.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("SELECTION", color = Color.Gray, fontSize = 9.sp)
                                    TextButton(onClick = { copiedLayers = layers.filter { it.id in groupSelection } }) { Text("Copy", fontSize = 9.sp) }
                                    TextButton(onClick = { duplicateSelection(layers.filter { it.id in groupSelection }) }) { Text("Duplicate", fontSize = 9.sp) }
                                    TextButton(onClick = {
                                        val source = copiedLayers
                                        if (source.isNotEmpty()) {
                                            val clones = source.mapIndexed { index, layer ->
                                                layer.copy(
                                                    id = "paste_${System.nanoTime()}_${index}",
                                                    name = layer.name + " copy",
                                                    x = (layer.x + 24f).coerceAtMost((320f - layer.width).coerceAtLeast(0f)),
                                                    y = (layer.y + 24f).coerceAtMost((640f - layer.height).coerceAtLeast(0f)),
                                                    groupId = ""
                                                )
                                            }
                                            onReplaceLayers(layers + clones)
                                            groupSelection = clones.map { it.id }.toSet()
                                            selectedId = clones.lastOrNull()?.id
                                        }
                                    }, enabled = copiedLayers.isNotEmpty()) { Text("Paste", fontSize = 9.sp) }
                                    TextButton(onClick = { distributeSelection(true) }) { Text("Distribute X", fontSize = 9.sp) }
                                    TextButton(onClick = { distributeSelection(false) }) { Text("Distribute Y", fontSize = 9.sp) }
                                }
                            }
                            if (groupSelection.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("ALIGN", color = Color.Gray, fontSize = 9.sp, modifier = Modifier.padding(end = 3.dp))
                                    listOf("LEFT", "CENTER_X", "RIGHT", "TOP", "CENTER_Y", "BOTTOM").forEach { mode ->
                                        TextButton(onClick = { alignGroupSelection(mode) }, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp)) {
                                            Text(
                                                when (mode) {
                                                    "CENTER_X" -> "Center X"
                                                    "CENTER_Y" -> "Center Y"
                                                    else -> mode.lowercase().replaceFirstChar { it.uppercase() }
                                                },
                                                fontSize = 9.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            if (showLayers) {
                                LazyColumn(Modifier.heightIn(max = 135.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    items(layers, key = { it.id }) { layer ->
                                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(if (layer.id == selectedId) Color(0xFF9A9A9A).copy(alpha = 0.2f) else Color(0xFF555555)).clickable { selectedId = layer.id }.padding(horizontal = 5.dp, vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.DragIndicator, null, tint = Color.Gray, modifier = Modifier.size(17.dp))
                                            IconButton(onClick = {
                                                groupSelection = if (layer.id in groupSelection) groupSelection - layer.id else groupSelection + layer.id
                                            }, modifier = Modifier.size(25.dp)) {
                                                Icon(if (layer.id in groupSelection) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked, "Select for group", tint = Color.White, modifier = Modifier.size(14.dp))
                                            }
                                            Text(layer.name, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                            IconButton(onClick = { onUpdateLayer(layer.copy(isHidden = !layer.isHidden)) }, modifier = Modifier.size(27.dp)) { Icon(if (layer.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility, "Visibility", modifier = Modifier.size(15.dp)) }
                                            IconButton(onClick = { onUpdateLayer(layer.copy(isLocked = !layer.isLocked)) }, modifier = Modifier.size(27.dp)) { Icon(if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen, "Lock", modifier = Modifier.size(15.dp)) }
                                            IconButton(onClick = {
                                                val index = layers.indexOfFirst { it.id == layer.id }
                                                if (index > 0) onReplaceLayers(layers.toMutableList().apply { add(index - 1, removeAt(index)) })
                                            }, modifier = Modifier.size(25.dp)) { Icon(Icons.Default.ArrowUpward, "Move layer up", modifier = Modifier.size(14.dp)) }
                                            IconButton(onClick = {
                                                val index = layers.indexOfFirst { it.id == layer.id }
                                                if (index in 0 until layers.lastIndex) onReplaceLayers(layers.toMutableList().apply { add(index + 1, removeAt(index)) })
                                            }, modifier = Modifier.size(25.dp)) { Icon(Icons.Default.ArrowDownward, "Move layer down", modifier = Modifier.size(14.dp)) }
                                            IconButton(onClick = { onAddLayer(layer.copy(id = System.nanoTime().toString(), name = layer.name + " copy", x = layer.x + 18f, y = layer.y + 18f)) }, modifier = Modifier.size(27.dp)) { Icon(Icons.Default.ContentCopy, "Duplicate", modifier = Modifier.size(15.dp)) }
                                            IconButton(onClick = { onDeleteLayer(layer.id); if (selectedId == layer.id) selectedId = null }, modifier = Modifier.size(27.dp)) { Icon(Icons.Default.DeleteOutline, "Delete", tint = Color(0xFFDDDDDD), modifier = Modifier.size(15.dp)) }
                                        }
                                    }
                                }
                            }
                            if (selected != null) {
                                HorizontalDivider(color = Color.DarkGray)
                                Text("SELECTED · " + selected.name, color = Color(0xFF9A9A9A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                if (selected.type in setOf(LayerType.TEXT, LayerType.MORPHING_TEXT, LayerType.SERIES, LayerType.COMPONENT, LayerType.CLOCK)) {
                                    Text("TYPOGRAPHY", color = Color(0xFFB388FF), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text("FONT FAMILY", color = Color(0xFFB8B8B8), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    val builtInFontFamilies = listOf(
                                        "sans-serif", "sans-serif-light", "sans-serif-condensed",
                                        "sans-serif-medium", "sans-serif-black", "serif", "monospace",
                                        "casual", "cursive", "sans-serif-smallcaps"
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        builtInFontFamilies.forEach { family ->
                                            FilterChip(
                                                selected = selected.fontName.equals(family, ignoreCase = true) && selected.fontAssetPath.isBlank(),
                                                onClick = {
                                                    onUpdateLayer(selected.copy(
                                                        fontName = family,
                                                        fontAssetId = "",
                                                        fontAssetPath = ""
                                                    ))
                                                },
                                                label = {
                                                    Text(
                                                        when (family) {
                                                            "sans-serif" -> "Sans"
                                                            "sans-serif-light" -> "Light"
                                                            "sans-serif-condensed" -> "Condensed"
                                                            "sans-serif-medium" -> "Medium"
                                                            "sans-serif-black" -> "Black"
                                                            "serif" -> "Serif"
                                                            "monospace" -> "Mono"
                                                            "casual" -> "Casual"
                                                            "cursive" -> "Cursive"
                                                            else -> "Small caps"
                                                        },
                                                        fontSize = 8.sp
                                                    )
                                                }
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Weight", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.width(52.dp))
                                        Slider(value = selected.fontWeight.coerceIn(100, 900).toFloat(), onValueChange = { onUpdateLayer(selected.copy(fontWeight = (it / 100f).roundToInt() * 100)) }, valueRange = 100f..900f, steps = 7, modifier = Modifier.weight(1f))
                                        Text(selected.fontWeight.toString(), color = Color(0xFFE6E6E6), fontSize = 9.sp)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Letter", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.width(52.dp))
                                        Slider(value = selected.letterSpacing.coerceIn(-2f, 10f), onValueChange = { onUpdateLayer(selected.copy(letterSpacing = it)) }, valueRange = -2f..10f, modifier = Modifier.weight(1f))
                                        Text("%.1f".format(selected.letterSpacing), color = Color(0xFFE6E6E6), fontSize = 9.sp)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Line", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.width(52.dp))
                                        Slider(value = selected.lineSpacing.coerceIn(0.8f, 2.5f), onValueChange = { onUpdateLayer(selected.copy(lineSpacing = it)) }, valueRange = 0.8f..2.5f, modifier = Modifier.weight(1f))
                                        Text("%.1f".format(selected.lineSpacing), color = Color(0xFFE6E6E6), fontSize = 9.sp)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Paragraph", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.width(52.dp))
                                        Slider(value = selected.paragraphSpacing.coerceIn(0f, 80f), onValueChange = { onUpdateLayer(selected.copy(paragraphSpacing = it)) }, valueRange = 0f..80f, modifier = Modifier.weight(1f))
                                        Text("${selected.paragraphSpacing.roundToInt()}px", color = Color(0xFFE6E6E6), fontSize = 9.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf("NONE", "UNDERLINE", "STRIKETHROUGH", "UNDERLINE_STRIKETHROUGH").forEach { decoration ->
                                            FilterChip(selected = selected.textDecoration == decoration, onClick = { onUpdateLayer(selected.copy(textDecoration = decoration)) }, label = { Text(when (decoration) { "UNDERLINE" -> "Underline"; "STRIKETHROUGH" -> "Strike"; "UNDERLINE_STRIKETHROUGH" -> "Both"; else -> "None" }, fontSize = 8.sp) })
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf("LEFT", "CENTER", "RIGHT", "JUSTIFY").forEach { alignment ->
                                            FilterChip(selected = selected.textAlign.equals(alignment, true), onClick = { onUpdateLayer(selected.copy(textAlign = alignment)) }, label = { Text(alignment, fontSize = 8.sp) })
                                        }
                                        FilterChip(selected = selected.fontStyle.contains("ITALIC"), onClick = { onUpdateLayer(selected.copy(fontStyle = if (selected.fontStyle.contains("ITALIC")) "NORMAL" else "ITALIC")) }, label = { Text("Italic", fontSize = 8.sp) })
                                    }
                                }
                                if (selected.type == LayerType.IMAGE) {
                                    Text("IMAGE FIT", color = Color(0xFFE6E6E6), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        listOf("STRETCH", "FIT_CENTER", "CENTER_CROP").forEach { mode ->
                                            FilterChip(
                                                selected = selected.imageContentMode == mode,
                                                onClick = { onUpdateLayer(selected.copy(imageContentMode = mode)) },
                                                label = { Text(when (mode) { "FIT_CENTER" -> "Fit"; "CENTER_CROP" -> "Crop"; else -> "Stretch" }, fontSize = 9.sp) }
                                            )
                                        }
                                    }
                                    Text("ALIGN TO CANVAS", color = Color(0xFFE6E6E6), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = { onUpdateLayer(selected.copy(x = 0f)) }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) { Text("Left", fontSize = 9.sp) }
                                        TextButton(onClick = { onUpdateLayer(selected.copy(x = ((320f - selected.width) / 2f).coerceAtLeast(0f)) ) }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) { Text("Center", fontSize = 9.sp) }
                                        TextButton(onClick = { onUpdateLayer(selected.copy(x = (320f - selected.width).coerceAtLeast(0f))) }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) { Text("Right", fontSize = 9.sp) }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = { onUpdateLayer(selected.copy(y = 0f)) }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) { Text("Top", fontSize = 9.sp) }
                                        TextButton(onClick = { onUpdateLayer(selected.copy(y = ((640f - selected.height) / 2f).coerceAtLeast(0f))) }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) { Text("Middle", fontSize = 9.sp) }
                                        TextButton(onClick = { onUpdateLayer(selected.copy(y = (640f - selected.height).coerceAtLeast(0f))) }, contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp)) { Text("Bottom", fontSize = 9.sp) }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("X", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.width(16.dp))
                                        Slider(value = selected.x.coerceIn(-320f, 640f), onValueChange = { onUpdateLayer(selected.copy(x = it)) }, valueRange = -320f..640f, modifier = Modifier.weight(1f))
                                        Text(selected.x.roundToInt().toString(), color = Color(0xFFE6E6E6), fontSize = 9.sp)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Y", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.width(16.dp))
                                        Slider(value = selected.y.coerceIn(-640f, 1280f), onValueChange = { onUpdateLayer(selected.copy(y = it)) }, valueRange = -640f..1280f, modifier = Modifier.weight(1f))
                                        Text(selected.y.roundToInt().toString(), color = Color(0xFFE6E6E6), fontSize = 9.sp)
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        TextButton(
                                            onClick = { onUpdateLayer(selected.copy(x = 100f, y = 100f, rotation = 0f, scale = 1f)) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) { Text("Reset transform", fontSize = 9.sp) }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Scale", color = Color.Gray, fontSize = 10.sp)
                                    Slider(value = selected.scale.coerceIn(0.25f, 3f), onValueChange = { onUpdateLayer(selected.copy(scale = it)) }, valueRange = 0.25f..3f, modifier = Modifier.weight(1f))
                                    Text((selected.scale * 100).roundToInt().toString() + "%", color = Color(0xFFE6E6E6), fontSize = 10.sp)
                                }
                                if (selected.groupId.isNotBlank() && selected.groupOrientation.uppercase() in setOf("VERTICAL", "HORIZONTAL")) {
                                    val groupMembers = layers.filter { it.groupId == selected.groupId }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Stack gap", color = Color.Gray, fontSize = 10.sp)
                                        Slider(
                                            value = selected.groupSpacing.coerceIn(0f, 100f),
                                            onValueChange = { spacing ->
                                                groupMembers.forEach { member -> onUpdateLayer(member.copy(groupSpacing = spacing)) }
                                            },
                                            valueRange = 0f..100f,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(selected.groupSpacing.roundToInt().toString() + "px", color = Color(0xFFE6E6E6), fontSize = 10.sp)
                                    }
                                    Text(if (selected.groupOrientation == "VERTICAL") "Vertical stack" else "Horizontal stack", color = Color.Gray, fontSize = 9.sp)
                                }
                            }
                        }
                        EditorTab.BACKGROUND -> {
                            Text("BACKGROUND", color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
                                listOf(Color(0xFF10131D), Color(0xFF424242), Color(0xFF505050), Color(0xFF202020), Color.Black).forEach { swatch ->
                                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(swatch).border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(8.dp)).clickable {
                                        background = swatch
                                        val colorHex = "#%08X".format(swatch.value.toLong().toInt())
                                        onUpdateCanvas(canvas.copy(backgroundColor = colorHex, backgroundAssetPath = ""))
                                        backgroundAssetPath = ""
                                        wallpaperPrefs.edit().putInt("background_color", swatch.value.toLong().toInt()).remove("background_asset").apply()
                                    })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { backgroundPicker.launch(arrayOf("image/*")) }) { Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp)); Text("Background image") }
                                Text(if (backgroundAssetPath.isBlank()) "No image" else "Image selected", color = Color.LightGray, fontSize = 10.sp)
                            }
                            Text("Background choice is saved for the active live wallpaper.", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                        EditorTab.TOUCH -> {
                            Text("TOUCH ACTIONS", color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text(if (selected == null) "Select an item to configure its touch action." else "Selected: " + selected.name, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                            selected?.let { layer ->
                                var menuExpanded by remember(layer.id) { mutableStateOf(false) }
                                ExposedDropdownMenuBox(expanded = menuExpanded, onExpandedChange = { menuExpanded = !menuExpanded }) {
                                    OutlinedTextField(value = layer.touchAction.displayLabel, onValueChange = {}, readOnly = true, label = { Text("On tap action") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                                    ExposedDropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                        TouchAction.values().filter { it != TouchAction.NEXT_PROJECT }.forEach { action ->
                                            DropdownMenuItem(text = { Text(action.displayLabel) }, onClick = { onUpdateLayer(layer.copy(touchAction = action)); menuExpanded = false })
                                        }
                                    }
                                }
                                if (layer.touchAction == TouchAction.OPEN_URL || layer.touchAction == TouchAction.OPEN_APP) {
                                    OutlinedTextField(value = layer.touchValue, onValueChange = { onUpdateLayer(layer.copy(touchValue = it)) }, label = { Text("URL / package name") }, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                        EditorTab.GLOBALS -> {
                            var newGlobalName by remember { mutableStateOf("") }
                            var newGlobalValue by remember { mutableStateOf("0") }
                            Text("GLOBALS & FORMULAS", color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            Text("Create reusable numeric/string values. Use a global name in formulas, for example battery / 2.", color = Color.LightGray, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(value = newGlobalName, onValueChange = { newGlobalName = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' } }, label = { Text("Name") }, modifier = Modifier.weight(1f), singleLine = true)
                                OutlinedTextField(value = newGlobalValue, onValueChange = { newGlobalValue = it }, label = { Text("Value") }, modifier = Modifier.weight(1f), singleLine = true)
                                IconButton(onClick = {
                                    val name = newGlobalName.trim()
                                    if (name.isNotEmpty() && globals.none { it.name == name }) {
                                        onUpdateGlobals(globals + ProjectGlobal(name = name, value = newGlobalValue))
                                        newGlobalName = ""; newGlobalValue = "0"
                                    }
                                }) { Icon(Icons.Default.AddCircle, "Add global", tint = Color(0xFFE6E6E6)) }
                            }
                            if (globals.isEmpty()) Text("No globals yet. Add one above.", color = Color.Gray, fontSize = 10.sp)
                            globals.forEach { global ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    OutlinedTextField(value = global.name, onValueChange = { name -> if (name.isNotBlank() && globals.none { it.name == name && it.name != global.name }) onUpdateGlobals(globals.map { if (it.name == global.name) it.copy(name = name.filter { ch -> ch.isLetterOrDigit() || ch == '_' }) else it }) }, label = { Text("Name") }, modifier = Modifier.weight(1f), singleLine = true)
                                    OutlinedTextField(value = global.value, onValueChange = { value -> onUpdateGlobals(globals.map { if (it.name == global.name) it.copy(value = value) else it }) }, label = { Text("Value") }, modifier = Modifier.weight(1f), singleLine = true)
                                    IconButton(onClick = { onUpdateGlobals(globals.filterNot { it.name == global.name }) }) { Icon(Icons.Default.DeleteOutline, "Delete global", tint = Color.LightGray) }
                                }
                                OutlinedTextField(value = global.formula, onValueChange = { formula -> onUpdateGlobals(globals.map { if (it.name == global.name) it.copy(formula = formula) else it }) }, label = { Text("Formula (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                val numericGlobals = ProjectRuntime.resolveGlobals(globals.associate { it.name to (it.value to it.formula) })
                                val preview = ProjectRuntime.evaluateFormula(global.formula, numericGlobals)
                                if (global.formula.isNotBlank()) Text("Preview: " + (preview?.toString() ?: "Invalid formula / unknown global"), color = if (preview == null) Color(0xFFFF8A80) else Color(0xFF80CBC4), fontSize = 9.sp)
                            }
                            selected?.takeIf { it.type == LayerType.PROGRESS }?.let { layer ->
                                OutlinedTextField(value = layer.formula, onValueChange = { onUpdateLayer(layer.copy(formula = it)) }, label = { Text("Selected progress formula") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                            }
                        }
                        EditorTab.FLOWS -> FlowStudioPanel(
                            flows = flows,
                            layers = layers,
                            onUpdateFlows = onUpdateFlows,
                            onRunFlow = { flowId ->
                                val request = org.json.JSONObject()
                                    .put("requestId", java.util.UUID.randomUUID().toString())
                                    .put("flowId", flowId)
                                wallpaperPrefs.edit()
                                    .putString(com.example.wallpaper.AkkiWallpaperService.KEY_MANUAL_FLOW_REQUEST, request.toString())
                                    .apply()
                            }
                        )
                        EditorTab.ANIMATIONS -> {
                            Text("ANIMATIONS", color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, fontSize = 11.sp)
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
                            selected?.let { layer ->
                                if (layer.type == LayerType.GIF) {
                                    Text("GIF PLAYBACK SPEED · ${String.format(java.util.Locale.US, "%.2f", layer.gifPlaybackSpeed)}×", color = Color(0xFFE6E6E6), fontSize = 10.sp)
                                    Slider(
                                        value = layer.gifPlaybackSpeed.coerceIn(0.25f, 3f),
                                        onValueChange = { onUpdateLayer(layer.copy(gifPlaybackSpeed = it)) },
                                        valueRange = 0.25f..3f,
                                        steps = 10
                                    )
                                    Text("0.25× slower  ·  1× original  ·  3× faster", color = Color.LightGray, fontSize = 9.sp)
                                }
                                var triggerMenuExpanded by remember(layer.id) { mutableStateOf(false) }
                                ExposedDropdownMenuBox(
                                    expanded = triggerMenuExpanded,
                                    onExpandedChange = { triggerMenuExpanded = !triggerMenuExpanded }
                                ) {
                                    OutlinedTextField(
                                        value = layer.animationTrigger,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Animation trigger") },
                                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(triggerMenuExpanded) },
                                        modifier = Modifier.menuAnchor().fillMaxWidth()
                                    )
                                    ExposedDropdownMenu(
                                        expanded = triggerMenuExpanded,
                                        onDismissRequest = { triggerMenuExpanded = false }
                                    ) {
                                        listOf("ALWAYS", "TAP", "UNLOCK", "LOOP", "TIMED").forEach { trigger ->
                                            DropdownMenuItem(
                                                text = { Text(trigger) },
                                                onClick = {
                                                    onUpdateLayer(layer.copy(animationTrigger = trigger))
                                                    triggerMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                                if (layer.animationTrigger == "TIMED") {
                                    OutlinedTextField(
                                        value = layer.animationIntervalMs.toString(),
                                        onValueChange = { raw -> raw.toLongOrNull()?.let { onUpdateLayer(layer.copy(animationIntervalMs = it.coerceIn(1000L, 86_400_000L))) } },
                                        label = { Text("Timed interval (ms, min 1000)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Text(
                                    when (layer.animationTrigger) {
                                        "TAP" -> "Starts when the wallpaper is tapped"
                                        "UNLOCK" -> "Starts after the device unlock broadcast"
                                        "LOOP" -> "Runs continuously in a repeating cycle"
                                        "TIMED" -> "Starts at the configured interval"
                                        else -> "Starts when the wallpaper becomes visible"
                                    },
                                    color = Color.LightGray,
                                    fontSize = 10.sp
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = {
                                        if (animationPlayheadMs >= layer.animationDuration) animationPlayheadMs = 0L
                                        isAnimationPlaying = !isAnimationPlaying
                                    }) { Text(if (isAnimationPlaying) "Pause" else "Play") }
                                    TextButton(onClick = {
                                        isAnimationPlaying = false
                                        animationPlayheadMs = 0L
                                    }) { Text("Stop") }
                                    TextButton(onClick = {
                                        animationReversePlayback = !animationReversePlayback
                                    }) { Text(if (animationReversePlayback) "Reverse: ON" else "Reverse") }
                                }
                                Text(
                                    "LIVE PREVIEW • ${animationPlayheadMs} / ${layer.animationDuration} ms",
                                    color = Color(0xFFE6E6E6),
                                    fontSize = 9.sp
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Duration", color = Color.Gray, fontSize = 10.sp)
                                    Slider(value = layer.animationDuration.coerceIn(250L, 10000L).toFloat(), onValueChange = { onUpdateLayer(layer.copy(animationDuration = it.toLong())) }, valueRange = 250f..10000f, modifier = Modifier.weight(1f))
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = layer.animationLoop, onCheckedChange = { onUpdateLayer(layer.copy(animationLoop = it)) })
                                    Text("Loop", color = Color.White, fontSize = 11.sp)
                                    Spacer(Modifier.width(12.dp))
                                    Checkbox(checked = layer.animationAutoReverse, onCheckedChange = { onUpdateLayer(layer.copy(animationAutoReverse = it)) }, enabled = layer.animationLoop)
                                    Text("Auto reverse", color = Color.White, fontSize = 11.sp)
                                }
                                OutlinedTextField(
                                    value = layer.animationRepeatCount.toString(),
                                    onValueChange = { raw -> raw.toIntOrNull()?.let { onUpdateLayer(layer.copy(animationRepeatCount = it.coerceIn(0, 1000))) } },
                                    label = { Text("Repeat count (0 = infinite)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("KEYFRAME TRACK", color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("x", "y", "scale", "alpha", "rotation").forEach { property ->
                                        FilterChip(selected = keyframeProperty == property, onClick = { keyframeProperty = property; selectedKeyframeTimeMs = null }, label = { Text(property.uppercase(), fontSize = 9.sp) })
                                    }
                                }
                                // Overview lanes keep every animated property visible at once.
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    listOf("x", "y", "scale", "alpha", "rotation").forEach { property ->
                                        val laneFrames = layer.keyframes
                                            .filter { it.property.equals(property, true) }
                                            .sortedBy { it.timeMs }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                property.uppercase(),
                                                color = if (keyframeProperty == property) Color(0xFFE6E6E6) else Color.Gray,
                                                fontSize = 9.sp,
                                                modifier = Modifier.width(52.dp)
                                                    .clickable { keyframeProperty = property; selectedKeyframeTimeMs = null }
                                            )
                                            if (laneFrames.isEmpty()) {
                                                Text("No keyframes", color = Color.DarkGray, fontSize = 9.sp)
                                            } else {
                                                laneFrames.forEach { frame ->
                                                    FilterChip(
                                                        selected = keyframeProperty == property && selectedKeyframeTimeMs == frame.timeMs,
                                                        onClick = {
                                                            keyframeProperty = property
                                                            animationPlayheadMs = frame.timeMs.coerceIn(0L, layer.animationDuration.coerceAtLeast(1L))
                                                            selectedKeyframeTimeMs = frame.timeMs
                                                        },
                                                        label = { Text("${frame.timeMs}ms", fontSize = 8.sp) },
                                                        modifier = Modifier.height(26.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Time ${animationPlayheadMs}ms", color = Color.Gray, fontSize = 10.sp)
                                    Slider(value = animationPlayheadMs.coerceIn(0L, layer.animationDuration.coerceAtLeast(1L)).toFloat(), onValueChange = { animationPlayheadMs = it.toLong() }, valueRange = 0f..layer.animationDuration.coerceAtLeast(1L).toFloat(), modifier = Modifier.weight(1f))
                                }
                                val currentTrackValue = when (keyframeProperty) {
                                    "x" -> layer.x
                                    "y" -> layer.y
                                    "scale" -> layer.scale
                                    "alpha" -> layer.alpha
                                    else -> layer.rotation
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Value: ${"%.2f".format(currentTrackValue)}", color = Color.White, fontSize = 10.sp, modifier = Modifier.weight(1f))
                                    TextButton(onClick = {
                                        val frame = AnimationKeyframe(animationPlayheadMs, keyframeProperty, currentTrackValue, "LINEAR")
                                        val updated = (layer.keyframes.filterNot { it.property.equals(keyframeProperty, true) && it.timeMs == animationPlayheadMs } + frame).sortedBy { it.timeMs }
                                        onUpdateLayer(layer.copy(keyframes = updated))
                                    }) { Text("Add keyframe") }
                                }
                                val trackFrames = layer.keyframes.filter { it.property.equals(keyframeProperty, true) }.sortedBy { it.timeMs }
                                val editingFrame = trackFrames.firstOrNull { it.timeMs == selectedKeyframeTimeMs }
                                if (editingFrame != null) {
                                    Text("EDIT KEYFRAME • ${editingFrame.timeMs}ms", color = Color(0xFFE6E6E6), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    OutlinedTextField(
                                        value = editingFrame.value.toString(),
                                        onValueChange = { raw ->
                                            raw.toFloatOrNull()?.let { nextValue ->
                                                val updatedFrames = layer.keyframes.map { frame ->
                                                    if (frame.property.equals(editingFrame.property, true) && frame.timeMs == editingFrame.timeMs) frame.copy(value = nextValue) else frame
                                                }
                                                onUpdateLayer(layer.copy(keyframes = updatedFrames))
                                            }
                                        },
                                        label = { Text("Keyframe value") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text("Easing", color = Color.Gray, fontSize = 10.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                        listOf("LINEAR", "EASE_IN", "EASE_OUT", "EASE_IN_OUT", "CUBIC_BEZIER", "BOUNCE", "ELASTIC").forEach { easing ->
                                            FilterChip(
                                                selected = editingFrame.easing.equals(easing, true),
                                                onClick = {
                                                    val updatedFrames = layer.keyframes.map { frame ->
                                                        if (frame.property.equals(editingFrame.property, true) && frame.timeMs == editingFrame.timeMs) frame.copy(easing = easing) else frame
                                                    }
                                                    onUpdateLayer(layer.copy(keyframes = updatedFrames))
                                                },
                                                label = { Text(easing.replace("_", " "), fontSize = 8.sp) }
                                            )
                                        }
                                    }
                                    if (editingFrame.easing.equals("CUBIC_BEZIER", true)) {
                                        listOf(
                                            "X1" to editingFrame.bezierX1,
                                            "Y1" to editingFrame.bezierY1,
                                            "X2" to editingFrame.bezierX2,
                                            "Y2" to editingFrame.bezierY2
                                        ).forEach { (label, value) ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(label, color = Color.Gray, fontSize = 9.sp, modifier = Modifier.width(24.dp))
                                                Slider(
                                                    value = value,
                                                    onValueChange = { next ->
                                                        val changed = when (label) {
                                                            "X1" -> editingFrame.copy(bezierX1 = next)
                                                            "Y1" -> editingFrame.copy(bezierY1 = next)
                                                            "X2" -> editingFrame.copy(bezierX2 = next)
                                                            else -> editingFrame.copy(bezierY2 = next)
                                                        }
                                                        onUpdateLayer(layer.copy(keyframes = layer.keyframes.map { frame ->
                                                            if (frame.property.equals(editingFrame.property, true) && frame.timeMs == editingFrame.timeMs) changed else frame
                                                        }))
                                                    },
                                                    valueRange = if (label.startsWith("X")) 0f..1f else -2f..2f,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Text("%.2f".format(value), color = Color.LightGray, fontSize = 8.sp)
                                            }
                                        }
                                    }
                                    Text("EASING CURVE • ${editingFrame.easing.replace("_", " ")}", color = Color.Gray, fontSize = 9.sp)
                                    Canvas(
                                        modifier = Modifier.fillMaxWidth().height(104.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF20242C))
                                    ) {
                                        val inset = 12.dp.toPx()
                                        val graphWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                                        val graphHeight = (size.height - inset * 2f).coerceAtLeast(1f)
                                        val samples = ProjectRuntime.easingSamples(
                                            editingFrame.easing, 51,
                                            editingFrame.bezierX1, editingFrame.bezierY1,
                                            editingFrame.bezierX2, editingFrame.bezierY2
                                        )
                                        val path = Path()
                                        samples.forEachIndexed { index, sample ->
                                            val x = inset + sample.first * graphWidth
                                            val y = inset + (1f - sample.second.coerceIn(-0.08f, 1.08f)) / 1.16f * graphHeight
                                            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                        }
                                        for (step in 0..4) {
                                            val x = inset + graphWidth * step / 4f
                                            val y = inset + graphHeight * step / 4f
                                            drawLine(Color(0xFF454B56), androidx.compose.ui.geometry.Offset(x, inset), androidx.compose.ui.geometry.Offset(x, inset + graphHeight), 1.dp.toPx())
                                            drawLine(Color(0xFF454B56), androidx.compose.ui.geometry.Offset(inset, y), androidx.compose.ui.geometry.Offset(inset + graphWidth, y), 1.dp.toPx())
                                        }
                                        drawPath(path, Color(0xFF80CBC4), style = Stroke(width = 3.dp.toPx()))
                                    }
                                } else {
                                    Text("Select a keyframe below to edit its value and easing.", color = Color.Gray, fontSize = 9.sp)
                                }
                                trackFrames.forEach { frame ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(onClick = {
                                            selectedKeyframeTimeMs = frame.timeMs
                                            animationPlayheadMs = frame.timeMs
                                        }, modifier = Modifier.weight(1f)) {
                                            Text("${if (selectedKeyframeTimeMs == frame.timeMs) "● " else ""}${frame.timeMs}ms  ${"%.2f".format(frame.value)}  ${frame.easing}", color = if (selectedKeyframeTimeMs == frame.timeMs) Color(0xFFE6E6E6) else Color.Gray, fontSize = 9.sp)
                                        }
                                        TextButton(onClick = {
                                            onUpdateLayer(layer.copy(keyframes = layer.keyframes.filterNot { it.property.equals(frame.property, true) && it.timeMs == frame.timeMs }))
                                            if (selectedKeyframeTimeMs == frame.timeMs) selectedKeyframeTimeMs = null
                                        }) { Text("Remove") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveComponentDialog) {
        val componentLayers = if (groupSelection.isNotEmpty()) layers.filter { it.id in groupSelection }
            else layers.filter { it.id == selectedId }
        AlertDialog(
            onDismissRequest = { showSaveComponentDialog = false },
            title = { Text("Save reusable component") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${componentLayers.size} layer(s) will be saved with their styling, animation and group relationships.", fontSize = 11.sp)
                    OutlinedTextField(
                        value = componentName,
                        onValueChange = { componentName = it },
                        label = { Text("Component name") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = componentName.trim()
                    if (name.isNotEmpty() && componentLayers.isNotEmpty()) {
                        val duplicate = savedComponents.any { it.name.equals(name, ignoreCase = true) }
                        if (duplicate) {
                            android.widget.Toast.makeText(context, "A component with this name already exists", android.widget.Toast.LENGTH_SHORT).show()
                        } else runCatching {
                            val component = com.example.data.SavedComponent.capture(name, componentLayers)
                            persistComponents(savedComponents + component)
                            showSaveComponentDialog = false
                            groupSelection = emptySet()
                            android.widget.Toast.makeText(context, "Component saved", android.widget.Toast.LENGTH_SHORT).show()
                        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Could not save component", android.widget.Toast.LENGTH_LONG).show() }
                    }
                }, enabled = componentName.isNotBlank() && componentLayers.isNotEmpty()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveComponentDialog = false }) { Text("Cancel") } }
        )
    }
    if (showComponentsDialog) {
        AlertDialog(
            onDismissRequest = { showComponentsDialog = false },
            title = { Text("My Components · ${savedComponents.size}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { componentExportPicker.launch("akki-components.zip") }, enabled = savedComponents.isNotEmpty()) { Text("Export ZIP") }
                        TextButton(onClick = { componentImportPicker.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Import ZIP") }
                    }
                    if (savedComponents.isEmpty()) {
                    Text("No saved components yet. Select one or more layers and tap Save component.")
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(savedComponents.size) { index ->
                            val component = savedComponents[index]
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF252B38)).padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(component.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("${component.layers.size} layer(s)", color = Color.LightGray, fontSize = 10.sp)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TextButton(onClick = {
                                        previewComponentIndex = index
                                        val textLayer = component.layers.firstOrNull { it.type == LayerType.TEXT || it.type == LayerType.MORPHING_TEXT }
                                        draftComponentText = textLayer?.textContent.orEmpty()
                                        draftComponentColor = component.layers.firstOrNull()?.colorHex.orEmpty()
                                        draftComponentFontSize = textLayer?.fontSize?.toString().orEmpty()
                                        draftComponentWidth = textLayer?.width?.toString().orEmpty()
                                        draftComponentHeight = textLayer?.height?.toString().orEmpty()
                                    }) { Text("Preview / Edit", fontSize = 10.sp) }
                                    TextButton(onClick = {
                                        runCatching {
                                            val clones = component.instantiate(layers)
                                            onReplaceLayers(layers + clones)
                                            groupSelection = clones.map { it.id }.toSet()
                                            selectedId = clones.lastOrNull()?.id
                                            showComponentsDialog = false
                                            android.widget.Toast.makeText(context, "Component added to project", android.widget.Toast.LENGTH_SHORT).show()
                                        }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Could not add component", android.widget.Toast.LENGTH_LONG).show() }
                                    }) { Text("Add", fontSize = 10.sp) }
                                    TextButton(onClick = {
                                        var copyName = "${component.name} Copy"
                                        var suffix = 2
                                        while (savedComponents.any { it.name.equals(copyName, ignoreCase = true) }) {
                                            copyName = "${component.name} Copy $suffix"
                                            suffix++
                                        }
                                        persistComponents(savedComponents + component.copy(name = copyName))
                                    }) { Text("Duplicate", fontSize = 10.sp) }
                                    TextButton(onClick = {
                                        renameComponentIndex = index
                                        renameComponentName = component.name
                                    }) { Text("Rename", fontSize = 10.sp) }
                                    TextButton(onClick = {
                                        persistComponents(savedComponents.filterIndexed { i, _ -> i != index })
                                    }) { Text("Delete", color = Color(0xFFFF8A80), fontSize = 10.sp) }
                                }
                            }
                        }
                    }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showComponentsDialog = false }) { Text("Done") } }
        )
    }
    if (previewComponentIndex in savedComponents.indices) {
        val previewComponent = savedComponents[previewComponentIndex]
        val previewSummary = com.example.data.ComponentPreviewSummary.from(previewComponent)
        AlertDialog(
            onDismissRequest = { previewComponentIndex = -1 },
            title = { Text("Preview · ${previewComponent.name}") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("${previewSummary.layerCount} layers · footprint ${previewSummary.canvasFootprint.first.toInt()} × ${previewSummary.canvasFootprint.second.toInt()}",
                        color = Color.LightGray, fontSize = 11.sp)
                    // Scaled miniature preview using the component's saved layer geometry.
                    Canvas(
                        modifier = Modifier.fillMaxWidth().height(210.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF171923))
                    ) {
                        val footprintW = previewSummary.canvasFootprint.first.coerceAtLeast(1f)
                        val footprintH = previewSummary.canvasFootprint.second.coerceAtLeast(1f)
                        val scale = minOf(size.width / footprintW, size.height / footprintH)
                        val offsetX = (size.width - footprintW * scale) / 2f
                        val offsetY = (size.height - footprintH * scale) / 2f
                        previewComponent.layers.forEach { layer ->
                            val left = offsetX + layer.x * scale
                            val top = offsetY + layer.y * scale
                            val w = (layer.width * scale).coerceAtLeast(1f)
                            val h = (layer.height * scale).coerceAtLeast(1f)
                            val tint = runCatching { Color(android.graphics.Color.parseColor(layer.colorHex)) }
                                .getOrDefault(Color.LightGray).copy(alpha = layer.alpha.coerceIn(0f, 1f))
                            rotate(layer.rotation, androidx.compose.ui.geometry.Offset(left + w / 2f, top + h / 2f)) {
                                when (layer.type) {
                                    LayerType.SHAPE_CIRCLE -> drawCircle(tint, radius = minOf(w, h) / 2f,
                                        center = androidx.compose.ui.geometry.Offset(left + w / 2f, top + h / 2f))
                                    LayerType.SHAPE_RECT -> drawRoundRect(tint,
                                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                                        size = androidx.compose.ui.geometry.Size(w, h),
                                        cornerRadius = androidx.compose.ui.geometry.CornerRadius((layer.cornerRadius * scale).coerceAtLeast(0f)))
                                    LayerType.TEXT, LayerType.MORPHING_TEXT -> drawContext.canvas.nativeCanvas.apply {
                                        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                            color = tint.toArgb()
                                            textSize = (layer.fontSize * scale).coerceIn(5f, 42f)
                                            typeface = android.graphics.Typeface.create(layer.fontName, android.graphics.Typeface.NORMAL)
                                        }
                                        drawText(layer.textContent.take(28), left, top + paint.textSize, paint)
                                    }
                                    else -> drawRoundRect(tint.copy(alpha = 0.28f),
                                        topLeft = androidx.compose.ui.geometry.Offset(left, top),
                                        size = androidx.compose.ui.geometry.Size(w, h),
                                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f))
                                }
                            }
                        }
                    }
                    previewSummary.textSamples.forEach { sample ->
                        Text(sample, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        previewSummary.colorSamples.forEach { hex ->
                            Box(Modifier.size(24.dp).clip(RoundedCornerShape(5.dp))
                                .background(runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)))
                        }
                    }
                    if (previewComponent.layers.any { it.type == LayerType.TEXT || it.type == LayerType.MORPHING_TEXT }) {
                        OutlinedTextField(value = draftComponentText, onValueChange = { draftComponentText = it },
                            label = { Text("Text content") }, singleLine = false)
                        OutlinedTextField(value = draftComponentFontSize, onValueChange = { draftComponentFontSize = it },
                            label = { Text("Font size") }, singleLine = true)
                        OutlinedTextField(value = draftComponentWidth, onValueChange = { draftComponentWidth = it },
                            label = { Text("Text width") }, singleLine = true)
                        OutlinedTextField(value = draftComponentHeight, onValueChange = { draftComponentHeight = it },
                            label = { Text("Text height") }, singleLine = true)
                    }
                    OutlinedTextField(value = draftComponentColor, onValueChange = { draftComponentColor = it },
                        label = { Text("Layer color (#AARRGGBB)") }, singleLine = true)
                    Text("Edits apply to the new copy only. Your saved component stays unchanged.",
                        color = Color.LightGray, fontSize = 10.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val overrides = com.example.data.ComponentDraftOverrides(
                            textContent = draftComponentText.takeIf { previewComponent.layers.any { layer -> layer.type == LayerType.TEXT || layer.type == LayerType.MORPHING_TEXT } },
                            colorHex = draftComponentColor.takeIf { it.isNotBlank() },
                            fontSize = draftComponentFontSize.toFloatOrNull(),
                            width = draftComponentWidth.toFloatOrNull(),
                            height = draftComponentHeight.toFloatOrNull()
                        )
                        val editedComponent = overrides.applyTo(previewComponent)
                        val clones = editedComponent.instantiate(layers)
                        onReplaceLayers(layers + clones)
                        groupSelection = clones.map { it.id }.toSet()
                        selectedId = clones.lastOrNull()?.id
                        previewComponentIndex = -1
                        showComponentsDialog = false
                        android.widget.Toast.makeText(context, "Edited component added", android.widget.Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        android.widget.Toast.makeText(context, it.message ?: "Check the entered properties", android.widget.Toast.LENGTH_LONG).show()
                    }
                }) { Text("Add edited copy") }
            },
            dismissButton = { TextButton(onClick = { previewComponentIndex = -1 }) { Text("Cancel") } }
        )
    }
    if (renameComponentIndex in savedComponents.indices) {
        AlertDialog(
            onDismissRequest = { renameComponentIndex = -1 },
            title = { Text("Rename component") },
            text = {
                OutlinedTextField(
                    value = renameComponentName,
                    onValueChange = { renameComponentName = it },
                    label = { Text("Component name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = renameComponentName.trim()
                    val collision = savedComponents.withIndex().any { (i, item) ->
                        i != renameComponentIndex && item.name.equals(cleanName, ignoreCase = true)
                    }
                    if (cleanName.isNotEmpty() && !collision) {
                        persistComponents(savedComponents.mapIndexed { i, item ->
                            if (i == renameComponentIndex) item.copy(name = cleanName) else item
                        })
                        renameComponentIndex = -1
                    } else {
                        android.widget.Toast.makeText(context, "Enter a unique component name", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }, enabled = renameComponentName.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameComponentIndex = -1 }) { Text("Cancel") } }
        )
    }

    if (showDuplicateAssets) {
        AlertDialog(onDismissRequest = { showDuplicateAssets = false },
            title = { Text("Duplicate assets") },
            text = {
                if (duplicateAssetGroups.isEmpty()) Text("No identical image files found.")
                else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${duplicateAssetGroups.size} duplicate group(s) found. Files are not deleted automatically.")
                    duplicateAssetGroups.forEachIndexed { index, group ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("${index + 1}. " + group.joinToString(" · ") { it.name }, fontSize = 12.sp)
                            val removable = group.drop(1).count { asset ->
                                com.example.data.AssetLibraryRepository.canDelete(asset, layers, backgroundAssetPath)
                            }
                            TextButton(
                                enabled = removable > 0,
                                onClick = {
                                    val deleted = group.drop(1).count { asset ->
                                        runCatching {
                                            com.example.data.AssetLibraryRepository.deleteUnused(asset, layers, backgroundAssetPath)
                                        }.getOrDefault(false)
                                    }
                                    assetRefresh++
                                    duplicateAssetGroups = com.example.data.AssetLibraryRepository.findDuplicates(File(context.filesDir, "project_assets"))
                                    android.widget.Toast.makeText(context, "Removed $deleted unused duplicate(s); referenced files were kept", android.widget.Toast.LENGTH_LONG).show()
                                }
                            ) {
                                Text("Remove $removable unused copy/copies", color = if (removable > 0) Color(0xFFFF8A80) else Color.Gray, fontSize = 10.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDuplicateAssets = false }) { Text("Done") } }
        )
    }
    if (showIconGlyphPicker && pendingIconLayer != null) {
        AlertDialog(
            onDismissRequest = { showIconGlyphPicker = false; pendingIconLayer = null },
            title = { Text("Choose Icon") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    com.example.data.IconGlyphCatalog.entries.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { item ->
                                OutlinedButton(
                                    onClick = {
                                        val layer = pendingIconLayer ?: return@OutlinedButton
                                        onAddLayer(layer.copy(name = item.label, textContent = item.glyph))
                                        pendingIconLayer = null
                                        showIconGlyphPicker = false
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(item.glyph, fontSize = 22.sp)
                                        Text(item.label, fontSize = 9.sp, maxLines = 1)
                                    }
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showIconGlyphPicker = false; pendingIconLayer = null }) { Text("Cancel") } }
        )
    }

    if (showProperties && selected != null) {
        AlertDialog(onDismissRequest = { showProperties = false }, title = { Text("Object Properties") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                OutlinedTextField(value = selected.name, onValueChange = { onUpdateLayer(selected.copy(name = it)) }, label = { Text("Name") })
                OutlinedTextField(value = selected.textContent, onValueChange = { onUpdateLayer(selected.copy(textContent = it)) }, label = { Text("Text") })
                OutlinedTextField(value = selected.visibilityFormula, onValueChange = { onUpdateLayer(selected.copy(visibilityFormula = it)) }, label = { Text("Visibility formula (e.g. battery > 20 AND charging == 1)") })
                OutlinedTextField(value = selected.textFormula, onValueChange = { onUpdateLayer(selected.copy(textFormula = it)) }, label = { Text("Text formula (e.g. battery + 10)") })
                OutlinedTextField(value = selected.colorFormula, onValueChange = { onUpdateLayer(selected.copy(colorFormula = it)) }, label = { Text("Color rules (e.g. battery < 20 => #FFFF0000; default => #FF00FF00)") })
                val formulaValues = ProjectRuntime.resolveGlobals(globals.associate { it.name to (it.value to it.formula) })
                val resolvedTextPreview = ProjectRuntime.resolveDynamicText(selected.textContent, selected.textFormula, formulaValues)
                val resolvedColorPreview = ProjectRuntime.evaluateColorRules(selected.colorFormula, formulaValues)
                Text("FORMULA PREVIEW", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text("Text: $resolvedTextPreview", style = MaterialTheme.typography.bodySmall)
                Text("Color: ${resolvedColorPreview ?: "Using base color"}", style = MaterialTheme.typography.bodySmall)
                if (selected.textFormula.isNotBlank() && resolvedTextPreview == selected.textContent) {
                    Text("Text formula is invalid or uses an unavailable global.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (selected.colorFormula.isNotBlank() && resolvedColorPreview == null) {
                    Text("Color rules are invalid or no rule matched; base color is kept.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = selected.x.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(x = v)) } }, label = { Text("X") })
                OutlinedTextField(value = selected.y.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(y = v)) } }, label = { Text("Y") })
                OutlinedTextField(value = selected.width.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(width = v.coerceAtLeast(1f))) } }, label = { Text("Width") })
                OutlinedTextField(value = selected.height.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(height = v.coerceAtLeast(1f))) } }, label = { Text("Height") })
                OutlinedTextField(value = selected.rotation.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(rotation = v)) } }, label = { Text("Rotation") })
                OutlinedTextField(value = selected.alpha.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(alpha = v.coerceIn(0f, 1f))) } }, label = { Text("Opacity (0-1)") })
                Text("DEVICE MOTION", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = selected.motionEnabled,
                        onCheckedChange = { onUpdateLayer(selected.copy(motionEnabled = it)) }
                    )
                    Column {
                        Text("Enable tilt parallax", color = Color.White)
                        Text("Uses device accelerometer / gyroscope while wallpaper is visible.", color = Color.LightGray, fontSize = 10.sp)
                    }
                }
                Text("Motion sensitivity: ${selected.motionSensitivity.roundToInt()}", color = Color.LightGray, fontSize = 11.sp)
                Slider(
                    value = selected.motionSensitivity.coerceIn(0f, 40f),
                    onValueChange = { onUpdateLayer(selected.copy(motionSensitivity = it)) },
                    valueRange = 0f..40f,
                    enabled = selected.motionEnabled
                )
                OutlinedTextField(value = selected.colorHex, onValueChange = { onUpdateLayer(selected.copy(colorHex = it)) }, label = { Text("Color (#AARRGGBB)") })
                OutlinedTextField(value = selected.fontName, onValueChange = { onUpdateLayer(selected.copy(fontName = it)) }, label = { Text("Font family") })
                OutlinedTextField(value = selected.fontStyle, onValueChange = { onUpdateLayer(selected.copy(fontStyle = it)) }, label = { Text("Font style (NORMAL/BOLD/ITALIC)") })
                OutlinedTextField(value = selected.textAlign, onValueChange = { onUpdateLayer(selected.copy(textAlign = it.uppercase())) }, label = { Text("Text alignment (LEFT/CENTER/RIGHT)") })
                OutlinedTextField(value = selected.gravity, onValueChange = { onUpdateLayer(selected.copy(gravity = it.uppercase())) }, label = { Text("Object gravity (TOP/CENTER/BOTTOM)") })
                Text("TEXT OVERFLOW", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("WRAP", "SHRINK", "CLIP").forEach { mode ->
                        FilterChip(
                            selected = selected.textOverflowMode == mode,
                            onClick = { onUpdateLayer(selected.copy(textOverflowMode = mode)) },
                            label = { Text(mode, fontSize = 10.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = selected.textMaxLines.toString(),
                    onValueChange = { it.toIntOrNull()?.let { value -> onUpdateLayer(selected.copy(textMaxLines = value.coerceIn(0, 100))) } },
                    label = { Text("Maximum lines (0 = unlimited)") }
                )
                Text("Minimum shrink font size: ${selected.textMinFontSize.roundToInt()} sp", color = Color.LightGray, fontSize = 11.sp)
                Slider(
                    value = selected.textMinFontSize.coerceIn(1f, 240f),
                    onValueChange = { onUpdateLayer(selected.copy(textMinFontSize = it)) },
                    valueRange = 1f..240f
                )
                if (selected.type == LayerType.TEXT || selected.type == LayerType.MORPHING_TEXT) {
                    Text("TEXT ENTRANCE ANIMATION", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("NONE", "CHARACTER", "WORD", "TYPEWRITER", "STAGGER").forEach { mode ->
                            FilterChip(
                                selected = selected.textAnimationMode == mode,
                                onClick = { onUpdateLayer(selected.copy(textAnimationMode = mode)) },
                                label = { Text(mode, fontSize = 9.sp) }
                            )
                        }
                    }
                    Text("Entrance style", color = Color.LightGray, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("FADE", "BOUNCE", "SLIDE").forEach { style ->
                            FilterChip(
                                selected = selected.textAnimationStyle == style,
                                onClick = { onUpdateLayer(selected.copy(textAnimationStyle = style)) },
                                label = { Text(style, fontSize = 10.sp) }
                            )
                        }
                    }
                    Text("Direction", color = Color.LightGray, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("UP", "DOWN", "LEFT", "RIGHT").forEach { direction ->
                            FilterChip(
                                selected = selected.textAnimationDirection == direction,
                                onClick = { onUpdateLayer(selected.copy(textAnimationDirection = direction)) },
                                label = { Text(direction, fontSize = 10.sp) }
                            )
                        }
                    }
                    Text("Character / word stagger: ${selected.textAnimationStaggerMs} ms", color = Color.LightGray, fontSize = 11.sp)
                    Slider(
                        value = selected.textAnimationStaggerMs.coerceIn(0L, 500L).toFloat(),
                        onValueChange = { onUpdateLayer(selected.copy(textAnimationStaggerMs = it.toLong())) },
                        valueRange = 0f..500f
                    )
                    OutlinedTextField(
                        value = selected.animationDelay.toString(),
                        onValueChange = { it.toLongOrNull()?.let { value -> onUpdateLayer(selected.copy(animationDelay = value.coerceIn(0L, 60000L))) } },
                        label = { Text("Text entrance start delay (ms)") }
                    )
                    Text("ANIMATION PRESET LIBRARY", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { animationPresetName = ""; showSaveAnimationPresetDialog = true }) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Text("Save animation")
                        }
                    }
                    Text("BUILT-IN PRESETS", color = Color.LightGray, fontSize = 10.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        com.example.data.SavedTextAnimationPreset.builtIns.forEach { preset ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(preset.name, color = Color.White, fontSize = 11.sp)
                                    Text("${preset.mode} • ${preset.style} • ${preset.durationMs} ms", color = Color.Gray, fontSize = 9.sp)
                                }
                                TextButton(onClick = { previewingAnimationPreset = preset }) { Text("Preview") }
                                TextButton(onClick = { onUpdateLayer(preset.applyTo(selected)); previewingAnimationPreset = null }) { Text("Apply") }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { exportAnimationPresets.launch("akki-text-animation-presets.json") }) {
                            Icon(Icons.Default.FileUpload, contentDescription = null)
                            Text("Export")
                        }
                        TextButton(onClick = { importAnimationPresets.launch(arrayOf("application/json", "text/*")) }) {
                            Icon(Icons.Default.FileDownload, contentDescription = null)
                            Text("Import")
                        }
                    }
                    Text("MY ANIMATION PRESETS", color = Color.LightGray, fontSize = 10.sp)
                    if (savedAnimationPresets.isEmpty()) {
                        Text("No animation presets saved yet.", color = Color.Gray, fontSize = 10.sp)
                    } else {
                        savedAnimationPresets.forEachIndexed { index, preset ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(preset.name, color = Color.White, fontSize = 11.sp)
                                    Text("${preset.mode} • ${preset.style} • ${preset.direction}", color = Color.Gray, fontSize = 9.sp)
                                }
                                TextButton(onClick = { previewingAnimationPreset = preset }) { Text("Preview") }
                                TextButton(onClick = { onUpdateLayer(preset.applyTo(selected)); previewingAnimationPreset = null }) { Text("Apply") }
                                TextButton(onClick = {
                                    renameAnimationPresetIndex = index
                                    renameAnimationPresetName = preset.name
                                    showRenameAnimationPresetDialog = true
                                }) { Text("Rename") }
                                TextButton(onClick = {
                                    var copyName = "${preset.name} Copy"
                                    var suffix = 2
                                    while (savedAnimationPresets.any { it.name.equals(copyName, ignoreCase = true) }) {
                                        copyName = "${preset.name} Copy $suffix"
                                        suffix++
                                    }
                                    persistAnimationPresets(savedAnimationPresets + preset.duplicate(copyName))
                                }) { Text("Duplicate") }
                                IconButton(onClick = { persistAnimationPresets(savedAnimationPresets.filterIndexed { i, _ -> i != index }) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete animation preset", tint = Color(0xFFFF8A80))
                                }
                            }
                        }
                    }
                    Text("Preview the entrance in the Animations tab using Play.", color = Color.Gray, fontSize = 10.sp)
                }
                Text("QUICK EFFECT PRESETS", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    com.example.data.TextEffectPreset.values().forEach { preset ->
                        TextButton(
                            onClick = { onUpdateLayer(com.example.data.TextEffectPresets.apply(selected, preset)) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) { Text(preset.title, fontSize = 10.sp) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MY SAVED PRESETS", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    TextButton(onClick = { textPresetName = ""; showSaveTextPresetDialog = true }) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Text("Save current")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = { exportTextPresets.launch("akki-text-effect-presets.json") }) {
                        Icon(Icons.Default.FileDownload, contentDescription = null)
                        Text("Export")
                    }
                    TextButton(onClick = { importTextPresets.launch(arrayOf("application/json", "text/*")) }) {
                        Icon(Icons.Default.FileUpload, contentDescription = null)
                        Text("Import")
                    }
                }
                if (savedTextPresets.isNotEmpty()) {
                    OutlinedTextField(
                        value = textPresetSearchQuery,
                        onValueChange = { textPresetSearchQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Search saved text presets") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
                    )
                }
                val matchingTextPresets = savedTextPresets.withIndex().filter {
                    it.value.name.contains(textPresetSearchQuery.trim(), ignoreCase = true)
                }
                if (savedTextPresets.isEmpty()) {
                    Text("No custom presets saved yet.", color = Color.LightGray, fontSize = 11.sp)
                } else if (matchingTextPresets.isEmpty()) {
                    Text("No presets match your search.", color = Color.LightGray, fontSize = 11.sp)
                } else {
                    matchingTextPresets.forEach { indexedPreset ->
                        val index = indexedPreset.index
                        val preset = indexedPreset.value
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(preset.name, color = Color.White, modifier = Modifier.weight(1f), fontSize = 12.sp)
                            TextButton(onClick = { onUpdateLayer(preset.applyTo(selected)) }) { Text("Apply") }
                            TextButton(onClick = {
                                renameTextPresetIndex = index
                                renameTextPresetName = preset.name
                                showRenameTextPresetDialog = true
                            }) { Text("Rename") }
                            TextButton(onClick = {
                                var copyName = "${preset.name} Copy"
                                var suffix = 2
                                while (savedTextPresets.any { it.name.equals(copyName, ignoreCase = true) }) {
                                    copyName = "${preset.name} Copy $suffix"
                                    suffix++
                                }
                                persistTextPresets(savedTextPresets + preset.duplicate(copyName))
                            }) { Text("Duplicate") }
                            IconButton(onClick = { persistTextPresets(savedTextPresets.filterIndexed { i, _ -> i != index }) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete preset", tint = Color(0xFFFF8A80))
                            }
                        }
                    }
                }
                Text("ADVANCED TEXT EFFECTS", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                if (selected.type == LayerType.SHAPE_PATH) {
                    Text("SVG PATH • 100 × 100 VIEWPORT", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    OutlinedTextField(
                        value = selected.svgPathData,
                        onValueChange = { onUpdateLayer(selected.copy(svgPathData = it)) },
                        label = { Text("SVG path data") },
                        placeholder = { Text("M 10 10 L 90 10 L 50 90 Z") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Supports standard SVG path commands. Keep coordinates in the 0–100 viewport; malformed paths are skipped safely.", color = Color.LightGray, fontSize = 10.sp)
                }
                OutlinedTextField(value = selected.gradientStart, onValueChange = { onUpdateLayer(selected.copy(gradientStart = it)) }, label = { Text("Gradient start color") })
                OutlinedTextField(value = selected.gradientEnd, onValueChange = { onUpdateLayer(selected.copy(gradientEnd = it)) }, label = { Text("Gradient end color") })
                Text("Gradient angle: ${selected.gradientAngle.roundToInt()}°", color = Color.LightGray, fontSize = 11.sp)
                Slider(value = selected.gradientAngle.coerceIn(0f, 360f), onValueChange = { onUpdateLayer(selected.copy(gradientAngle = it)) }, valueRange = 0f..360f)
                OutlinedTextField(value = selected.textStrokeColor, onValueChange = { onUpdateLayer(selected.copy(textStrokeColor = it)) }, label = { Text("Text outline color") })
                Text("Outline width: ${"%.1f".format(selected.textStrokeWidth)}", color = Color.LightGray, fontSize = 11.sp)
                Slider(value = selected.textStrokeWidth.coerceIn(0f, 40f), onValueChange = { onUpdateLayer(selected.copy(textStrokeWidth = it)) }, valueRange = 0f..40f)
                OutlinedTextField(value = selected.borderColor, onValueChange = { onUpdateLayer(selected.copy(borderColor = it)) }, label = { Text("Border color") })
                OutlinedTextField(value = selected.borderWidth.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(borderWidth = v.coerceAtLeast(0f))) } }, label = { Text("Border width") })
                OutlinedTextField(value = selected.cornerRadius.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(cornerRadius = v.coerceAtLeast(0f))) } }, label = { Text("Corner radius") })
                OutlinedTextField(value = selected.shadowColor, onValueChange = { onUpdateLayer(selected.copy(shadowColor = it)) }, label = { Text("Shadow color") })
                Text("Shadow blur: ${selected.shadowRadius.roundToInt()} px", color = Color.LightGray, fontSize = 11.sp)
                Slider(value = selected.shadowRadius.coerceIn(0f, 100f), onValueChange = { onUpdateLayer(selected.copy(shadowRadius = it)) }, valueRange = 0f..100f)
                Text("Shadow X: ${selected.shadowDx.roundToInt()} px", color = Color.LightGray, fontSize = 11.sp)
                Slider(value = selected.shadowDx.coerceIn(-100f, 100f), onValueChange = { onUpdateLayer(selected.copy(shadowDx = it)) }, valueRange = -100f..100f)
                Text("Shadow Y: ${selected.shadowDy.roundToInt()} px", color = Color.LightGray, fontSize = 11.sp)
                Slider(value = selected.shadowDy.coerceIn(-100f, 100f), onValueChange = { onUpdateLayer(selected.copy(shadowDy = it)) }, valueRange = -100f..100f)
                val shadowDistance = kotlin.math.sqrt(
                    selected.shadowDx * selected.shadowDx + selected.shadowDy * selected.shadowDy
                )
                val shadowAngle = if (shadowDistance < 0.01f) 45f else
                    ((Math.toDegrees(kotlin.math.atan2(selected.shadowDy, selected.shadowDx).toDouble()).toFloat() + 360f) % 360f)
                val parsedShadowColor = runCatching { android.graphics.Color.parseColor(selected.shadowColor) }
                    .getOrDefault(android.graphics.Color.BLACK)
                val shadowOpacity = android.graphics.Color.alpha(parsedShadowColor) / 255f
                Text("Shadow angle: ${shadowAngle.roundToInt()}°", color = Color.LightGray, fontSize = 11.sp)
                Slider(
                    value = shadowAngle.coerceIn(0f, 360f),
                    onValueChange = { angle ->
                        val radians = Math.toRadians(angle.toDouble())
                        onUpdateLayer(selected.copy(
                            shadowDx = kotlin.math.cos(radians).toFloat() * shadowDistance,
                            shadowDy = kotlin.math.sin(radians).toFloat() * shadowDistance
                        ))
                    },
                    valueRange = 0f..360f
                )
                Text("Shadow opacity: ${(shadowOpacity * 100).roundToInt()}%", color = Color.LightGray, fontSize = 11.sp)
                Slider(
                    value = shadowOpacity,
                    onValueChange = { opacity ->
                        val alpha = (opacity.coerceIn(0f, 1f) * 255).roundToInt()
                        val color = android.graphics.Color.argb(
                            alpha,
                            android.graphics.Color.red(parsedShadowColor),
                            android.graphics.Color.green(parsedShadowColor),
                            android.graphics.Color.blue(parsedShadowColor)
                        )
                        onUpdateLayer(selected.copy(shadowColor = "#%08X".format(color)))
                    },
                    valueRange = 0f..1f
                )
                OutlinedTextField(value = selected.padding.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(padding = v.coerceAtLeast(0f))) } }, label = { Text("Padding") })
                OutlinedTextField(value = selected.fontSize.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(fontSize = v.coerceIn(1f, 240f))) } }, label = { Text("Font size (sp)") })
                OutlinedTextField(value = selected.blurRadius.toString(), onValueChange = { it.toFloatOrNull()?.let { v -> onUpdateLayer(selected.copy(blurRadius = v.coerceIn(0f, 100f))) } }, label = { Text("Blur radius") })
                OutlinedTextField(value = selected.glowColor, onValueChange = { onUpdateLayer(selected.copy(glowColor = it)) }, label = { Text("Glow color") })
                Text("Glow radius: ${selected.glowRadius.roundToInt()} px", color = Color.LightGray, fontSize = 11.sp)
                Slider(value = selected.glowRadius.coerceIn(0f, 100f), onValueChange = { onUpdateLayer(selected.copy(glowRadius = it)) }, valueRange = 0f..100f)
                OutlinedTextField(value = selected.animationDelay.toString(), onValueChange = { it.toLongOrNull()?.let { v -> onUpdateLayer(selected.copy(animationDelay = v.coerceAtLeast(0L))) } }, label = { Text("Animation delay (ms)") })
                OutlinedTextField(value = selected.animationTrigger, onValueChange = { onUpdateLayer(selected.copy(animationTrigger = it.uppercase())) }, label = { Text("Animation trigger (ALWAYS / TAP)") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = selected.animationReverse, onCheckedChange = { onUpdateLayer(selected.copy(animationReverse = it)) })
                    Text("Reverse animation", color = Color.White)
                }
                if (selected.type == LayerType.PROGRESS) {
                    Text("PROGRESS COMPONENT", color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Text("Value source", color = Color.LightGray, fontSize = 11.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = selected.progressSource == "MANUAL", onClick = { onUpdateLayer(selected.copy(progressSource = "MANUAL")) }, label = { Text("Manual") })
                            FilterChip(selected = selected.progressSource == "BATTERY", onClick = { onUpdateLayer(selected.copy(progressSource = "BATTERY", progressMax = 100f)) }, label = { Text("Battery %") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = selected.progressSource == "STORAGE", onClick = { onUpdateLayer(selected.copy(progressSource = "STORAGE", progressMax = 100f)) }, label = { Text("Storage used") })
                            FilterChip(selected = selected.progressSource == "MEMORY", onClick = { onUpdateLayer(selected.copy(progressSource = "MEMORY", progressMax = 100f)) }, label = { Text("Memory used") })
                        }
                    }
                    Text("Display style", color = Color.LightGray, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = selected.progressStyle == "LINEAR", onClick = { onUpdateLayer(selected.copy(progressStyle = "LINEAR")) }, label = { Text("Linear") })
                        FilterChip(selected = selected.progressStyle == "RADIAL", onClick = { onUpdateLayer(selected.copy(progressStyle = "RADIAL")) }, label = { Text("Circular") })
                    }
                    if (selected.progressSource == "MANUAL") OutlinedTextField(
                        value = selected.progressValue.toString(),
                        onValueChange = { raw -> raw.toFloatOrNull()?.takeIf { it.isFinite() }?.let { value ->
                            onUpdateLayer(selected.copy(progressValue = value.coerceIn(0f, selected.progressMax.takeIf { it.isFinite() && it > 0f } ?: 1f)))
                        } },
                        label = { Text("Progress value") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = selected.progressMax.toString(),
                        onValueChange = { raw -> raw.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }?.let { maximum ->
                            onUpdateLayer(selected.copy(progressMax = maximum, progressValue = selected.progressValue.coerceIn(0f, maximum)))
                        } },
                        label = { Text("Maximum value") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = selected.progressColor,
                        onValueChange = { onUpdateLayer(selected.copy(progressColor = it)) },
                        label = { Text("Progress color (#AARRGGBB)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = selected.borderColor,
                        onValueChange = { onUpdateLayer(selected.copy(borderColor = it)) },
                        label = { Text("Track color (#AARRGGBB)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text("Track thickness: ${selected.borderWidth.coerceAtLeast(1f).roundToInt()} px", color = Color.LightGray, fontSize = 11.sp)
                    Slider(
                        value = selected.borderWidth.coerceIn(1f, 30f),
                        onValueChange = { onUpdateLayer(selected.copy(borderWidth = it)) },
                        valueRange = 1f..30f
                    )
                    if (selected.progressStyle == "RADIAL") {
                        Text("Start angle: ${selected.progressStartAngle.roundToInt()}°", color = Color.LightGray, fontSize = 11.sp)
                        Slider(
                            value = selected.progressStartAngle.coerceIn(-180f, 180f),
                            onValueChange = { onUpdateLayer(selected.copy(progressStartAngle = it)) },
                            valueRange = -180f..180f
                        )
                        Text("Arc range: ${selected.progressSweepAngle.roundToInt()}°", color = Color.LightGray, fontSize = 11.sp)
                        Slider(
                            value = selected.progressSweepAngle.coerceIn(30f, 360f),
                            onValueChange = { onUpdateLayer(selected.copy(progressSweepAngle = it)) },
                            valueRange = 30f..360f
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selected.progressClockwise, onCheckedChange = { onUpdateLayer(selected.copy(progressClockwise = it)) })
                            Text("Clockwise direction", color = Color.White)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = selected.progressShowPercentage,
                            onCheckedChange = { onUpdateLayer(selected.copy(progressShowPercentage = it)) }
                        )
                        Text("Show value label", color = Color.White)
                    }
                    Text("Label format", color = Color.LightGray, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selected.progressDisplayMode != "VALUE",
                            onClick = { onUpdateLayer(selected.copy(progressDisplayMode = "PERCENT")) },
                            label = { Text("Percentage") }
                        )
                        FilterChip(
                            selected = selected.progressDisplayMode == "VALUE",
                            onClick = { onUpdateLayer(selected.copy(progressDisplayMode = "VALUE")) },
                            label = { Text("Actual value") }
                        )
                    }
                    OutlinedTextField(
                        value = selected.progressPrefix,
                        onValueChange = { onUpdateLayer(selected.copy(progressPrefix = it.take(24))) },
                        label = { Text("Label prefix") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = selected.progressSuffix,
                        onValueChange = { onUpdateLayer(selected.copy(progressSuffix = it.take(24))) },
                        label = { Text("Label suffix") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    if (selected.progressDisplayMode == "VALUE") {
                        Text("Decimal places: ${selected.progressPrecision.coerceIn(0, 3)}", color = Color.LightGray, fontSize = 11.sp)
                        Slider(
                            value = selected.progressPrecision.coerceIn(0, 3).toFloat(),
                            onValueChange = { onUpdateLayer(selected.copy(progressPrecision = it.toInt())) },
                            valueRange = 0f..3f,
                            steps = 2
                        )
                    }
                }
                if (selected.type == LayerType.MORPHING_TEXT) {
                    Text("Text follows a curved path. Adjust the curve and orientation.", color = Color.LightGray, fontSize = 11.sp)
                    Text("Curve: ${selected.morphingCurveDegrees.toInt()}°", color = Color.White, fontSize = 12.sp)
                    Slider(
                        value = selected.morphingCurveDegrees.coerceIn(-180f, 180f),
                        onValueChange = { onUpdateLayer(selected.copy(morphingCurveDegrees = it)) },
                        valueRange = -180f..180f
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = selected.morphingFlip, onCheckedChange = { onUpdateLayer(selected.copy(morphingFlip = it)) })
                        Text("Flip text", color = Color.White)
                    }
                }
                if (selected.type == LayerType.SERIES) {
                    var sourceMenuExpanded by remember(selected.id) { mutableStateOf(false) }
                    val sourceLabel = when (selected.seriesSource.uppercase()) {
                        "TIME" -> "Time"
                        "BATTERY" -> "Battery"
                        else -> "Date"
                    }
                    Text("Live value source", color = Color.LightGray, fontSize = 11.sp)
                    ExposedDropdownMenuBox(
                        expanded = sourceMenuExpanded,
                        onExpandedChange = { sourceMenuExpanded = !sourceMenuExpanded }
                    ) {
                        OutlinedTextField(
                            value = sourceLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Series source") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(sourceMenuExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = sourceMenuExpanded,
                            onDismissRequest = { sourceMenuExpanded = false }
                        ) {
                            com.example.data.SeriesValueFormatter.sources.forEach { source ->
                                DropdownMenuItem(
                                    text = { Text(source.lowercase().replaceFirstChar { it.uppercase() }) },
                                    onClick = {
                                        val defaultFormat = if (source == "TIME") "HH:mm" else "dd MMM yyyy"
                                        onUpdateLayer(selected.copy(seriesSource = source, seriesFormat = if (source == "BATTERY") "" else defaultFormat))
                                        sourceMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    if (selected.seriesSource.uppercase() != "BATTERY") {
                        val formatOptions = if (selected.seriesSource.uppercase() == "TIME")
                            com.example.data.SeriesValueFormatter.timeFormats
                        else com.example.data.SeriesValueFormatter.dateFormats
                        var formatMenuExpanded by remember(selected.id, selected.seriesSource) { mutableStateOf(false) }
                        val activeFormat = selected.seriesFormat.takeIf { it in formatOptions } ?: formatOptions.first()
                        ExposedDropdownMenuBox(
                            expanded = formatMenuExpanded,
                            onExpandedChange = { formatMenuExpanded = !formatMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = activeFormat,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Display format") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(formatMenuExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = formatMenuExpanded,
                                onDismissRequest = { formatMenuExpanded = false }
                            ) {
                                formatOptions.forEach { format ->
                                    DropdownMenuItem(
                                        text = { Text(format) },
                                        onClick = {
                                            onUpdateLayer(selected.copy(seriesFormat = format))
                                            formatMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        Text("Battery percentage updates from the live device battery.", color = Color.LightGray, fontSize = 10.sp)
                    }
                }
                if (selected.type == LayerType.CALENDAR) {
                    Text("Calendar access is read-only. Events are not changed.", color = Color.LightGray, fontSize = 12.sp)
                    OutlinedTextField(value = selected.calendarDaysAhead.toString(), onValueChange = { it.toIntOrNull()?.let { v -> onUpdateLayer(selected.copy(calendarDaysAhead = v.coerceIn(1, 365))) } }, label = { Text("Look ahead (days, 1–365)") })
                    OutlinedTextField(value = selected.calendarMaxEvents.toString(), onValueChange = { it.toIntOrNull()?.let { v -> onUpdateLayer(selected.copy(calendarMaxEvents = v.coerceIn(1, 20))) } }, label = { Text("Maximum events (1–20)") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = selected.calendarShowTime, onCheckedChange = { onUpdateLayer(selected.copy(calendarShowTime = it)) })
                        Text("Show event time", color = Color.White)
                    }
                    Text(if (com.example.wallpaper.CalendarEventRepository.hasReadPermission(context)) "Calendar permission granted" else "Tap Add Calendar & Events to request calendar permission.", color = Color.LightGray, fontSize = 11.sp)
                }
                if (selected.type == LayerType.WEATHER) {
                    var latitudeInput by remember(selected.id) { mutableStateOf(selected.weatherLatitude.toString()) }
                    var longitudeInput by remember(selected.id) { mutableStateOf(selected.weatherLongitude.toString()) }
                    OutlinedTextField(value = latitudeInput, onValueChange = { input ->
                        latitudeInput = input
                        input.toFloatOrNull()?.let { value ->
                            onUpdateLayer(selected.copy(weatherLatitude = value.coerceIn(-90f, 90f)))
                        }
                    }, label = { Text("Latitude (-90 to 90)") })
                    OutlinedTextField(value = longitudeInput, onValueChange = { input ->
                        longitudeInput = input
                        input.toFloatOrNull()?.let { value ->
                            onUpdateLayer(selected.copy(weatherLongitude = value.coerceIn(-180f, 180f)))
                        }
                    }, label = { Text("Longitude (-180 to 180)") })
                    Text("Temperature unit", color = Color.White, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = selected.weatherTemperatureUnit == "C", onClick = { onUpdateLayer(selected.copy(weatherTemperatureUnit = "C")) }, label = { Text("Celsius (°C)") })
                        FilterChip(selected = selected.weatherTemperatureUnit == "F", onClick = { onUpdateLayer(selected.copy(weatherTemperatureUnit = "F")) }, label = { Text("Fahrenheit (°F)") })
                    }
                    Text("Wind speed unit", color = Color.White, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = selected.weatherWindUnit == "KMH", onClick = { onUpdateLayer(selected.copy(weatherWindUnit = "KMH")) }, label = { Text("km/h") })
                        FilterChip(selected = selected.weatherWindUnit == "MPH", onClick = { onUpdateLayer(selected.copy(weatherWindUnit = "MPH")) }, label = { Text("mph") })
                    }
                    Text("Enter coordinates for the location whose weather you want to display.", color = Color.LightGray, fontSize = 12.sp)
                }
                if (selected.type == LayerType.COMPONENT) {
                    Text("Component type", color = Color.White, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("CLOCK" to "Clock", "BATTERY" to "Battery", "MUSIC" to "Music").forEach { (kind, label) ->
                            FilterChip(
                                selected = selected.componentKind.equals(kind, ignoreCase = true),
                                onClick = { onUpdateLayer(selected.copy(componentKind = kind)) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Text(
                        when (selected.componentKind.uppercase()) {
                            "CLOCK" -> "Displays the current time on the lock screen."
                            "MUSIC" -> "Displays the active media session when notification access is enabled."
                            else -> "Displays the live device battery percentage and charging state."
                        },
                        color = Color.LightGray,
                        fontSize = 11.sp
                    )
                }
            }
        }, confirmButton = { TextButton(onClick = { showProperties = false }) { Text("Done") } })
    }

    if (previewingAnimationPreset != null && selected != null) {
        val previewLayer = previewingAnimationPreset!!.applyTo(selected)
        AlertDialog(
            onDismissRequest = { previewingAnimationPreset = null },
            title = { Text("Preview: ${previewingAnimationPreset!!.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Live preview using the selected text layer. Your layer is unchanged until you tap Apply.", color = Color.Gray, fontSize = 11.sp)
                    Box(
                        Modifier.fillMaxWidth().height(150.dp)
                            .background(Color(0xFF20242B), RoundedCornerShape(12.dp))
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AndroidView(
                            factory = { StyledTextPreviewView(it) },
                            update = { it.setLayer(previewLayer, presetPreviewPlayheadMs) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { presetPreviewReplayNonce++ }) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Text("Replay")
                        }
                    }
                    Text("${previewingAnimationPreset!!.mode} • ${previewingAnimationPreset!!.style} • ${previewingAnimationPreset!!.durationMs} ms", color = Color.LightGray, fontSize = 10.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateLayer(previewLayer)
                    previewingAnimationPreset = null
                }) { Text("Apply to layer") }
            },
            dismissButton = {
                TextButton(onClick = { previewingAnimationPreset = null }) { Text("Close") }
            }
        )
    }

    if (showRenameAnimationPresetDialog) {
        AlertDialog(
            onDismissRequest = { showRenameAnimationPresetDialog = false },
            title = { Text("Rename Animation Preset") },
            text = {
                OutlinedTextField(
                    value = renameAnimationPresetName,
                    onValueChange = { renameAnimationPresetName = it },
                    label = { Text("Preset name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = renameAnimationPresetName.trim()
                    if (cleanName.isNotEmpty() && renameAnimationPresetIndex in savedAnimationPresets.indices) {
                        val collision = savedAnimationPresets.withIndex().any { (i, item) ->
                            i != renameAnimationPresetIndex && item.name.equals(cleanName, ignoreCase = true)
                        }
                        if (!collision) {
                            persistAnimationPresets(savedAnimationPresets.mapIndexed { i, item ->
                                if (i == renameAnimationPresetIndex) item.renamed(cleanName) else item
                            })
                            showRenameAnimationPresetDialog = false
                        } else {
                            android.widget.Toast.makeText(context, "A preset with this name already exists", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }, enabled = renameAnimationPresetName.isNotBlank()) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameAnimationPresetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveAnimationPresetDialog && selected != null) {
        AlertDialog(
            onDismissRequest = { showSaveAnimationPresetDialog = false },
            title = { Text("Save Text Animation Preset") },
            text = {
                OutlinedTextField(
                    value = animationPresetName,
                    onValueChange = { animationPresetName = it },
                    label = { Text("Preset name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = animationPresetName.trim()
                    if (name.isNotEmpty()) {
                        val preset = com.example.data.SavedTextAnimationPreset.capture(name, selected)
                        val updated = savedAnimationPresets.filterNot { it.name.equals(name, ignoreCase = true) } + preset
                        persistAnimationPresets(updated)
                        showSaveAnimationPresetDialog = false
                    }
                }, enabled = animationPresetName.isNotBlank()) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveAnimationPresetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRenameTextPresetDialog) {
        AlertDialog(
            onDismissRequest = { showRenameTextPresetDialog = false },
            title = { Text("Rename Text Effect Preset") },
            text = {
                OutlinedTextField(
                    value = renameTextPresetName,
                    onValueChange = { renameTextPresetName = it },
                    label = { Text("Preset name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleanName = renameTextPresetName.trim()
                    if (cleanName.isNotEmpty() && renameTextPresetIndex in savedTextPresets.indices) {
                        val collision = savedTextPresets.withIndex().any { (i, item) ->
                            i != renameTextPresetIndex && item.name.equals(cleanName, ignoreCase = true)
                        }
                        if (!collision) {
                            persistTextPresets(savedTextPresets.mapIndexed { i, item ->
                                if (i == renameTextPresetIndex) item.renamed(cleanName) else item
                            })
                            showRenameTextPresetDialog = false
                        } else {
                            android.widget.Toast.makeText(context, "A preset with this name already exists", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }, enabled = renameTextPresetName.isNotBlank()) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameTextPresetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSaveTextPresetDialog && selected != null) {
        AlertDialog(
            onDismissRequest = { showSaveTextPresetDialog = false },
            title = { Text("Save Text Effect Preset") },
            text = {
                OutlinedTextField(
                    value = textPresetName,
                    onValueChange = { textPresetName = it },
                    label = { Text("Preset name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = textPresetName.trim()
                    if (name.isNotEmpty()) {
                        val preset = com.example.data.SavedTextEffectPreset.capture(name, selected)
                        val updated = savedTextPresets.filterNot { it.name.equals(name, ignoreCase = true) } + preset
                        persistTextPresets(updated)
                        showSaveTextPresetDialog = false
                    }
                }, enabled = textPresetName.isNotBlank()) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveTextPresetDialog = false }) { Text("Cancel") } }
        )
    }

    if (showFontLibrary) {
        FontLibraryDialog(
            fontDirectory = File(context.filesDir, "project_assets/fonts"),
            layers = layers,
            selectedLayer = selected,
            onApply = { font ->
                selected?.let { layer ->
                    onUpdateLayer(layer.copy(
                        fontAssetPath = font.absolutePath,
                        fontAssetId = font.nameWithoutExtension,
                        fontName = font.nameWithoutExtension
                    ))
                }
            },
            onReplaceLayers = onReplaceLayers,
            onDismiss = { showFontLibrary = false }
        )
    }

    if (renameAsset != null) {
        AlertDialog(
            onDismissRequest = { renameAsset = null },
            title = { Text("Rename asset") },
            text = { OutlinedTextField(value = renameAssetName, onValueChange = { renameAssetName = it },
                label = { Text("Asset name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    val source = renameAsset
                    if (source != null) runCatching {
                        val result = com.example.data.AssetLibraryRepository.rename(source, renameAssetName, layers, backgroundAssetPath)
                        onReplaceLayers(result.layers)
                        if (result.backgroundAssetPath != backgroundAssetPath) {
                            backgroundAssetPath = result.backgroundAssetPath
                            onUpdateCanvas(canvas.copy(backgroundAssetPath = backgroundAssetPath))
                            wallpaperPrefs.edit().putString("background_asset", backgroundAssetPath).apply()
                        }
                        assetRefresh++
                        renameAsset = null
                    }.onFailure { android.widget.Toast.makeText(context, it.message ?: "Rename failed", android.widget.Toast.LENGTH_LONG).show() }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameAsset = null }) { Text("Cancel") } }
        )
    }

    if (showAddDialog) {
        val options = AddItemCatalog.definitions
        val left = options.filterIndexed { index, _ -> index % 2 == 0 }
        val right = options.filterIndexed { index, _ -> index % 2 == 1 }
        Dialog(
            onDismissRequest = { showAddDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(Modifier.fillMaxSize().background(Color(0xFF303030))) {
                Row(
                    Modifier.fillMaxWidth().height(56.dp).background(Color(0xFF424242)).clickable { showAddDialog = false }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Menu, "Menu", tint = Color.White)
                    Spacer(Modifier.width(18.dp))
                    Text("Add Item", color = Color.White, fontSize = 18.sp)
                }
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    @Composable
                    fun itemColumn(itemsForColumn: List<com.example.data.AddItemDefinition>) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            itemsForColumn.forEach { option ->
                                Card(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        if (option.type == LayerType.CALENDAR) {
                                            val calendarLayer = option.createLayer(System.nanoTime().toString())
                                            if (com.example.wallpaper.CalendarEventRepository.hasReadPermission(context)) onAddLayer(calendarLayer)
                                            else {
                                                pendingCalendarLayer = calendarLayer
                                                calendarPermissionLauncher.launch(android.Manifest.permission.READ_CALENDAR)
                                            }
                                            showAddDialog = false
                                            return@clickable
                                        }
                                        if (option.requiresAssetPicker) {
                                            assetPicker.launch(arrayOf("image/*"))
                                            showAddDialog = false
                                            return@clickable
                                        }
                                        if (option.type == LayerType.ICON) {
                                            pendingIconLayer = option.createLayer(System.nanoTime().toString())
                                            showIconGlyphPicker = true
                                            showAddDialog = false
                                            return@clickable
                                        }
                                        onAddLayer(option.createLayer(System.nanoTime().toString()))
                                        showAddDialog = false
                                    },
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF606060)),
                                    shape = RoundedCornerShape(1.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                ) {
                                    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                when (option.title) {
                                                    "Component", "Clock Component", "Battery Component", "Music Component" -> Icons.Default.Inventory2
                                                    "Text" -> Icons.Default.TextFields
                                                    "Shape", "Rectangle", "Circle", "Path" -> Icons.Default.Category
                                                    "Image" -> Icons.Default.Image
                                                    "Icon" -> Icons.Default.Extension
                                                    "Progress" -> Icons.Default.DonutLarge
                                                    "Morphing Text" -> Icons.Default.FormatItalic
                                                    "Series" -> Icons.Default.FormatListNumbered
                                                    "Overlap Group" -> Icons.Default.Layers
                                                    "Stack Group" -> Icons.Default.Storage
                                                    else -> Icons.Default.Movie
                                                },
                                                contentDescription = null,
                                                tint = Color(0xFFE0E0E0),
                                                modifier = Modifier.size(27.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(option.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Normal, maxLines = 1)
                                        }
                                        Spacer(Modifier.height(5.dp))
                                        Text(option.description, color = Color(0xFFE0E0E0), fontSize = 14.sp, lineHeight = 20.sp)
                                    }
                                }
                            }
                        }
                    }
                    itemColumn(left)
                    itemColumn(right)
                }
            }
        }
    }
}

private fun layerColor(hex: String): Color = try { Color(android.graphics.Color.parseColor(hex)) } catch (_: Exception) { Color(0xFFE6E6E6) }

private class SvgPathPreviewView(context: Context, private var layer: LayerModel) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    fun setLayer(value: LayerModel) {
        if (layer != value) { layer = value; invalidate() }
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val current = layer
        val bounds = android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat())
        val style = org.json.JSONObject().apply {
            put("svgPathData", current.svgPathData)
            put("borderColor", current.borderColor)
            put("borderWidth", current.borderWidth)
        }
        val color = runCatching { android.graphics.Color.parseColor(current.colorHex) }
            .getOrDefault(android.graphics.Color.WHITE)
        com.example.wallpaper.LayerStyleRenderer.preparePaint(
            paint, style, bounds, color, (current.alpha.coerceIn(0f, 1f) * 255f).toInt()
        )
        com.example.wallpaper.SvgPathShapeRenderer.draw(canvas, bounds, style, paint)
    }
}

private class GifPreviewView(context: Context, initialLayer: LayerModel) : View(context) {
    private var layer = initialLayer
    private var source = initialLayer.assetPath
    private var movie: Movie? = decode(source)
    private var startedAt = android.os.SystemClock.uptimeMillis()
    private var eventStartedAt: Long? = null
    private var unlockReceiverRegistered = false
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            eventStartedAt = android.os.SystemClock.uptimeMillis()
            invalidate()
        }
    }
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

    init {
        isClickable = true
    }

    fun setLayer(updated: LayerModel) {
        if (updated.assetPath != source) {
            source = updated.assetPath
            movie = decode(source)
            startedAt = android.os.SystemClock.uptimeMillis()
            eventStartedAt = null
        }
        layer = updated
        updateUnlockReceiver()
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateUnlockReceiver()
    }

    override fun onDetachedFromWindow() {
        if (unlockReceiverRegistered) {
            runCatching { context.unregisterReceiver(unlockReceiver) }
            unlockReceiverRegistered = false
        }
        super.onDetachedFromWindow()
    }

    private fun updateUnlockReceiver() {
        val shouldRegister = isAttachedToWindow && layer.animationTrigger.equals("UNLOCK", ignoreCase = true)
        if (shouldRegister && !unlockReceiverRegistered) {
            runCatching {
                val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    context.registerReceiver(unlockReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    context.registerReceiver(unlockReceiver, filter)
                }
                unlockReceiverRegistered = true
            }
        } else if (!shouldRegister && unlockReceiverRegistered) {
            runCatching { context.unregisterReceiver(unlockReceiver) }
            unlockReceiverRegistered = false
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (layer.animationTrigger.equals("TAP", ignoreCase = true)) {
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                eventStartedAt = android.os.SystemClock.uptimeMillis()
                invalidate()
            }
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val current = movie ?: return
        if (width <= 0 || height <= 0) return
        val now = android.os.SystemClock.uptimeMillis()
        val mode = com.example.wallpaper.AnimationTriggerEngine.parse(layer.animationTrigger)
        val triggerStart = com.example.wallpaper.AnimationTriggerEngine.startTime(
            mode, startedAt, eventStartedAt, now, layer.animationIntervalMs
        )
        val duration = current.duration().takeIf { it > 0 }?.toLong() ?: 1000L
        val delay = layer.animationDelay.coerceAtLeast(0L)
        val elapsed = triggerStart?.let { (now - it - delay).coerceAtLeast(0L) } ?: 0L
        val scaledElapsed = com.example.data.ProjectRuntime.gifFrameTimeMs(elapsed, layer.gifPlaybackSpeed)
        val looping = layer.animationLoop || mode == com.example.wallpaper.AnimationTriggerEngine.Mode.LOOP
        val timeline = com.example.data.ProjectRuntime.animationTimeMs(
            scaledElapsed, duration, looping, layer.animationRepeatCount, layer.animationAutoReverse
        )
        current.setTime(timeline.toInt().coerceIn(0, duration.toInt()))
        val repeatCount = layer.animationRepeatCount.coerceAtLeast(0).toLong()
        val cycles = if (layer.animationLoop) repeatCount + 1L else 1L
        val totalDuration = if (looping || cycles > Long.MAX_VALUE / duration) {
            Long.MAX_VALUE
        } else {
            cycles * duration
        }
        val shouldContinue = triggerStart != null && (
            mode == com.example.wallpaper.AnimationTriggerEngine.Mode.TIMED ||
                looping || scaledElapsed < totalDuration
            )
        if (shouldContinue) {
            postInvalidateDelayed(33L)
        } else if (triggerStart == null && mode == com.example.wallpaper.AnimationTriggerEngine.Mode.TIMED) {
            postInvalidateDelayed(250L)
        }
        val save = canvas.save()
        val scale = minOf(width.toFloat() / current.width().coerceAtLeast(1), height.toFloat() / current.height().coerceAtLeast(1))
        canvas.translate((width - current.width() * scale) / 2f, (height - current.height() * scale) / 2f)
        canvas.scale(scale, scale)
        current.draw(canvas, 0f, 0f, paint)
        canvas.restoreToCount(save)
    }

    private fun decode(path: String): Movie? = runCatching {
        File(path).takeIf { it.isFile }?.inputStream()?.use { Movie.decodeStream(it) }
    }.getOrNull()
}


/** Editor preview backed by the same Paint renderer used by the live wallpaper. */
private class StyledTextPreviewView(context: Context) : View(context) {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var currentLayer: LayerModel? = null
    private var previewElapsedMs: Long = 0L
    fun setLayer(layer: LayerModel, elapsedMs: Long = 0L) {
        currentLayer = layer
        previewElapsedMs = elapsedMs.coerceAtLeast(0L)
        invalidate()
    }
    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val layer = currentLayer ?: return
        if (width <= 0 || height <= 0) return
        val style = org.json.JSONObject().apply {
            put("fontName", layer.fontName); put("fontStyle", layer.fontStyle)
            put("fontWeight", layer.fontWeight); put("fontAssetPath", layer.fontAssetPath)
            put("textAlign", layer.textAlign); put("gradientStart", layer.gradientStart)
            put("gradientEnd", layer.gradientEnd); put("gradientAngle", layer.gradientAngle)
            put("shadowRadius", layer.shadowRadius); put("shadowColor", layer.shadowColor)
            put("shadowDx", layer.shadowDx); put("shadowDy", layer.shadowDy)
            put("glowRadius", layer.glowRadius); put("glowColor", layer.glowColor)
            put("textStrokeWidth", layer.textStrokeWidth); put("textStrokeColor", layer.textStrokeColor)
            put("textDecoration", layer.textDecoration)
            put("blurRadius", layer.blurRadius)
            put("padding", layer.padding)
            put("textOverflowMode", layer.textOverflowMode)
            put("textMaxLines", layer.textMaxLines)
            put("textMinFontSize", layer.textMinFontSize)
        }
        val color = runCatching { android.graphics.Color.parseColor(layer.colorHex) }.getOrDefault(android.graphics.Color.WHITE)
        paint.textSize = layer.fontSize.coerceIn(1f, 240f) * resources.displayMetrics.scaledDensity
        val bounds = android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat())
        com.example.wallpaper.LayerStyleRenderer.preparePaint(paint, style, bounds, color, (layer.alpha.coerceIn(0f, 1f) * 255).toInt())
        val x = when (paint.textAlign) {
            android.graphics.Paint.Align.CENTER -> bounds.centerX()
            android.graphics.Paint.Align.RIGHT -> bounds.right
            else -> bounds.left
        }
        if (layer.type == LayerType.MORPHING_TEXT && kotlin.math.abs(layer.morphingCurveDegrees) >= 1f) {
            if (layer.morphingFlip) canvas.scale(1f, -1f, bounds.centerX(), bounds.centerY())
            paint.textAlign = android.graphics.Paint.Align.CENTER
            val path = android.graphics.Path()
            val curve = layer.morphingCurveDegrees.coerceIn(-180f, 180f)
            path.addArc(android.graphics.RectF(bounds.left, bounds.top, bounds.right, bounds.bottom * 2f), 180f + curve / 2f, -curve)
            com.example.wallpaper.LayerStyleRenderer.drawAnimatedTextOnPath(
                canvas, layer.textContent, path, paint, style,
                layer.textAnimationMode, layer.textAnimationStyle, layer.textAnimationDirection,
                (previewElapsedMs - layer.animationDelay).coerceAtLeast(0L),
                layer.animationDuration, layer.textAnimationStaggerMs
            )
        } else {
            com.example.wallpaper.LayerStyleRenderer.drawStyledTextBlock(
                canvas,
                layer.textContent,
                bounds,
                paint,
                style,
                letterSpacingPx = layer.letterSpacing * resources.displayMetrics.scaledDensity,
                lineSpacing = layer.lineSpacing,
                verticalGravity = layer.gravity,
                paragraphSpacingPx = layer.paragraphSpacing * resources.displayMetrics.scaledDensity,
                overflowMode = layer.textOverflowMode,
                maxLines = layer.textMaxLines,
                minFontSize = layer.textMinFontSize * resources.displayMetrics.scaledDensity,
                textAnimationMode = layer.textAnimationMode,
                textAnimationStyle = layer.textAnimationStyle,
                textAnimationDirection = layer.textAnimationDirection,
                textAnimationElapsedMs = (previewElapsedMs - layer.animationDelay).coerceAtLeast(0L),
                textAnimationDurationMs = layer.animationDuration,
                textAnimationStaggerMs = layer.textAnimationStaggerMs
            )
        }
    }
}

/**
 * Copies a user-selected image into private app storage and verifies its real
 * file signature. Provider MIME types and file names are intentionally ignored.
 */
private fun importValidatedImageAsset(context: Context, uri: Uri, prefix: String): File {
    val directory = File(context.filesDir, "project_assets").apply {
        if (!exists() && !mkdirs()) error("Unable to create project asset folder")
    }
    val stamp = System.currentTimeMillis()
    val temporary = File(directory, "${prefix}_${stamp}.part")
    try {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Unable to open the selected image")
        input.use { source ->
            temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(8 * 1024)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= com.example.data.ImageAssetValidator.MAX_IMAGE_BYTES) {
                        "Image is larger than 32 MB"
                    }
                    output.write(buffer, 0, count)
                }
            }
        }
        val format = com.example.data.ImageAssetValidator.detectFormat(temporary)
            ?: error("Unsupported image. Choose a valid PNG, JPEG, WEBP or GIF file.")
        val destination = File(directory, "${prefix}_${stamp}.${format.extension}")
        check(temporary.renameTo(destination)) { "Unable to save the imported image" }
        return destination
    } catch (error: Throwable) {
        temporary.delete()
        throw error
    }
}
