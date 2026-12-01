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

class MainActivity : ComponentActivity() {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val layerListType = Types.newParameterizedType(List::class.java, LayerModel::class.java)
    private val layerAdapter = moshi.adapter<List<LayerModel>>(layerListType)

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
                    val context = androidx.compose.ui.platform.LocalContext.current
                    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
                    ) { permissions ->
                        // Permissions handled
                    }

                    LaunchedEffect(Unit) {
                        val permissionsToRequest = mutableListOf(
                            android.Manifest.permission.ACCESS_FINE_LOCATION
                        )
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            permissionsToRequest.add(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                        permissionLauncher.launch(permissionsToRequest.toTypedArray())
                    }
                    var currentScreen by remember { mutableStateOf("dashboard") }
                    var selectedProjectId by remember { mutableStateOf<Long?>(null) }
                    var projects by remember { mutableStateOf<List<ProjectEntity>>(emptyList()) }
                    var currentProject by remember { mutableStateOf<ProjectEntity?>(null) }
                    var currentLayers by remember { mutableStateOf<List<LayerModel>>(emptyList()) }

                    // Load projects from Room
                    LaunchedEffect(Unit) {
                        dao.getAllProjects().collectLatest { list ->
                            projects = list
                        }
                    }

                    // Load active project layers
                    LaunchedEffect(selectedProjectId) {
                        if (selectedProjectId != null) {
                            val proj = dao.getProjectById(selectedProjectId!!)
                            currentProject = proj
                            if (proj != null) {
                                currentLayers = try {
                                    layerAdapter.fromJson(proj.jsonLayers) ?: emptyList()
                                } catch (e: Exception) {
                                    emptyList()
                                }
                            }
                        }
                    }

                    fun saveCurrentProjectLayers(newLayers: List<LayerModel>) {
                        currentLayers = newLayers
                        val proj = currentProject
                        if (proj != null) {
                            val json = layerAdapter.toJson(newLayers)
                            lifecycleScope.launch {
                                dao.updateProject(proj.copy(jsonLayers = json, updatedAt = System.currentTimeMillis()))
                            }
                        }
                    }

                    when (currentScreen) {
                        "dashboard" -> DashboardScreen(
                            projects = projects,
                            onNewProject = { name, type ->
                                lifecycleScope.launch {
                                    val defaultLayer = LayerModel(id = "1", name = "Default Clock", type = com.example.data.LayerType.CLOCK)
                                    val json = layerAdapter.toJson(listOf(defaultLayer))
                                    val id = dao.insertProject(ProjectEntity(name = name, type = type, jsonLayers = json))
                                    selectedProjectId = id
                                    currentScreen = "editor"
                                }
                            },
                            onOpenProject = { id ->
                                selectedProjectId = id
                                currentScreen = "editor"
                            },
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
                            onBack = { currentScreen = "dashboard" }
                        )
                        "motion" -> MotionStudioScreen(onBack = { currentScreen = "dashboard" })
                        "widgets" -> WidgetStudioScreen(onBack = { currentScreen = "dashboard" })
                        "ai" -> AiAssistantScreen(onBack = { currentScreen = "dashboard" })
                        "settings" -> SettingsScreen(onBack = { currentScreen = "dashboard" })
                    }
                }
            }
        }
    }
}
