package com.example.domain.mesh

import com.example.domain.model.Mesh3D
import com.example.domain.model.ScanSource
import com.example.domain.model.Triangle
import com.example.domain.model.Vec3

/**
 * Generates real parametric 3D-printable calibration & hardware utility models
 * for verifying printer dimensional accuracy and mounting the Kinect 1520 scanner setup.
 */
object CalibrationMeshGenerator {

    fun generateCalibrationCube20mm(): Mesh3D {
        return createBoxPrism(
            name = "20mm_XYZ_Calibration_Cube",
            widthMm = 20f,
            depthMm = 20f,
            heightMm = 20f
        )
    }

    fun generateKinectTurntableMountWedge(): Mesh3D {
        // 15-degree angled sensor leveling cradle for Xbox One Kinect Model 1520
        val w = 72f
        val d = 48f
        val hFront = 6f
        val hBack = 20f
        val hw = w / 2f
        val hd = d / 2f

        val vertices = listOf(
            Vec3(-hw, -hd, 0f),     // 0 bottom front-left
            Vec3(hw, -hd, 0f),      // 1 bottom front-right
            Vec3(hw, hd, 0f),       // 2 bottom back-right
            Vec3(-hw, hd, 0f),      // 3 bottom back-left
            Vec3(-hw, -hd, hFront), // 4 top front-left
            Vec3(hw, -hd, hFront),  // 5 top front-right
            Vec3(hw, hd, hBack),    // 6 top back-right
            Vec3(-hw, hd, hBack)    // 7 top back-left
        )
        val triangles = listOf(
            // Bottom (Z = 0, outward -Z)
            Triangle(0, 2, 1), Triangle(0, 3, 2),
            // Top sloped face (outward +Z)
            Triangle(4, 5, 6), Triangle(4, 6, 7),
            // Front (-Y)
            Triangle(0, 1, 5), Triangle(0, 5, 4),
            // Back (+Y)
            Triangle(2, 3, 7), Triangle(2, 7, 6),
            // Left (-X)
            Triangle(3, 0, 4), Triangle(3, 4, 7),
            // Right (+X)
            Triangle(1, 2, 6), Triangle(1, 6, 5)
        )
        return Mesh3D(
            name = "Kinect_1520_Leveling_Wedge",
            vertices = vertices,
            triangles = triangles,
            source = ScanSource.CALIBRATION_CAD
        )
    }

    private fun createBoxPrism(
        name: String,
        widthMm: Float,
        depthMm: Float,
        heightMm: Float
    ): Mesh3D {
        val hw = widthMm / 2f
        val hd = depthMm / 2f
        val vertices = listOf(
            Vec3(-hw, -hd, 0f),
            Vec3(hw, -hd, 0f),
            Vec3(hw, hd, 0f),
            Vec3(-hw, hd, 0f),
            Vec3(-hw, -hd, heightMm),
            Vec3(hw, -hd, heightMm),
            Vec3(hw, hd, heightMm),
            Vec3(-hw, hd, heightMm)
        )
        val triangles = listOf(
            Triangle(0, 2, 1), Triangle(0, 3, 2),
            Triangle(4, 5, 6), Triangle(4, 6, 7),
            Triangle(0, 1, 5), Triangle(0, 5, 4),
            Triangle(2, 3, 7), Triangle(2, 7, 6),
            Triangle(3, 0, 4), Triangle(3, 4, 7),
            Triangle(1, 2, 6), Triangle(1, 6, 5)
        )
        return Mesh3D(
            name = name,
            vertices = vertices,
            triangles = triangles,
            source = ScanSource.CALIBRATION_CAD
        )
    }
}
