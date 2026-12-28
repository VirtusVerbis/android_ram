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
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material3.Surface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import android.graphics.Color as AndroidColor
import com.rammonitor.MemoryTrimHelper
import com.rammonitor.RamMonitorApp
import com.rammonitor.data.RamSnapshotHolder
import com.rammonitor.data.SystemMetricsHolder
import com.rammonitor.data.system.SystemMetricsReader
import com.rammonitor.data.system.SystemMetricsSnapshot
import com.rammonitor.data.system.SystemProbeDiagnostics
import com.rammonitor.format.SystemMetricsFormatter
import com.rammonitor.data.prefs.UserPrefs
import com.rammonitor.data.ram.ActivityRamReader
import com.rammonitor.data.ram.ExtendedRamReader
import com.rammonitor.data.ram.MeminfoCategoryId
import com.rammonitor.data.ram.MeminfoCategoryReader
import com.rammonitor.data.ram.MeminfoCategorySnapshot
import com.rammonitor.data.ram.ProbeDiagnostics
import com.rammonitor.data.ram.RamAggregator
import com.rammonitor.data.ram.RamSnapshot
import com.rammonitor.format.MeminfoDeltaFormatter
import com.rammonitor.format.RamFormatter
import com.rammonitor.overlay.OverlayAppearanceResolver
import com.rammonitor.service.MonitorController
import com.rammonitor.ui.theme.RamMonitorTheme
import com.rammonitor.widget.WidgetAppearance
import com.rammonitor.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class BreakdownRefreshResult(
    val ramSnapshot: RamSnapshot,
    val ramProbes: ProbeDiagnostics,
    val systemProbes: SystemProbeDiagnostics,
)

class MainActivity : ComponentActivity() {

