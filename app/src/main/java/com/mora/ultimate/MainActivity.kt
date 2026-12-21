package com.mora.ultimate

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Bundle
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MoraBlack = Color(0xFF09080D)
private val MoraPanel = Color(0xFF17131F)
private val MoraPurple = Color(0xFFB99AFF)
private val MoraViolet = Color(0xFF7650C8)
private val MoraText = Color(0xFFF4F0FA)
private val MoraMuted = Color(0xFFAAA2B8)

data class LaunchApp(val label: String, val packageName: String, val className: String) {
    val id: String get() = packageName + "/" + className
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
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val battery = if (level >= 0 && scale > 0) level * 100 / scale else -1

        setContent {
            var apps by remember { mutableStateOf<List<LaunchApp>>(emptyList()) }
            var loading by remember { mutableStateOf(true) }
            MoraTheme {
                MoraLauncherUI(
                    apps = apps, isLoading = loading, initialFavorites = savedFavorites,
                    batteryPercent = battery, iconLoader = ::loadAppIcon,
                    onFavoritesChanged = { preferences.edit().putStringSet("favorites", it.toSet()).apply() },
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
        return packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL).map {
            LaunchApp(it.loadLabel(packageManager).toString(), it.activityInfo.packageName, it.activityInfo.name)
        }.distinctBy { it.id }.sortedBy { it.label.lowercase() }
    }

    private suspend fun loadAppIcon(app: LaunchApp): Bitmap? = withContext(Dispatchers.IO) {
        iconCache.get(app.id)?.let { return@withContext it }
        runCatching {
            val drawable = packageManager.getActivityIcon(ComponentName(app.packageName, app.className))
            val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also {
                drawable.setBounds(0, 0, 96, 96)
                drawable.draw(Canvas(it))
            }
            iconCache.put(app.id, bitmap)
            bitmap
        }.getOrNull()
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
    val scheme = darkColorScheme(
        primary = MoraPurple, onPrimary = Color(0xFF24143D),
        primaryContainer = Color(0xFF39265B), onPrimaryContainer = MoraText,
        background = MoraBlack, onBackground = MoraText,
        surface = MoraPanel, onSurface = MoraText,
        surfaceVariant = Color(0xFF211B2B), onSurfaceVariant = MoraMuted,
        secondary = Color(0xFFC6AFFF)
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

private enum class LauncherScreen { HOME, APPS, WIDGETS, SETTINGS, ROOT }

@Composable
private fun MoraLauncherUI(
    apps: List<LaunchApp>, isLoading: Boolean, initialFavorites: Set<String>,
    batteryPercent: Int, iconLoader: suspend (LaunchApp) -> Bitmap?,
    onFavoritesChanged: (Set<String>) -> Unit, onLaunch: (LaunchApp) -> Unit
) {
    var screen by remember { mutableStateOf(LauncherScreen.HOME) }
    var query by remember { mutableStateOf("") }
    var favorites by remember { mutableStateOf(initialFavorites) }
    val favoriteApps = remember(apps, favorites) { apps.filter { it.id in favorites } }
    val filteredApps = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), true) }
    }
    fun toggleFavorite(app: LaunchApp) {
        favorites = if (app.id in favorites) favorites - app.id else favorites + app.id
        onFavoritesChanged(favorites)
    }
    BackHandler(enabled = screen != LauncherScreen.HOME) {
        screen = LauncherScreen.HOME
        query = ""
    }
    Surface(Modifier.fillMaxSize(), color = MoraBlack) {
        when (screen) {
            LauncherScreen.HOME -> HomeScreen(
                favoriteApps, apps.size, isLoading, batteryPercent, iconLoader, onLaunch,
                { screen = LauncherScreen.APPS }, { screen = LauncherScreen.WIDGETS },
                { screen = LauncherScreen.SETTINGS }, ::toggleFavorite
            )
            LauncherScreen.APPS -> AppsScreen(
                filteredApps, query, { query = it }, favorites, isLoading, iconLoader,
                onLaunch, { screen = LauncherScreen.HOME; query = "" }, ::toggleFavorite
            )
            LauncherScreen.WIDGETS -> WidgetsScreen(batteryPercent) { screen = LauncherScreen.HOME }
            LauncherScreen.SETTINGS -> SettingsScreen(apps.size, { screen = LauncherScreen.HOME }) { screen = LauncherScreen.ROOT }
            LauncherScreen.ROOT -> RootTweaksScreen { screen = LauncherScreen.SETTINGS }
        }
    }
}

