package com.example.domain.mesh

import com.example.data.usb.KinectUsbDriver
import com.example.domain.model.DepthFrame
import com.example.domain.model.Mesh3D
import com.example.domain.model.ScanProcessingConfig
import com.example.domain.model.ScanSource
import com.example.domain.model.Triangle
import com.example.domain.model.Vec3
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Converts Kinect v2 (Model 1520) 512x424 depth frames or imported heightfields
 * into clean, smoothed, watertight 3D-printable meshes oriented with Z-up on a flat build plate.
 */
object DepthMeshBuilder {

    private const val MAX_EDGE_JUMP_MM = 45f

    fun buildFromDepthFrame(
        frame: DepthFrame,
        config: ScanProcessingConfig,
        name: String,
        source: ScanSource = ScanSource.KINECT_1520_USB
    ): Mesh3D {
        val step = config.gridStep.coerceIn(1, 8)
        val cols = frame.width / step
        val rows = frame.height / step
        if (cols < 2 || rows < 2) {
            return Mesh3D(name, emptyList(), emptyList(), source)
        }

        // 1. Sample & median-denoise depth grid
        val filteredDepth = FloatArray(cols * rows)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val u = c * step
                val v = r * step
                filteredDepth[r * cols + c] = sampleFilteredDepth(
                    frame = frame,
                    u = u,
                    v = v,
                    minDepthMm = config.minDepthMm,
                    maxDepthMm = config.maxDepthMm
                )
            }
        }

        // 2. Project valid depth points into 3D space (Z-up for 3D printing: X=right, Y=height-relief, Z=upright)
        // We map camera X -> print X, camera depth -> print Z height relief, camera -Y -> print Y
        // so frontal scans lie cleanly or stand cleanly on the build plate.
        val rawPoints = arrayOfNulls<Vec3>(cols * rows)
        var minReliefZ = Float.POSITIVE_INFINITY
        var maxReliefZ = Float.NEGATIVE_INFINITY

        for (r in 0 until rows) {
            val v = (r * step).toFloat()
            for (c in 0 until cols) {
                val d = filteredDepth[r * cols + c]
                if (d <= 0f) continue
                val u = (c * step).toFloat()
                val camX = (u - KinectUsbDriver.KINECT_CX) * d / KinectUsbDriver.KINECT_FX
                val camY = -(v - KinectUsbDriver.KINECT_CY) * d / KinectUsbDriver.KINECT_FY
                // Relief depth: closer to Kinect = taller print height (+Z)
                val reliefZ = config.maxDepthMm - d
                val pt = Vec3(camX, camY, reliefZ)
                rawPoints[r * cols + c] = pt
                if (reliefZ < minReliefZ) minReliefZ = reliefZ
                if (reliefZ > maxReliefZ) maxReliefZ = reliefZ
            }
        }

        if (minReliefZ.isInfinite()) {
            return Mesh3D(name, emptyList(), emptyList(), source)
        }

        // 3. Build quad-triangulated surface avoiding silhouette depth tears
        val frontTriangles = ArrayList<Triangle>()
        val gridToVertex = IntArray(cols * rows) { -1 }
        val vertices = ArrayList<Vec3>()

        fun getOrAddVertex(idx: Int): Int {
            val existing = gridToVertex[idx]
            if (existing >= 0) return existing
            val p = rawPoints[idx]!!
            val shifted = Vec3(p.x, p.y, (p.z - minReliefZ) + config.baseThicknessMm)
            val newIndex = vertices.size
            vertices.add(shifted)
            gridToVertex[idx] = newIndex
            return newIndex
        }

        for (r in 0 until rows - 1) {
            for (c in 0 until cols - 1) {
                val i00 = r * cols + c
                val i10 = r * cols + (c + 1)
                val i01 = (r + 1) * cols + c
                val i11 = (r + 1) * cols + (c + 1)

                val p00 = rawPoints[i00] ?: continue
                val p10 = rawPoints[i10] ?: continue
                val p01 = rawPoints[i01] ?: continue
                val p11 = rawPoints[i11] ?: continue

                val maxDiff = max(
                    max(abs(p00.z - p10.z), abs(p00.z - p01.z)),
                    max(abs(p11.z - p10.z), abs(p11.z - p01.z))
                )
                if (maxDiff > MAX_EDGE_JUMP_MM) continue

                val v00 = getOrAddVertex(i00)
                val v10 = getOrAddVertex(i10)
                val v01 = getOrAddVertex(i01)
                val v11 = getOrAddVertex(i11)

                // Counter-clockwise upward-facing winding (+Z normal)
                frontTriangles.add(Triangle(v00, v01, v10))
                frontTriangles.add(Triangle(v10, v01, v11))
            }
        }

        if (frontTriangles.isEmpty()) {
            return Mesh3D(name, emptyList(), emptyList(), source)
        }

        var mesh = Mesh3D(name, vertices, frontTriangles, source)

        // 4. Optional smoothing passes before watertight extrusion
        if (config.smoothingPasses > 0) {
            mesh = smoothSurface(mesh, passes = config.smoothingPasses)
        }

        // 5. Watertight manifold base capping for 3D printing
        if (config.capBaseToWatertight) {
            mesh = solidifyWithFlatBase(mesh, config.baseThicknessMm)
        }

        // 6. Normalize onto print bed center (X=0, Y=0, minZ=0) and apply scale
        return normalizeAndScaleForPrint(mesh, config)
    }

    /**
     * Converts any open surface patch into a 100% watertight solid resting flat on Z = 0
     * by mirroring the surface onto Z = 0 with reversed winding and stitching every boundary
     * edge with oriented side-wall quads.
     */
    fun solidifyWithFlatBase(surface: Mesh3D, baseThicknessMm: Float): Mesh3D {
        if (surface.vertices.isEmpty() || surface.triangles.isEmpty()) return surface

        var minZ = Float.POSITIVE_INFINITY
        for (v in surface.vertices) {
            if (v.z < minZ) minZ = v.z
        }
        val lift = baseThicknessMm.coerceAtLeast(1.5f) - minZ

        val topCount = surface.vertices.size
        val combinedVertices = ArrayList<Vec3>(topCount * 2)
        // Top vertices lifted so lowest point sits at >= baseThicknessMm
        for (v in surface.vertices) {
            combinedVertices.add(Vec3(v.x, v.y, v.z + lift))
        }
        // Bottom mirrored vertices on flat Z = 0 build plate
        for (v in surface.vertices) {
            combinedVertices.add(Vec3(v.x, v.y, 0f))
        }

        val combinedTriangles = ArrayList<Triangle>(surface.triangles.size * 2 + 128)
        val directedEdgeCounts = HashMap<Long, Int>(surface.triangles.size * 3)

        // Top surface + mirrored bottom surface
        for (tri in surface.triangles) {
            combinedTriangles.add(tri)
            combinedTriangles.add(Triangle(tri.v0 + topCount, tri.v2 + topCount, tri.v1 + topCount))
            incEdge(directedEdgeCounts, tri.v0, tri.v1)
            incEdge(directedEdgeCounts, tri.v1, tri.v2)
            incEdge(directedEdgeCounts, tri.v2, tri.v0)
        }

        // Stitch boundary edges (edges whose reverse half-edge is absent on the top surface)
        for ((key, count) in directedEdgeCounts) {
            val u = (key ushr 32).toInt()
            val v = (key and 0xFFFFFFFFL).toInt()
            val twinCount = directedEdgeCounts[packEdge(v, u)] ?: 0
            if (count > twinCount) {
                val uBot = u + topCount
                val vBot = v + topCount
                // Outward-facing wall quad matching (u -> v) boundary orientation
                combinedTriangles.add(Triangle(u, uBot, vBot))
                combinedTriangles.add(Triangle(u, vBot, v))
            }
        }

        return surface.copy(
            vertices = combinedVertices,
            triangles = combinedTriangles
        )
    }

    fun smoothSurface(mesh: Mesh3D, passes: Int): Mesh3D {
        if (passes <= 0 || mesh.vertices.isEmpty() || mesh.triangles.isEmpty()) return mesh
        val neighbors = Array<MutableSet<Int>>(mesh.vertices.size) { HashSet() }
        for (tri in mesh.triangles) {
            neighbors[tri.v0].add(tri.v1)
            neighbors[tri.v0].add(tri.v2)
            neighbors[tri.v1].add(tri.v0)
            neighbors[tri.v1].add(tri.v2)
            neighbors[tri.v2].add(tri.v0)
            neighbors[tri.v2].add(tri.v1)
        }

        var current = mesh.vertices.toMutableList()
        val lambda = 0.45f
        repeat(passes.coerceIn(1, 6)) {
            val next = ArrayList<Vec3>(current.size)
            for (i in current.indices) {
                val nbrs = neighbors[i]
                if (nbrs.isEmpty()) {
                    next.add(current[i])
                    continue
                }
                var sx = 0f
                var sy = 0f
                var sz = 0f
                for (n in nbrs) {
                    val p = current[n]
                    sx += p.x
                    sy += p.y
                    sz += p.z
                }
                val inv = 1f / nbrs.size
                val avg = Vec3(sx * inv, sy * inv, sz * inv)
                val cur = current[i]
                next.add(
                    Vec3(
                        cur.x + (avg.x - cur.x) * lambda,
                        cur.y + (avg.y - cur.y) * lambda,
                        cur.z + (avg.z - cur.z) * lambda
                    )
                )
            }
            current = next
        }
        return mesh.copy(vertices = current)
    }

    fun normalizeAndScaleForPrint(mesh: Mesh3D, config: ScanProcessingConfig): Mesh3D {
        if (mesh.vertices.isEmpty()) return mesh
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        for (v in mesh.vertices) {
            minX = min(minX, v.x)
            maxX = max(maxX, v.x)
            minY = min(minY, v.y)
            maxY = max(maxY, v.y)
            minZ = min(minZ, v.z)
            maxZ = max(maxZ, v.z)
        }

        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val spanMax = max(max(maxX - minX, maxY - minY), maxZ - minZ).coerceAtLeast(1f)

        val scale = if (config.targetMaxDimensionMm != null && config.targetMaxDimensionMm > 5f) {
            (config.targetMaxDimensionMm / spanMax) * (config.scalePercent / 100f)
        } else {
            config.scalePercent / 100f
        }

        val scaled = mesh.vertices.map { v ->
            Vec3(
                x = (v.x - cx) * scale,
                y = (v.y - cy) * scale,
                z = (v.z - minZ) * scale
            )
        }
        return mesh.copy(vertices = scaled)
    }

    private fun sampleFilteredDepth(
        frame: DepthFrame,
        u: Int,
        v: Int,
        minDepthMm: Float,
        maxDepthMm: Float
    ): Float {
        val samples = FloatArray(9)
        var count = 0
        for (dv in -1..1) {
            val yy = v + dv
            if (yy < 0 || yy >= frame.height) continue
            for (du in -1..1) {
                val xx = u + du
                if (xx < 0 || xx >= frame.width) continue
                val d = frame.depthMm[yy * frame.width + xx]
                if (d in minDepthMm..maxDepthMm) {
                    samples[count++] = d
                }
            }
        }
        if (count < 3) return 0f
        samples.sort(0, count)
        return samples[count / 2]
    }

    private fun packEdge(u: Int, v: Int): Long =
        (u.toLong() shl 32) or (v.toLong() and 0xFFFFFFFFL)

    private fun incEdge(map: HashMap<Long, Int>, u: Int, v: Int) {
        val key = packEdge(u, v)
        map[key] = (map[key] ?: 0) + 1
    }
}
