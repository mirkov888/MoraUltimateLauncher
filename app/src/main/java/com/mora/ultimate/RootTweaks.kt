package com.mora.ultimate

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class RootProbe(val title: String, val path: String, val value: String)

private suspend fun runRootRead(command: String): String = withContext(Dispatchers.IO) {
    runCatching {
        val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.take(12000)
        if (!process.waitFor().let { it == 0 }) "" else output.trim()
    }.getOrDefault("")
}

private suspend fun probeRoot(): Pair<Boolean, List<RootProbe>> {
    val id = runRootRead("id")
    if (!id.contains("uid=0")) return false to emptyList()
    val paths = listOf(
        "CPU governor" to "/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor",
        "CPU available governors" to "/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_governors",
        "CPU current frequency" to "/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq",
        "CPU minimum frequency" to "/sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq",
        "CPU maximum frequency" to "/sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq",
        "CPU available frequencies" to "/sys/devices/system/cpu/cpu0/cpufreq/scaling_available_frequencies",
        "GPU devfreq" to "/sys/class/kgsl/kgsl-3d0/devfreq/governor",
        "GPU current frequency" to "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
        "ZRAM device size" to "/sys/block/zram0/disksize",
        "ZRAM algorithm" to "/sys/block/zram0/comp_algorithm",
        "Thermal zone 0" to "/sys/class/thermal/thermal_zone0/temp",
        "I/O scheduler" to "/sys/block/sda/queue/scheduler",
        "TCP congestion control" to "/proc/sys/net/ipv4/tcp_congestion_control"
    )
    val result = paths.mapNotNull { (title, path) ->
        val value = runRootRead("if [ -r '$path' ]; then cat '$path'; else echo UNSUPPORTED; fi")
        if (value.isBlank() || value == "UNSUPPORTED") null else RootProbe(title, path, value)
    }
    return true to result
}

@Composable
fun RootTweaksScreen(onBack: () -> Unit) {
    var isChecking by remember { mutableStateOf(true) }
    var hasRoot by remember { mutableStateOf(false) }
    var probes by remember { mutableStateOf<List<RootProbe>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
        isChecking = true
        error = null
        val result = probeRoot()
        hasRoot = result.first
        probes = result.second
        if (!hasRoot) error = "Root tidak terdeteksi atau izin su belum diberikan."
        isChecking = false
    }
    LaunchedEffect(Unit) { refresh() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Mora Root Tweaks", style = MaterialTheme.typography.headlineSmall)
                Text("Deteksi kemampuan kernel secara aman", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { scope.launch { refresh() } }) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
            }
        }
        Spacer(Modifier.height(14.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(if (isChecking) "Memeriksa akses root…" else if (hasRoot) "Root tersedia" else "Root tidak tersedia",
                    style = MaterialTheme.typography.titleMedium)
                Text(if (hasRoot) "Akses su berhasil. Parameter di bawah dibaca langsung dari perangkat."
                    else error ?: "Periksa manager root dan berikan izin su.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isChecking) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("Kernel capability scan", style = MaterialTheme.typography.titleMedium)
        Text("Hanya parameter yang benar-benar ditemukan akan ditampilkan. Belum ada nilai kernel yang diubah.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        if (!isChecking && hasRoot && probes.isEmpty()) {
            Text("Tidak ada node tuning yang dikenal ditemukan. Kernel mungkin memakai jalur sysfs berbeda.")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(probes) { probe ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(probe.title, style = MaterialTheme.typography.titleSmall)
                        Text(probe.value, color = MaterialTheme.colorScheme.primary)
                        Text(probe.path, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Perangkat: ${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Kembali") }
    }
}
