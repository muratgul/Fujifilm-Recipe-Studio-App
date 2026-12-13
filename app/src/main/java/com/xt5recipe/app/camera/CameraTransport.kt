package com.xt5recipe.app.camera

import com.xt5recipe.app.domain.model.BleGattProfileSummary
import com.xt5recipe.app.domain.model.CameraDeviceInfo
import com.xt5recipe.app.domain.model.CameraExposureSettings
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.ProtocolLogEntry
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Common transport interface implemented by:
 * - FujifilmBleTransport (Android BLE GATT)
 * - FujifilmWifiPtpIpTransport (TCP Port 55740 PTP/IP)
 * - FujifilmUsbPtpTransport (Android USB Host OTG PTP)
 * - DemoXT5Transport (Realistic local camera simulator)
 */
interface CameraTransport {
    val type: TransportType
    val logs: Flow<ProtocolLogEntry>
    val discoveredGattServices: StateFlow<List<BleGattProfileSummary>>

    val supportsLiveView: Boolean get() = false
    val supportsManualExposure: Boolean get() = false

    suspend fun scanDevices(timeoutMs: Long = 6000L): List<DiscoveredCamera>
    suspend fun connect(camera: DiscoveredCamera): Result<CameraDeviceInfo>
    suspend fun disconnect()

    suspend fun readAllSlots(): Result<Map<CameraSlot, SlotAssignment>>
    suspend fun readSlot(slot: CameraSlot): Result<SlotAssignment>
    suspend fun writeSlot(slot: CameraSlot, recipe: Recipe): Result<SlotAssignment>

    // Remote Shutter, Bulb, Live View & Manual Exposure Controls
    suspend fun triggerHalfPress(pressed: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException("Bu bağlantı türü yarım deklanşör desteklemiyor."))

    suspend fun triggerShutterCapture(): Result<Unit> =
        Result.failure(UnsupportedOperationException("Bu bağlantı türü uzaktan çekim desteklemiyor."))

    suspend fun setBulbExposure(open: Boolean): Result<Unit> =
        Result.failure(UnsupportedOperationException("Bu bağlantı türü Bulb pozlama desteklemiyor."))

    suspend fun readExposureSettings(): Result<CameraExposureSettings> =
        Result.failure(UnsupportedOperationException("Manuel pozlama okuma yalnızca Wi-Fi / USB-C bağlantısında desteklenir."))

    suspend fun applyExposureSettings(settings: CameraExposureSettings): Result<CameraExposureSettings> =
        Result.failure(UnsupportedOperationException("Manuel pozlama kontrolü yalnızca Wi-Fi / USB-C bağlantısında desteklenir."))

    suspend fun fetchLiveViewFrame(): Result<ByteArray?> =
        Result.failure(UnsupportedOperationException("Canlı izleme (Live View) yalnızca Wi-Fi / USB-C bağlantısında desteklenir."))
}
