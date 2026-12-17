package com.example.data.repository

import android.content.Context
import com.example.data.db.ScanDao
import com.example.data.db.ScanEntity
import com.example.domain.mesh.MeshDiagnosticsAnalyzer
import com.example.domain.mesh.MeshExporter
import com.example.domain.mesh.MeshFileParser
import com.example.domain.model.ExportFormat
import com.example.domain.model.Mesh3D
import com.example.domain.model.ScanProcessingConfig
import com.example.domain.model.ScanSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ScanRepository(
    context: Context,
    private val scanDao: ScanDao
) {
    private val appContext = context.applicationContext
    private val scansDir: File = File(appContext.filesDir, "scans").apply { mkdirs() }

    val allScans: Flow<List<ScanEntity>> = scanDao.observeAllScans()

    suspend fun saveMesh(mesh: Mesh3D): Result<ScanEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val diagnostics = MeshDiagnosticsAnalyzer.analyze(mesh)
            val file = File(scansDir, "scan_${UUID.randomUUID()}.stl")
            val stlBytes = MeshExporter.exportToBytes(mesh, ExportFormat.STL_BINARY)
            file.writeBytes(stlBytes)

            val entity = ScanEntity(
                name = mesh.name,
                sourceLabel = mesh.source.label,
                filePath = file.absolutePath,
                vertexCount = diagnostics.vertexCount,
                triangleCount = diagnostics.triangleCount,
                widthMm = diagnostics.widthMm,
                depthMm = diagnostics.depthMm,
                heightMm = diagnostics.heightMm,
                volumeCm3 = diagnostics.volumeCm3,
                isWatertight = diagnostics.isWatertight
            )
            val rowId = scanDao.insertScan(entity)
            entity.copy(id = rowId)
        }
    }

    suspend fun loadMesh(entity: ScanEntity, config: ScanProcessingConfig): Result<Mesh3D> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(entity.filePath)
                require(file.exists()) { "Saved mesh file no longer exists on disk." }
                val parsed = MeshFileParser.parse(file.readBytes(), "${entity.name}.stl", config)
                    .getOrThrow()
                val source = ScanSource.entries.firstOrNull { it.label == entity.sourceLabel }
                    ?: ScanSource.IMPORTED_FILE
                parsed.copy(name = entity.name, source = source)
            }
        }

    suspend fun deleteScan(entity: ScanEntity) = withContext(Dispatchers.IO) {
        runCatching { File(entity.filePath).delete() }
        scanDao.deleteScanById(entity.id)
    }
}
