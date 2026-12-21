package com.example.ui.settings

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.ClipData
import android.content.ClipboardManager
import android.util.Base64
import java.security.SecureRandom
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.wallpaper.AkkiMediaNotificationListener
import com.example.wallpaper.AkkiWallpaperService
import com.example.wallpaper.TaskerGlobalReceiver
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var musicAccessEnabled by remember { mutableStateOf(false) }
    var taskerToken by remember { mutableStateOf("") }

    fun refreshMusicAccess() {
        val expectedComponent = ComponentName(
            context,
            AkkiMediaNotificationListener::class.java
        ).flattenToString()
        musicAccessEnabled = isNotificationListenerEnabled(
            Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ),
            expectedComponent
        )
    }

    LaunchedEffect(Unit) {
        refreshMusicAccess()
        taskerToken = context.getSharedPreferences(AkkiWallpaperService.PREFS, android.content.Context.MODE_PRIVATE)
            .getString(TaskerGlobalReceiver.KEY_TASKER_TOKEN, "") ?: ""
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshMusicAccess()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Wallpaper", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Music Access", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Allow notification access to show the current song and artist in your lock-screen design.",
                    color = Color.Gray,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (musicAccessEnabled) Icons.Default.CheckCircle else Icons.Default.MusicNote,
                                contentDescription = null,
                                tint = if (musicAccessEnabled) MaterialTheme.colorScheme.primary else NeonPurple
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Media notification access", fontWeight = FontWeight.Bold)
                                Text(
                                    if (musicAccessEnabled) "Enabled" else "Not enabled",
                                    color = if (musicAccessEnabled) MaterialTheme.colorScheme.primary else Color.Gray,
                                    fontSize = 13.sp
                                )
                            }
                        }
                        if (!musicAccessEnabled) {
                            Text(
                                "Akki uses this optional Android access to read media-session song details. You can enable or revoke it anytime in system settings.",
                                color = Color.Gray,
                                fontSize = 13.sp
                            )
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open notification access settings")
                            }
                        }
                    }
                }
            }

            item {
                Text("Tasker Integration", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    "Tasker can update existing project globals through an authenticated broadcast. Formula-driven globals are read-only.",
                    color = Color.Gray,
                    fontSize = 14.sp
                )
                Text(
                    "Tasker action: com.example.akki.action.UPDATE_GLOBAL\\n" +
                        "Target package: com.aistudio.akkilockstudio.xkqwmn\\n" +
                        "Required extras: bridge_token, global_name, global_value",
                    color = Color.Gray,
                    fontSize = 12.sp
                )
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(
                            ClipData.newPlainText(
                                "Akki Tasker broadcast setup",
                                "Action: com.example.akki.action.UPDATE_GLOBAL\\n" +
                                    "Package: com.aistudio.akkilockstudio.xkqwmn\\n" +
                                    "Extra (String): bridge_token = [your bridge token]\\n" +
                                    "Extra (String): global_name = [existing global name]\\n" +
                                    "Extra (String): global_value = [new value]"
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Copy Tasker broadcast setup") }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(if (taskerToken.isBlank()) "Bridge not configured" else "Bridge token ready", fontWeight = FontWeight.Bold)
                        if (taskerToken.isNotBlank()) {
                            Text(taskerToken, color = NeonCyan, fontSize = 12.sp)
                            OutlinedButton(
                                onClick = {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Akki Tasker token", taskerToken))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Copy bridge token") }
                        }
                        Button(
                            onClick = {
                                val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
                                val generated = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
                                context.getSharedPreferences(AkkiWallpaperService.PREFS, android.content.Context.MODE_PRIVATE)
                                    .edit()
                                    .putString(TaskerGlobalReceiver.KEY_TASKER_TOKEN, generated)
                                    .apply()
                                taskerToken = generated
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (taskerToken.isBlank()) "Generate secure bridge token" else "Regenerate bridge token")
                        }
                        Text(
                            "Keep this token private. Regenerating it invalidates the previous Tasker token.",
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            item {
                Text("Live Wallpaper Integration", color = NeonCyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text("Open Android's wallpaper preview. Your device may offer Home screen, Lock screen, or Both; availability depends on ColorOS.", color = Color.Gray, fontSize = 14.sp)
            }

            item {
                Button(
                    onClick = {
                        try {
                            val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                                putExtra(
                                    WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                    ComponentName(context, AkkiWallpaperService::class.java)
                                )
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            try {
                                val fallbackIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
                                context.startActivity(fallbackIntent)
                            } catch (ex: Exception) {
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.Black),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Wallpaper, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Preview & Apply Live Wallpaper", fontWeight = FontWeight.Bold)
                }
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text("About Akki Lock Studio", color = NeonPurple, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Development build · Feature verification in progress", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Akki Lock Studio is an independent lock-screen design and live-wallpaper editor. Some KLCK-style editing tools and device-specific lock-screen features are still being implemented and tested.", color = Color.Gray, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
