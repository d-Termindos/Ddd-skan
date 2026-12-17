package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.PrecisionManufacturing
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.UsbOff
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.usb.KinectConnectionState
import com.example.data.usb.UsbDeviceSnapshot
import com.example.domain.model.ScanProcessingConfig
import com.example.ui.theme.AmberOverhang
import com.example.ui.theme.CoralError
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.MintManifold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import kotlin.math.roundToInt

@Composable
fun ScannerScreen(
    kinectState: KinectConnectionState,
    config: ScanProcessingConfig,
    isBusy: Boolean,
    onRefreshUsb: () -> Unit,
    onRequestUsbPermission: () -> Unit,
    onCaptureKinect: () -> Unit,
    onImportScanFile: () -> Unit,
    onLoadCalibrationCube: () -> Unit,
    onLoadLevelingWedge: () -> Unit,
    onUpdateConfig: ((ScanProcessingConfig) -> ScanProcessingConfig) -> Unit,
    onOpenSetupGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Hardware Banner
                KinectHeroCard(
                    kinectState = kinectState,
                    isBusy = isBusy,
                    onRefreshUsb = onRefreshUsb,
                    onRequestUsbPermission = onRequestUsbPermission,
                    onCaptureKinect = onCaptureKinect,
                    onImportScanFile = onImportScanFile,
                    onOpenSetupGuide = onOpenSetupGuide
                )

                // Depth Window & Reconstruction Quality Card
                DepthCaptureSettingsCard(
                    config = config,
                    onUpdateConfig = onUpdateConfig
                )

                // Parametric 3D-Print Utilities
                UtilityModelsCard(
                    onLoadCalibrationCube = onLoadCalibrationCube,
                    onLoadLevelingWedge = onLoadLevelingWedge
                )

                // Live Android USB Host Bus Diagnostics
                UsbBusDiagnosticsCard(
                    kinectState = kinectState,
                    onRefreshUsb = onRefreshUsb
                )
            }
        }
    }
}

@Composable
private fun KinectHeroCard(
    kinectState: KinectConnectionState,
    isBusy: Boolean,
    onRefreshUsb: () -> Unit,
    onRequestUsbPermission: () -> Unit,
    onCaptureKinect: () -> Unit,
    onImportScanFile: () -> Unit,
    onOpenSetupGuide: () -> Unit
) {
    val (statusLabel, statusColor, statusIcon) = when (kinectState) {
        is KinectConnectionState.Ready -> Triple(
            "Model 1520 Connected (${kinectState.hardwareInfo.usbVersionLabel})",
            MintManifold,
            Icons.Rounded.CheckCircle
        )
        is KinectConnectionState.Capturing -> Triple(
            "Capturing ToF Frame ${kinectState.framesAccumulated}/${kinectState.targetFrames}...",
            LaserCyan,
            Icons.Rounded.CameraAlt
        )
        is KinectConnectionState.PermissionRequired -> Triple(
            "Model 1520 Detected — Grant USB Permission",
            AmberOverhang,
            Icons.Rounded.WarningAmber
        )
        is KinectConnectionState.HostUnsupported -> Triple(
            "Android USB Host Unsupported",
            CoralError,
            Icons.Rounded.UsbOff
        )
        is KinectConnectionState.Error -> Triple(
            "USB Error",
            CoralError,
            Icons.Rounded.WarningAmber
        )
        is KinectConnectionState.Disconnected -> Triple(
            "Awaiting Kinect Model 1520 on USB-C OTG",
            AmberOverhang,
            Icons.Rounded.Usb
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_kinect_hero_1797546372646),
                    contentDescription = stringResource(R.string.kinect_hero_description),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    ObsidianBg.copy(alpha = 0.55f),
                                    ObsidianSurface
                                )
                            )
                        )
                )

                // Top Status Pill + Refresh Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = ObsidianBg.copy(alpha = 0.85f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.border(1.dp, statusColor.copy(alpha = 0.5f), MaterialTheme.shapes.small)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor
                            )
                        }
                    }

                    Surface(
                        color = ObsidianBg.copy(alpha = 0.85f),
                        shape = CircleShape
                    ) {
                        IconButton(
                            onClick = onRefreshUsb,
                            modifier = Modifier.testTag("refresh_usb_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.action_refresh_usb),
                                tint = LaserCyan
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Xbox One Kinect · Model 1520",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "512×424 Time-of-Flight Depth -> Watertight STL",
                        style = MaterialTheme.typography.labelMedium,
                        color = LaserCyan
                    )
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (kinectState is KinectConnectionState.Error) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = kinectState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Primary Hardware Action
                when (kinectState) {
                    is KinectConnectionState.Ready -> {
                        Button(
                            onClick = onCaptureKinect,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("capture_kinect_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null)
                            }
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.action_capture_kinect))
                        }
                    }

                    is KinectConnectionState.PermissionRequired -> {
                        Button(
                            onClick = onRequestUsbPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberOverhang,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("grant_usb_permission_button")
                        ) {
                            Icon(Icons.Rounded.Usb, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text(stringResource(R.string.action_request_usb_permission))
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onRefreshUsb,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("scan_usb_bus_button")
                            ) {
                                Icon(Icons.Rounded.Usb, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text("Check USB OTG")
                            }
                            OutlinedButton(
                                onClick = onOpenSetupGuide,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("open_setup_guide_button")
                            ) {
                                Text("1520 Wiring")
                            }
                        }
                    }
                }

                // Import external scan (.stl, .obj, .ply, .xyz, .pgm)
                OutlinedButton(
                    onClick = onImportScanFile,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("import_scan_button")
                ) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Import Depth / Scan (.STL, .OBJ, .PLY, .XYZ, .PGM)")
                }
            }
        }
    }
}

