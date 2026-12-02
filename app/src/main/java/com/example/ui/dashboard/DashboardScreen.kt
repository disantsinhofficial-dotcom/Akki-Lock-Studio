package com.example.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ProjectEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    projects: List<ProjectEntity>,
    onNewProject: (String, String) -> Unit,
    onOpenProject: (Long) -> Unit,
    onRenameProject: (Long, String) -> Unit,
    onDuplicateProject: (Long) -> Unit,
    onDeleteProject: (Long) -> Unit,
    onOpenMotionStudio: () -> Unit,
    onOpenWidgetStudio: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenSettings: () -> Unit,
    onApplyWallpaper: () -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var projectName by remember { mutableStateOf("") }
    var projectType by remember { mutableStateOf("LOCKSCREEN") }
    var menuProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var renameProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteProject by remember { mutableStateOf<ProjectEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FlashOn, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("AKKI LOCK STUDIO", fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    }
                },
                actions = {
                    IconButton(onClick = onOpenAiAssistant) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "AI Assistant", tint = Color.White)
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF424242))
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF424242)) {
                NavigationBarItem(
                    selected = true,
                    onClick = { },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
                    label = { Text("Projects") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenMotionStudio,
                    icon = { Icon(Icons.Default.Movie, contentDescription = null) },
                    label = { Text("Motion") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onOpenWidgetStudio,
                    icon = { Icon(Icons.Default.Widgets, contentDescription = null) },
                    label = { Text("Widgets") }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = onApplyWallpaper,
                    icon = { Icon(Icons.Default.Wallpaper, contentDescription = null) },
                    label = { Text("Wallpaper") }
                )
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = Color(0xFF777777),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Project")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0xFF303030))
                .padding(16.dp)
        ) {
            // Quick Banner
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF555555))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF555555))
                        .padding(20.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Column {
                        Text("Create. Animate. Customize.", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Next-Gen Lock Screen & Live Wallpaper Studio", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { showCreateDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF777777), contentColor = Color.White)
                        ) {
                            Text("Start New Project", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text("Your Projects (${projects.size})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Spacer(modifier = Modifier.height(12.dp))

            if (projects.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No projects yet. Tap + to create one!", color = Color.Gray)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(projects) { project ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProject(project.id) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF424242))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(project.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text("Type: ${project.type}", color = Color.White, fontSize = 12.sp)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
                                    Box {
                                        IconButton(onClick = { menuProject = project }) { Icon(Icons.Default.MoreVert, "Project options", tint = Color.White) }
                                        DropdownMenu(expanded = menuProject?.id == project.id, onDismissRequest = { menuProject = null }) {
                                            DropdownMenuItem(text = { Text("Rename") }, onClick = { renameText = project.name; renameProject = project; menuProject = null })
                                            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { onDuplicateProject(project.id); menuProject = null })
                                            DropdownMenuItem(text = { Text("Delete") }, onClick = { deleteProject = project; menuProject = null })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        renameProject?.let { project ->
            AlertDialog(onDismissRequest = { renameProject = null }, title = { Text("Rename project") },
                text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, label = { Text("Project name") }) },
                confirmButton = { TextButton(onClick = { if (renameText.isNotBlank()) onRenameProject(project.id, renameText.trim()); renameProject = null }) { Text("Save") } },
                dismissButton = { TextButton(onClick = { renameProject = null }) { Text("Cancel") } })
        }
        deleteProject?.let { project ->
            AlertDialog(onDismissRequest = { deleteProject = null }, title = { Text("Delete project?") },
                text = { Text("This project will be permanently deleted.") },
                confirmButton = { TextButton(onClick = { onDeleteProject(project.id); deleteProject = null }) { Text("Delete") } },
                dismissButton = { TextButton(onClick = { deleteProject = null }) { Text("Cancel") } })
        }

        if (showCreateDialog) {
            AlertDialog(
                onDismissRequest = { showCreateDialog = false },
                title = { Text("Create New Project") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = projectName,
                            onValueChange = { projectName = it },
                            label = { Text("Project Name") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Type", color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = projectType == "LOCKSCREEN",
                                onClick = { projectType = "LOCKSCREEN" },
                                label = { Text("Lock Screen") }
                            )
                            FilterChip(
                                selected = projectType == "LIVEWALLPAPER",
                                onClick = { projectType = "LIVEWALLPAPER" },
                                label = { Text("Live Wallpaper") }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (projectName.isNotBlank()) {
                                onNewProject(projectName, projectType)
                                projectName = ""
                                showCreateDialog = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF777777))
                    ) {
                        Text("Create", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}
