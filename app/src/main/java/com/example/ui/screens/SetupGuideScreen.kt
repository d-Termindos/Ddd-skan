package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.usb.KinectConnectionState
import com.example.ui.theme.AmberOverhang
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.MintManifold
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated

@Composable
fun SetupGuideScreen(
    kinectState: KinectConnectionState,
    onRefreshUsb: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Xbox One Kinect Model 1520 Hardware Guide",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Model 1520 is the original Xbox One Kinect v2 sensor bar. Unlike standard USB webcams, its proprietary 12-pin connector carries both USB 3.0 SuperSpeed data and a 12V rail for the infrared Time-of-Flight (ToF) laser projectors.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            color = ObsidianSurfaceElevated,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "USB IDs: VID 0x045E (Microsoft) · PID 0x02C4 / 0x02D8 / 0x02D9\nDepth Sensor: 512×424 px ToF @ 30 Hz (0.5m – 4.5m)",
                                style = MaterialTheme.typography.labelSmall,
                                color = LaserCyan,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                GuideStepCard(
                    stepNumber = "01",
                    title = "12V Power + Proprietary Adapter",
                    body = "Plug the Kinect Model 1520 proprietary cable into the official Microsoft Xbox One Kinect Adapter (Model 1775) or a 12V 2.67A power-injector harness. Confirm the adapter power brick LED is lit white.",
                    icon = Icons.Rounded.ElectricalServices,
                    accentColor = AmberOverhang
                )

                GuideStepCard(
                    stepNumber = "02",
                    title = "USB 3.0 SuperSpeed OTG Cable",
                    body = "Connect the adapter's USB 3.0 Type-B port to your Android device using a true USB 3.0 (9-pin SuperSpeed) Type-B to USB-C OTG cable. Standard USB 2.0 OTG cables lack the TX/RX SuperSpeed differential pairs required by Model 1520.",
                    icon = Icons.Rounded.Cable,
                    accentColor = LaserCyan
                )

                GuideStepCard(
                    stepNumber = "03",
                    title = "Capture Range & Turntable Lighting",
                    body = "Position the subject 600–1300 mm in front of the Kinect bar on a matte surface. Avoid direct sunlight or glossy black objects that scatter 850nm infrared light. Use 1px or 2px resolution for figurines and busts.",
                    icon = Icons.Rounded.Layers,
                    accentColor = MintManifold
                )

                GuideStepCard(
                    stepNumber = "04",
                    title = "Watertight STL -> Slicer -> 3D Print",
                    body = "In 3D Studio, enable 'Solidify Flat Print Base' so every open boundary edge is capped onto a flat Z=0 build plate. Export Binary STL and open it directly in PrusaSlicer, Bambu Studio, OrcaSlicer, or UltiMaker Cura.",
                    icon = Icons.Rounded.Print,
                    accentColor = MintManifold
                )

                // Live Check Card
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
                        val connected = kinectState is KinectConnectionState.Ready ||
                            kinectState is KinectConnectionState.PermissionRequired
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (connected) Icons.Rounded.CheckCircle else Icons.Rounded.Usb,
                                contentDescription = null,
                                tint = if (connected) MintManifold else LaserCyan
                            )
                            Text(
                                text = when (kinectState) {
                                    is KinectConnectionState.Ready -> "Kinect 1520 Ready on USB"
                                    is KinectConnectionState.PermissionRequired -> "Kinect 1520 Found — Permission Needed"
                                    is KinectConnectionState.HostUnsupported -> "Device Lacks USB Host OTG"
                                    else -> "Waiting for USB Connection"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Button(
                            onClick = onRefreshUsb,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("setup_refresh_usb_button")
                        ) {
                            Icon(Icons.Rounded.Usb, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Re-scan USB OTG Bus")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStepCard(
    stepNumber: String,
    title: String,
    body: String,
    icon: ImageVector,
    accentColor: androidx.compose.ui.graphics.Color
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.14f),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.padding(10.dp).size(24.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "STEP $stepNumber",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
