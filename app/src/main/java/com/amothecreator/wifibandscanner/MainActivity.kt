package com.amothecreator.wifibandscanner

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amothecreator.wifibandscanner.ui.EmfScreen
import com.amothecreator.wifibandscanner.ui.ScannerScreen
import com.amothecreator.wifibandscanner.ui.theme.WifiBandScannerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WifiBandScannerTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    WifiBandScannerApp()
                }
            }
        }
    }
}

private enum class AppCategory(val label: String, val iconRes: Int) {
    WIFI("Wi-Fi", R.drawable.ic_tab_wifi),
    EMF("EMF", R.drawable.ic_tab_emf),
}

private val requiredPermissions: Array<String> = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.NEARBY_WIFI_DEVICES)
    }
}.toTypedArray()

/** Fine location is the permission Android actually checks before returning scan results. */
private fun Context.hasScanPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

@Composable
fun WifiBandScannerApp(
    scannerViewModel: ScannerViewModel = viewModel(),
    emfViewModel: EmfViewModel = viewModel(),
) {
    val context = LocalContext.current
    var category by rememberSaveable { mutableStateOf(AppCategory.WIFI) }
    var granted by rememberSaveable { mutableStateOf(context.hasScanPermission()) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        askedOnce = true
        granted = context.hasScanPermission()
    }

    // Re-check on resume in case the user changed permissions in system settings.
    LifecycleResumeEffect(Unit) {
        granted = context.hasScanPermission()
        onPauseOrDispose { }
    }

    // Only run Wi-Fi scans while the Wi-Fi category is active and permitted.
    LifecycleResumeEffect(scannerViewModel, category, granted) {
        if (category == AppCategory.WIFI && granted) {
            scannerViewModel.start()
        }
        onPauseOrDispose { scannerViewModel.stop() }
    }

    // Only sample the magnetometer while the EMF category is active.
    LifecycleResumeEffect(emfViewModel, category) {
        if (category == AppCategory.EMF) {
            emfViewModel.start()
        }
        onPauseOrDispose { emfViewModel.stop() }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar {
                AppCategory.entries.forEach { item ->
                    NavigationBarItem(
                        selected = category == item,
                        onClick = { category = item },
                        icon = {
                            Icon(
                                painter = painterResource(item.iconRes),
                                contentDescription = item.label,
                            )
                        },
                        label = { Text(item.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        val bottomPad = innerPadding.calculateBottomPadding()
        when (category) {
            AppCategory.WIFI -> {
                if (!granted) {
                    Box(Modifier.fillMaxSize().padding(bottom = bottomPad)) {
                        PermissionScreen(
                            askedOnce = askedOnce,
                            onRequest = { launcher.launch(requiredPermissions) },
                            onOpenSettings = {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(Uri.fromParts("package", context.packageName, null)),
                                )
                            },
                        )
                    }
                } else {
                    val state by scannerViewModel.state.collectAsStateWithLifecycle()
                    ScannerScreen(
                        state = state,
                        onScan = scannerViewModel::scanNow,
                        onBandSelected = scannerViewModel::selectBand,
                        onSelect = scannerViewModel::toggleSelection,
                        onInspect = scannerViewModel::inspectRouter,
                        onOpenOptimizer = scannerViewModel::openOptimizer,
                        onCloseOptimizer = scannerViewModel::closeOptimizer,
                        onToggleDfs = scannerViewModel::setIncludeDfs,
                        onStartVerify = scannerViewModel::startOptimizationVerification,
                        onClearVerify = scannerViewModel::clearOptimizationVerification,
                        onSearchChanged = scannerViewModel::updateSearch,
                        onSortChanged = scannerViewModel::selectSortOrder,
                        onAutoScanChanged = scannerViewModel::setAutoScan,
                        onClearHistory = scannerViewModel::clearHistory,
                        bottomPadding = bottomPad,
                    )
                }
            }

            AppCategory.EMF -> {
                val emfState by emfViewModel.state.collectAsStateWithLifecycle()
                EmfScreen(
                    state = emfState,
                    onModeSelected = emfViewModel::selectMode,
                    onToggleUnit = emfViewModel::toggleUnit,
                    onToggleSound = emfViewModel::toggleSoundAlert,
                    onToggleHaptic = emfViewModel::toggleHapticAlert,
                    onThresholdChanged = emfViewModel::updateThresholdUt,
                    onTogglePaused = emfViewModel::togglePaused,
                    onZeroBaseline = emfViewModel::zeroBaseline,
                    onClearSpikes = emfViewModel::clearSpikes,
                    onResetStats = emfViewModel::resetStats,
                    bottomPadding = bottomPad,
                )
            }
        }
    }
}

@Composable
private fun PermissionScreen(askedOnce: Boolean, onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Location access needed", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Android treats nearby Wi-Fi networks as location data, so the app needs " +
                "precise location and Nearby devices permission to scan for routers. " +
                "Nothing leaves your phone.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRequest) { Text("Grant permission") }
        if (askedOnce) {
            Text(
                "If the prompt doesn't appear, allow \"Precise location\" in app settings.",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onOpenSettings) { Text("Open app settings") }
        }
    }
}
