package com.example.domain.mesh

import android.content.Context
import android.net.Uri
import com.example.domain.model.ExportFormat
import com.example.domain.model.Mesh3D
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

object MeshExporter {

    fun exportToBytes(mesh: Mesh3D, format: ExportFormat): ByteArray {
        return when (format) {
            ExportFormat.STL_BINARY -> buildBinaryStl(mesh)
            ExportFormat.STL_ASCII -> buildAsciiStl(mesh).toByteArray(Charsets.UTF_8)
            ExportFormat.OBJ -> buildObj(mesh).toByteArray(Charsets.UTF_8)
        }
    }

    suspend fun writeToUri(
        context: Context,
        uri: Uri,
        mesh: Mesh3D,
        format: ExportFormat
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = exportToBytes(mesh, format)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(bytes)
                stream.flush()
            } ?: error("Unable to open output stream for selected file location.")
            bytes.size
        }
    }

    suspend fun writeShareFile(
        context: Context,
        mesh: Mesh3D,
        format: ExportFormat
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
            val safeName = mesh.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "kinect_scan" }
            val outFile = File(exportDir, "$safeName.${format.extension}")
            val bytes = exportToBytes(mesh, format)
            outFile.writeBytes(bytes)
            outFile
        }
    }

    private fun buildBinaryStl(mesh: Mesh3D): ByteArray {
        val validTriangles = mesh.triangles.filter {
            it.v0 in mesh.vertices.indices &&
                it.v1 in mesh.vertices.indices &&
                it.v2 in mesh.vertices.indices
        }
        val totalSize = 84 + validTriangles.size * 50
        val buffer = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

        // 80-byte STL header
        val headerText = "KinectScan Model 1520 Watertight STL (mm)".toByteArray(Charsets.US_ASCII)
        val header = ByteArray(80)
        System.arraycopy(headerText, 0, header, 0, minOf(headerText.size, 80))
        buffer.put(header)

        // Triangle count (uint32)
        buffer.putInt(validTriangles.size)

        for (tri in validTriangles) {
            val a = mesh.vertices[tri.v0]
            val b = mesh.vertices[tri.v1]
            val c = mesh.vertices[tri.v2]
            val n = (b - a).cross(c - a).normalized()

            buffer.putFloat(n.x)
            buffer.putFloat(n.y)
            buffer.putFloat(n.z)

            buffer.putFloat(a.x)
            buffer.putFloat(a.y)
            buffer.putFloat(a.z)

            buffer.putFloat(b.x)
            buffer.putFloat(b.y)
            buffer.putFloat(b.z)

            buffer.putFloat(c.x)
            buffer.putFloat(c.y)
            buffer.putFloat(c.z)

            buffer.putShort(0) // attribute byte count
        }

        return buffer.array()
    }

    private fun buildAsciiStl(mesh: Mesh3D): String {
        val sb = StringBuilder(mesh.triangles.size * 180 + 64)
        val safeName = mesh.name.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "KinectScan" }
        sb.append("solid ").append(safeName).append('\n')

        for (tri in mesh.triangles) {
            if (tri.v0 !in mesh.vertices.indices ||
                tri.v1 !in mesh.vertices.indices ||
                tri.v2 !in mesh.vertices.indices
            ) continue
            val a = mesh.vertices[tri.v0]
            val b = mesh.vertices[tri.v1]
            val c = mesh.vertices[tri.v2]
            val n = (b - a).cross(c - a).normalized()

            sb.append(
                String.format(
                    Locale.US,
                    "  facet normal %.6f %.6f %.6f\n" +
                        "    outer loop\n" +
                        "      vertex %.4f %.4f %.4f\n" +
                        "      vertex %.4f %.4f %.4f\n" +
                        "      vertex %.4f %.4f %.4f\n" +
                        "    endloop\n" +
                        "  endfacet\n",
                    n.x, n.y, n.z,
                    a.x, a.y, a.z,
                    b.x, b.y, b.z,
                    c.x, c.y, c.z
                )
            )
        }
        sb.append("endsolid ").append(safeName).append('\n')
        return sb.toString()
    }

    private fun buildObj(mesh: Mesh3D): String {
        val out = ByteArrayOutputStream(mesh.vertices.size * 32 + mesh.triangles.size * 24)
        val writer = out.bufferedWriter(Charsets.UTF_8)
        writer.appendLine("# Exported by KinectScan (Xbox One Kinect Model 1520, units: mm)")
        writer.appendLine("o ${mesh.name.ifBlank { "KinectScan" }}")
        for (v in mesh.vertices) {
            writer.appendLine(String.format(Locale.US, "v %.4f %.4f %.4f", v.x, v.y, v.z))
        }
        for (tri in mesh.triangles) {
            if (tri.v0 in mesh.vertices.indices &&
                tri.v1 in mesh.vertices.indices &&
                tri.v2 in mesh.vertices.indices
            ) {
                writer.appendLine("f ${tri.v0 + 1} ${tri.v1 + 1} ${tri.v2 + 1}")
            }
        }
        writer.flush()
        return out.toString(Charsets.UTF_8.name())
    }
}