@Composable
private fun HomeScreen(
    favorites: List<LaunchApp>, totalApps: Int, isLoading: Boolean, batteryPercent: Int,
    iconLoader: suspend (LaunchApp) -> Bitmap?, onLaunch: (LaunchApp) -> Unit,
    onApps: () -> Unit, onWidgets: () -> Unit, onSettings: () -> Unit,
    onRemoveFavorite: (LaunchApp) -> Unit
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(30_000)
        }
    }
    val time = now.format(DateTimeFormatter.ofPattern("HH:mm"))
    val date = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()))
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("M O R A", color = MoraPurple, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Your space.", fontSize = 29.sp, fontWeight = FontWeight.SemiBold, color = MoraText)
            }
            IconButton(onClick = onSettings, modifier = Modifier.clip(CircleShape).background(MoraPanel)) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = MoraPurple)
            }
        }
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF4B2C7D), Color(0xFF21152F), Color(0xFF17121F))))
                .padding(22.dp)
        ) {
            Column {
                Text(time, fontSize = 54.sp, lineHeight = 58.sp, fontWeight = FontWeight.Light, color = Color.White)
                Spacer(Modifier.height(3.dp))
                Text(date.replaceFirstChar { it.uppercase() }, color = Color(0xFFD9C9F6), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BatteryFull, contentDescription = null, tint = MoraPurple, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(if (batteryPercent >= 0) "Battery  " + batteryPercent + "%" else "Battery status unavailable",
                        color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.weight(1f))
                    Text(totalApps.toString() + " apps", color = Color(0xFFD9C9F6), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Favourites", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text(if (isLoading) "Loading…" else favorites.size.toString() + " pinned",
                color = MoraMuted, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(13.dp))
        if (isLoading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MoraPurple, strokeWidth = 2.dp)
            }
        } else if (favorites.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Star, contentDescription = null, tint = MoraPurple, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Make this space yours", fontWeight = FontWeight.SemiBold)
                    Text("Pin the apps you use most.", color = MoraMuted, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(14.dp))
                    FilledTonalButton(onClick = onApps) { Text("Choose apps") }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4), modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(favorites, key = { it.id }) { app ->
                    AppIconTile(app, iconLoader, { onLaunch(app) }, onLongPressAction = { onRemoveFavorite(app) })
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp))
                .background(Color(0xFF1B1624)).padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically
        ) {
            NavigationItem(Icons.Default.Home, "Home", true) { }
            NavigationItem(Icons.Default.Apps, "Apps", false, onApps)
            NavigationItem(Icons.Default.Widgets, "Widgets", false, onWidgets)
            NavigationItem(Icons.Default.Settings, "Settings", false, onSettings)
        }
    }
}

@Composable
private fun NavigationItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) MoraPurple else MoraMuted, modifier = Modifier.size(21.dp))
        Text(label, color = if (selected) MoraPurple else MoraMuted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun AppsScreen(
    apps: List<LaunchApp>, query: String, onQueryChange: (String) -> Unit,
    favorites: Set<String>, isLoading: Boolean, iconLoader: suspend (LaunchApp) -> Bitmap?,
    onLaunch: (LaunchApp) -> Unit, onBack: () -> Unit, onToggleFavorite: (LaunchApp) -> Unit
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("App Library", fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
                Text(apps.size.toString() + " applications", color = MoraMuted, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, contentDescription = "Close", tint = MoraPurple) }
        }
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = query, onValueChange = onQueryChange, modifier = Modifier.fillMaxWidth(),
            singleLine = true, shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Search your apps") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MoraPurple) },
            trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Default.Close, contentDescription = "Clear")
            } }
        )
        Spacer(Modifier.height(14.dp))
        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MoraPurple) }
            apps.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No matching apps", color = MoraMuted) }
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(76.dp), contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(apps, key = { it.id }) { app ->
                    AppIconTile(app, iconLoader, { onLaunch(app) }, app.id in favorites, { onToggleFavorite(app) })
                }
            }
        }
    }
}

@Composable
private fun WidgetsScreen(batteryPercent: Int, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Widgets", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, contentDescription = "Close", tint = MoraPurple) }
        }
        Text("At a glance", color = MoraMuted, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoCard("BATTERY", if (batteryPercent >= 0) batteryPercent.toString() + "%" else "Unavailable", "Device charge", Modifier.weight(1f))
            InfoCard("INSTALLED", "On device", "App library", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        InfoCard("WEATHER & MUSIC", "Not connected", "Live weather and playback integrations are not enabled yet.", Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Text("No fake live data: connect a provider to enable these cards.", color = MoraMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InfoCard(title: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(MoraPanel).padding(17.dp)) {
        Text(title, color = MoraPurple, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Spacer(Modifier.height(12.dp))
        Text(value, color = MoraText, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(detail, color = MoraMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SettingsScreen(appCount: Int, onBack: () -> Unit, onRootTweaks: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onBack) { Icon(Icons.Default.Close, contentDescription = "Close", tint = MoraPurple) }
        }
        Spacer(Modifier.height(18.dp))
        InfoCard("MORA ULTIMATE", "Launcher 0.3.0", appCount.toString() + " apps detected on this device.", Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        SettingsRow("Appearance", "Dark theme with Mora purple accent")
        SettingsRow("Home screen", "Pinned apps and launcher navigation")
        SettingsRow("App library", "Search and manage favourite apps")
        SettingsRow("Performance", "Lazy icon loading and bounded 4 MB cache")
        SettingsRow("Mora Root Tweaks", "Root access and kernel capability scanner", onRootTweaks)
        Text("More customization options will appear when they are implemented.", color = MoraMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun SettingsRow(title: String, detail: String, onClick: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 12.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(detail, color = MoraMuted, style = MaterialTheme.typography.bodySmall)
    }
    HorizontalDivider(color = Color(0xFF30283A))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppIconTile(
    app: LaunchApp, iconLoader: suspend (LaunchApp) -> Bitmap?, onLaunch: () -> Unit,
    isFavorite: Boolean = false, onFavorite: (() -> Unit)? = null,
    onLongPressAction: (() -> Unit)? = null
) {
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = app.id) { value = iconLoader(app) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(18.dp))
                    .combinedClickable(onClick = onLaunch, onLongClick = { onLongPressAction?.invoke() }),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(bitmap!!.asImageBitmap(), contentDescription = app.label, modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(MoraPanel), contentAlignment = Alignment.Center) {
                        Text(app.label.take(1).uppercase(), color = MoraPurple, fontSize = 23.sp)
                    }
                }
            }
            if (onFavorite != null) {
                IconButton(onClick = onFavorite, modifier = Modifier.size(24.dp).offset(x = 7.dp, y = (-7).dp)
                    .clip(CircleShape).background(MoraPanel)) {
                    Icon(if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) "Unpin app" else "Pin app",
                        tint = MoraPurple, modifier = Modifier.size(15.dp))
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(app.label, color = MoraText, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onLaunch))
    }
}
