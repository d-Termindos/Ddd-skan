package com.example.domain.mesh

import com.example.domain.model.Mesh3D
import com.example.domain.model.MeshDiagnostics
import kotlin.math.abs

object MeshDiagnosticsAnalyzer {

    private const val STANDARD_BED_XY_MM = 220f
    private const val STANDARD_BED_Z_MM = 250f
    private const val PLA_DENSITY_G_PER_CM3 = 1.24f
    private const val DEFAULT_INFILL_FACTOR = 0.25f

    fun analyze(mesh: Mesh3D): MeshDiagnostics {
        if (mesh.vertices.isEmpty() || mesh.triangles.isEmpty()) {
            return MeshDiagnostics.Empty
        }

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        for (v in mesh.vertices) {
            if (v.x < minX) minX = v.x
            if (v.x > maxX) maxX = v.x
            if (v.y < minY) minY = v.y
            if (v.y > maxY) maxY = v.y
            if (v.z < minZ) minZ = v.z
            if (v.z > maxZ) maxZ = v.z
        }

        val widthMm = (maxX - minX).coerceAtLeast(0f)
        val depthMm = (maxY - minY).coerceAtLeast(0f)
        val heightMm = (maxZ - minZ).coerceAtLeast(0f)

        // Directed half-edge map to verify closed watertight manifold
        val directedEdges = HashMap<Long, Int>(mesh.triangles.size * 3)
        var signedVolume6Mm3 = 0.0
        var overhangFaces = 0
        var validFaces = 0

        for (tri in mesh.triangles) {
            if (tri.v0 !in mesh.vertices.indices ||
                tri.v1 !in mesh.vertices.indices ||
                tri.v2 !in mesh.vertices.indices
            ) continue

            validFaces++
            val a = mesh.vertices[tri.v0]
            val b = mesh.vertices[tri.v1]
            val c = mesh.vertices[tri.v2]

            // Signed tetrahedron volume * 6
            signedVolume6Mm3 += (
                a.x.toDouble() * (b.y.toDouble() * c.z.toDouble() - b.z.toDouble() * c.y.toDouble()) +
                    a.y.toDouble() * (b.z.toDouble() * c.x.toDouble() - b.x.toDouble() * c.z.toDouble()) +
                    a.z.toDouble() * (b.x.toDouble() * c.y.toDouble() - b.y.toDouble() * c.x.toDouble())
                )

            val normal = (b - a).cross(c - a).normalized()
            // Faces pointing steeply downward (Z < -0.707, excluding flat bottom on Z=minZ)
            val isOnBottomPlate = abs(a.z - minZ) < 0.05f &&
                abs(b.z - minZ) < 0.05f &&
                abs(c.z - minZ) < 0.05f
            if (!isOnBottomPlate && normal.z < -0.7071f) {
                overhangFaces++
            }

            addDirectedEdge(directedEdges, tri.v0, tri.v1)
            addDirectedEdge(directedEdges, tri.v1, tri.v2)
            addDirectedEdge(directedEdges, tri.v2, tri.v0)
        }

        var openEdgeCount = 0
        for ((edgeKey, count) in directedEdges) {
            val u = (edgeKey ushr 32).toInt()
            val v = (edgeKey and 0xFFFFFFFFL).toInt()
            val twinKey = packEdge(v, u)
            val twinCount = directedEdges[twinKey] ?: 0
            if (count != twinCount) {
                openEdgeCount += abs(count - twinCount)
            }
        }

        val volumeCm3 = (abs(signedVolume6Mm3) / 6.0 / 1000.0).toFloat()
        val plaGrams = volumeCm3 * PLA_DENSITY_G_PER_CM3 * DEFAULT_INFILL_FACTOR
        val overhangPercent = if (validFaces > 0) (overhangFaces * 100f) / validFaces else 0f

        return MeshDiagnostics(
            vertexCount = mesh.vertices.size,
            triangleCount = validFaces,
            widthMm = widthMm,
            depthMm = depthMm,
            heightMm = heightMm,
            volumeCm3 = volumeCm3,
            estimatedPlaGrams = plaGrams,
            openEdgeCount = openEdgeCount,
            isWatertight = openEdgeCount == 0 && validFaces >= 4,
            overhangFacePercent = overhangPercent,
            fitsStandardBed220 = widthMm <= STANDARD_BED_XY_MM &&
                depthMm <= STANDARD_BED_XY_MM &&
                heightMm <= STANDARD_BED_Z_MM
        )
    }

    private fun packEdge(u: Int, v: Int): Long =
        (u.toLong() shl 32) or (v.toLong() and 0xFFFFFFFFL)

    private fun addDirectedEdge(map: HashMap<Long, Int>, u: Int, v: Int) {
        val key = packEdge(u, v)
        map[key] = (map[key] ?: 0) + 1
    }
}
