package com.mora.ultimate

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.DrawablePainter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val MoraPurple = Color(0xFFB9A0FF)
private val MoraBg = Color(0xFF111018)
private val MoraSurface = Color(0xFF211E2B)

data class LaunchApp(val label: String, val packageName: String, val icon: android.graphics.drawable.Drawable)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MoraLauncherUI(onLaunch = ::launchPackage, apps = loadApps()) }
    }

    private fun loadApps(): List<LaunchApp> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map { LaunchApp(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun launchPackage(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
    }
}

@Composable
private fun MoraLauncherUI(apps: List<LaunchApp>, onLaunch: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var drawer by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val filtered = remember(query, apps) { apps.filter { it.label.contains(query, ignoreCase = true) } }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = MoraPurple, background = MoraBg, surface = MoraSurface,
        onPrimary = Color(0xFF20143A), onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = MoraBg) {
            when {
                settings -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Mora Ultimate Settings", fontSize = 26.sp, color = MoraPurple)
                    Text("MVP 0.1.0 • Purple Dark theme")
                    Text("Planned: icon packs, gestures, widget host, adaptive themes, categorized drawer.")
                    Button(onClick = { settings = false }) { Text("Back to Home") }
                }
                drawer -> Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("All Apps", fontSize = 28.sp, color = MoraPurple, modifier = Modifier.weight(1f))
                        IconButton(onClick = { drawer = false }) { Icon(Icons.Default.Apps, "Home") }
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Default.Search, "Search") },
                        placeholder = { Text("Search apps") }, singleLine = true
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyVerticalGrid(columns = GridCells.Adaptive(84.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                        items(filtered, key = { it.packageName }) { app ->
                            Column(Modifier.fillMaxWidth().clickable { onLaunch(app.packageName) }.padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(painter = DrawablePainter(app.icon), contentDescription = app.label, modifier = Modifier.size(48.dp))
                                Spacer(Modifier.height(6.dp))
                                Text(app.label, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 2)
                            }
                        }
                    }
                }
                else -> Box(Modifier.fillMaxSize().padding(22.dp)) {
                    Column(Modifier.align(Alignment.TopStart)) {
                        Text("MORA", fontSize = 14.sp, color = MoraPurple, letterSpacing = 5.sp)
                        Text("Ultimate", fontSize = 34.sp, color = Color.White)
                        Text("Your space. Your control.", color = Color.LightGray, fontSize = 13.sp)
                    }
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(28.dp))
                        .background(MoraSurface).padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { drawer = true }) { Icon(Icons.Default.Apps, "Apps", tint = MoraPurple) }
                        Text("MORA", color = MoraPurple, fontSize = 12.sp, letterSpacing = 2.sp)
                        IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Settings", tint = MoraPurple) }
                    }
                }
            }
        }
    }
}
