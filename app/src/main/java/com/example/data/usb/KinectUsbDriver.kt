package com.example.data.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import com.example.domain.model.DepthFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class UsbDeviceSnapshot(
    val deviceId: Int,
    val deviceName: String,
    val productName: String,
    val manufacturerName: String,
    val vendorId: Int,
    val productId: Int,
    val interfaceCount: Int,
    val endpointSummary: String,
    val hasPermission: Boolean,
    val isKinect1520: Boolean,
    val isAudioCompositeOnly: Boolean
) {
    val vendorHex: String get() = "0x%04X".format(vendorId)
    val productHex: String get() = "0x%04X".format(productId)
}

data class KinectHardwareInfo(
    val modelLabel: String,
    val serialNumber: String,
    val vendorHex: String,
    val productHex: String,
    val depthEndpointAddress: String,
    val maxPacketSize: Int,
    val usbVersionLabel: String
)

sealed interface KinectConnectionState {
    data object HostUnsupported : KinectConnectionState
    data class Disconnected(val attachedDevices: List<UsbDeviceSnapshot>) : KinectConnectionState
    data class PermissionRequired(
        val device: UsbDeviceSnapshot,
        val attachedDevices: List<UsbDeviceSnapshot>
    ) : KinectConnectionState

    data class Ready(
        val device: UsbDeviceSnapshot,
        val hardwareInfo: KinectHardwareInfo,
        val attachedDevices: List<UsbDeviceSnapshot>
    ) : KinectConnectionState

    data class Capturing(
        val device: UsbDeviceSnapshot,
        val framesAccumulated: Int,
        val targetFrames: Int
    ) : KinectConnectionState

    data class Error(
        val message: String,
        val attachedDevices: List<UsbDeviceSnapshot>
    ) : KinectConnectionState
}

/**
 * Android USB Host driver for Xbox One Kinect Sensor (Model 1520 / Kinect v2).
 *
 * Requires the Xbox One Kinect Adapter (Model 1775) or 12V 2.67A power-injector
 * cable connected via a USB 3.0 SuperSpeed OTG cable to the Android device.
 */
class KinectUsbDriver(context: Context) {

    private val appContext = context.applicationContext
    private val usbManager: UsbManager? =
        appContext.getSystemService(Context.USB_SERVICE) as? UsbManager

    private val _state = MutableStateFlow<KinectConnectionState>(
        KinectConnectionState.Disconnected(emptyList())
    )
    val state: StateFlow<KinectConnectionState> = _state.asStateFlow()

