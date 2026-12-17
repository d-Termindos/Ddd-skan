package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.ExportFormat
import com.example.domain.model.Mesh3D
import com.example.domain.model.MeshDiagnostics
import com.example.domain.model.ScanProcessingConfig
import com.example.domain.model.ViewportRenderMode
import com.example.ui.components.MeshViewport3D
import com.example.ui.theme.AmberOverhang
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.MintManifold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StudioScreen(
    activeMesh: Mesh3D?,
    diagnostics: MeshDiagnostics,
    config: ScanProcessingConfig,
    renderMode: ViewportRenderMode,
    isBusy: Boolean,
    onRenderModeChange: (ViewportRenderMode) -> Unit,
    onUpdateConfig: ((ScanProcessingConfig) -> ScanProcessingConfig) -> Unit,
    onApplyPrintPrep: () -> Unit,
    onMakeWatertight: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onExportFormat: (ExportFormat) -> Unit,
    onShareStl: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 820.dp

        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MeshViewport3D(
                    mesh = activeMesh,
                    diagnostics = diagnostics,
                    renderMode = renderMode,
                    onRenderModeChange = onRenderModeChange,
                    modifier = Modifier.weight(1.25f).fillMaxHeight()
                )
                StudioInspectorColumn(
                    activeMesh = activeMesh,
                    diagnostics = diagnostics,
                    config = config,
                    isBusy = isBusy,
                    onUpdateConfig = onUpdateConfig,
                    onApplyPrintPrep = onApplyPrintPrep,
                    onMakeWatertight = onMakeWatertight,
                    onSaveToLibrary = onSaveToLibrary,
                    onExportFormat = onExportFormat,
                    onShareStl = onShareStl,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                item {
                    MeshViewport3D(
                        mesh = activeMesh,
                        diagnostics = diagnostics,
                        renderMode = renderMode,
                        onRenderModeChange = onRenderModeChange,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .height(310.dp)
                    )
                }
                item {
                    StudioInspectorCards(
                        activeMesh = activeMesh,
                        diagnostics = diagnostics,
                        config = config,
                        isBusy = isBusy,
                        onUpdateConfig = onUpdateConfig,
                        onApplyPrintPrep = onApplyPrintPrep,
                        onMakeWatertight = onMakeWatertight,
                        onSaveToLibrary = onSaveToLibrary,
                        onExportFormat = onExportFormat,
                        onShareStl = onShareStl,
                        modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioInspectorColumn(
    activeMesh: Mesh3D?,
    diagnostics: MeshDiagnostics,
    config: ScanProcessingConfig,
    isBusy: Boolean,
    onUpdateConfig: ((ScanProcessingConfig) -> ScanProcessingConfig) -> Unit,
    onApplyPrintPrep: () -> Unit,
    onMakeWatertight: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onExportFormat: (ExportFormat) -> Unit,
    onShareStl: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            StudioInspectorCards(
                activeMesh = activeMesh,
                diagnostics = diagnostics,
                config = config,
                isBusy = isBusy,
                onUpdateConfig = onUpdateConfig,
                onApplyPrintPrep = onApplyPrintPrep,
                onMakeWatertight = onMakeWatertight,
                onSaveToLibrary = onSaveToLibrary,
                onExportFormat = onExportFormat,
                onShareStl = onShareStl
            )
        }
    }
}

@Composable
private fun StudioInspectorCards(
    activeMesh: Mesh3D?,
    diagnostics: MeshDiagnostics,
    config: ScanProcessingConfig,
    isBusy: Boolean,
    onUpdateConfig: ((ScanProcessingConfig) -> ScanProcessingConfig) -> Unit,
    onApplyPrintPrep: () -> Unit,
    onMakeWatertight: () -> Unit,
    onSaveToLibrary: () -> Unit,
    onExportFormat: (ExportFormat) -> Unit,
    onShareStl: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasMesh = activeMesh != null && diagnostics.triangleCount > 0

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Slicer Printability & Manifold Card
        Card(
            colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeMesh?.name ?: "No Active Mesh",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = activeMesh?.source?.label ?: "Capture or import a scan to begin",
                            style = MaterialTheme.typography.labelSmall,
                            color = LaserCyan
                        )
                    }

                    if (hasMesh) {
                        val badgeColor = if (diagnostics.isWatertight) MintManifold else AmberOverhang
                        Surface(
                            color = badgeColor.copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.border(1.dp, badgeColor.copy(alpha = 0.5f), MaterialTheme.shapes.small)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (diagnostics.isWatertight) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.WarningAmber
                                    },
                                    contentDescription = null,
                                    tint = badgeColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (diagnostics.isWatertight) {
                                        "Watertight"
                                    } else {
                                        "${diagnostics.openEdgeCount} Open Edges"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor
                                )
                            }
                        }
                    }
                }

                if (hasMesh) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Size (mm)",
                            value = String.format(
                                Locale.US,
                                "%.0f×%.0f×%.0f",
                                diagnostics.widthMm,
                                diagnostics.depthMm,
                                diagnostics.heightMm
                            ),
                            modifier = Modifier.weight(1.3f)
                        )
                        MetricTile(
                            label = "Volume / PLA",
                            value = String.format(
                                Locale.US,
                                "%.1f cm³ · %.0fg",
                                diagnostics.volumeCm3,
                                diagnostics.estimatedPlaGrams
                            ),
                            modifier = Modifier.weight(1.1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricTile(
                            label = "Triangles",
                            value = "${diagnostics.triangleCount}",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "220mm Bed",
                            value = if (diagnostics.fitsStandardBed220) "Fits Plate" else "Scale Down",
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = "Overhang >45°",
                            value = String.format(Locale.US, "%.0f%%", diagnostics.overhangFacePercent),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (!diagnostics.isWatertight) {
                        Button(
                            onClick = onMakeWatertight,
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberOverhang,
                                contentColor = ObsidianBg
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("repair_watertight_button")
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Cap Open Base into Watertight Solid")
                        }
                    }
                }
            }
        }

        // 2. Print Prep Parameters Card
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = LaserCyan)
                    Text("3D-Print Mesh Preparation", style = MaterialTheme.typography.titleMedium)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Solidify Flat Print Base", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Adds ${config.baseThicknessMm.roundToInt()} mm base & closes back shell",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.capBaseToWatertight,
                        onCheckedChange = { checked ->
                            onUpdateConfig { it.copy(capBaseToWatertight = checked) }
                        },
                        modifier = Modifier.testTag("watertight_switch")
                    )
                }

                val targetMax = config.targetMaxDimensionMm ?: 140f
                Text(
                    text = "Target Max Dimension: ${targetMax.roundToInt()} mm",
                    style = MaterialTheme.typography.labelMedium,
                    color = LaserCyan
                )
                Slider(
                    value = targetMax,
                    onValueChange = { v ->
                        onUpdateConfig { it.copy(targetMaxDimensionMm = v, scalePercent = 100f) }
                    },
                    valueRange = 20f..210f
                )

                Text(
                    text = "Laplacian Denoise Smoothing",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2, 4).forEach { passes ->
                        FilterChip(
                            selected = config.smoothingPasses == passes,
                            onClick = { onUpdateConfig { it.copy(smoothingPasses = passes) } },
                            label = { Text("${passes}x", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("smooth_passes_$passes")
                        )
                    }
                }

                OutlinedButton(
                    onClick = onApplyPrintPrep,
                    enabled = hasMesh && !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("apply_print_prep_button")
                ) {
                    Text("Rebuild Mesh with Print Settings")
                }
            }
        }

        // 3. Export & Slicer Actions Card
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
                Text("Export for 3D Printing", style = MaterialTheme.typography.titleMedium)

                Button(
                    onClick = { onExportFormat(ExportFormat.STL_BINARY) },
                    enabled = hasMesh && !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("export_binary_stl_button")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Save Binary STL (.stl)")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onShareStl,
                        enabled = hasMesh && !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("share_stl_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Share STL")
                    }

                    OutlinedButton(
                        onClick = { onExportFormat(ExportFormat.OBJ) },
                        enabled = hasMesh && !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_obj_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Save OBJ")
                    }
                }

                OutlinedButton(
                    onClick = onSaveToLibrary,
                    enabled = hasMesh && !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_to_library_button")
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Save Mesh to Local Library")
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurfaceElevated,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
