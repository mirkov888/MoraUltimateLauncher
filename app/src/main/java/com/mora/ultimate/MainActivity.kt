package com.mora.ultimate

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LaunchApp(
    val label: String,
    val packageName: String,
    val className: String
) {
    val id: String get() = "$packageName/$className"
}

class MainActivity : ComponentActivity() {
    private val iconCache by lazy {
        object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferences = getSharedPreferences("mora_launcher", MODE_PRIVATE)
        val savedFavorites = preferences.getStringSet("favorites", emptySet()).orEmpty().toSet()

        setContent {
            var apps by remember { mutableStateOf<List<LaunchApp>>(emptyList()) }
            var loading by remember { mutableStateOf(true) }
            MoraTheme {
                MoraLauncherUI(
                    apps = apps,
                    isLoading = loading,
                    initialFavorites = savedFavorites,
                    iconLoader = ::loadAppIcon,
                    onFavoritesChanged = {
                        preferences.edit().putStringSet("favorites", it.toSet()).apply()
                    },
                    onLaunch = ::launchApp
                )
            }
            LaunchedEffect(Unit) {
                apps = withContext(Dispatchers.IO) { loadApps() }
                loading = false
            }
        }
    }

    private fun loadApps(): List<LaunchApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .map {
                LaunchApp(
                    label = it.loadLabel(packageManager).toString(),
                    packageName = it.activityInfo.packageName,
                    className = it.activityInfo.name
                )
            }
            .distinctBy { it.id }
            .sortedBy { it.label.lowercase() }
    }

    private suspend fun loadAppIcon(app: LaunchApp): Bitmap? = withContext(Dispatchers.IO) {
        iconCache.get(app.id)?.let { return@withContext it }
        runCatching {
            val drawable = packageManager.getActivityIcon(ComponentName(app.packageName, app.className))
            val bitmap = drawableToBitmap(drawable, 96)
            iconCache.put(app.id, bitmap)
            bitmap
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable, size: Int): Bitmap {
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bitmap))
        }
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
private fun MoraTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = if (android.os.Build.VERSION.SDK_INT >= 31) {
        dynamicDarkColorScheme(context)
    } else {
        darkColorScheme(
            primary = androidx.compose.ui.graphics.Color(0xFFC7B5FF),
            onPrimary = androidx.compose.ui.graphics.Color(0xFF241344),
            background = androidx.compose.ui.graphics.Color(0xFF101014),
            surface = androidx.compose.ui.graphics.Color(0xFF19191F),
            surfaceVariant = androidx.compose.ui.graphics.Color(0xFF24242C),
            onSurface = androidx.compose.ui.graphics.Color(0xFFE8E6EE),
            onBackground = androidx.compose.ui.graphics.Color(0xFFE8E6EE)
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
private fun MoraLauncherUI(
    apps: List<LaunchApp>,
    isLoading: Boolean,
    initialFavorites: Set<String>,
    iconLoader: suspend (LaunchApp) -> Bitmap?,
    onFavoritesChanged: (Set<String>) -> Unit,
    onLaunch: (LaunchApp) -> Unit
) {
    var screen by remember { mutableStateOf(LauncherScreen.HOME) }
    var query by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(initialFavorites) }
    val favoriteApps = remember(apps, favorites) { apps.filter { it.id in favorites } }
    val filteredApps = remember(apps, query) {
        val term = query.trim()
        if (term.isEmpty()) apps else apps.filter { it.label.contains(term, ignoreCase = true) }
    }

    fun toggleFavorite(app: LaunchApp) {
        favorites = if (app.id in favorites) favorites - app.id else favorites + app.id
        onFavoritesChanged(favorites)
    }

    BackHandler(enabled = screen != LauncherScreen.HOME) {
        screen = LauncherScreen.HOME
        query = ""
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (screen) {
            LauncherScreen.HOME -> HomeScreen(
                favorites = favoriteApps,
                totalApps = apps.size,
                isLoading = isLoading,
                iconLoader = iconLoader,
                onLaunch = onLaunch,
                onOpenApps = { screen = LauncherScreen.APPS },
                onOpenSettings = { screen = LauncherScreen.SETTINGS },
                onRemoveFavorite = ::toggleFavorite
            )
            LauncherScreen.APPS -> AppsScreen(
                apps = filteredApps,
                query = query,
                onQueryChange = { query = it },
                favorites = favorites,
                isLoading = isLoading,
                iconLoader = iconLoader,
                onLaunch = onLaunch,
                onBack = { screen = LauncherScreen.HOME; query = "" },
                onToggleFavorite = ::toggleFavorite
            )
            LauncherScreen.SETTINGS -> SettingsScreen(
                appCount = apps.size,
                onBack = { screen = LauncherScreen.HOME }
            )
        }
    }
}

private enum class LauncherScreen { HOME, APPS, SETTINGS }

@Composable
private fun HomeScreen(
    favorites: List<LaunchApp>,
    totalApps: Int,
    isLoading: Boolean,
    iconLoader: suspend (LaunchApp) -> Bitmap?,
    onLaunch: (LaunchApp) -> Unit,
    onOpenApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onRemoveFavorite: (LaunchApp) -> Unit
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("MORA", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary, letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Text("Everything,\nin its place.", style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold, lineHeight = 34.sp)
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(44.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
        }

        Spacer(Modifier.height(34.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Favourites", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(if (isLoading) "Loading" else "$totalApps apps",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))

        if (isLoading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.dp)
            }
        } else if (favorites.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Star, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(27.dp))
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Make this space yours", fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    Text("Pin the apps you use most.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(18.dp))
                    FilledTonalButton(onClick = onOpenApps) { Text("Choose apps") }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items(favorites, key = { it.id }, contentType = { "launcher-app" }) { app ->
                    AppIconTile(app, iconLoader, { onLaunch(app) },
                        onLongPressAction = { onRemoveFavorite(app) })
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenApps, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Search, contentDescription = "Search apps")
            }
            Box(Modifier.size(38.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center) {
                Text("M", color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onOpenApps, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Apps, contentDescription = "All apps")
            }
        }
    }
}

