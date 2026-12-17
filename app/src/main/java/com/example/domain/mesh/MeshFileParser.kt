package com.example.domain.mesh

import com.example.data.usb.KinectUsbDriver
import com.example.domain.model.DepthFrame
import com.example.domain.model.Mesh3D
import com.example.domain.model.ScanProcessingConfig
import com.example.domain.model.ScanSource
import com.example.domain.model.Triangle
import com.example.domain.model.Vec3
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Parses real external 3D scan & depth files (.stl, .obj, .ply, .xyz, .pgm)
 * imported via Android Storage Access Framework.
 */
object MeshFileParser {

    fun parse(
        bytes: ByteArray,
        fileName: String,
        config: ScanProcessingConfig
    ): Result<Mesh3D> = runCatching {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val baseName = fileName.substringBeforeLast('.').ifBlank { "Imported_Scan" }

        when (ext) {
            "stl" -> parseStl(bytes, baseName)
            "obj" -> parseObj(bytes, baseName)
            "ply" -> parsePly(bytes, baseName, config)
            "xyz", "pts" -> parsePointCloudText(bytes, baseName, config)
            "pgm" -> parsePgmDepth(bytes, baseName, config)
            else -> {
                // Attempt auto-detection
                val header = bytes.take(64).toByteArray().toString(Charsets.UTF_8)
                when {
                    header.startsWith("ply") -> parsePly(bytes, baseName, config)
                    header.startsWith("P5") || header.startsWith("P2") -> parsePgmDepth(bytes, baseName, config)
                    header.trimStart().startsWith("solid") -> parseStl(bytes, baseName)
                    else -> parseStl(bytes, baseName)
                }
            }
        }
    }

    private fun parseStl(bytes: ByteArray, name: String): Mesh3D {
        val textPreview = bytes.take(256).toByteArray().toString(Charsets.UTF_8).trimStart()
        val isAscii = textPreview.startsWith("solid") && textPreview.contains("facet")
        return if (isAscii) parseAsciiStl(bytes, name) else parseBinaryStl(bytes, name)
    }

    private fun parseBinaryStl(bytes: ByteArray, name: String): Mesh3D {
        require(bytes.size >= 84) { "File is too small to be a valid Binary STL." }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(80)
        val triCount = buffer.int
        require(triCount in 1..2_000_000 && bytes.size >= 84 + triCount * 50) {
            "Invalid Binary STL triangle count ($triCount)."
        }

        val vertexMap = HashMap<Long, Int>(triCount)
        val vertices = ArrayList<Vec3>(triCount)
        val triangles = ArrayList<Triangle>(triCount)

        fun internVertex(x: Float, y: Float, z: Float): Int {
            // Quantize to 0.01mm for clean topological vertex welding
            val qx = (x * 100f).roundToInt().toLong()
            val qy = (y * 100f).roundToInt().toLong()
            val qz = (z * 100f).roundToInt().toLong()
            val hash = (qx * 73856093L) xor (qy * 19349663L) xor (qz * 83492791L)
            val existing = vertexMap[hash]
            if (existing != null) {
                val p = vertices[existing]
                if (kotlin.math.abs(p.x - x) < 0.02f &&
                    kotlin.math.abs(p.y - y) < 0.02f &&
                    kotlin.math.abs(p.z - z) < 0.02f
                ) {
                    return existing
                }
            }
            val idx = vertices.size
            vertices.add(Vec3(x, y, z))
            vertexMap[hash] = idx
            return idx
        }

        for (i in 0 until triCount) {
            // Skip normal (12 bytes)
            buffer.float; buffer.float; buffer.float
            val v0 = internVertex(buffer.float, buffer.float, buffer.float)
            val v1 = internVertex(buffer.float, buffer.float, buffer.float)
            val v2 = internVertex(buffer.float, buffer.float, buffer.float)
            buffer.short // attribute byte count
            triangles.add(Triangle(v0, v1, v2))
        }

        return Mesh3D(name, vertices, triangles, ScanSource.IMPORTED_FILE)
    }

