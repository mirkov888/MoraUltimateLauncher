package com.mora.ultimate

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val MoraPurple = Color(0xFFB9A0FF)
private val MoraBg = Color(0xFF111018)
private val MoraSurface = Color(0xFF211E2B)

data class LaunchApp(
    val label: String,
    val packageName: String,
    val className: String,
    val icon: android.graphics.drawable.Drawable
) {
    val id: String get() = "$packageName/$className"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val apps = loadApps()
        val preferences = getSharedPreferences("mora_launcher", MODE_PRIVATE)
        val savedFavorites = preferences.getStringSet("favorites", emptySet()).orEmpty()
        setContent {
            MoraLauncherUI(
                apps = apps,
                initialFavorites = savedFavorites,
                onFavoritesChanged = { preferences.edit().putStringSet("favorites", it.toSet()).apply() },
                onLaunch = ::launchApp
            )
        }
    }

    private fun loadApps(): List<LaunchApp> {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map {
                LaunchApp(
                    label = it.loadLabel(pm).toString(),
                    packageName = it.activityInfo.packageName,
                    className = it.activityInfo.name,
                    icon = it.loadIcon(pm)
                )
            }
            .distinctBy { it.id }
            .sortedBy { it.label.lowercase() }
    }

    private fun launchApp(app: LaunchApp) {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(app.packageName, app.className)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }
}

@Composable
private fun MoraLauncherUI(
    apps: List<LaunchApp>,
    initialFavorites: Set<String>,
    onFavoritesChanged: (Set<String>) -> Unit,
    onLaunch: (LaunchApp) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var drawer by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf(initialFavorites) }
    val favoriteApps = remember(apps, favorites) { apps.filter { it.id in favorites } }
    val filtered = remember(query, apps) {
        apps.filter { it.label.contains(query.trim(), ignoreCase = true) }
    }

    fun toggleFavorite(app: LaunchApp) {
        favorites = if (app.id in favorites) favorites - app.id else favorites + app.id
        onFavoritesChanged(favorites)
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = MoraPurple,
            background = MoraBg,
            surface = MoraSurface,
            onPrimary = Color(0xFF20143A),
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = MoraBg) {
            when {
                settings -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Mora Ultimate Settings", fontSize = 26.sp, color = MoraPurple)
                    Text("Version 0.2.0 • Purple Dark theme")
                    Text("Favorites are saved on this device.")
                    Text("Coming next: icon packs, gestures, widgets, adaptive colors and drawer categories.")
                    Button(onClick = { settings = false }) { Text("Back to Home") }
                }

                drawer -> Column(
                    Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 22.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("All Apps", fontSize = 28.sp, color = MoraPurple, modifier = Modifier.weight(1f))
                        IconButton(onClick = { drawer = false }) {
                            Icon(Icons.Default.Apps, contentDescription = "Home")
                        }
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        placeholder = { Text("Search apps") },
                        singleLine = true
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(100.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(filtered, key = { it.id }) { app ->
                            AppTile(
                                app = app,
                                favorite = app.id in favorites,
                                onLaunch = { onLaunch(app) },
                                onFavorite = { toggleFavorite(app) }
                            )
                        }
                    }
                    if (filtered.isEmpty()) {
                        Text("No apps found", color = Color.LightGray, modifier = Modifier.padding(16.dp))
                    }
                }

                else -> Column(
                    Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp)
                ) {
                    Text("MORA", fontSize = 14.sp, color = MoraPurple, letterSpacing = 5.sp)
                    Text("Ultimate", fontSize = 34.sp, color = Color.White)
                    Text("Your space. Your control.", color = Color.LightGray, fontSize = 13.sp)
                    Spacer(Modifier.height(28.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Favorites", color = Color.White, fontSize = 18.sp, modifier = Modifier.weight(1f))
                        Text("${favoriteApps.size}", color = MoraPurple, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    if (favoriteApps.isEmpty()) {
                        Box(
                            Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Your favorite apps will appear here.\nOpen All Apps and tap ☆ to pin one.",
                                color = Color.LightGray,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(88.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            items(favoriteApps, key = { it.id }) { app ->
                                AppTile(
                                    app = app,
                                    favorite = true,
                                    onLaunch = { onLaunch(app) },
                                    onFavorite = { toggleFavorite(app) }
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                            .background(MoraSurface).padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { drawer = true }) {
                            Icon(Icons.Default.Apps, contentDescription = "All apps", tint = MoraPurple)
                        }
                        Text("MORA", color = MoraPurple, fontSize = 12.sp, letterSpacing = 2.sp)
                        IconButton(onClick = { settings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MoraPurple)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTile(
    app: LaunchApp,
    favorite: Boolean,
    onLaunch: () -> Unit,
    onFavorite: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val iconBitmap = remember(app.icon) {
            val drawable = app.icon
            val width = drawable.intrinsicWidth.coerceAtLeast(1)
            val height = drawable.intrinsicHeight.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, width, height)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }
        Image(
            bitmap = iconBitmap,
            contentDescription = app.label,
            modifier = Modifier.size(48.dp).clickable(onClick = onLaunch)
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                app.label,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.weight(1f).clickable(onClick = onLaunch)
            )
            IconButton(onClick = onFavorite, modifier = Modifier.size(28.dp)) {
                Icon(
                    if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (favorite) "Remove favorite" else "Add favorite",
                    tint = MoraPurple,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
