package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domain.model.LabModule
import com.example.ui.components.DemoScenariosSheet
import com.example.ui.components.EStopFloatingButton
import com.example.ui.components.ExBaudAboutDialog
import com.example.ui.components.ExBaudSplashScreen
import com.example.ui.components.LabTopBar
import com.example.ui.components.PermissionOnboardingDialog
import com.example.ui.screens.AcquisitionScreen
import com.example.ui.screens.BenchPhoneScreen
import com.example.ui.screens.JournalTpScreen
import com.example.ui.screens.OscilloPidScreen
import com.example.ui.screens.ProtocolsCyberScreen
import com.example.ui.screens.VisionRoboticsScreen
import com.example.ui.theme.LocalLabColors
import com.example.ui.theme.SEIoTLabTheme
import com.example.ui.viewmodel.SEIoTLabViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: SEIoTLabViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val sessions by viewModel.savedSessions.collectAsStateWithLifecycle()
            val markers by viewModel.recentMarkers.collectAsStateWithLifecycle()

            SEIoTLabTheme(darkTheme = state.darkTheme) {
                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) {
                    viewModel.dismissPermissionPrompt()
                }

                if (state.showSplash) {
                    ExBaudSplashScreen(
                        onFinished = {
                            viewModel.finishSplash(
                                showPermissionPrompt = !hasRequiredRuntimePermissions()
                            )
                        }
                    )
                } else {
                    if (state.activeModule != LabModule.ACQUISITION) {
                        BackHandler { viewModel.selectModule(LabModule.ACQUISITION) }
                    }

                    SEIoTLabWorkspace(
                        viewModel = viewModel,
                        sessions = sessions,
                        markers = markers
                    )

                    if (state.showPermissionPrompt) {
                        PermissionOnboardingDialog(
                            onRequestPermissions = {
                                permissionLauncher.launch(runtimePermissions())
                            },
                            onContinueSimulatorOnly = viewModel::dismissPermissionPrompt
                        )
                    }

                    if (state.showAboutDialog) {
                        ExBaudAboutDialog(onDismiss = { viewModel.setAboutDialog(false) })
                    }

                    if (state.showScenariosSheet) {
                        DemoScenariosSheet(
                            activeScenario = state.activeScenario,
                            onSelectScenario = { viewModel.activateScenario(it, switchModule = true) },
                            onDismiss = { viewModel.setScenariosSheet(false) }
                        )
                    }
                }
            }
        }
    }

    private fun hasRequiredRuntimePermissions(): Boolean {
        val permissions = runtimePermissions()
        val locationGranted = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ).any { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
        val otherPermissionsGranted = permissions
            .filterNot {
                it == Manifest.permission.ACCESS_FINE_LOCATION ||
                    it == Manifest.permission.ACCESS_COARSE_LOCATION
            }
            .all { permission ->
                ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
            }
        return locationGranted && otherPermissionsGranted
    }

    private fun runtimePermissions(): Array<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }.toTypedArray()
}

@Composable
private fun SEIoTLabWorkspace(
    viewModel: SEIoTLabViewModel,
    sessions: List<com.example.data.local.LabSessionEntity>,
    markers: List<com.example.data.local.LabMarkerEntity>
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lab = LocalLabColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = lab.bg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (state.isTeleopOrActiveControl || state.eStopTriggered) {
                    EStopFloatingButton(
                        eStopTriggered = state.eStopTriggered,
                        onTriggerEStop = viewModel::triggerEStop,
                        onResetEStop = viewModel::resetEStop
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = lab.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        LabModule.entries.forEach { mod ->
                            NavigationBarItem(
                                selected = state.activeModule == mod,
                                onClick = { viewModel.selectModule(mod) },
                                icon = { Icon(moduleIcon(mod), contentDescription = mod.title) },
                                label = { Text(mod.shortLabel, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${mod.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = lab.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        LabModule.entries.forEach { mod ->
                            NavigationRailItem(
                                selected = state.activeModule == mod,
                                onClick = { viewModel.selectModule(mod) },
                                icon = { Icon(moduleIcon(mod), contentDescription = mod.title) },
                                label = { Text(mod.shortLabel, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${mod.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    LabTopBar(
                        activeModule = state.activeModule,
                        profileMode = state.profileMode,
                        darkTheme = state.darkTheme,
                        realHz = state.timingMetrics.realHz,
                        eStopTriggered = state.eStopTriggered,
                        onToggleProfile = viewModel::toggleProfileMode,
                        onToggleTheme = viewModel::toggleTheme,
                        onOpenScenarios = { viewModel.setScenariosSheet(true) },
                        onOpenAbout = { viewModel.setAboutDialog(true) }
                    )

                    Box(modifier = Modifier.fillMaxSize()) {
                        when (state.activeModule) {
                            LabModule.ACQUISITION -> AcquisitionScreen(state, viewModel)
                            LabModule.OSCILLO_PID -> OscilloPidScreen(state, viewModel)
                            LabModule.VISION_ROBOTICS -> VisionRoboticsScreen(state, viewModel)
                            LabModule.BENCH_PHONE -> BenchPhoneScreen(state, viewModel)
                            LabModule.PROTOCOLS_CYBER -> ProtocolsCyberScreen(state, viewModel)
                            LabModule.JOURNAL_TP -> JournalTpScreen(state, sessions, markers, viewModel)
                        }
                    }
                }
            }
        }
    }
}

private fun moduleIcon(module: LabModule): ImageVector = when (module) {
    LabModule.ACQUISITION -> Icons.Default.Sensors
    LabModule.OSCILLO_PID -> Icons.Default.ShowChart
    LabModule.VISION_ROBOTICS -> Icons.Default.ViewInAr
    LabModule.BENCH_PHONE -> Icons.Default.Build
    LabModule.PROTOCOLS_CYBER -> Icons.Default.Memory
    LabModule.JOURNAL_TP -> Icons.Default.Book
}
