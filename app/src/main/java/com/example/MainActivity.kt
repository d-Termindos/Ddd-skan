package com.example

import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cable
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.ExportFormat
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SetupGuideScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.KinectScanTheme
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.viewmodel.ScannerViewModel

private enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SCANNER("scanner", R.string.nav_scanner, Icons.Rounded.CameraAlt, Icons.Outlined.CameraAlt),
    STUDIO("studio", R.string.nav_studio, Icons.Rounded.ViewInAr, Icons.Outlined.ViewInAr),
    LIBRARY("library", R.string.nav_library, Icons.Rounded.Folder, Icons.Outlined.Folder),
    SETUP("setup", R.string.nav_setup, Icons.Rounded.Cable, Icons.Outlined.Cable)
}

class MainActivity : ComponentActivity() {

    private val viewModel: ScannerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KinectScanTheme {
                KinectScanApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.refreshUsbDevices()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KinectScanApp(viewModel: ScannerViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val kinectState by viewModel.kinectState.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val activeMesh by viewModel.activeMesh.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val renderMode by viewModel.renderMode.collectAsStateWithLifecycle()
    val savedScans by viewModel.savedScans.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var pendingExportFormat by remember { mutableStateOf(ExportFormat.STL_BINARY) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importScanUri(context, uri) {
                navController.navigate(AppDestination.STUDIO.route) {
                    launchSingleTop = true
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            viewModel.exportMeshToUri(context, uri, pendingExportFormat)
        }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.SCANNER.route

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = ObsidianSurface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = ObsidianSurface) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_${dest.route}")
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
                    NavigationRail(containerColor = ObsidianSurface) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                        tint = if (selected) LaserCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppDestination.SCANNER.route,
                    modifier = Modifier.weight(1f).fillMaxSize()
                ) {
                    composable(AppDestination.SCANNER.route) {
                        ScannerScreen(
                            kinectState = kinectState,
                            config = config,
                            isBusy = isBusy,
                            onRefreshUsb = viewModel::refreshUsbDevices,
                            onRequestUsbPermission = viewModel::requestUsbPermission,
                            onCaptureKinect = {
                                viewModel.captureFromKinect1520 {
                                    navigateTo(AppDestination.STUDIO.route)
                                }
                            },
                            onImportScanFile = {
                                importLauncher.launch(arrayOf("*/*"))
                            },
                            onLoadCalibrationCube = {
                                viewModel.loadCalibrationCube {
                                    navigateTo(AppDestination.STUDIO.route)
                                }
                            },
                            onLoadLevelingWedge = {
                                viewModel.loadKinectLevelingWedge {
                                    navigateTo(AppDestination.STUDIO.route)
                                }
                            },
                            onUpdateConfig = viewModel::updateConfig,
                            onOpenSetupGuide = { navigateTo(AppDestination.SETUP.route) }
                        )
                    }

                    composable(AppDestination.STUDIO.route) {
                        StudioScreen(
                            activeMesh = activeMesh,
                            diagnostics = diagnostics,
                            config = config,
                            renderMode = renderMode,
                            isBusy = isBusy,
                            onRenderModeChange = viewModel::setRenderMode,
                            onUpdateConfig = viewModel::updateConfig,
                            onApplyPrintPrep = viewModel::applyPrintPrepToActiveMesh,
                            onMakeWatertight = viewModel::makeActiveMeshWatertight,
                            onSaveToLibrary = viewModel::saveCurrentMeshToLibrary,
                            onExportFormat = { fmt ->
                                pendingExportFormat = fmt
                                val base = (activeMesh?.name ?: "kinect_scan")
                                    .replace(Regex("[^a-zA-Z0-9_-]"), "_")
                                exportLauncher.launch("$base.${fmt.extension}")
                            },
                            onShareStl = {
                                viewModel.prepareShareFile(context, ExportFormat.STL_BINARY) { file ->
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/octet-stream"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Share 3D Printable STL")
                                    )
                                }
                            }
                        )
                    }

                    composable(AppDestination.LIBRARY.route) {
                        LibraryScreen(
                            scans = savedScans,
                            onOpenScan = { scan ->
                                viewModel.loadSavedScan(scan) {
                                    navigateTo(AppDestination.STUDIO.route)
                                }
                            },
                            onDeleteScan = viewModel::deleteSavedScan,
                            onGoToScanner = { navigateTo(AppDestination.SCANNER.route) }
                        )
                    }

                    composable(AppDestination.SETUP.route) {
                        SetupGuideScreen(
                            kinectState = kinectState,
                            onRefreshUsb = viewModel::refreshUsbDevices
                        )
                    }
                }
            }
        }
    }
}