@Composable
private fun AppsScreen(
    apps: List<LaunchApp>,
    query: String,
    onQueryChange: (String) -> Unit,
    favorites: Set<String>,
    isLoading: Boolean,
    iconLoader: suspend (LaunchApp) -> Bitmap?,
    onLaunch: (LaunchApp) -> Unit,
    onBack: () -> Unit,
    onToggleFavorite: (LaunchApp) -> Unit
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
        .padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Library", style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold)
                Text("${apps.size} applications", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, contentDescription = "Close library") }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = query, onValueChange = onQueryChange, modifier = Modifier.fillMaxWidth(),
            singleLine = true, shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Search your apps") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                }
            }
        )
        Spacer(Modifier.height(14.dp))
        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.dp)
            }
            apps.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No matching apps", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(76.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(apps, key = { it.id }, contentType = { "launcher-app" }) { app ->
                    AppIconTile(app, iconLoader, { onLaunch(app) },
                        isFavorite = app.id in favorites,
                        onFavorite = { onToggleFavorite(app) })
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(appCount: Int, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, contentDescription = "Close settings") }
        }
        Spacer(Modifier.height(24.dp))
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(20.dp)) {
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text("Mora Ultimate", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(5.dp))
                Text("A lightweight home for your apps.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Text("$appCount apps available", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AppIconTile(
    app: LaunchApp,
    iconLoader: suspend (LaunchApp) -> Bitmap?,
    onLaunch: () -> Unit,
    isFavorite: Boolean = false,
    onFavorite: (() -> Unit)? = null,
    onLongPressAction: (() -> Unit)? = null
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = app.id) {
        value = iconLoader(app)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)).clickable(onClick = onLaunch),
                contentAlignment = Alignment.Center) {
                if (bitmap != null) {
                    Image(bitmap = bitmap!!.asImageBitmap(), contentDescription = app.label,
                        modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center) {
                        Text(app.label.take(1).uppercase(), style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (onFavorite != null) {
                IconButton(onClick = onFavorite,
                    modifier = Modifier.size(24.dp).offset(x = 7.dp, y = (-7).dp)
                        .clip(CircleShape).background(MaterialTheme.colorScheme.surface)) {
                    Icon(if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) "Unpin app" else "Pin app",
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(app.label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onLaunch))
    }
}