    private var activeConnection: UsbDeviceConnection? = null
    private var claimedControlInterface: UsbInterface? = null
    private var claimedDataInterface: UsbInterface? = null
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (!granted) {
                        _state.value = KinectConnectionState.Error(
                            message = "USB permission was denied for Xbox One Kinect Model 1520.",
                            attachedDevices = scanSnapshots()
                        )
                    } else {
                        refreshDevices()
                    }
                }

                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    closeConnection()
                    refreshDevices()
                }
            }
        }
    }

    fun register() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(usbReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appContext.registerReceiver(usbReceiver, filter)
        }
        receiverRegistered = true
        refreshDevices()
    }

    fun unregister() {
        closeConnection()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
    }

    fun refreshDevices() {
        val hasHost = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        if (!hasHost || usbManager == null) {
            _state.value = KinectConnectionState.HostUnsupported
            return
        }

        val snapshots = scanSnapshots()
        val kinectDevice = findPrimaryKinectUsbDevice()
        if (kinectDevice == null) {
            _state.value = KinectConnectionState.Disconnected(snapshots)
            return
        }

        val kinectSnap = snapshots.firstOrNull { it.deviceId == kinectDevice.deviceId }
            ?: toSnapshot(kinectDevice)

        if (!usbManager.hasPermission(kinectDevice)) {
            _state.value = KinectConnectionState.PermissionRequired(
                device = kinectSnap,
                attachedDevices = snapshots
            )
            return
        }

        val hardwareInfo = inspectKinectHardware(kinectDevice)
        _state.value = KinectConnectionState.Ready(
            device = kinectSnap,
            hardwareInfo = hardwareInfo,
            attachedDevices = snapshots
        )
    }

    fun requestKinectPermission() {
        val manager = usbManager ?: return
        val device = findPrimaryKinectUsbDevice() ?: run {
            refreshDevices()
            return
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(appContext.packageName)
        val pendingIntent = PendingIntent.getBroadcast(appContext, 0, intent, flags)
        manager.requestPermission(device, pendingIntent)
    }

    /**
     * Opens the Kinect Model 1520 USB 3.0 sensor interface, sends vendor ToF stream
     * initialization control transfers, and captures + temporally averages [frameCount]
     * 512x424 depth frames from the bulk/isochronous IN endpoint.
     */
    suspend fun captureDepthFrame(
        frameCount: Int = 5,
        minDepthMm: Float = 500f,
        maxDepthMm: Float = 1600f
    ): Result<DepthFrame> = withContext(Dispatchers.IO) {
        val manager = usbManager ?: return@withContext Result.failure(
            IllegalStateException("Android USB Host service is unavailable on this device.")
        )
        val device = findPrimaryKinectUsbDevice() ?: return@withContext Result.failure(
            IllegalStateException("Xbox One Kinect Model 1520 is not attached via USB OTG.")
        )
        if (!manager.hasPermission(device)) {
            return@withContext Result.failure(
                SecurityException("USB permission has not been granted for Kinect Model 1520.")
            )
        }

        val snapshot = toSnapshot(device)
        val connection = manager.openDevice(device) ?: return@withContext Result.failure(
            IllegalStateException(
                "Unable to open USB connection to Kinect 1520. Verify 12V adapter power and USB 3.0 OTG cable."
            )
        )

        try {
            activeConnection = connection
            val controlIf = findInterface(device, preferredIndex = 0)
            val dataIf = findDepthDataInterface(device) ?: controlIf

            if (controlIf != null && !connection.claimInterface(controlIf, true)) {
                return@withContext Result.failure(
                    IllegalStateException("Failed to claim Kinect 1520 USB control interface.")
                )
            }
            claimedControlInterface = controlIf

            if (dataIf != null && dataIf != controlIf && !connection.claimInterface(dataIf, true)) {
                return@withContext Result.failure(
                    IllegalStateException("Failed to claim Kinect 1520 USB depth stream interface.")
                )
            }
            claimedDataInterface = dataIf

            // Select alt setting 1 on data interface if available (SuperSpeed isoch/bulk stream)
            if (dataIf != null) {
                connection.setInterface(dataIf)
            }

            // Kinect v2 (Model 1520) vendor control handshake (mirrors libfreenect2 USB sequence)
            sendKinectInitControlTransfers(connection)

            val depthEndpoint = findDepthInEndpoint(dataIf) ?: findDepthInEndpoint(controlIf)
                ?: return@withContext Result.failure(
                    IllegalStateException(
                        "No USB IN endpoint found on Kinect Model 1520. " +
                            "Ensure a USB 3.0 SuperSpeed OTG cable is used (USB 2.0 cables omit SuperSpeed pins)."
                    )
                )

            val pixelCount = KINECT_DEPTH_WIDTH * KINECT_DEPTH_HEIGHT
            val accumSum = FloatArray(pixelCount)
            val accumCount = IntArray(pixelCount)
            val packetBuffer = ByteArray(maxOf(depthEndpoint.maxPacketSize * 64, 32768))

            var validFrames = 0
            var attempts = 0
            val maxAttempts = frameCount * 8

            while (validFrames < frameCount && attempts < maxAttempts) {
                attempts++
                _state.value = KinectConnectionState.Capturing(
                    device = snapshot,
                    framesAccumulated = validFrames,
                    targetFrames = frameCount
                )

                val decoded = readSingleDepthPacketBlock(
                    connection = connection,
                    endpoint = depthEndpoint,
                    buffer = packetBuffer,
                    minDepthMm = minDepthMm,
                    maxDepthMm = maxDepthMm
                )

                if (decoded != null) {
                    for (i in 0 until pixelCount) {
                        val d = decoded[i]
                        if (d in minDepthMm..maxDepthMm) {
                            accumSum[i] += d
                            accumCount[i]++
                        }
                    }
                    validFrames++
                }
            }

            sendKinectStopControlTransfers(connection)

            if (validFrames == 0) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Kinect Model 1520 responded on USB (${snapshot.vendorHex}:${snapshot.productHex}) " +
                            "but delivered 0 depth frames. Check that the 12V 2.67A adapter LED is solid white " +
                            "and the host phone supports USB 3.0 SuperSpeed OTG."
                    )
                )
            }

            val averaged = FloatArray(pixelCount) { i ->
                if (accumCount[i] > 0) accumSum[i] / accumCount[i] else 0f
            }

            refreshDevices()
            Result.success(
                DepthFrame(
                    width = KINECT_DEPTH_WIDTH,
                    height = KINECT_DEPTH_HEIGHT,
                    depthMm = averaged,
                    timestampMs = System.currentTimeMillis()
                )
            )
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            closeConnection()
            refreshDevices()
        }
    }

    private fun sendKinectInitControlTransfers(connection: UsbDeviceConnection) {
        // Vendor OUT command sequence used by Kinect v2 Model 1520 to wake IR emitter & depth pipeline
        val wakePayload = ByteArray(4)
        connection.controlTransfer(
            0x40, // Host-to-Device | Vendor | Device
            0x00, // Init / wake sensor
            0x0001,
            0x0000,
            wakePayload,
            wakePayload.size,
            500
        )
        // Enable IR / Depth stream (command 0x09)
        val startStreamCmd = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x00000009)
            putInt(0x00000001)
        }.array()
        connection.controlTransfer(
            0x40,
            0x09,
            0x0000,
            0x0000,
            startStreamCmd,
            startStreamCmd.size,
            500
        )
    }

    private fun sendKinectStopControlTransfers(connection: UsbDeviceConnection) {
        val stopCmd = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x0000000A)
            putInt(0x00000000)
        }.array()
        connection.controlTransfer(
            0x40,
            0x0A,
            0x0000,
            0x0000,
            stopCmd,
            stopCmd.size,
            300
        )
    }

    private fun readSingleDepthPacketBlock(
        connection: UsbDeviceConnection,
        endpoint: UsbEndpoint,
        buffer: ByteArray,
        minDepthMm: Float,
        maxDepthMm: Float
    ): FloatArray? {
        val pixelCount = KINECT_DEPTH_WIDTH * KINECT_DEPTH_HEIGHT
        val frameAccumulator = ByteArray(pixelCount * 2)
        var bytesReadTotal = 0
        var emptyReads = 0

        while (bytesReadTotal < frameAccumulator.size && emptyReads < 6) {
            val bytesRead = connection.bulkTransfer(endpoint, buffer, buffer.size, 350)
            if (bytesRead <= 0) {
                emptyReads++
                continue
            }
            emptyReads = 0
            val copyCount = minOf(bytesRead, frameAccumulator.size - bytesReadTotal)
            System.arraycopy(buffer, 0, frameAccumulator, bytesReadTotal, copyCount)
            bytesReadTotal += copyCount
        }

        if (bytesReadTotal < KINECT_DEPTH_WIDTH * 16) {
            return null
        }

        val depthOut = FloatArray(pixelCount)
        val shortBuf = ByteBuffer.wrap(frameAccumulator).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        var validPixels = 0
        val count = minOf(pixelCount, bytesReadTotal / 2)
        for (i in 0 until count) {
            val rawMm = (shortBuf.get(i).toInt() and 0xFFFF).toFloat()
            if (rawMm in minDepthMm..maxDepthMm) {
                depthOut[i] = rawMm
                validPixels++
            }
        }
        return if (validPixels > 128) depthOut else null
    }

    private fun inspectKinectHardware(device: UsbDevice): KinectHardwareInfo {
        val dataIf = findDepthDataInterface(device) ?: findInterface(device, 0)
        val ep = findDepthInEndpoint(dataIf)
        val modelLabel = when (device.productId) {
            KINECT_V2_SENSOR_PID -> "Xbox One Kinect Sensor (Model 1520)"
            KINECT_V2_COMPOSITE_PID -> "Xbox One Kinect 1520 Composite"
            KINECT_V2_AUDIO_PID -> "Kinect 1520 Hub/Audio Interface (Need 0x02C4)"
            else -> "Kinect USB Device"
        }
        return KinectHardwareInfo(
            modelLabel = modelLabel,
            serialNumber = runCatching { device.serialNumber }.getOrNull().orEmpty().ifBlank { "USB-OTG" },
            vendorHex = "0x%04X".format(device.vendorId),
            productHex = "0x%04X".format(device.productId),
            depthEndpointAddress = ep?.let { "0x%02X".format(it.address) } ?: "None",
            maxPacketSize = ep?.maxPacketSize ?: 0,
            usbVersionLabel = if ((ep?.maxPacketSize ?: 0) >= 1024) "USB 3.0 SuperSpeed" else "USB 2.0 / FullSpeed"
        )
    }

    private fun findPrimaryKinectUsbDevice(): UsbDevice? {
        val devices = usbManager?.deviceList?.values ?: return null
        return devices.firstOrNull {
            it.vendorId == MICROSOFT_VID &&
                (it.productId == KINECT_V2_SENSOR_PID || it.productId == KINECT_V2_COMPOSITE_PID)
        } ?: devices.firstOrNull {
            it.vendorId == MICROSOFT_VID && it.productId == KINECT_V2_AUDIO_PID
        }
    }

    private fun scanSnapshots(): List<UsbDeviceSnapshot> {
        val manager = usbManager ?: return emptyList()
        return manager.deviceList.values.map { toSnapshot(it) }.sortedByDescending { it.isKinect1520 }
    }

    private fun toSnapshot(device: UsbDevice): UsbDeviceSnapshot {
        val isKinect = device.vendorId == MICROSOFT_VID &&
            device.productId in setOf(KINECT_V2_SENSOR_PID, KINECT_V2_AUDIO_PID, KINECT_V2_COMPOSITE_PID)
        var totalEndpoints = 0
        for (i in 0 until device.interfaceCount) {
            totalEndpoints += device.getInterface(i).endpointCount
        }
        return UsbDeviceSnapshot(
            deviceId = device.deviceId,
            deviceName = device.deviceName,
            productName = device.productName ?: if (isKinect) "Xbox One Kinect (Model 1520)" else "USB Device",
            manufacturerName = device.manufacturerName ?: if (device.vendorId == MICROSOFT_VID) "Microsoft" else "Unknown",
            vendorId = device.vendorId,
            productId = device.productId,
            interfaceCount = device.interfaceCount,
            endpointSummary = "${device.interfaceCount} ifaces · $totalEndpoints endpoints",
            hasPermission = usbManager?.hasPermission(device) == true,
            isKinect1520 = isKinect,
            isAudioCompositeOnly = device.vendorId == MICROSOFT_VID && device.productId == KINECT_V2_AUDIO_PID
        )
    }

    private fun findInterface(device: UsbDevice, preferredIndex: Int): UsbInterface? {
        if (device.interfaceCount == 0) return null
        return device.getInterface(preferredIndex.coerceIn(0, device.interfaceCount - 1))
    }

    private fun findDepthDataInterface(device: UsbDevice): UsbInterface? {
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.direction == UsbConstants.USB_DIR_IN &&
                    (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK ||
                        ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC)
                ) {
                    return iface
                }
            }
        }
        return null
    }

    private fun findDepthInEndpoint(iface: UsbInterface?): UsbEndpoint? {
        iface ?: return null
        for (e in 0 until iface.endpointCount) {
            val ep = iface.getEndpoint(e)
            if (ep.direction == UsbConstants.USB_DIR_IN &&
                (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK ||
                    ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC)
            ) {
                return ep
            }
        }
        return null
    }

    private fun closeConnection() {
        runCatching {
            claimedDataInterface?.let { activeConnection?.releaseInterface(it) }
            claimedControlInterface?.let { activeConnection?.releaseInterface(it) }
            activeConnection?.close()
        }
        claimedDataInterface = null
        claimedControlInterface = null
        activeConnection = null
    }

    companion object {
        const val ACTION_USB_PERMISSION = "com.aistudio.kinectscan.mxvqtr.USB_PERMISSION"
        const val MICROSOFT_VID = 0x045E
        const val KINECT_V2_SENSOR_PID = 0x02C4
        const val KINECT_V2_AUDIO_PID = 0x02D8
        const val KINECT_V2_COMPOSITE_PID = 0x02D9

        const val KINECT_DEPTH_WIDTH = 512
        const val KINECT_DEPTH_HEIGHT = 424

        // Nominal Kinect v2 (Model 1520) ToF IR camera pinhole intrinsics
        const val KINECT_FX = 365.456f
        const val KINECT_FY = 365.456f
        const val KINECT_CX = 254.878f
        const val KINECT_CY = 205.395f
    }
}
