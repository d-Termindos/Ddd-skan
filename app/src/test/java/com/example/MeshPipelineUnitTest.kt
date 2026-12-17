package com.example

import com.example.data.usb.KinectUsbDriver
import com.example.domain.mesh.CalibrationMeshGenerator
import com.example.domain.mesh.DepthMeshBuilder
import com.example.domain.mesh.MeshDiagnosticsAnalyzer
import com.example.domain.mesh.MeshExporter
import com.example.domain.mesh.MeshFileParser
import com.example.domain.model.DepthFrame
import com.example.domain.model.ExportFormat
import com.example.domain.model.ScanProcessingConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshPipelineUnitTest {

    @Test
    fun `calibration cube is 20mm watertight 8cm3`() {
        val cube = CalibrationMeshGenerator.generateCalibrationCube20mm()
        val diag = MeshDiagnosticsAnalyzer.analyze(cube)
        assertTrue(diag.isWatertight)
        assertEquals(0, diag.openEdgeCount)
        assertEquals(12, diag.triangleCount)
        assertEquals(20f, diag.widthMm, 0.01f)
        assertEquals(20f, diag.depthMm, 0.01f)
        assertEquals(20f, diag.heightMm, 0.01f)
        assertEquals(8.0f, diag.volumeCm3, 0.05f)
    }

    @Test
    fun `depth frame reconstructs watertight mesh and round-trips binary STL`() {
        val w = KinectUsbDriver.KINECT_DEPTH_WIDTH
        val h = KinectUsbDriver.KINECT_DEPTH_HEIGHT
        val depth = FloatArray(w * h)
        // Populate a curved hemisphere subject at ~850mm inside the Kinect 512x424 frame
        for (y in 120 until 300) {
            for (x in 160 until 350) {
                val dx = (x - 255) / 95f
                val dy = (y - 210) / 90f
                val r2 = dx * dx + dy * dy
                if (r2 <= 1.0f) {
                    depth[y * w + x] = 900f - 120f * (1f - r2)
                }
            }
        }

        val frame = DepthFrame(width = w, height = h, depthMm = depth)
        val config = ScanProcessingConfig(
            minDepthMm = 500f,
            maxDepthMm = 1400f,
            gridStep = 4,
            smoothingPasses = 1,
            capBaseToWatertight = true,
            baseThicknessMm = 4f,
            targetMaxDimensionMm = 120f
        )

        val mesh = DepthMeshBuilder.buildFromDepthFrame(frame, config, "Test_Kinect_Scan")
        val diag = MeshDiagnosticsAnalyzer.analyze(mesh)

        assertTrue("Expected non-empty reconstructed mesh", diag.triangleCount > 100)
        assertTrue("Expected watertight closed manifold (openEdges=${diag.openEdgeCount})", diag.isWatertight)
        assertTrue("Expected positive print volume", diag.volumeCm3 > 1f)
        assertTrue("Expected mesh to fit 220mm bed", diag.fitsStandardBed220)

        // Binary STL export + parse round-trip
        val stlBytes = MeshExporter.exportToBytes(mesh, ExportFormat.STL_BINARY)
        assertEquals(84 + diag.triangleCount * 50, stlBytes.size)

        val parsed = MeshFileParser.parse(stlBytes, "Test_Kinect_Scan.stl", config).getOrThrow()
        val parsedDiag = MeshDiagnosticsAnalyzer.analyze(parsed)
        assertEquals(diag.triangleCount, parsedDiag.triangleCount)
        assertTrue("Round-tripped STL must remain watertight", parsedDiag.isWatertight)
    }

    @Test
    fun `ascii stl and obj export contain expected headers`() {
        val wedge = CalibrationMeshGenerator.generateKinectTurntableMountWedge()
        val asciiStl = MeshExporter.exportToBytes(wedge, ExportFormat.STL_ASCII).toString(Charsets.UTF_8)
        val obj = MeshExporter.exportToBytes(wedge, ExportFormat.OBJ).toString(Charsets.UTF_8)

        assertTrue(asciiStl.startsWith("solid "))
        assertTrue(asciiStl.contains("endsolid "))
        assertTrue(obj.contains("v "))
        assertTrue(obj.contains("f "))
    }
}
