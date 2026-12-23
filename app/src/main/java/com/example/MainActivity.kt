package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.example.data.AppDatabase
import com.example.data.LayerModel
import com.example.data.ProjectEntity
import com.example.data.ProjectDocument
import com.example.data.ProjectDocumentCodec
import com.example.data.ProjectGlobal
import com.example.data.ProjectFlow
import com.example.data.ProjectCanvas
import com.example.ui.ai.AiAssistantScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.editor.EditorScreen
import com.example.ui.motion.MotionStudioScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.widgets.WidgetStudioScreen
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private fun encodeWallpaperGlobals(globals: List<ProjectGlobal>): String {
    val array = org.json.JSONArray()
    globals.forEach { global ->
        array.put(
            org.json.JSONObject()
                .put("name", global.name)
                .put("value", global.value)
                .put("formula", global.formula)
        )
    }
    return array.toString()
}

class MainActivity : ComponentActivity() {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val layerListType = Types.newParameterizedType(List::class.java, LayerModel::class.java)
    private val layerAdapter = moshi.adapter<List<LayerModel>>(layerListType)
    private val flowListType = Types.newParameterizedType(List::class.java, ProjectFlow::class.java)
    private val flowAdapter = moshi.adapter<List<ProjectFlow>>(flowListType)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getDatabase(applicationContext)
        val dao = database.projectDao()

        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    var currentScreen by remember { mutableStateOf("dashboard") }
                    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
                    var projects by remember { mutableStateOf<List<ProjectEntity>>(emptyList()) }
                    var currentProject by remember { mutableStateOf<ProjectEntity?>(null) }
                    var currentLayers by remember { mutableStateOf<List<LayerModel>>(emptyList()) }
                    var currentFlows by remember { mutableStateOf<List<ProjectFlow>>(emptyList()) }
                    var currentCanvas by remember { mutableStateOf(ProjectCanvas()) }

                    // Load projects from Room
                    LaunchedEffect(Unit) {
                        dao.getAllProjects().collectLatest { list ->
                            projects = list
                        }
                    }

                    fun activateProject(project: ProjectEntity) {
                        currentProject = project
                        val document = runCatching {
                            ProjectDocumentCodec.decode(project.jsonDocument)
                        }.getOrNull()
                        currentCanvas = document?.canvas ?: ProjectCanvas()
                        currentFlows = document?.flows ?: emptyList()
                        currentLayers = document?.layers ?: runCatching {
                            layerAdapter.fromJson(project.jsonLayers) ?: emptyList()
                        }.getOrDefault(emptyList())
                        // Migrate older rows lazily without changing the wallpaper's legacy layer payload.
                        if (document == null) {
                            val migrated = ProjectDocumentCodec.encode(
                                ProjectDocumentCodec.fromLegacyLayers(currentLayers)
                            )
                            val migratedProject = project.copy(
                                jsonLayers = layerAdapter.toJson(currentLayers),
                                jsonDocument = migrated,
                                updatedAt = System.currentTimeMillis()
                            )
                            currentProject = migratedProject
                            lifecycleScope.launch {
                                dao.updateProject(migratedProject)
                            }
                        }
                        getSharedPreferences(com.example.wallpaper.AkkiWallpaperService.PREFS, MODE_PRIVATE)
                            .edit()
                            .putString(com.example.wallpaper.AkkiWallpaperService.KEY_LAYERS, layerAdapter.toJson(currentLayers))
                            .putString(com.example.wallpaper.AkkiWallpaperService.KEY_GLOBALS, encodeWallpaperGlobals(document?.globals ?: emptyList()))
                            .putString(com.example.wallpaper.AkkiWallpaperService.KEY_FLOWS, flowAdapter.toJson(document?.flows ?: emptyList()))
                            .apply()
                        selectedProjectId = project.id
                        currentScreen = "editor"
                    }