    private fun parseAsciiStl(bytes: ByteArray, name: String): Mesh3D {
        val text = bytes.toString(Charsets.UTF_8)
        val vertices = ArrayList<Vec3>()
        val triangles = ArrayList<Triangle>()
        val vertexMap = HashMap<String, Int>()
        val currentTri = ArrayList<Int>(3)

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("vertex ")) {
                val parts = line.split(Regex("\\s+"))
                if (parts.size >= 4) {
                    val x = parts[1].toFloatOrNull() ?: 0f
                    val y = parts[2].toFloatOrNull() ?: 0f
                    val z = parts[3].toFloatOrNull() ?: 0f
                    val key = "${(x * 100f).roundToInt()}_${(y * 100f).roundToInt()}_${(z * 100f).roundToInt()}"
                    val idx = vertexMap.getOrPut(key) {
                        val next = vertices.size
                        vertices.add(Vec3(x, y, z))
                        next
                    }
                    currentTri.add(idx)
                    if (currentTri.size == 3) {
                        triangles.add(Triangle(currentTri[0], currentTri[1], currentTri[2]))
                        currentTri.clear()
                    }
                }
            }
        }
        require(triangles.isNotEmpty()) { "ASCII STL contains no triangles." }
        return Mesh3D(name, vertices, triangles, ScanSource.IMPORTED_FILE)
    }

    private fun parseObj(bytes: ByteArray, name: String): Mesh3D {
        val vertices = ArrayList<Vec3>()
        val triangles = ArrayList<Triangle>()
        bytes.toString(Charsets.UTF_8).lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("v ") -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        vertices.add(
                            Vec3(
                                parts[1].toFloatOrNull() ?: 0f,
                                parts[2].toFloatOrNull() ?: 0f,
                                parts[3].toFloatOrNull() ?: 0f
                            )
                        )
                    }
                }
                line.startsWith("f ") -> {
                    val tokens = line.split(Regex("\\s+")).drop(1)
                    val indices = tokens.mapNotNull { tok ->
                        val rawIdx = tok.substringBefore('/').toIntOrNull() ?: return@mapNotNull null
                        if (rawIdx > 0) rawIdx - 1 else vertices.size + rawIdx
                    }
                    for (i in 1 until indices.size - 1) {
                        triangles.add(Triangle(indices[0], indices[i], indices[i + 1]))
                    }
                }
            }
        }
        require(vertices.isNotEmpty() && triangles.isNotEmpty()) { "OBJ file has no valid geometry." }
        return Mesh3D(name, vertices, triangles, ScanSource.IMPORTED_FILE)
    }

    private fun parsePly(bytes: ByteArray, name: String, config: ScanProcessingConfig): Mesh3D {
        val text = bytes.toString(Charsets.UTF_8)
        val lines = text.lines()
        var headerEndIndex = -1
        var vertexCount = 0
        var faceCount = 0
        var isAscii = false

        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.startsWith("format ascii")) isAscii = true
            if (line.startsWith("element vertex ")) {
                vertexCount = line.removePrefix("element vertex ").trim().toIntOrNull() ?: 0
            }
            if (line.startsWith("element face ")) {
                faceCount = line.removePrefix("element face ").trim().toIntOrNull() ?: 0
            }
            if (line == "end_header") {
                headerEndIndex = i
                break
            }
        }
        require(headerEndIndex >= 0 && isAscii && vertexCount > 0) {
            "Only ASCII PLY point clouds or meshes are supported."
        }

        val vertices = ArrayList<Vec3>(vertexCount)
        val triangles = ArrayList<Triangle>(faceCount)

        val dataStart = headerEndIndex + 1
        for (i in 0 until vertexCount) {
            val idx = dataStart + i
            if (idx >= lines.size) break
            val parts = lines[idx].trim().split(Regex("\\s+"))
            if (parts.size >= 3) {
                vertices.add(
                    Vec3(
                        parts[0].toFloatOrNull() ?: 0f,
                        parts[1].toFloatOrNull() ?: 0f,
                        parts[2].toFloatOrNull() ?: 0f
                    )
                )
            }
        }

        val faceStart = dataStart + vertexCount
        for (i in 0 until faceCount) {
            val idx = faceStart + i
            if (idx >= lines.size) break
            val parts = lines[idx].trim().split(Regex("\\s+"))
            val n = parts.firstOrNull()?.toIntOrNull() ?: 0
            if (n >= 3 && parts.size >= n + 1) {
                val indices = (1..n).mapNotNull { parts[it].toIntOrNull() }
                for (k in 1 until indices.size - 1) {
                    triangles.add(Triangle(indices[0], indices[k], indices[k + 1]))
                }
            }
        }

        return if (triangles.isNotEmpty()) {
            Mesh3D(name, vertices, triangles, ScanSource.IMPORTED_FILE)
        } else {
            pointCloudToHeightfieldMesh(vertices, name, config)
        }
    }

    private fun parsePointCloudText(
        bytes: ByteArray,
        name: String,
        config: ScanProcessingConfig
    ): Mesh3D {
        val points = ArrayList<Vec3>()
        bytes.toString(Charsets.UTF_8).lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            val parts = line.split(Regex("[,\\s]+"))
            if (parts.size >= 3) {
                val x = parts[0].toFloatOrNull() ?: return@forEach
                val y = parts[1].toFloatOrNull() ?: return@forEach
                val z = parts[2].toFloatOrNull() ?: return@forEach
                points.add(Vec3(x, y, z))
            }
        }
        require(points.size >= 16) { "Point cloud needs at least 16 valid XYZ points." }
        return pointCloudToHeightfieldMesh(points, name, config)
    }

    private fun parsePgmDepth(
        bytes: ByteArray,
        name: String,
        config: ScanProcessingConfig
    ): Mesh3D {
        val input: InputStream = ByteArrayInputStream(bytes)
        fun readToken(): String {
            val sb = StringBuilder()
            var ch = input.read()
            while (ch != -1) {
                val c = ch.toChar()
                if (c == '#') {
                    while (ch != -1 && ch != '\n'.code) ch = input.read()
                } else if (!c.isWhitespace()) {
                    sb.append(c)
                    break
                }
                ch = input.read()
            }
            ch = input.read()
            while (ch != -1) {
                val c = ch.toChar()
                if (c.isWhitespace()) break
                sb.append(c)
                ch = input.read()
            }
            return sb.toString()
        }

        val magic = readToken()
        val width = readToken().toIntOrNull() ?: KinectUsbDriver.KINECT_DEPTH_WIDTH
        val height = readToken().toIntOrNull() ?: KinectUsbDriver.KINECT_DEPTH_HEIGHT
        val maxVal = readToken().toIntOrNull() ?: 65535
        val pixelCount = width * height
        val depthMm = FloatArray(pixelCount)

        if (magic == "P5") {
            val twoBytes = maxVal > 255
            for (i in 0 until pixelCount) {
                val b0 = input.read()
                if (b0 == -1) break
                val value = if (twoBytes) {
                    val b1 = input.read().coerceAtLeast(0)
                    (b0 shl 8) or b1
                } else {
                    b0 * 16
                }
                depthMm[i] = value.toFloat()
            }
        } else {
            for (i in 0 until pixelCount) {
                val tok = readToken()
                if (tok.isEmpty()) break
                depthMm[i] = tok.toFloatOrNull() ?: 0f
            }
        }

        return DepthMeshBuilder.buildFromDepthFrame(
            frame = DepthFrame(width = width, height = height, depthMm = depthMm),
            config = config,
            name = name,
            source = ScanSource.IMPORTED_FILE
        )
    }

    private fun pointCloudToHeightfieldMesh(
        points: List<Vec3>,
        name: String,
        config: ScanProcessingConfig
    ): Mesh3D {
        // Resample point cloud onto a regular 96x96 XY heightfield grid to create a printable solid
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (p in points) {
            if (p.x < minX) minX = p.x
            if (p.x > maxX) maxX = p.x
            if (p.y < minY) minY = p.y
            if (p.y > maxY) maxY = p.y
            if (p.z < minZ) minZ = p.z
            if (p.z > maxZ) maxZ = p.z
        }

        // Auto-convert meters -> millimeters if bounding span < 10
        val unitScale = if (maxOf(maxX - minX, maxY - minY, maxZ - minZ) < 10f) 1000f else 1f
        val gridRes = 72
        val sumZ = FloatArray(gridRes * gridRes)
        val countZ = IntArray(gridRes * gridRes)

        val spanX = ((maxX - minX) * unitScale).coerceAtLeast(1f)
        val spanY = ((maxY - minY) * unitScale).coerceAtLeast(1f)

        for (p in points) {
            val gx = (((p.x - minX) * unitScale / spanX) * (gridRes - 1)).roundToInt()
                .coerceIn(0, gridRes - 1)
            val gy = (((p.y - minY) * unitScale / spanY) * (gridRes - 1)).roundToInt()
                .coerceIn(0, gridRes - 1)
            val idx = gy * gridRes + gx
            sumZ[idx] += (p.z - minZ) * unitScale
            countZ[idx]++
        }

        val vertices = ArrayList<Vec3>()
        val gridIdx = IntArray(gridRes * gridRes) { -1 }
        val dx = spanX / (gridRes - 1)
        val dy = spanY / (gridRes - 1)

        for (y in 0 until gridRes) {
            for (x in 0 until gridRes) {
                val idx = y * gridRes + x
                if (countZ[idx] > 0) {
                    gridIdx[idx] = vertices.size
                    vertices.add(
                        Vec3(
                            x * dx,
                            y * dy,
                            (sumZ[idx] / countZ[idx]) + config.baseThicknessMm
                        )
                    )
                }
            }
        }

        val triangles = ArrayList<Triangle>()
        for (y in 0 until gridRes - 1) {
            for (x in 0 until gridRes - 1) {
                val v00 = gridIdx[y * gridRes + x]
                val v10 = gridIdx[y * gridRes + (x + 1)]
                val v01 = gridIdx[(y + 1) * gridRes + x]
                val v11 = gridIdx[(y + 1) * gridRes + (x + 1)]
                if (v00 >= 0 && v10 >= 0 && v01 >= 0 && v11 >= 0) {
                    triangles.add(Triangle(v00, v10, v11))
                    triangles.add(Triangle(v00, v11, v01))
                }
            }
        }

        val surface = Mesh3D(name, vertices, triangles, ScanSource.IMPORTED_FILE)
        val solidified = if (config.capBaseToWatertight && triangles.isNotEmpty()) {
            DepthMeshBuilder.solidifyWithFlatBase(surface, config.baseThicknessMm)
        } else {
            surface
        }
        return DepthMeshBuilder.normalizeAndScaleForPrint(solidified, config)
    }
}