    private val activityReader by lazy { ActivityRamReader(this) }
    private val extendedReader = ExtendedRamReader()
    private val meminfoCategoryReader = MeminfoCategoryReader()
    private val aggregator = RamAggregator()

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        MemoryTrimHelper.onTrimMemory(level)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = RamMonitorApp.from(application)
        val prefsRepo = app.userPrefs
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    app.monitorWakeCoordinator.onScreenInteractive()
                }
            },
        )
        setContent {
            RamMonitorTheme {
                val prefs by prefsRepo.prefsFlow.collectAsState(initial = UserPrefs())
                val liveSnapshot by RamSnapshotHolder.snapshot.collectAsState()
                val liveSystem by SystemMetricsHolder.snapshot.collectAsState()
                var breakdown by remember { mutableStateOf<RamSnapshot?>(null) }
                var systemBreakdown by remember { mutableStateOf<SystemMetricsSnapshot?>(null) }
                var probes by remember { mutableStateOf<ProbeDiagnostics?>(null) }
                var systemProbes by remember { mutableStateOf<SystemProbeDiagnostics?>(null) }
                var diagnosticsExpanded by remember { mutableStateOf(false) }
                var compositionCurrent by remember { mutableStateOf<MeminfoCategorySnapshot?>(null) }
                var compositionBaseline by remember { mutableStateOf<MeminfoCategorySnapshot?>(null) }
                var compositionLoading by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                val context = LocalContext.current

                val trimClearListener = remember {
                    {
                        probes = null
                        systemProbes = null
                        breakdown = null
                        systemBreakdown = null
                        if (diagnosticsExpanded) {
                            diagnosticsExpanded = false
                        }
                    }
                }
                DisposableEffect(Unit) {
                    MemoryTrimHelper.registerClearUiDiagnosticsListener(trimClearListener)
                    onDispose {
                        MemoryTrimHelper.unregisterClearUiDiagnosticsListener(trimClearListener)
                    }
                }

                fun refreshComposition() {
                    scope.launch {
                        compositionLoading = true
                        try {
                            val snapshot = withContext(Dispatchers.IO) {
                                meminfoCategoryReader.readCategories()
                            }
                            compositionCurrent = snapshot
                            if (snapshot != null && compositionBaseline == null) {
                                compositionBaseline = snapshot
                            }
                        } finally {
                            compositionLoading = false
                        }
                    }
                }

                fun refreshBreakdown() {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            val activity = activityReader.read()
                            val warm = extendedReader.readWarm(prefs, forceAll = true)
                            val snapshot = aggregator.aggregate(activity, warm)
                            val ramDiag = extendedReader.runColdDiagnostics(activity)
                            prefsRepo.setProbeCache(
                                meminfo = ramDiag.meminfoReadable,
                                swaps = ramDiag.swapsReadable,
                                zramDisk = ramDiag.zramDisksizeReadable,
                                zramMem = ramDiag.zramMemUsedReadable,
                                zteProp = ramDiag.ztePropReadable,
                            )
                            val systemReader = SystemMetricsReader(context.applicationContext)
                            val systemDiag = systemReader.runColdDiagnostics()
                            BreakdownRefreshResult(snapshot, ramDiag, systemDiag)
                        }
                        breakdown = result.ramSnapshot
                        probes = result.ramProbes
                        systemBreakdown = result.systemProbes.snapshot
                        systemProbes = result.systemProbes
                        SystemMetricsHolder.publish(result.systemProbes.snapshot)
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
                    liveSystem = liveSystem,
                    breakdown = breakdown,
                    systemBreakdown = systemBreakdown,
                    probes = probes,
                    systemProbes = systemProbes,
                    diagnosticsExpanded = diagnosticsExpanded,
                    onDiagnosticsExpand = { diagnosticsExpanded = it },
                    onRefreshDiagnostics = { refreshBreakdown() },
                    compositionCurrent = compositionCurrent,
                    compositionBaseline = compositionBaseline,
                    compositionLoading = compositionLoading,
                    onRefreshComposition = { refreshComposition() },
                    onResetCompositionBaseline = {
                        if (compositionCurrent != null) {
                            compositionBaseline = compositionCurrent
                        }
                    },
                    onPrefsChange = { block ->
                        scope.launch {
                            prefsRepo.update(block)
                            val next = prefsRepo.getSnapshot()
                            if (next.monitorEnabled && MonitorController.isInteractive(context)) {
                                MonitorController.resumeMonitoring(context)
                            } else if (!next.monitorEnabled) {
                                MonitorController.stopService(context)
                            }
                            WidgetUpdater.updateAllWithLastSnapshot(context)
                        }
                    },
                    onMonitorToggled = { enabled ->
                        scope.launch {
                            prefsRepo.update { it.copy(monitorEnabled = enabled) }
                            if (enabled && MonitorController.isInteractive(context)) {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    // Notification permission handled by launcher
                                }
                                MonitorController.resumeMonitoring(context)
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
    liveSystem: SystemMetricsSnapshot?,
    breakdown: RamSnapshot?,
    systemBreakdown: SystemMetricsSnapshot?,
    probes: ProbeDiagnostics?,
    systemProbes: SystemProbeDiagnostics?,
    diagnosticsExpanded: Boolean,
    onDiagnosticsExpand: (Boolean) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    compositionCurrent: MeminfoCategorySnapshot?,
    compositionBaseline: MeminfoCategorySnapshot?,
    compositionLoading: Boolean,
    onRefreshComposition: () -> Unit,
    onResetCompositionBaseline: () -> Unit,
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
    val systemMetrics = liveSystem ?: systemBreakdown

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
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
                        "Pauses RAM polling when the screen turns off; resumes when the display is on. " +
                            "The foreground notification is shown on the lock screen when the display is on.",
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
            Text(
                "Android usually blocks third-party overlays on the PIN/pattern lock screen. " +
                    "Use the foreground notification for RAM on the lock screen; the overlay appears after unlock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        "Status bar colors: dark text (light mode), light text (dark mode)",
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
            val systemAppearance = remember(prefs.useSystemOverlayAppearance, context) {
                OverlayAppearanceResolver.resolve(context, prefs)
            }
            val customHsv = remember(prefs.fontColorArgb) {
                FloatArray(3).also { AndroidColor.colorToHSV(prefs.fontColorArgb, it) }
            }
            val fontSizeLabel = if (prefs.useSystemOverlayAppearance) {
                "Font size: ${"%.1f".format(systemAppearance.textSizeSp)} sp (system)"
            } else {
                "Font size: ${prefs.fontSizeSp} sp"
            }
            Text(fontSizeLabel)
            Slider(
                value = if (prefs.useSystemOverlayAppearance) {
                    systemAppearance.textSizeSp
                } else {
                    prefs.fontSizeSp.toFloat()
                },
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
                enabled = !prefs.useSystemOverlayAppearance,
            )
            Text(
                if (prefs.useSystemOverlayAppearance) {
                    "Font color (system)"
                } else {
                    "Font color (hue)"
                },
            )
            Slider(
                value = customHsv[0],
                onValueChange = { hue ->
                    val hsv = floatArrayOf(hue, customHsv[1].coerceAtLeast(0.85f), customHsv[2].coerceAtLeast(0.85f))
                    val argb = AndroidColor.HSVToColor(hsv)
                    onPrefsChange {
                        it.copy(fontColorArgb = argb, useSystemOverlayAppearance = false)
                    }
                },
                valueRange = 0f..360f,
                enabled = !prefs.useSystemOverlayAppearance,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Semi-transparent overlay background",
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = prefs.overlaySemiTransparentBackground,
                    onCheckedChange = { checked ->
                        onPrefsChange { p -> p.copy(overlaySemiTransparentBackground = checked) }
                    },
                )
            }
            Text(
                "Dark mode: black plate. Light mode: light grey plate. Font color does not change the plate.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionCard("Home screen widget") {
            Text(
                "Widget uses a semi-transparent background for readability on wallpapers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Custom widget text color")
                    Text(
                        if (prefs.useCustomWidgetColor) {
                            "Using widget hue below"
                        } else if (prefs.useSystemOverlayAppearance) {
                            "Light text on widget (overlay uses status bar colors)"
                        } else {
                            "Matches overlay color"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = prefs.useCustomWidgetColor,
                    onCheckedChange = { enabled ->
                        onPrefsChange { p -> p.copy(useCustomWidgetColor = enabled) }
                    },
                )
            }
            val widgetColor = WidgetAppearance.textColor(context, prefs)
            Text(
                "Effective widget color: #${Integer.toHexString(widgetColor).uppercase().takeLast(8)}",
                style = MaterialTheme.typography.bodySmall,
            )
            val widgetHsv = remember(prefs.widgetFontColorArgb) {
                FloatArray(3).also { AndroidColor.colorToHSV(prefs.widgetFontColorArgb, it) }
            }
            Text("Widget font color (hue)")
            Slider(
                value = widgetHsv[0],
                onValueChange = { hue ->
                    val hsv = floatArrayOf(
                        hue,
                        widgetHsv[1].coerceAtLeast(0.85f),
                        widgetHsv[2].coerceAtLeast(0.85f),
                    )
                    val argb = AndroidColor.HSVToColor(hsv)
                    onPrefsChange {
                        it.copy(
                            widgetFontColorArgb = argb,
                            useCustomWidgetColor = true,
                        )
                    }
                },
                valueRange = 0f..360f,
                enabled = prefs.useCustomWidgetColor,
            )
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

        SectionCard("Memory composition") {
            Text(
                "Categories show system-wide memory from the kernel, not per-app usage. " +
                    "Refresh after you start or stop heavy apps to see what moved.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRefreshComposition,
                    enabled = !compositionLoading,
                ) {
                    Text(if (compositionLoading) "Refreshing…" else "Refresh")
                }
                Button(
                    onClick = onResetCompositionBaseline,
                    enabled = compositionCurrent != null && !compositionLoading,
                ) {
                    Text("Reset baseline")
                }
            }
            if (compositionCurrent == null) {
                Text(
                    "Tap Refresh to read /proc/meminfo categories.",
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                MeminfoCompositionRows(compositionCurrent, compositionBaseline)
            }
        }

        SectionCard("System breakdown") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show temperatures in °F")
                Switch(
                    checked = prefs.useFahrenheitForTemps,
                    onCheckedChange = { onPrefsChange { p -> p.copy(useFahrenheitForTemps = it) } },
                )
            }
            SystemBreakdownRows(systemMetrics, prefs.useFahrenheitForTemps)
            Text(
                "Battery temp is usually reliable. GPU % needs kgsl sysfs. CPU % and load average need " +
                    "/proc access — many OEM ROMs block both for sideloaded apps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
                Text("RAM probes", style = MaterialTheme.typography.labelMedium)
                probes.rows.forEach { row ->
                    ProbeRowLine(row)
                }
                if (systemProbes != null) {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    Text("System probes", style = MaterialTheme.typography.labelMedium)
                    systemProbes.rows.forEach { row ->
                        ProbeRowLine(row)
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
            val labelModifier = if (appearance.semiTransparentBackground) {
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(appearance.backgroundColorArgb))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            } else {
                Modifier
            }
            Text(
                sample,
                modifier = labelModifier,
                fontSize = appearance.textSizeSp.sp,
                color = Color(appearance.textColorArgb),
                fontFamily = FontFamily.Monospace,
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
private fun ProbeRowLine(row: com.rammonitor.data.ram.ProbeRow) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(row.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        Text(row.value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SystemBreakdownRows(snapshot: SystemMetricsSnapshot?, useFahrenheit: Boolean) {
    if (snapshot == null) {
        Text("—")
        return
    }
    Text("Battery temp: ${SystemMetricsFormatter.formatTemp(snapshot.batteryTempC, useFahrenheit)}")
    Text("CPU temp: ${SystemMetricsFormatter.formatTemp(snapshot.cpuTempC, useFahrenheit)}")
    Text("GPU temp: ${SystemMetricsFormatter.formatTemp(snapshot.gpuTempC, useFahrenheit)}")
    if (snapshot.cpuUtilizationPercent != null) {
        Text("CPU utilization: ${SystemMetricsFormatter.formatPercent(snapshot.cpuUtilizationPercent)}")
    }
    Text("GPU utilization: ${SystemMetricsFormatter.formatPercent(snapshot.gpuUtilizationPercent)}")
    if (snapshot.loadAverage1Min != null) {
        Text(
            "Load average (1 min): ${SystemMetricsFormatter.formatLoadAverage1Min(snapshot.loadAverage1Min)} " +
                "(busy-ness hint, not CPU %)",
        )
    }
    if (snapshot.cpuUtilizationPercent == null && snapshot.loadAverage1Min == null) {
        Text(
            "CPU utilization and load average are not available — /proc/stat and /proc/loadavg are " +
                "blocked for this app on your build.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun MeminfoCompositionRows(
    current: MeminfoCategorySnapshot,
    baseline: MeminfoCategorySnapshot?,
) {
    MeminfoCategoryId.entries.forEach { id ->
        Text(MeminfoDeltaFormatter.formatRow(id, current, baseline))
    }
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