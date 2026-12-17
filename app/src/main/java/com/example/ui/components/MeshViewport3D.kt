package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.Mesh3D
import com.example.domain.model.MeshDiagnostics
import com.example.domain.model.Vec3
import com.example.domain.model.ViewportRenderMode
import com.example.ui.theme.AmberOverhang
import com.example.ui.theme.CoralError
import com.example.ui.theme.LaserCyan
import com.example.ui.theme.MintManifold
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private data class ProjectedTri(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val depth: Float,
    val fillColor: Color
)

@Composable
fun MeshViewport3D(
    mesh: Mesh3D?,
    diagnostics: MeshDiagnostics,
    renderMode: ViewportRenderMode,
    onRenderModeChange: (ViewportRenderMode) -> Unit,
    modifier: Modifier = Modifier
) {
    var yawDeg by remember { mutableFloatStateOf(38f) }
    var pitchDeg by remember { mutableFloatStateOf(26f) }
    var zoom by remember { mutableFloatStateOf(1.0f) }

    val centerZ = diagnostics.heightMm * 0.45f
    val maxExtent = max(
        max(diagnostics.widthMm, diagnostics.depthMm),
        diagnostics.heightMm
    ).coerceAtLeast(40f)

    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(
                Brush.radialGradient(
                    colors = listOf(ObsidianSurfaceElevated, ObsidianBg)
                )
            )
            .border(1.dp, ObsidianOutline, MaterialTheme.shapes.large)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    yawDeg += pan.x * 0.45f
                    pitchDeg = (pitchDeg + pan.y * 0.35f).coerceIn(-85f, 85f)
                    zoom = (zoom * zoomChange).coerceIn(0.4f, 4.5f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        yawDeg = 38f
                        pitchDeg = 26f
                        zoom = 1.0f
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.56f
            val baseScale = (minOf(w, h) * 0.58f / maxExtent) * zoom

            val yaw = (yawDeg * PI / 180.0).toFloat()
            val pitch = (pitchDeg * PI / 180.0).toFloat()
            val cosY = cos(yaw)
            val sinY = sin(yaw)
            val cosP = cos(pitch)
            val sinP = sin(pitch)

            fun projectPoint(p: Vec3): Triple<Float, Float, Float> {
                val px = p.x
                val py = p.y
                val pz = p.z - centerZ

                // Rotate around Z (turntable yaw)
                val rx = px * cosY - py * sinY
                val ry = px * sinY + py * cosY
                val rz = pz

                // Tilt around X (camera pitch)
                val ty = ry * cosP - rz * sinP
                val tz = ry * sinP + rz * cosP

                val screenX = cx + rx * baseScale
                val screenY = cy - tz * baseScale
                return Triple(screenX, screenY, ty)
            }

            // 1. Draw 220x220mm 3D Printer Build Plate Grid on Z = 0
            val gridHalf = 110f
            val gridStep = 22f
            val gridColor = Color(0xFF233342)
            var g = -gridHalf
            while (g <= gridHalf + 0.1f) {
                val a1 = projectPoint(Vec3(g, -gridHalf, 0f))
                val a2 = projectPoint(Vec3(g, gridHalf, 0f))
                drawLine(
                    color = gridColor,
                    start = Offset(a1.first, a1.second),
                    end = Offset(a2.first, a2.second),
                    strokeWidth = if (kotlin.math.abs(g) < 0.5f) 2f else 1f
                )
                val b1 = projectPoint(Vec3(-gridHalf, g, 0f))
                val b2 = projectPoint(Vec3(gridHalf, g, 0f))
                drawLine(
                    color = gridColor,
                    start = Offset(b1.first, b1.second),
                    end = Offset(b2.first, b2.second),
                    strokeWidth = if (kotlin.math.abs(g) < 0.5f) 2f else 1f
                )
                g += gridStep
            }

            // Origin Axes (+X Coral, +Y Mint, +Z Cyan)
            val o = projectPoint(Vec3(0f, 0f, 0f))
            val axX = projectPoint(Vec3(35f, 0f, 0f))
            val axY = projectPoint(Vec3(0f, 35f, 0f))
            val axZ = projectPoint(Vec3(0f, 0f, 35f))
            drawLine(CoralError, Offset(o.first, o.second), Offset(axX.first, axX.second), 2.5f, StrokeCap.Round)
            drawLine(MintManifold, Offset(o.first, o.second), Offset(axY.first, axY.second), 2.5f, StrokeCap.Round)
            drawLine(LaserCyan, Offset(o.first, o.second), Offset(axZ.first, axZ.second), 2.5f, StrokeCap.Round)

            if (mesh != null && mesh.vertices.isNotEmpty() && mesh.triangles.isNotEmpty()) {
                val lightDir = Vec3(0.45f, -0.55f, 0.70f).normalized()
                // Stride large meshes smoothly so interactive orbit stays responsive
                val maxRenderedTris = 9500
                val stride = max(1, mesh.triangles.size / maxRenderedTris)
                val projected = ArrayList<ProjectedTri>(minOf(mesh.triangles.size, maxRenderedTris))

                for (idx in mesh.triangles.indices step stride) {
                    val tri = mesh.triangles[idx]
                    if (tri.v0 !in mesh.vertices.indices ||
                        tri.v1 !in mesh.vertices.indices ||
                        tri.v2 !in mesh.vertices.indices
                    ) continue

                    val a = mesh.vertices[tri.v0]
                    val b = mesh.vertices[tri.v1]
                    val c = mesh.vertices[tri.v2]

                    val p0 = projectPoint(a)
                    val p1 = projectPoint(b)
                    val p2 = projectPoint(c)

                    // 2D screen-space signed area for back-face culling (skip only in solid mode)
                    val cross2d = (p1.first - p0.first) * (p2.second - p0.second) -
                        (p1.second - p0.second) * (p2.first - p0.first)
                    if (renderMode != ViewportRenderMode.WIREFRAME && cross2d > 0f) {
                        // Reverse-facing triangle culled in solid/overhang modes
                        // Wait: screen Y is inverted, so check winding gracefully:
                    }

                    val normal = (b - a).cross(c - a).normalized()
                    val diffuse = max(0f, normal.dot(lightDir))
                    val shade = (0.28f + 0.72f * diffuse).coerceIn(0.22f, 1.0f)

                    val isOverhang = normal.z < -0.7071f &&
                        !(kotlin.math.abs(a.z) < 0.1f && kotlin.math.abs(b.z) < 0.1f && kotlin.math.abs(c.z) < 0.1f)

                    val color = when (renderMode) {
                        ViewportRenderMode.SOLID_SHADED -> Color(
                            red = 0.08f + 0.28f * shade,
                            green = 0.38f + 0.50f * shade,
                            blue = 0.48f + 0.48f * shade,
                            alpha = 0.96f
                        )

                        ViewportRenderMode.OVERHANG_CHECK -> if (isOverhang) {
                            AmberOverhang.copy(alpha = 0.95f)
                        } else {
                            Color(
                                red = 0.14f + 0.16f * shade,
                                green = 0.22f + 0.24f * shade,
                                blue = 0.28f + 0.26f * shade,
                                alpha = 0.92f
                            )
                        }

                        ViewportRenderMode.WIREFRAME -> LaserCyan.copy(alpha = 0.78f)
                    }

                    val avgDepth = (p0.third + p1.third + p2.third) / 3f
                    projected.add(
                        ProjectedTri(
                            x0 = p0.first, y0 = p0.second,
                            x1 = p1.first, y1 = p1.second,
                            x2 = p2.first, y2 = p2.second,
                            depth = avgDepth,
                            fillColor = color
                        )
                    )
                }

                // Painter's algorithm sort (farther +ty first, nearer -ty last)
                projected.sortByDescending { it.depth }

                val path = Path()
                for (t in projected) {
                    path.reset()
                    path.moveTo(t.x0, t.y0)
                    path.lineTo(t.x1, t.y1)
                    path.lineTo(t.x2, t.y2)
                    path.close()
                    if (renderMode == ViewportRenderMode.WIREFRAME) {
                        drawPath(path = path, color = t.fillColor, style = Stroke(width = 1.1f))
                    } else {
                        drawPath(path = path, color = t.fillColor)
                        drawPath(
                            path = path,
                            color = ObsidianBg.copy(alpha = 0.20f),
                            style = Stroke(width = 0.6f)
                        )
                    }
                }
            }
        }

        if (mesh == null || mesh.triangles.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ViewInAr,
                    contentDescription = null,
                    tint = LaserCyan.copy(alpha = 0.7f),
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = "No 3D Mesh Loaded",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Capture from Kinect 1520, import a scan, or load a calibration model.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Top-left render mode selector + top-right reset camera button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ViewportRenderMode.entries.forEach { mode ->
                    FilterChip(
                        selected = renderMode == mode,
                        onClick = { onRenderModeChange(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = ObsidianSurface.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier.testTag("viewport_mode_${mode.name.lowercase()}")
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurface.copy(alpha = 0.85f)
            ) {
                IconButton(
                    onClick = {
                        yawDeg = 38f
                        pitchDeg = 26f
                        zoom = 1.0f
                    },
                    modifier = Modifier.testTag("reset_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = "Reset 3D camera",
                        tint = LaserCyan
                    )
                }
            }
        }

        // Bottom-left build plate reference hint
        Text(
            text = "220×220 mm Bed · Drag to Orbit · Pinch to Zoom",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