@Composable
private fun DepthCaptureSettingsCard(
    config: ScanProcessingConfig,
    onUpdateConfig: ((ScanProcessingConfig) -> ScanProcessingConfig) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceElevated),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "ToF Depth Window & Mesh Grid",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Near Clip: ${config.minDepthMm.roundToInt()} mm",
                    style = MaterialTheme.typography.labelMedium,
                    color = LaserCyan
                )
                Text(
                    text = "Far Clip: ${config.maxDepthMm.roundToInt()} mm",
                    style = MaterialTheme.typography.labelMedium,
                    color = LaserCyan
                )
            }

            Slider(
                value = config.minDepthMm,
                onValueChange = { v ->
                    onUpdateConfig { c -> c.copy(minDepthMm = v.coerceAtMost(c.maxDepthMm - 200f)) }
                },
                valueRange = 450f..1400f
            )

            Slider(
                value = config.maxDepthMm,
                onValueChange = { v ->
                    onUpdateConfig { c -> c.copy(maxDepthMm = v.coerceAtLeast(c.minDepthMm + 200f)) }
                },
                valueRange = 800f..3500f
            )

            Text(
                text = "Triangulation Resolution",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "High (1px)", 2 to "Balanced (2px)", 4 to "Fast (4px)").forEach { (step, label) ->
                    FilterChip(
                        selected = config.gridStep == step,
                        onClick = { onUpdateConfig { it.copy(gridStep = step) } },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.testTag("grid_step_$step")
                    )
                }
            }
        }
    }
}

@Composable
private fun UtilityModelsCard(
    onLoadCalibrationCube: () -> Unit,
    onLoadLevelingWedge: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PrecisionManufacturing,
                    contentDescription = null,
                    tint = MintManifold
                )
                Text(
                    text = "3D-Print Calibration & Kinect Mounts",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = "Generate parametric watertight STL files to calibrate your printer or mount the Model 1520.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onLoadCalibrationCube,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("load_calibration_cube_button")
                ) {
                    Icon(Icons.Rounded.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("20mm Cube")
                }
                OutlinedButton(
                    onClick = onLoadLevelingWedge,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("load_leveling_wedge_button")
                ) {
                    Icon(Icons.Rounded.ViewInAr, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("1520 Wedge")
                }
            }
        }
    }
}

@Composable
private fun UsbBusDiagnosticsCard(
    kinectState: KinectConnectionState,
    onRefreshUsb: () -> Unit
) {
    val devices: List<UsbDeviceSnapshot> = when (kinectState) {
        is KinectConnectionState.Disconnected -> kinectState.attachedDevices
        is KinectConnectionState.PermissionRequired -> kinectState.attachedDevices
        is KinectConnectionState.Ready -> kinectState.attachedDevices
        is KinectConnectionState.Error -> kinectState.attachedDevices
        else -> emptyList()
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "USB Host Bus Inspector",
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = onRefreshUsb,
                    modifier = Modifier.testTag("usb_inspector_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.action_refresh_usb),
                        tint = LaserCyan
                    )
                }
            }

            if (devices.isEmpty()) {
                Text(
                    text = "No USB peripherals detected on Android USB Host bus. Connect the Xbox One Kinect Adapter (Model 1775) via a USB 3.0 OTG cable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                devices.forEach { dev ->
                    Surface(
                        color = ObsidianSurfaceElevated,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = dev.productName,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (dev.isKinect1520) MintManifold else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "VID ${dev.vendorHex} · PID ${dev.productHex} · ${dev.endpointSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LaserCyan
                            )
                            Text(
                                text = if (dev.hasPermission) "USB Permission: Granted" else "USB Permission: Pending",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
