package com.rammonitor.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.rammonitor.RamMonitorApp
import com.rammonitor.data.RamSnapshotHolder
import com.rammonitor.data.prefs.UserPrefs
import com.rammonitor.data.ram.ActivityRamReader
import com.rammonitor.data.ram.ExtendedRamReader
import com.rammonitor.data.ram.ProbeDiagnostics
import com.rammonitor.data.ram.RamAggregator
import com.rammonitor.data.ram.RamSnapshot
import com.rammonitor.format.RamFormatter
import com.rammonitor.overlay.OverlayAppearanceResolver
import com.rammonitor.service.MonitorController
import com.rammonitor.ui.theme.RamMonitorTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val activityReader by lazy { ActivityRamReader(this) }
    private val extendedReader = ExtendedRamReader()
    private val aggregator = RamAggregator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefsRepo = RamMonitorApp.from(application).userPrefs
        setContent {
            RamMonitorTheme {
                val prefs by prefsRepo.prefsFlow.collectAsState(initial = UserPrefs())
                val liveSnapshot by RamSnapshotHolder.snapshot.collectAsState()
                var breakdown by remember { mutableStateOf<RamSnapshot?>(null) }
                var probes by remember { mutableStateOf<ProbeDiagnostics?>(null) }
                var diagnosticsExpanded by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                val context = LocalContext.current

                fun refreshBreakdown() {
                    scope.launch {
                        val activity = activityReader.read()
                        val warm = extendedReader.readWarm(prefs, forceAll = true)
                        breakdown = aggregator.aggregate(activity, warm)
                        probes = extendedReader.runColdDiagnostics(activity).also { diag ->
                            prefsRepo.setProbeCache(
                                meminfo = diag.meminfoReadable,
                                swaps = diag.swapsReadable,
                                zramDisk = diag.zramDisksizeReadable,
                                zramMem = diag.zramMemUsedReadable,
                                zteProp = diag.ztePropReadable,
                            )
                        }
                    }
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                LaunchedEffect(lifecycleOwner, prefs.monitorEnabled) {
                    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                        refreshBreakdown()
                    }
                }

                MainScreen(
                    prefs = prefs,
                    liveSnapshot = liveSnapshot,
                    breakdown = breakdown,
                    probes = probes,
                    diagnosticsExpanded = diagnosticsExpanded,
                    onDiagnosticsExpand = { diagnosticsExpanded = it },
                    onRefreshDiagnostics = { refreshBreakdown() },
                    onPrefsChange = { block ->
                        scope.launch {
                            prefsRepo.update(block)
                            val next = prefsRepo.getSnapshot()
                            if (next.monitorEnabled && MonitorController.isInteractive(context)) {
                                MonitorController.startService(context)
                            } else if (!next.monitorEnabled) {
                                MonitorController.stopService(context)
                            }
                        }
                    },
                    onMonitorToggled = { enabled ->
                        scope.launch {
                            prefsRepo.update { it.copy(monitorEnabled = enabled) }
                            if (enabled && MonitorController.isInteractive(context)) {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    // Notification permission handled by launcher
                                }
                                MonitorController.startService(context)
                            } else {
                                MonitorController.stopService(context)
                            }
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    prefs: UserPrefs,
    liveSnapshot: RamSnapshot?,
    breakdown: RamSnapshot?,
    probes: ProbeDiagnostics?,
    diagnosticsExpanded: Boolean,
    onDiagnosticsExpand: (Boolean) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onPrefsChange: ((UserPrefs) -> UserPrefs) -> Unit,
    onMonitorToggled: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scroll = rememberScrollState()
    val overlayGranted = Settings.canDrawOverlays(context)

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    val snapshot = liveSnapshot ?: breakdown

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("RAM Monitor", style = MaterialTheme.typography.headlineMedium)

        SectionCard("Monitor") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Enable monitor")
                    Text(
                        "Stops when the screen turns off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = prefs.monitorEnabled, onCheckedChange = onMonitorToggled)
            }
            Text("Poll interval: ${prefs.pollIntervalSeconds}s")
            Slider(
                value = prefs.pollIntervalSeconds.toFloat(),
                onValueChange = { v ->
                    onPrefsChange { it.copy(pollIntervalSeconds = v.toInt()) }
                },
                valueRange = 1f..60f,
                steps = 58,
            )
        }

        SectionCard("Overlay") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show overlay")
                Switch(
                    checked = prefs.overlayEnabled,
                    onCheckedChange = { onPrefsChange { p -> p.copy(overlayEnabled = it) } },
                )
            }
            Text(
                if (overlayGranted) "Overlay permission granted" else "Overlay permission required",
                color = if (overlayGranted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
            )
            if (!overlayGranted) {
                Button(onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}"),
                        ),
                    )
                }) {
                    Text("Grant overlay access")
                }
            }
            Text(
                "Position: adjust from center of status bar",
                style = MaterialTheme.typography.bodySmall,
            )
            OffsetControl("X", prefs.offsetX, maxDelta = 400) {
                onPrefsChange { p -> p.copy(offsetX = it) }
            }
            OffsetControl("Y", prefs.offsetY, maxDelta = 200) {
                onPrefsChange { p -> p.copy(offsetY = it) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Separate landscape offsets")
                Switch(
                    checked = prefs.useLandscapeOffsets,
                    onCheckedChange = {
                        onPrefsChange { p -> p.copy(useLandscapeOffsets = it) }
                    },
                )
            }
            if (prefs.useLandscapeOffsets) {
                OffsetControl("Landscape X", prefs.landscapeOffsetX, 400) {
                    onPrefsChange { p -> p.copy(landscapeOffsetX = it) }
                }
                OffsetControl("Landscape Y", prefs.landscapeOffsetY, 200) {
                    onPrefsChange { p -> p.copy(landscapeOffsetY = it) }
                }
            }
            OverlayPreviewStrip(prefs, snapshot)
        }

        SectionCard("Appearance") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Match system")
                    Text(
                        "Light/dark mode and display text size",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = prefs.useSystemOverlayAppearance,
                    onCheckedChange = {
                        onPrefsChange { p -> p.copy(useSystemOverlayAppearance = it) }
                    },
                )
            }
            if (!prefs.useSystemOverlayAppearance) {
                Text("Font size: ${prefs.fontSizeSp}sp")
                Slider(
                    value = prefs.fontSizeSp.toFloat(),
                    onValueChange = { v ->
                        onPrefsChange {
                            it.copy(
                                fontSizeSp = v.toInt(),
                                useSystemOverlayAppearance = false,
                            )
                        }
                    },
                    valueRange = 8f..24f,
                    steps = 16,
                )
                Text("Font color (red channel)")
                Slider(
                    value = ((prefs.fontColorArgb ushr 16) and 0xFF) / 255f,
                    onValueChange = { r ->
                        val g = ((prefs.fontColorArgb ushr 8) and 0xFF) / 255f
                        val b = (prefs.fontColorArgb and 0xFF) / 255f
                        val argb = Color(r, g, b).toArgb()
                        onPrefsChange {
                            it.copy(fontColorArgb = argb, useSystemOverlayAppearance = false)
                        }
                    },
                    valueRange = 0f..1f,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Text outline")
                    Switch(
                        checked = prefs.textOutlineEnabled,
                        onCheckedChange = { checked ->
                            onPrefsChange { p ->
                                p.copy(
                                    textOutlineEnabled = checked,
                                    useSystemOverlayAppearance = false,
                                )
                            }
                        },
                    )
                }
            }
        }

        SectionCard("RAM breakdown") {
            BreakdownRows(snapshot)
            if (snapshot?.breakdownReliable == false) {
                Text(
                    "Extended split unavailable; showing best-effort values.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SectionCard("Diagnostics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Probe table")
                Switch(checked = diagnosticsExpanded, onCheckedChange = onDiagnosticsExpand)
            }
            Button(onClick = onRefreshDiagnostics) { Text("Refresh") }
            if (diagnosticsExpanded && probes != null) {
                probes.rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(row.value, style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("RedMagic / ZTE notes", style = MaterialTheme.typography.labelMedium)
                Text(
                    "Extended RAM is often zRAM/swap. Reliable rows: SwapTotal/Free, zram disksize, " +
                        "persist.zte.mindsync.zram.wb_size. If N/A, SELinux may block sysfs on your build.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        SectionCard("Reliability") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Start on boot")
                Switch(
                    checked = prefs.startOnBoot,
                    onCheckedChange = { onPrefsChange { p -> p.copy(startOnBoot = it) } },
                )
            }
            Button(onClick = {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                context.startActivity(intent)
            }) {
                Text("Battery optimization settings")
            }
            if (Build.VERSION.SDK_INT >= 33) {
                Button(onClick = {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) {
                    Text("Notification permission")
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun OverlayPreviewStrip(prefs: UserPrefs, snapshot: RamSnapshot?) {
    val context = LocalContext.current
    val appearance = remember(prefs, context.resources.configuration) {
        OverlayAppearanceResolver.resolve(context, prefs)
    }
    val sample = snapshot?.let { RamFormatter.formatConsolidatedOverlay(it) } ?: "4.2G"
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Status bar preview", style = MaterialTheme.typography.labelSmall)
            Text(
                sample,
                fontSize = appearance.textSizeSp.sp,
                color = Color(appearance.textColorArgb),
            )
        }
    }
}

@Composable
private fun OffsetControl(
    label: String,
    value: Int,
    maxDelta: Int,
    onChange: (Int) -> Unit,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    Text("$label offset: $value")
    Slider(
        value = value.toFloat(),
        onValueChange = { onChange(it.toInt()) },
        valueRange = -maxDelta.toFloat()..maxDelta.toFloat(),
    )
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw
            raw.toIntOrNull()?.let { v ->
                onChange(v.coerceIn(-maxDelta, maxDelta))
            }
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("$label input") },
        singleLine = true,
    )
}

@Composable
private fun BreakdownRows(snapshot: RamSnapshot?) {
    if (snapshot == null) {
        Text("—")
        return
    }
    Text("Consolidated free: ${RamFormatter.formatBytes(snapshot.consolidatedFreeBytes)}")
    Text(
        "Physical: ${
            snapshot.physicalAvailableBytes?.let {
                "${RamFormatter.formatBytes(it)} / ${RamFormatter.formatBytes(snapshot.physicalTotalBytes)}"
            } ?: "N/A"
        }",
    )
    Text(
        "Extended: ${
            snapshot.extendedFreeBytes?.let { free ->
                snapshot.extendedTotalBytes?.let { tot ->
                    "${RamFormatter.formatBytes(free)} / ${RamFormatter.formatBytes(tot)}"
                } ?: RamFormatter.formatBytes(free)
            } ?: "N/A"
        }",
    )
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}