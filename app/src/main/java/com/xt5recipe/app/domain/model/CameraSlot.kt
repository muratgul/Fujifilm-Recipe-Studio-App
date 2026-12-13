package com.xt5recipe.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Fujifilm X-T5 Custom Settings Banks C1 through C7.
 */
@Serializable
enum class CameraSlot(val index: Int, val code: String, val labelTr: String) {
    C1(1, "C1", "Slot C1"),
    C2(2, "C2", "Slot C2"),
    C3(3, "C3", "Slot C3"),
    C4(4, "C4", "Slot C4"),
    C5(5, "C5", "Slot C5"),
    C6(6, "C6", "Slot C6"),
    C7(7, "C7", "Slot C7");

    companion object {
        fun fromIndex(index: Int): CameraSlot = entries.firstOrNull { it.index == index } ?: C1
    }
}

@Serializable
data class SlotAssignment(
    val slot: CameraSlot,
    val recipe: Recipe,
    val lastSyncedAt: Long = System.currentTimeMillis(),
    val isModifiedLocally: Boolean = false
)

enum class TransportType(val labelTr: String, val shortLabel: String) {
    BLUETOOTH_LE("Bluetooth LE (Kablosuz)", "BLE"),
    WIFI_PTP_IP("Wi-Fi PTP/IP (BLE Geçişi)", "Wi-Fi"),
    USB_OTG_PTP("USB-C OTG (PTP)", "USB-C"),
    DEMO_XT5("X-T5 Demo Simülatör", "Demo")
}

data class DiscoveredCamera(
    val id: String,
    val name: String,
    val address: String,
    val transport: TransportType,
    val rssi: Int? = null,
    val isFujifilmLikely: Boolean = true,
    val subtitle: String = ""
)

data class CameraDeviceInfo(
    val modelName: String,
    val firmwareVersion: String,
    val serialNumber: String,
    val transport: TransportType,
    val batteryPercent: Int? = null,
    val supportedSlotCount: Int = 7
)

enum class LogDirection { TX, RX, INFO, WARN, ERROR }

data class ProtocolLogEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val direction: LogDirection,
    val transport: TransportType,
    val message: String,
    val hexPayload: String? = null
)

data class BleGattProfileSummary(
    val serviceUuid: String,
    val characteristicUuids: List<String>
)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Scanning(val transport: TransportType) : ConnectionState
    data class Connecting(val camera: DiscoveredCamera, val stepMessage: String) : ConnectionState
    data class Connected(
        val camera: DiscoveredCamera,
        val info: CameraDeviceInfo,
        val gattServices: List<BleGattProfileSummary> = emptyList()
    ) : ConnectionState
    data class Error(val message: String, val transport: TransportType? = null) : ConnectionState
}