                    fun saveCurrentProjectCanvas(newCanvas: ProjectCanvas) {
                        currentCanvas = newCanvas
                        val proj = currentProject ?: return
                        val previousDocument = runCatching { ProjectDocumentCodec.decode(proj.jsonDocument) }
                            .getOrElse { ProjectDocumentCodec.fromLegacyLayers(currentLayers) }
                        val updated = proj.copy(
                            jsonDocument = ProjectDocumentCodec.encode(previousDocument.copy(canvas = newCanvas)),
                            updatedAt = System.currentTimeMillis()
                        )
                        currentProject = updated
                        val prefs = getSharedPreferences(com.example.wallpaper.AkkiWallpaperService.PREFS, MODE_PRIVATE)
                        val editor = prefs.edit().putString("background_asset", newCanvas.backgroundAssetPath)
                        runCatching { android.graphics.Color.parseColor(newCanvas.backgroundColor) }.getOrNull()?.let { editor.putInt("background_color", it) }
                        editor.apply()
                        lifecycleScope.launch { dao.updateProject(updated) }
                    }

                    fun saveCurrentProjectGlobals(newGlobals: List<ProjectGlobal>) {
                        val proj = currentProject ?: return
                        val previousDocument = runCatching { ProjectDocumentCodec.decode(proj.jsonDocument) }
                            .getOrElse { ProjectDocumentCodec.fromLegacyLayers(currentLayers) }
                        val updated = proj.copy(
                            jsonDocument = ProjectDocumentCodec.encode(previousDocument.copy(globals = newGlobals)),
                            updatedAt = System.currentTimeMillis()
                        )
                        currentProject = updated
                        getSharedPreferences(com.example.wallpaper.AkkiWallpaperService.PREFS, MODE_PRIVATE)
                            .edit()
                            .putString(com.example.wallpaper.AkkiWallpaperService.KEY_GLOBALS, encodeWallpaperGlobals(newGlobals))
                            .apply()
                        lifecycleScope.launch { dao.updateProject(updated) }
                    }

                    fun saveCurrentProjectFlows(newFlows: List<ProjectFlow>) {
                        currentFlows = newFlows
                        val proj = currentProject ?: return
                        val previousDocument = runCatching { ProjectDocumentCodec.decode(proj.jsonDocument) }
                            .getOrElse { ProjectDocumentCodec.fromLegacyLayers(currentLayers) }
                        val updated = proj.copy(
                            jsonDocument = ProjectDocumentCodec.encode(previousDocument.copy(flows = newFlows)),
                            updatedAt = System.currentTimeMillis()
                        )
                        currentProject = updated
                        getSharedPreferences(com.example.wallpaper.AkkiWallpaperService.PREFS, MODE_PRIVATE)
                            .edit()
                            .putString(com.example.wallpaper.AkkiWallpaperService.KEY_FLOWS, flowAdapter.toJson(newFlows))
                            .apply()
                        lifecycleScope.launch { dao.updateProject(updated) }
                    }

                    fun saveCurrentProjectLayers(newLayers: List<LayerModel>) {
                        currentLayers = newLayers
                        val proj = currentProject
                        if (proj != null) {
                            val json = layerAdapter.toJson(newLayers)
                            val previousDocument = runCatching {
                                ProjectDocumentCodec.decode(proj.jsonDocument)
                            }.getOrElse {
                                ProjectDocumentCodec.fromLegacyLayers(
                                    runCatching { layerAdapter.fromJson(proj.jsonLayers) ?: emptyList() }
                                        .getOrDefault(emptyList())
                                )
                            }
                            val documentJson = ProjectDocumentCodec.encode(
                                previousDocument.copy(layers = newLayers)
                            )
                            val updatedProject = proj.copy(
                                jsonLayers = json,
                                jsonDocument = documentJson,
                                updatedAt = System.currentTimeMillis()
                            )
                            currentProject = updatedProject
                            getSharedPreferences(com.example.wallpaper.AkkiWallpaperService.PREFS, MODE_PRIVATE)
                                .edit()
                                .putString(com.example.wallpaper.AkkiWallpaperService.KEY_LAYERS, json)
                                .apply()
                            lifecycleScope.launch {
                                dao.updateProject(updatedProject)
                            }
                        }
                    }

