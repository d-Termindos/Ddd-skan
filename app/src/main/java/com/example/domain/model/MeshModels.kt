package com.example.domain.model

import kotlin.math.sqrt

data class Vec3(
    val x: Float,
    val y: Float,
    val z: Float
) {
    operator fun plus(other: Vec3): Vec3 = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3): Vec3 = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float): Vec3 = Vec3(x * scalar, y * scalar, z * scalar)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    fun length(): Float = sqrt(x * x + y * y + z * z)

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 0f, 1f)
    }
}

data class Triangle(
    val v0: Int,
    val v1: Int,
    val v2: Int
)

enum class ScanSource(val label: String) {
    KINECT_1520_USB("Kinect 1520 USB"),
    IMPORTED_FILE("Imported Scan"),
    CALIBRATION_CAD("Print Utility CAD")
}

data class Mesh3D(
    val name: String,
    val vertices: List<Vec3>,
    val triangles: List<Triangle>,
    val source: ScanSource
)

data class DepthFrame(
    val width: Int = 512,
    val height: Int = 424,
    val depthMm: FloatArray,
    val timestampMs: Long = System.currentTimeMillis()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DepthFrame) return false
        return width == other.width &&
            height == other.height &&
            timestampMs == other.timestampMs &&
            depthMm.contentEquals(other.depthMm)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + depthMm.contentHashCode()
        result = 31 * result + timestampMs.hashCode()
        return result
    }
}

data class ScanProcessingConfig(
    val minDepthMm: Float = 500f,
    val maxDepthMm: Float = 1600f,
    val gridStep: Int = 2,
    val smoothingPasses: Int = 2,
    val capBaseToWatertight: Boolean = true,
    val baseThicknessMm: Float = 4.0f,
    val scalePercent: Float = 100f,
    val targetMaxDimensionMm: Float? = 140f
)

data class MeshDiagnostics(
    val vertexCount: Int,
    val triangleCount: Int,
    val widthMm: Float,
    val depthMm: Float,
    val heightMm: Float,
    val volumeCm3: Float,
    val estimatedPlaGrams: Float,
    val openEdgeCount: Int,
    val isWatertight: Boolean,
    val overhangFacePercent: Float,
    val fitsStandardBed220: Boolean
) {
    companion object {
        val Empty = MeshDiagnostics(
            vertexCount = 0,
            triangleCount = 0,
            widthMm = 0f,
            depthMm = 0f,
            heightMm = 0f,
            volumeCm3 = 0f,
            estimatedPlaGrams = 0f,
            openEdgeCount = 0,
            isWatertight = false,
            overhangFacePercent = 0f,
            fitsStandardBed220 = true
        )
    }
}

enum class ExportFormat(val extension: String, val mimeType: String, val label: String) {
    STL_BINARY("stl", "application/octet-stream", "Binary STL (3D Print)"),
    STL_ASCII("stl", "model/stl", "ASCII STL"),
    OBJ("obj", "text/plain", "Wavefront OBJ")
}

enum class ViewportRenderMode(val label: String) {
    SOLID_SHADED("Solid"),
    WIREFRAME("Wireframe"),
    OVERHANG_CHECK("Overhangs >45°")
}
