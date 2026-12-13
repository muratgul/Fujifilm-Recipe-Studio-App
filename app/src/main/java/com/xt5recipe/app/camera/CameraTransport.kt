package com.xt5recipe.app.camera

import com.xt5recipe.app.domain.model.BleGattProfileSummary
import com.xt5recipe.app.domain.model.CameraDeviceInfo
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
 * - DemoXT5Transport (Realistic local X-T5 simulator)
 */
interface CameraTransport {
    val type: TransportType
    val logs: Flow<ProtocolLogEntry>
    val discoveredGattServices: StateFlow<List<BleGattProfileSummary>>

    suspend fun scanDevices(timeoutMs: Long = 6000L): List<DiscoveredCamera>
    suspend fun connect(camera: DiscoveredCamera): Result<CameraDeviceInfo>
    suspend fun disconnect()

    suspend fun readAllSlots(): Result<Map<CameraSlot, SlotAssignment>>
    suspend fun readSlot(slot: CameraSlot): Result<SlotAssignment>
    suspend fun writeSlot(slot: CameraSlot, recipe: Recipe): Result<SlotAssignment>
}
