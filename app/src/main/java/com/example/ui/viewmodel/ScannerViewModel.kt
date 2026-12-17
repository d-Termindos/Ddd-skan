package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.ScanDatabase
import com.example.data.db.ScanEntity
import com.example.data.repository.ScanRepository
import com.example.data.usb.KinectConnectionState
import com.example.data.usb.KinectUsbDriver
import com.example.domain.mesh.CalibrationMeshGenerator
import com.example.domain.mesh.DepthMeshBuilder
import com.example.domain.mesh.MeshDiagnosticsAnalyzer
import com.example.domain.mesh.MeshExporter
import com.example.domain.mesh.MeshFileParser
import com.example.domain.model.DepthFrame
import com.example.domain.model.ExportFormat
import com.example.domain.model.Mesh3D
import com.example.domain.model.MeshDiagnostics
import com.example.domain.model.ScanProcessingConfig
import com.example.domain.model.ScanSource
import com.example.domain.model.ViewportRenderMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val usbDriver = KinectUsbDriver(application)
    private val repository = ScanRepository(
        context = application,
        scanDao = ScanDatabase.getInstance(application).scanDao()
    )

    val kinectState: StateFlow<KinectConnectionState> = usbDriver.state

    val savedScans: StateFlow<List<ScanEntity>> = repository.allScans.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    private val _config = MutableStateFlow(ScanProcessingConfig())
    val config: StateFlow<ScanProcessingConfig> = _config.asStateFlow()

    private val _lastDepthFrame = MutableStateFlow<DepthFrame?>(null)
    val lastDepthFrame: StateFlow<DepthFrame?> = _lastDepthFrame.asStateFlow()

    private val _rawUnprocessedMesh = MutableStateFlow<Mesh3D?>(null)

    private val _activeMesh = MutableStateFlow<Mesh3D?>(null)
    val activeMesh: StateFlow<Mesh3D?> = _activeMesh.asStateFlow()

    private val _diagnostics = MutableStateFlow(MeshDiagnostics.Empty)
    val diagnostics: StateFlow<MeshDiagnostics> = _diagnostics.asStateFlow()

    private val _renderMode = MutableStateFlow(ViewportRenderMode.SOLID_SHADED)
    val renderMode: StateFlow<ViewportRenderMode> = _renderMode.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        usbDriver.register()
    }

    override fun onCleared() {
        usbDriver.unregister()
        super.onCleared()
    }

    fun refreshUsbDevices() {
        usbDriver.refreshDevices()
    }

    fun requestUsbPermission() {
        usbDriver.requestKinectPermission()
    }

    fun captureFromKinect1520(onCaptured: () -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val currentCfg = _config.value
            val result = usbDriver.captureDepthFrame(
                frameCount = 5,
                minDepthMm = currentCfg.minDepthMm,
                maxDepthMm = currentCfg.maxDepthMm
            )
            result.fold(
                onSuccess = { frame ->
                    _lastDepthFrame.value = frame
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val mesh = withContext(Dispatchers.Default) {
                        DepthMeshBuilder.buildFromDepthFrame(
                            frame = frame,
                            config = currentCfg,
                            name = "Kinect1520_$stamp",
                            source = ScanSource.KINECT_1520_USB
                        )
                    }
                    if (mesh.triangles.isEmpty()) {
                        _statusMessage.value =
                            "Captured depth frame, but 0 foreground triangles fell within " +
                            "${currentCfg.minDepthMm.toInt()}–${currentCfg.maxDepthMm.toInt()} mm."
                    } else {
                        setMeshAndAnalyze(mesh, rawBase = null)
                        _statusMessage.value = "Captured Kinect 1520 scan (${mesh.triangles.size} tris)."
                        onCaptured()
                    }
                },
                onFailure = { err ->
                    _statusMessage.value = err.message ?: "Failed to capture from Kinect Model 1520."
                }
            )
            _isBusy.value = false
        }
    }

    fun importScanUri(context: Context, uri: Uri, onImported: () -> Unit) {
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            val displayName = resolveDisplayName(context, uri) ?: "imported_scan.stl"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Unable to read selected file.")
                    MeshFileParser.parse(bytes, displayName, _config.value).getOrThrow()
                }
            }
            result.fold(
                onSuccess = { mesh ->
                    _lastDepthFrame.value = null
                    setMeshAndAnalyze(mesh, rawBase = mesh)
                    _statusMessage.value = "Loaded $displayName (${mesh.triangles.size} tris)."
                    onImported()
                },
                onFailure = { err ->
                    _statusMessage.value = err.message ?: "Unsupported or invalid 3D file."
                }
            )
            _isBusy.value = false
        }
    }

    fun loadCalibrationCube(onLoaded: () -> Unit) {
        viewModelScope.launch {
            val cube = CalibrationMeshGenerator.generateCalibrationCube20mm()
            _lastDepthFrame.value = null
            _config.value = _config.value.copy(targetMaxDimensionMm = null, scalePercent = 100f)
            setMeshAndAnalyze(cube, rawBase = cube)
            _statusMessage.value = "Loaded 20mm XYZ Printer Calibration Cube."
            onLoaded()
        }
    }

    fun loadKinectLevelingWedge(onLoaded: () -> Unit) {
        viewModelScope.launch {
            val wedge = CalibrationMeshGenerator.generateKinectTurntableMountWedge()
            _lastDepthFrame.value = null
            _config.value = _config.value.copy(targetMaxDimensionMm = null, scalePercent = 100f)
            setMeshAndAnalyze(wedge, rawBase = wedge)
            _statusMessage.value = "Loaded Kinect 1520 Leveling Wedge (72×48×20 mm)."
            onLoaded()
        }
    }

    fun updateConfig(transform: (ScanProcessingConfig) -> ScanProcessingConfig) {
        _config.value = transform(_config.value)
    }

    fun applyPrintPrepToActiveMesh() {
        val depthFrame = _lastDepthFrame.value
        val baseMesh = _rawUnprocessedMesh.value ?: _activeMesh.value
        if (depthFrame == null && baseMesh == null) return

        viewModelScope.launch {
            _isBusy.value = true
            val cfg = _config.value
            val rebuilt = withContext(Dispatchers.Default) {
                if (depthFrame != null) {
                    DepthMeshBuilder.buildFromDepthFrame(
                        frame = depthFrame,
                        config = cfg,
                        name = baseMesh?.name ?: "Kinect1520_Scan",
                        source = ScanSource.KINECT_1520_USB
                    )
                } else {
                    var m = baseMesh!!
                    if (cfg.smoothingPasses > 0 && m.triangles.size > 24) {
                        m = DepthMeshBuilder.smoothSurface(m, cfg.smoothingPasses)
                    }
                    val diagBefore = MeshDiagnosticsAnalyzer.analyze(m)
                    if (cfg.capBaseToWatertight && !diagBefore.isWatertight) {
                        m = DepthMeshBuilder.solidifyWithFlatBase(m, cfg.baseThicknessMm)
                    }
                    DepthMeshBuilder.normalizeAndScaleForPrint(m, cfg)
                }
            }
            setMeshAndAnalyze(rebuilt, rawBase = _rawUnprocessedMesh.value)
            _statusMessage.value = "Updated mesh for 3D printing."
            _isBusy.value = false
        }
    }

    fun makeActiveMeshWatertight() {
        val current = _activeMesh.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val cfg = _config.value
            val repaired = withContext(Dispatchers.Default) {
                val diag = MeshDiagnosticsAnalyzer.analyze(current)
                if (diag.isWatertight) {
                    current
                } else {
                    DepthMeshBuilder.solidifyWithFlatBase(current, cfg.baseThicknessMm)
                }
            }
            setMeshAndAnalyze(repaired, rawBase = _rawUnprocessedMesh.value)
            _statusMessage.value = "Capped open boundaries into watertight solid."
            _isBusy.value = false
        }
    }

    fun saveCurrentMeshToLibrary() {
        val mesh = _activeMesh.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveMesh(mesh)
            res.fold(
                onSuccess = { saved ->
                    _statusMessage.value = "Saved \"${saved.name}\" to Scan Library."
                },
                onFailure = { err ->
                    _statusMessage.value = err.message ?: "Failed to save scan."
                }
            )
            _isBusy.value = false
        }
    }

    fun loadSavedScan(entity: ScanEntity, onLoaded: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.loadMesh(entity, _config.value)
            res.fold(
                onSuccess = { mesh ->
                    _lastDepthFrame.value = null
                    _config.value = _config.value.copy(targetMaxDimensionMm = null, scalePercent = 100f)
                    setMeshAndAnalyze(mesh, rawBase = mesh)
                    _statusMessage.value = "Opened \"${entity.name}\" in 3D Studio."
                    onLoaded()
                },
                onFailure = { err ->
                    _statusMessage.value = err.message ?: "Failed to open saved scan."
                }
            )
            _isBusy.value = false
        }
    }

    fun deleteSavedScan(entity: ScanEntity) {
        viewModelScope.launch {
            repository.deleteScan(entity)
            _statusMessage.value = "Removed \"${entity.name}\"."
        }
    }

    fun exportMeshToUri(context: Context, uri: Uri, format: ExportFormat) {
        val mesh = _activeMesh.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = MeshExporter.writeToUri(context, uri, mesh, format)
            res.fold(
                onSuccess = { byteCount ->
                    val kb = byteCount / 1024
                    _statusMessage.value = "Exported ${format.label} (${kb} KB)."
                },
                onFailure = { err ->
                    _statusMessage.value = err.message ?: "Failed to export mesh."
                }
            )
            _isBusy.value = false
        }
    }

    fun prepareShareFile(
        context: Context,
        format: ExportFormat,
        onReady: (File) -> Unit
    ) {
        val mesh = _activeMesh.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = MeshExporter.writeShareFile(context, mesh, format)
            res.fold(
                onSuccess = { file -> onReady(file) },
                onFailure = { err ->
                    _statusMessage.value = err.message ?: "Unable to prepare file for sharing."
                }
            )
            _isBusy.value = false
        }
    }

    fun setRenderMode(mode: ViewportRenderMode) {
        _renderMode.value = mode
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private suspend fun setMeshAndAnalyze(mesh: Mesh3D, rawBase: Mesh3D?) {
        val diag = withContext(Dispatchers.Default) {
            MeshDiagnosticsAnalyzer.analyze(mesh)
        }
        _rawUnprocessedMesh.value = rawBase
        _activeMesh.value = mesh
        _diagnostics.value = diag
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }
}