                    when (currentScreen) {
                        "dashboard" -> DashboardScreen(
                            projects = projects,
                            onNewProject = { name, type ->
                                lifecycleScope.launch {
                                    val defaultLayer = LayerModel(id = "1", name = "Default Clock", type = com.example.data.LayerType.CLOCK)
                                    val initialLayers = listOf(defaultLayer)
                                    val json = layerAdapter.toJson(initialLayers)
                                    val documentJson = ProjectDocumentCodec.encode(
                                        ProjectDocument(layers = initialLayers)
                                    )
                                    val project = ProjectEntity(
                                        name = name,
                                        type = type,
                                        jsonLayers = json,
                                        jsonDocument = documentJson
                                    )
                                    val id = dao.insertProject(project)
                                    activateProject(project.copy(id = id))
                                }
                            },
                            onOpenProject = { id ->
                                lifecycleScope.launch {
                                    dao.getProjectById(id)?.let(::activateProject)
                                }
                            },
                            onRenameProject = { id, name -> lifecycleScope.launch {
                                dao.getProjectById(id)?.let { dao.updateProject(it.copy(name = name, updatedAt = System.currentTimeMillis())) }
                            } },
                            onDuplicateProject = { id -> lifecycleScope.launch {
                                dao.getProjectById(id)?.let { source ->
                                    dao.insertProject(source.copy(id = 0L, name = source.name + " copy", updatedAt = System.currentTimeMillis()))
                                }
                            } },
                            onDeleteProject = { id -> lifecycleScope.launch {
                                dao.getProjectById(id)?.let { dao.deleteProject(it) }
                            } },
                            onOpenMotionStudio = { currentScreen = "motion" },
                            onOpenWidgetStudio = { currentScreen = "widgets" },
                            onOpenAiAssistant = { currentScreen = "ai" },
                            onOpenSettings = { currentScreen = "settings" },
                            onApplyWallpaper = { currentScreen = "settings" }
                        )
                        "editor" -> EditorScreen(
                            projectName = currentProject?.name ?: "Project",
                            layers = currentLayers,
                            onAddLayer = { layer ->
                                saveCurrentProjectLayers(currentLayers + layer)
                            },
                            onUpdateLayer = { updated ->
                                saveCurrentProjectLayers(currentLayers.map { if (it.id == updated.id) updated else it })
                            },
                            onDeleteLayer = { id ->
                                saveCurrentProjectLayers(currentLayers.filter { it.id != id })
                            },
                            onReplaceLayers = { imported ->
                                saveCurrentProjectLayers(imported)
                            },
                            globals = currentProject?.let { runCatching { ProjectDocumentCodec.decode(it.jsonDocument).globals }.getOrDefault(emptyList()) } ?: emptyList(),
                            onUpdateGlobals = ::saveCurrentProjectGlobals,
                            flows = currentFlows,
                            onUpdateFlows = ::saveCurrentProjectFlows,
                            canvas = currentCanvas,
                            onUpdateCanvas = ::saveCurrentProjectCanvas,
                            onBack = { currentScreen = "dashboard" }
                        )
                        "motion" -> MotionStudioScreen(
                            layers = currentLayers,
                            onUpdateLayer = { updated ->
                                saveCurrentProjectLayers(currentLayers.map { if (it.id == updated.id) updated else it })
                            },
                            onBack = { currentScreen = if (currentProject != null) "editor" else "dashboard" }
                        )
                        "widgets" -> WidgetStudioScreen(onBack = { currentScreen = "dashboard" })
                        "ai" -> AiAssistantScreen(onBack = { currentScreen = "dashboard" })
                        "settings" -> SettingsScreen(onBack = { currentScreen = "dashboard" })
                    }
                }
            }
        }
    }
}
