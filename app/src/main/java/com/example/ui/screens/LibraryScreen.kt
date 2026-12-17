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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.db.ScanEntity
import com.example.ui.theme.AmberOverhang
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.MintManifold
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    scans: List<ScanEntity>,
    onOpenScan: (ScanEntity) -> Unit,
    onDeleteScan: (ScanEntity) -> Unit,
    onGoToScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (scans.isEmpty()) {
        Column(
            modifier = modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.ViewInAr,
                contentDescription = null,
                tint = LaserCyan.copy(alpha = 0.75f),
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.size(12.dp))
            Text(
                text = "Your 3D Scan Library is Empty",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.size(6.dp))
            Text(
                text = "Capture a depth scan with your Xbox One Kinect Model 1520, import a scan file, or save a calibration model from the 3D Studio.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.size(18.dp))
            Button(
                onClick = onGoToScanner,
                modifier = Modifier.testTag("empty_library_scan_button")
            ) {
                Text("Open Scanner")
            }
        }
        return
    }

    val dateFormatter = SimpleDateFormat("MMM d, HH:mm", Locale.US)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(scans, key = { it.id }) { scan ->
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = scan.name,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${scan.sourceLabel} · ${dateFormatter.format(Date(scan.createdAtMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteScan(scan) },
                            modifier = Modifier.testTag("delete_scan_${scan.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete ${scan.name}",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = ObsidianSurfaceElevated,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%.0f×%.0f×%.0f mm · %d tris",
                                    scan.widthMm,
                                    scan.depthMm,
                                    scan.heightMm,
                                    scan.triangleCount
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = LaserCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }

                        val statusColor = if (scan.isWatertight) MintManifold else AmberOverhang
                        Surface(
                            color = statusColor.copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (scan.isWatertight) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.WarningAmber
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (scan.isWatertight) "Watertight" else "Needs Cap",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { onOpenScan(scan) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_scan_${scan.id}")
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Open in 3D Studio")
                    }
                }
            }
        }
    }
}
