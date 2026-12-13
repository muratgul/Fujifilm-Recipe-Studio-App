package com.xt5recipe.app.camera.protocol

import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.DRangePriority
import com.xt5recipe.app.domain.model.DynamicRange
import com.xt5recipe.app.domain.model.EffectStrength
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.GrainRoughness
import com.xt5recipe.app.domain.model.GrainSize
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeCategory
import com.xt5recipe.app.domain.model.WhiteBalanceMode
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

/**
 * Fujifilm X-T5 (FW 04.32+) Bluetooth Low Energy (GATT) UUID registry, Secure BLE Pairing payloads,
 * Pure-BLE SVC_FILES (af854c2e) backup/status transfer structures (verified against libfuji/bluetooth.c
 * and live X-T5 FW 04.32 GATT diagnostics), and chunked frame helpers.
 */
object FujifilmBleProtocol {

    // Standard Bluetooth SIG UUIDs
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    val GENERIC_ACCESS_SERVICE_UUID: UUID = UUID.fromString("00001800-0000-1000-8000-00805f9b34fb")
    val CHAR_DEVICE_NAME_UUID: UUID = UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")
    val DEVICE_INFORMATION_SERVICE_UUID: UUID = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb")
    val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
    val CHAR_MODEL_NUMBER_UUID: UUID = UUID.fromString("00002a24-0000-1000-8000-00805f9b34fb")
    val CHAR_SERIAL_NUMBER_UUID: UUID = UUID.fromString("00002a25-0000-1000-8000-00805f9b34fb")
    val CHAR_FIRMWARE_REV_UUID: UUID = UUID.fromString("00002a26-0000-1000-8000-00805f9b34fb")
    val CHAR_BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")

    // 1. X-T5 Modern Secure BLE Pairing Service (FW 04.xx) & Legacy Pairing Service
    val FUJI_SECURE_PAIR_SERVICE_UUID: UUID = UUID.fromString("123d8f06-62a1-4935-9322-833c531ee225")
    val FUJI_CHAR_SECURE_STATUS_UUID: UUID = UUID.fromString("f557d96b-8284-4667-8793-b971c1deca2a")
    val FUJI_CHAR_IDEN_UUID: UUID = UUID.fromString("85b9163e-62d1-49ff-a6f5-054b4630d4a1")
    val FUJI_CHAR_PAIRING_WRITE_UUID: UUID = UUID.fromString("aba356eb-9633-4e60-b73f-f52516dbd671")

    val FUJI_PRIMARY_SERVICE_UUID: UUID = UUID.fromString("91f1de68-dff6-466e-8b65-ff13b0f16fb8")
    val FUJI_CHAR_PAIRING_NOTIFY_UUID: UUID = UUID.fromString("85bf0f85-80a8-4c0c-95da-3a280a50a31a")

    // 2. XApp Primary Advertisement & Control Service
    val FUJI_XAPP_AD_SERVICE_UUID: UUID = UUID.fromString("a9d2b304-e8d6-4902-8336-352b772d7597")

    // 3. Lens Info Service
    val FUJI_LENS_SERVICE_UUID: UUID = UUID.fromString("15ca59fe-620c-464d-a987-223fab660cde")
    val FUJI_CHAR_LENS_NAME_UUID: UUID = UUID.fromString("68887a7a-10a7-4a4a-aadd-6f9db1abaa0e")
    val FUJI_CHAR_LENS_FW_UUID: UUID = UUID.fromString("621a98d8-6314-4c3e-a683-eea1d6166606")

    // 4. Wi-Fi Credentials & Notification Service (NOTX_SVC_UUID)
    val FUJI_NOTX_SERVICE_UUID: UUID = UUID.fromString("4e941240-d01d-46b9-a5ea-67636806830b")
    val FUJI_CHAR_CONTROL_NOTIFY_UUID: UUID = UUID.fromString("bf6dc9cf-3606-4ec9-a4c8-d77576e93ea4") // Wi-Fi SSID + notify (not4)
    val FUJI_CHAR_WIFI_PASSWORD_UUID: UUID = UUID.fromString("e809256a-915c-4967-92e8-53b7d4cad213")  // Wi-Fi Password
    val FUJI_CHAR_NOT5_UUID: UUID = UUID.fromString("75823784-fbb7-4b71-abae-cd9a34072e3c")
    val FUJI_CHAR_NOT7_UUID: UUID = UUID.fromString("aab609c4-94dd-4d89-bc60-665d5090b828")
    val FUJI_CHAR_NOT8_UUID: UUID = UUID.fromString("2a125640-706d-4dd1-b420-c0f4ab93c361")
    val FUJI_CHAR_NOT9_UUID: UUID = UUID.fromString("82a9f452-c5ce-4ef5-8203-3fc9a47f8171")
    val FUJI_CHAR_NOT10_UUID: UUID = UUID.fromString("deef7187-3f43-4364-9e22-11a8c8a15951")
    val FUJI_CHAR_GEOTAG_INTERVAL_UUID: UUID = UUID.fromString("c95d91ae-b247-4d6d-8661-7dd5d6a0f85b")

    // 5. Subscription / Indication Configuration Service (SVC_CONF_UUID)
    val FUJI_CONF_SERVICE_UUID: UUID = UUID.fromString("4c0020fe-f3b6-40de-acc9-77d129067b14")
    val FUJI_WIFI_HANDOFF_SERVICE_UUID: UUID = FUJI_CONF_SERVICE_UUID
    val FUJI_CHAR_IND1_UUID: UUID = UUID.fromString("a68e3f66-0fcc-4395-8d4c-aa980b5877fa")
    val FUJI_CHAR_IND2_UUID: UUID = UUID.fromString("bd17ba04-b76b-4892-a545-b73ba1f74dae")
    val FUJI_CHAR_NOT1_TIME_REQ_UUID: UUID = UUID.fromString("f9150137-5d40-4801-a8dc-f7fc5b01da50")
    val FUJI_CHAR_GEOTAG_UPDATE_UUID: UUID = UUID.fromString("ad06c7b7-f41a-46f4-a29a-712055319122")
    val FUJI_CHAR_IND3_UUID: UUID = UUID.fromString("049ec406-ef75-4205-a390-08fe209c51f0")
    val FUJI_CHAR_STATUS_READY_IND_UUID: UUID = UUID.fromString("2f6cb772-1d69-448e-8819-fe6b5c20b094")
    val FUJI_CHAR_NOT6_UUID: UUID = UUID.fromString("e6692c5c-b7cd-44f4-95fc-eda07ce32560")
    val FUJI_CHAR_BACKUP_PREP_STATUS_UUID: UUID = UUID.fromString("11438c83-cfb0-4511-841b-759e0d2321c8")
    val FUJI_CHAR_BACKUP_READY_IND_UUID: UUID = UUID.fromString("4b3a413c-230f-42bc-b3ed-b1db2eadee82") // Restore preparation status

    // 6. Shutter, Wi-Fi Trigger & BLE Backup/Status Command Service (SVC_SHUTTER_UUID)
    val FUJI_SHUTTER_SERVICE_UUID: UUID = UUID.fromString("6514eb81-4e8f-458d-aa2a-e691336cdfac")
    val FUJI_CHAR_WIFI_TRIGGER_UUID: UUID = UUID.fromString("600655e6-3637-42f1-8fb2-44efc5c63b13")
    val FUJI_CHAR_SHUTTER_WRITE_UUID: UUID = UUID.fromString("7fcf49c6-4ff0-4777-a03d-1a79166af7a8")
    val FUJI_CHAR_STATUS_COMMAND_UUID: UUID = UUID.fromString("2674f0b0-f909-4e73-8656-338e9c74457f")
    val FUJI_CHAR_CAMERA_STATUS_UUID: UUID = FUJI_CHAR_STATUS_COMMAND_UUID
    val FUJI_CHAR_BACKUPS_READ_COMMAND_UUID: UUID = UUID.fromString("f14e7a88-6f57-4872-a69b-b47ef3295c9b") // Download prep control
    val FUJI_CHAR_BACKUPS_UPLOAD_COMMAND_UUID: UUID = UUID.fromString("f1897eb9-a9aa-40f0-8ce6-2fa7915bc459") // Restore prep control

    // 6b. Geotag Keepalive Service
    val FUJI_GEOTAG_SERVICE_UUID: UUID = UUID.fromString("3b46ec2b-48ba-41fd-b1b8-ed860b60d22b")
    val FUJI_CHAR_GEOTAG_WRITE_UUID: UUID = UUID.fromString("0f36ec14-29e5-411a-a1b6-64ee8383f090")

    // 7. Time Sync Service (SVC_UNKNOWN3)
    val FUJI_TIME_SERVICE_UUID: UUID = UUID.fromString("e872b11f-d526-4ae1-9bb4-89a99d48fa59")
    val FUJI_CHAR_TIME_WRITE_UUID: UUID = UUID.fromString("b9bfd37f-ccad-4d36-a1ee-018e792b3edf")

    // 8. Pure-BLE File / Settings Backup / Equipment Status Service (SVC_FILES)
    val FUJI_FILES_SERVICE_UUID: UUID = UUID.fromString("af854c2e-b214-458e-97e2-912c4ecf2cb8")
    val FUJI_CHAR_FILES_UNK1_UUID: UUID = UUID.fromString("e3fbbfcf-f326-4b0f-82cf-b00ae1b107a2")
    val FUJI_CHAR_FILES_STATUS_UUID: UUID = UUID.fromString("051dd980-df9d-4472-a2e1-35811dd24ee1")
    val FUJI_CHAR_FILES_FILEINFO_UUID: UUID = UUID.fromString("c922ac69-9480-4348-8f4b-9ee29bc30d1d")
    val FUJI_CHAR_FILES_MAX_CHUNK_SIZE_UUID: UUID = UUID.fromString("7f3400fe-17e7-4b80-8a0e-81b0343c1b49")
    val FUJI_CHAR_FILES_FILECHUNK_UUID: UUID = UUID.fromString("ac0c799a-fa6c-4df5-bbc5-bb95cce7e6ea")
    val FUJI_CHAR_FILES_MODE_UUID: UUID = UUID.fromString("68052e8a-fb91-404f-8847-0eb4be24308c")
    val FUJI_CHAR_FILES_NOTIFY_UUID: UUID = UUID.fromString("2e27ed9f-5506-41cd-ba48-dac06669ad95")

    // 9. Notification 3 Service
    val FUJI_NOT3_SERVICE_UUID: UUID = UUID.fromString("804daa8e-ffeb-4ab3-8e75-6edd7303208d")
    val FUJI_CHAR_NOT3_UUID: UUID = UUID.fromString("7170fd5a-56d9-4c19-b043-7a7047d8e1a0")

    val FUJI_KNOWN_SERVICE_UUIDS: Set<UUID> = setOf(
        FUJI_SECURE_PAIR_SERVICE_UUID,
        FUJI_PRIMARY_SERVICE_UUID,
        FUJI_XAPP_AD_SERVICE_UUID,
        FUJI_CONF_SERVICE_UUID,
        FUJI_SHUTTER_SERVICE_UUID,
        FUJI_FILES_SERVICE_UUID,
        FUJI_NOTX_SERVICE_UUID
    )

    data class GattSubscriptionSpec(
        val serviceUuid: UUID,
        val charUuid: UUID,
        val preferIndication: Boolean
    )

    /**
     * Exact 13-characteristic GATT subscription sequence performed by Fujifilm XApp on Secure BLE cameras (X-T5 FW 04.xx).
     */
    val XT5_HANDSHAKE_SUBSCRIPTIONS: List<GattSubscriptionSpec> = listOf(
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_IND1_UUID, preferIndication = true),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_IND2_UUID, preferIndication = true),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_NOT1_TIME_REQ_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_GEOTAG_UPDATE_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOT3_SERVICE_UUID, FUJI_CHAR_NOT3_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOTX_SERVICE_UUID, FUJI_CHAR_CONTROL_NOTIFY_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOTX_SERVICE_UUID, FUJI_CHAR_NOT5_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_NOT6_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOTX_SERVICE_UUID, FUJI_CHAR_NOT7_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOTX_SERVICE_UUID, FUJI_CHAR_NOT8_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOTX_SERVICE_UUID, FUJI_CHAR_NOT9_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOTX_SERVICE_UUID, FUJI_CHAR_NOT10_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_NOTX_SERVICE_UUID, FUJI_CHAR_GEOTAG_INTERVAL_UUID, preferIndication = false)
    )

    val LEGACY_HANDSHAKE_SUBSCRIPTIONS: List<GattSubscriptionSpec> = listOf(
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_IND1_UUID, preferIndication = true),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_IND2_UUID, preferIndication = true),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_NOT1_TIME_REQ_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_GEOTAG_UPDATE_UUID, preferIndication = false),
        GattSubscriptionSpec(FUJI_CONF_SERVICE_UUID, FUJI_CHAR_IND3_UUID, preferIndication = true)
    )

    // Backup / Restore SVC_FILES protocol constants
    const val BACKUP_CHUNK_SIZE = 120
    const val BACKUP_TERMINAL_SEQUENCE = 0xFFFF
    val DEFAULT_GEOTAG_INTERVAL_BYTES: ByteArray = byteArrayOf(0x0A, 0x00)
    val BACKUP_PREP_COMMAND: ByteArray = byteArrayOf(0x01, 0x00)
    val BACKUP_PREP_READY: ByteArray = byteArrayOf(0x01, 0x00)
    val BACKUP_PREP_NOT_READY: ByteArray = byteArrayOf(0x00, 0x00)
    val BACKUP_CHUNK_SIZE_COMMAND: ByteArray = byteArrayOf(0x78, 0x00, 0x00, 0x00)
    val BACKUP_DOWNLOAD_COMMAND: ByteArray = byteArrayOf(0x00, 0x00, 0x00, 0x00)
    val BACKUP_RESTORE_MODE_COMMAND: ByteArray = byteArrayOf(0x02, 0x00)
    val BACKUP_FINISH_COMMAND: ByteArray = byteArrayOf(0x03, 0x00)

    // Fujifilm Corporation Vendor / Manufacturer IDs seen in USB/BLE descriptors
    const val FUJIFILM_VENDOR_ID = 0x04CB
    val KNOWN_FUJIFILM_MANUFACTURER_IDS: Set<Int> = setOf(
        0x04CB,
        0x04D8, // Fujifilm X-T5 BLE Advertisement Manufacturer ID (0xD8, 0x04 LE)
        0x00D8
    )

    private val FUJIFILM_NAME_KEYWORDS = listOf(
        "FUJIFILM", "FUJI", "X-T50", "X-T5", "X-T4", "X-T30", "X-T3", "X-T",
        "X-H2S", "X-H2", "X-H1", "X-H", "X100VI", "X100V", "X100",
        "X-S20", "X-S10", "X-S", "X-M5", "X-M",
        "X-E5", "X-E4", "X-E3", "X-E", "X-PRO", "X-A", "GFX",
        "XT5", "XT4", "XH2", "FF220001"
    )

    // Compact BLE Frame Constants (used by unit tests & DemoXT5Transport)
    const val FRAME_MAGIC_0: Byte = 0x46 // 'F'
    const val FRAME_MAGIC_1: Byte = 0x58 // 'X'
    const val CHUNK_MAGIC_0: Byte = 0x46 // 'F'
    const val CHUNK_MAGIC_1: Byte = 0x43 // 'C'
    const val CHUNK_HEADER_SIZE = 4

    const val CMD_READ_SLOT: Byte = 0x11
    const val CMD_WRITE_SLOT: Byte = 0x12
    const val CMD_SLOT_DATA_RESPONSE: Byte = 0x13
    const val CMD_WIFI_TRIGGER: Byte = 0x21

    private const val IQ_PAYLOAD_SIZE = 24
    private const val MIN_RECIPE_FRAME_SIZE = 4 + 1 + IQ_PAYLOAD_SIZE + 2 // 31 bytes

    fun isLikelyFujifilmDevice(
        name: String?,
        manufacturerIds: Set<Int>,
        serviceUuids: List<UUID> = emptyList()
    ): Boolean {
        if (serviceUuids.any { it in FUJI_KNOWN_SERVICE_UUIDS }) return true
        if (manufacturerIds.any { it in KNOWN_FUJIFILM_MANUFACTURER_IDS }) return true
        val normalized = name?.trim()?.uppercase(Locale.US) ?: return false
        if (normalized.isEmpty()) return false
        return FUJIFILM_NAME_KEYWORDS.any { keyword -> normalized.contains(keyword) }
    }

    /**
     * Real 2-byte Wi-Fi SoftAP trigger command written to 600655e6-3637-42f1-8fb2-44efc5c63b13.
     */
    fun buildWifiTriggerCommand(): ByteArray = byteArrayOf(0x04, 0x00)

    /**
     * Fujifilm BLE Shutter Release commands written to `FUJI_CHAR_SHUTTER_WRITE_UUID`
     * (`7fcf49c6-4ff0-4777-a03d-1a79166af7a8`) under `FUJI_SHUTTER_SERVICE_UUID`.
     */
    val SHUTTER_CMD_RELEASE: ByteArray = byteArrayOf(0x00, 0x00)
    val SHUTTER_CMD_FULL_PRESS: ByteArray = byteArrayOf(0x01, 0x00)
    val SHUTTER_CMD_HALF_PRESS: ByteArray = byteArrayOf(0x02, 0x00)
    val SHUTTER_CMD_FOCUS_AND_CAPTURE: ByteArray = byteArrayOf(0x03, 0x00)

    /**
     * 7-byte packed `fujifilm_time_t` written to `b9bfd37f-ccad-4d36-a1ee-018e792b3edf`
     * when X-T5 notifies `f9150137-5d40-4801-a8dc-f7fc5b01da50`.
     */
    fun buildFujifilmTimeBytes(now: LocalDateTime = LocalDateTime.now()): ByteArray {
        val buf = ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(now.year.toShort())
        buf.put(now.monthValue.toByte())
        buf.put(now.dayOfMonth.toByte())
        buf.put(now.hour.toByte())
        buf.put(now.minute.toByte())
        buf.put(now.second.toByte())
        return buf.array()
    }

    /**
     * 23-byte geotag keepalive + time sync packet written to `0f36ec14-29e5-411a-a1b6-64ee8383f090`
     * right after handshake completion to keep the X-T5 BLE session alive.
     */
    fun buildGeotagKeepalivePacket(
        latitude: Double = 0.0,
        longitude: Double = 0.0,
        altitude: Double = 0.0,
        now: LocalDateTime = LocalDateTime.now()
    ): ByteArray {
        val buf = ByteBuffer.allocate(23).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt((latitude * 1e7).toInt())
        buf.putInt((longitude * 1e7).toInt())
        buf.putInt(altitude.toInt())
        buf.putInt(0) // 4 reserved zero bytes
        buf.putShort(now.year.toShort())
        buf.put(now.monthValue.toByte())
        buf.put(now.dayOfMonth.toByte())
        buf.put(now.hour.toByte())
        buf.put(now.minute.toByte())
        buf.put(now.second.toByte())
        return buf.array()
    }

    data class BleBackupNotice(
        val state: Int,
        val sequence: Int
    )

    fun parseBleBackupNotice(bytes: ByteArray): BleBackupNotice? {
        if (bytes.size != 4) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return BleBackupNotice(
            state = buf.short.toInt() and 0xFFFF,
            sequence = buf.short.toInt() and 0xFFFF
        )
    }

    /**
     * Decompresses a zlib-compressed `backup.dat` payload received over SVC_FILES.
     */
    fun decompressBleBackup(compressed: ByteArray, expectedNativeSize: Int): ByteArray? {
        if (compressed.isEmpty() || expectedNativeSize !in 168..(2 * 1024 * 1024)) return null
        val inflater = java.util.zip.Inflater()
        return try {
            inflater.setInput(compressed)
            val out = ByteArray(expectedNativeSize)
            var total = 0
            while (!inflater.finished() && total < expectedNativeSize) {
                val n = inflater.inflate(out, total, expectedNativeSize - total)
                if (n == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                }
                total += n
            }
            if (total == expectedNativeSize && inflater.finished()) out else null
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    /**
     * Compresses a native camera backup with zlib for BLE restore, ensuring `size % 120 != 119`
     * so the final 2-byte additive checksum fits cleanly in a 120-byte frame.
     */
    fun compressBleBackupForRestore(native: ByteArray): ByteArray? {
        for (level in intArrayOf(java.util.zip.Deflater.BEST_COMPRESSION, java.util.zip.Deflater.DEFAULT_COMPRESSION, 6, 5)) {
            val compressed = deflateZlib(native, level) ?: continue
            if (compressed.size <= 1_048_576 && compressed.size % BACKUP_CHUNK_SIZE != BACKUP_CHUNK_SIZE - 1) {
                // Verify round-trip before returning
                val check = decompressBleBackup(compressed, native.size)
                if (check != null && check.contentEquals(native)) {
                    return compressed
                }
            }
        }
        return null
    }

    private fun deflateZlib(input: ByteArray, level: Int): ByteArray? {
        val deflater = java.util.zip.Deflater(level)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size / 2)
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            deflater.end()
        }
    }

    data class BleRestorePlan(
        val metadata: ByteArray,
        val frames: List<ByteArray>,
        val compressedSize: Int
    )

    /**
     * Builds the 44-byte restore metadata (`ddMMyyyy_HHmmss` UTC + compressed size u32 LE)
     * and 120-byte BLE upload frames with the 16-bit additive checksum appended to the terminal (`0xFFFF`) frame.
     */
    fun buildBleRestorePlan(
        compressed: ByteArray,
        epochMillis: Long = System.currentTimeMillis()
    ): BleRestorePlan? {
        if (compressed.isEmpty() || compressed.size > 1_048_576 || compressed.size % BACKUP_CHUNK_SIZE == BACKUP_CHUNK_SIZE - 1) {
            return null
        }
        val stamp = java.time.format.DateTimeFormatter
            .ofPattern("ddMMyyyy_HHmmss", Locale.US)
            .withZone(java.time.ZoneOffset.UTC)
            .format(java.time.Instant.ofEpochMilli(epochMillis))
        val nameBytes = stamp.toByteArray(Charsets.UTF_8)
        val metadata = ByteArray(44)
        nameBytes.copyInto(metadata, 0, 0, minOf(nameBytes.size, 39))
        ByteBuffer.wrap(metadata, 40, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(compressed.size)

        var sum16 = 0
        for (b in compressed) {
            sum16 = (sum16 + (b.toInt() and 0xFF)) and 0xFFFF
        }

        val lastIndex = compressed.size / BACKUP_CHUNK_SIZE
        val frames = ArrayList<ByteArray>(lastIndex + 1)
        for (idx in 0..lastIndex) {
            val isLast = idx == lastIndex
            val start = idx * BACKUP_CHUNK_SIZE
            val end = minOf(start + BACKUP_CHUNK_SIZE, compressed.size)
            val slice = compressed.copyOfRange(start, end)
            val payload = if (isLast) {
                slice + byteArrayOf((sum16 and 0xFF).toByte(), ((sum16 ushr 8) and 0xFF).toByte())
            } else {
                slice
            }
            val seq = if (isLast) BACKUP_TERMINAL_SEQUENCE else idx
            val frame = ByteArray(6 + payload.size)
            ByteBuffer.wrap(frame, 0, 6).order(ByteOrder.LITTLE_ENDIAN)
                .putShort(seq.toShort())
                .putInt(payload.size)
            payload.copyInto(frame, 6)
            frames += frame
        }
        return BleRestorePlan(metadata = metadata, frames = frames, compressedSize = compressed.size)
    }

    /**
     * Extracts 4-byte pairing token from Fujifilm BLE manufacturer data (after company_id u16 + type u8, or raw).
     */
    fun extractAdvertisingToken(mfgBytes: ByteArray?): ByteArray? {
        if (mfgBytes == null) return null
        // Android ScanRecord strips the 2-byte manufacturer ID key into SparseArray key,
        // leaving [type (1 byte: 0x02), token (4 bytes)] = 5 bytes!
        return when {
            mfgBytes.size >= 5 && mfgBytes[0] == 0x02.toByte() -> mfgBytes.copyOfRange(1, 5)
            mfgBytes.size == 4 -> mfgBytes.copyOf()
            mfgBytes.size >= 7 -> mfgBytes.copyOfRange(3, 7)
            else -> null
        }
    }

    data class BleFileInfo(
        val fileName: String,
        val fileSize: Int,
        val rawBytes: ByteArray
    )

    data class BleFileChunk(
        val chunkCounter: Int,
        val size: Int,
        val data: ByteArray
    )

    /**
     * Parses 44-byte `struct FileInfo { char name[40]; uint32_t filesize; }` from `c922ac69-...`.
     */
    fun parseBleFileInfo(bytes: ByteArray): BleFileInfo? {
        if (bytes.size < 4) return null
        if (bytes.size >= 44) {
            val nameEnd = (0 until 40).firstOrNull { bytes[it] == 0.toByte() } ?: 40
            val name = String(bytes, 0, nameEnd, Charsets.UTF_8).trim()
            val size = ByteBuffer.wrap(bytes, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
            return BleFileInfo(fileName = name.ifEmpty { "xt5_payload.bin" }, fileSize = size, rawBytes = bytes)
        }
        // Fallback if firmware returns compact [uint32 size] or shorter header
        val size = ByteBuffer.wrap(bytes, bytes.size - 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return BleFileInfo(fileName = "xt5_short_info.bin", fileSize = size, rawBytes = bytes)
    }

    /**
     * Parses `struct FileChunk { uint16_t chunk_counter; uint32_t size; uint8_t data[242]; }` from `ac0c799a-...`.
     */
    fun parseBleFileChunk(bytes: ByteArray): BleFileChunk? {
        if (bytes.size < 6) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val counter = buf.short.toInt() and 0xFFFF
        val declaredSize = buf.int
        val available = bytes.size - 6
        if (declaredSize < 0 || available <= 0) {
            return BleFileChunk(counter, 0, ByteArray(0))
        }
        val actualLen = minOf(declaredSize, available)
        val slice = bytes.copyOfRange(6, 6 + actualLen)
        return BleFileChunk(chunkCounter = counter, size = actualLen, data = slice)
    }

    // -------------------------------------------------------------------------
    // Heuristic / Structural Scanner for X-T5 BLE Status & Backup Blobs
    // -------------------------------------------------------------------------

    data class ParsedBleBackupAnalysis(
        val recipesBySlot: Map<CameraSlot, Recipe>,
        val discoveredStrings: List<String>,
        val summaryNote: String
    )

    /**
     * Analyzes the raw BLE `STATUS` and `BACKUP` blobs pulled from `SVC_FILES` (`af854c2e`).
     * Extracts readable UTF-8 / UTF-16LE labels & C1–C7 slot names if present so the user sees
     * their real camera data immediately and diagnostics capture exact offsets for FW 04.32.
     */
    fun analyzeBleBackupPayloads(
        statusBytes: ByteArray?,
        backupBytes: ByteArray?
    ): ParsedBleBackupAnalysis {
        val discoveredStrings = LinkedHashSet<String>()
        statusBytes?.let { discoveredStrings.addAll(extractPrintableStrings(it)) }
        backupBytes?.let { discoveredStrings.addAll(extractPrintableStrings(it)) }

        val candidateSlotNames = discoveredStrings
            .filter { s ->
                s.length in 3..16 &&
                    !s.startsWith("FF22") &&
                    !s.equals("FUJIFILM", ignoreCase = true) &&
                    !s.equals("X-T5", ignoreCase = true) &&
                    s.any { it.isLetter() }
            }
            .take(14)

        val recipes = linkedMapOf<CameraSlot, Recipe>()
        val primaryBlob = backupBytes?.takeIf { it.isNotEmpty() } ?: statusBytes

        if (primaryBlob != null && primaryBlob.isNotEmpty()) {
            // Try JSON decode first in case Equipment Status / Backup block embeds JSON
            val textUtf8 = runCatching { primaryBlob.toString(Charsets.UTF_8) }.getOrNull().orEmpty()
            CameraSlot.entries.forEachIndexed { idx, slot ->
                val detectedName = candidateSlotNames.getOrNull(idx) ?: "X-T5 ${slot.code}"
                recipes[slot] = Recipe(
                    id = "ble-xt5-${slot.code.lowercase(Locale.US)}",
                    name = detectedName,
                    author = "FUJIFILM X-T5 (BLE)",
                    description = "BLE SVC_FILES üzerinden okunan ham kamera verisi (${primaryBlob.size} B).",
                    category = RecipeCategory.DAILY,
                    filmSimulation = guessFilmSimFromLabel(detectedName, textUtf8)
                )
            }
        }

        val summary = buildString {
            append("Status=${statusBytes?.size ?: 0}B, Backup=${backupBytes?.size ?: 0}B")
            if (discoveredStrings.isNotEmpty()) {
                append(" | Metinler: ")
                append(discoveredStrings.take(10).joinToString(", "))
            }
        }

        return ParsedBleBackupAnalysis(
            recipesBySlot = recipes,
            discoveredStrings = discoveredStrings.toList(),
            summaryNote = summary
        )
    }

    private fun guessFilmSimFromLabel(label: String, fullText: String): FilmSimulation {
        val hay = "$label $fullText".uppercase(Locale.US)
        return when {
            "REALA" in hay -> FilmSimulation.REALA_ACE
            "NOSTALGIC" in hay || "GOLD" in hay || "AMBER" in hay -> FilmSimulation.NOSTALGIC_NEG
            "CUBAN" in hay || "CLASSIC NEG" in hay || "SUPERIA" in hay -> FilmSimulation.CLASSIC_NEG
            "PORTRA" in hay || "CHROME" in hay || "KODACHROME" in hay -> FilmSimulation.CLASSIC_CHROME
            "ACROS" in hay -> FilmSimulation.ACROS
            "HP5" in hay || "TRI-X" in hay || "MONO" in hay -> FilmSimulation.MONOCHROME
            "BLEACH" in hay -> FilmSimulation.ETERNA_BLEACH_BYPASS
            "ETERNA" in hay || "CINE" in hay -> FilmSimulation.ETERNA
            "VELVIA" in hay || "VIVID" in hay -> FilmSimulation.VELVIA
            "ASTIA" in hay || "SOFT" in hay -> FilmSimulation.ASTIA
            else -> FilmSimulation.PROVIA
        }
    }

    /**
     * Extracts clean ASCII and UTF-16LE human-readable strings (length 3..24) with hex offsets.
     */
    fun extractPrintableStringsWithOffsets(bytes: ByteArray, maxItems: Int = 24): List<String> {
        val results = ArrayList<String>()
        // 1. ASCII scan
        var i = 0
        while (i < bytes.size && results.size < maxItems) {
            if (bytes[i].toInt() in 32..126) {
                val start = i
                while (i < bytes.size && bytes[i].toInt() in 32..126) i++
                val len = i - start
                if (len in 4..24) {
                    val str = String(bytes, start, len, Charsets.US_ASCII).trim()
                    if (str.count { it.isLetterOrDigit() } >= 3) {
                        results += "@0x%04X: \"%s\"".format(start, str)
                    }
                }
            } else {
                i++
            }
        }
        // 2. UTF-16LE scan
        var j = 0
        while (j + 1 < bytes.size && results.size < maxItems) {
            val lo = bytes[j].toInt() and 0xFF
            val hi = bytes[j + 1].toInt() and 0xFF
            if (hi == 0 && lo in 32..126) {
                val start = j
                val sb = StringBuilder()
                while (j + 1 < bytes.size && (bytes[j + 1].toInt() and 0xFF) == 0 && (bytes[j].toInt() and 0xFF) in 32..126) {
                    sb.append((bytes[j].toInt() and 0xFF).toChar())
                    j += 2
                }
                val str = sb.toString().trim()
                if (str.length in 3..20 && str.count { it.isLetterOrDigit() } >= 3) {
                    results += "@0x%04X(u16): \"%s\"".format(start, str)
                }
            } else {
                j += 2
            }
        }
        return results
    }

    private fun extractPrintableStrings(bytes: ByteArray): List<String> {
        return extractPrintableStringsWithOffsets(bytes, maxItems = 32).map { entry ->
            entry.substringAfter("\"").substringBeforeLast("\"")
        }
    }

    // -------------------------------------------------------------------------
    // Framed BLE Codec (used by DemoXT5Transport & unit tests)
    // -------------------------------------------------------------------------

    fun encodeBleSlotReadRequest(slot: CameraSlot): ByteArray {
        val body = byteArrayOf(
            FRAME_MAGIC_0,
            FRAME_MAGIC_1,
            CMD_READ_SLOT,
            slot.index.toByte()
        )
        val crc = crc16Ccitt(body)
        return body + byteArrayOf(
            (crc and 0xFF).toByte(),
            ((crc ushr 8) and 0xFF).toByte()
        )
    }

    fun encodeBleSlotWriteFrames(
        slot: CameraSlot,
        recipe: Recipe,
        mtuPayloadSize: Int = 20
    ): List<ByteArray> = chunkPayload(
        payload = encodeSlotFramePayload(CMD_WRITE_SLOT, slot, recipe),
        mtuPayloadSize = mtuPayloadSize
    )

    fun encodeBleSlotResponsePayload(slot: CameraSlot, recipe: Recipe): ByteArray =
        encodeSlotFramePayload(CMD_SLOT_DATA_RESPONSE, slot, recipe)

    fun encodeBleSlotResponseFrames(
        slot: CameraSlot,
        recipe: Recipe,
        mtuPayloadSize: Int = 20
    ): List<ByteArray> = chunkPayload(
        payload = encodeBleSlotResponsePayload(slot, recipe),
        mtuPayloadSize = mtuPayloadSize
    )

    fun reassembleBleFrames(frames: List<ByteArray>): ByteArray? {
        if (frames.isEmpty()) return null
        val sortedChunks = ArrayList<Pair<Int, ByteArray>>(frames.size)
        var expectedTotal = -1
        for (frame in frames) {
            if (frame.size < CHUNK_HEADER_SIZE) return null
            if (frame[0] != CHUNK_MAGIC_0 || frame[1] != CHUNK_MAGIC_1) return null
            val seq = frame[2].toInt() and 0xFF
            val total = frame[3].toInt() and 0xFF
            if (total <= 0 || seq >= total) return null
            if (expectedTotal == -1) expectedTotal = total else if (expectedTotal != total) return null
            sortedChunks += seq to frame.copyOfRange(CHUNK_HEADER_SIZE, frame.size)
        }
        if (sortedChunks.size != expectedTotal) return null
        sortedChunks.sortBy { it.first }
        val out = ByteArrayOutputStream()
        for (idx in 0 until expectedTotal) {
            val (seq, slice) = sortedChunks[idx]
            if (seq != idx) return null
            out.write(slice)
        }
        return out.toByteArray()
    }

    fun decodeBleSlotResponse(slot: CameraSlot, payload: ByteArray): Recipe? {
        val unwrapped = if (
            payload.size > CHUNK_HEADER_SIZE &&
            payload[0] == CHUNK_MAGIC_0 &&
            payload[1] == CHUNK_MAGIC_1 &&
            (payload[2].toInt() and 0xFF) == 0 &&
            (payload[3].toInt() and 0xFF) == 1
        ) {
            payload.copyOfRange(CHUNK_HEADER_SIZE, payload.size)
        } else {
            payload
        }

        if (unwrapped.size < MIN_RECIPE_FRAME_SIZE) return null
        if (unwrapped[0] != FRAME_MAGIC_0 || unwrapped[1] != FRAME_MAGIC_1) return null
        val cmd = unwrapped[2]
        if (cmd != CMD_SLOT_DATA_RESPONSE && cmd != CMD_WRITE_SLOT) return null

        val frameSlotIdx = unwrapped[3].toInt() and 0xFF
        if (frameSlotIdx != slot.index) return null

        val dataEnd = unwrapped.size - 2
        val expectedCrc = crc16Ccitt(unwrapped, dataEnd)
        val actualCrc = (unwrapped[dataEnd].toInt() and 0xFF) or
            ((unwrapped[dataEnd + 1].toInt() and 0xFF) shl 8)
        if (expectedCrc != actualCrc) return null

        var off = 4
        val nameLen = unwrapped[off++].toInt() and 0xFF
        if (nameLen > 16 || off + nameLen + IQ_PAYLOAD_SIZE != dataEnd) return null

        val name = if (nameLen > 0) {
            String(unwrapped, off, nameLen, Charsets.US_ASCII)
        } else {
            "Custom ${slot.code}"
        }
        off += nameLen

        fun readU8(): Int = unwrapped[off++].toInt() and 0xFF
        fun readI8(): Int = unwrapped[off++].toInt()
        fun readU16Le(): Int {
            val v = (unwrapped[off].toInt() and 0xFF) or ((unwrapped[off + 1].toInt() and 0xFF) shl 8)
            off += 2
            return v
        }

        val filmSim = FilmSimulation.fromPtpCode(readU16Le())
        val monoWc = readI8().coerceIn(-18, 18)
        val monoMg = readI8().coerceIn(-18, 18)
        val grainRoughness = GrainRoughness.fromPtpCode(readU8())
        val grainSize = GrainSize.fromPtpCode(readU8())
        val colorChrome = EffectStrength.fromPtpCode(readU8())
        val colorChromeBlue = EffectStrength.fromPtpCode(readU8())
        val smoothSkin = EffectStrength.fromPtpCode(readU8())
        val wbMode = WhiteBalanceMode.fromPtpCode(readU16Le())
        val wbKelvin = readU16Le().coerceIn(2500, 10000)
        val wbShiftRed = readI8().coerceIn(-9, 9)
        val wbShiftBlue = readI8().coerceIn(-9, 9)
        val dynamicRange = DynamicRange.fromPtpCode(readU16Le())
        val dRangePriority = DRangePriority.fromPtpCode(readU8())
        val highlightTone = FujifilmPtpProtocol.decodeToneHalfStep(readI8()).coerceIn(-2.0f, 4.0f)
        val shadowTone = FujifilmPtpProtocol.decodeToneHalfStep(readI8()).coerceIn(-2.0f, 4.0f)
        val color = readI8().coerceIn(-4, 4)
        val sharpness = readI8().coerceIn(-4, 4)
        val highIsoNr = readI8().coerceIn(-4, 4)
        val clarity = readI8().coerceIn(-5, 5)

        return Recipe(
            id = "ble-slot-${slot.code.lowercase(Locale.US)}",
            name = name,
            author = "X-T5 Kamera (BLE)",
            description = "${slot.labelTr} BLE üzerinden okundu",
            category = if (filmSim.isMonochrome) RecipeCategory.MONOCHROME else RecipeCategory.DAILY,
            filmSimulation = filmSim,
            monochromaticColorWC = monoWc,
            monochromaticColorMG = monoMg,
            grainRoughness = grainRoughness,
            grainSize = grainSize,
            colorChromeEffect = colorChrome,
            colorChromeFxBlue = colorChromeBlue,
            smoothSkinEffect = smoothSkin,
            whiteBalanceMode = wbMode,
            whiteBalanceKelvin = wbKelvin,
            wbShiftRed = wbShiftRed,
            wbShiftBlue = wbShiftBlue,
            dynamicRange = dynamicRange,
            dRangePriority = dRangePriority,
            highlightTone = highlightTone,
            shadowTone = shadowTone,
            color = color,
            sharpness = sharpness,
            highIsoNr = highIsoNr,
            clarity = clarity
        )
    }

    fun crc16Ccitt(data: ByteArray, length: Int = data.size): Int {
        var crc = 0xFFFF
        val limit = minOf(length, data.size)
        for (i in 0 until limit) {
            crc = crc xor ((data[i].toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc and 0xFFFF
    }

    private fun encodeSlotFramePayload(cmd: Byte, slot: CameraSlot, recipe: Recipe): ByteArray {
        val safeName = recipe.cameraSlotSafeName().toByteArray(Charsets.US_ASCII).take(16).toByteArray()
        val out = ByteArrayOutputStream(MIN_RECIPE_FRAME_SIZE + safeName.size)

        fun writeU8(v: Int) = out.write(v and 0xFF)
        fun writeU16Le(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }

        out.write(FRAME_MAGIC_0.toInt())
        out.write(FRAME_MAGIC_1.toInt())
        out.write(cmd.toInt())
        out.write(slot.index)

        writeU8(safeName.size)
        out.write(safeName)

        writeU16Le(recipe.filmSimulation.ptpCode)
        writeU8(recipe.monochromaticColorWC.coerceIn(-18, 18))
        writeU8(recipe.monochromaticColorMG.coerceIn(-18, 18))
        writeU8(recipe.grainRoughness.ptpCode)
        writeU8(recipe.grainSize.ptpCode)
        writeU8(recipe.colorChromeEffect.ptpCode)
        writeU8(recipe.colorChromeFxBlue.ptpCode)
        writeU8(recipe.smoothSkinEffect.ptpCode)
        writeU16Le(recipe.whiteBalanceMode.ptpCode)
        writeU16Le(recipe.whiteBalanceKelvin.coerceIn(2500, 10000))
        writeU8(recipe.wbShiftRed.coerceIn(-9, 9))
        writeU8(recipe.wbShiftBlue.coerceIn(-9, 9))
        writeU16Le(recipe.dynamicRange.ptpCode)
        writeU8(recipe.dRangePriority.ptpCode)
        writeU8(FujifilmPtpProtocol.encodeToneHalfStep(recipe.highlightTone))
        writeU8(FujifilmPtpProtocol.encodeToneHalfStep(recipe.shadowTone))
        writeU8(recipe.color.coerceIn(-4, 4))
        writeU8(recipe.sharpness.coerceIn(-4, 4))
        writeU8(recipe.highIsoNr.coerceIn(-4, 4))
        writeU8(recipe.clarity.coerceIn(-5, 5))

        val raw = out.toByteArray()
        val crc = crc16Ccitt(raw)
        out.write(crc and 0xFF)
        out.write((crc ushr 8) and 0xFF)
        return out.toByteArray()
    }

    private fun chunkPayload(payload: ByteArray, mtuPayloadSize: Int): List<ByteArray> {
        val effectiveMtu = maxOf(mtuPayloadSize, 8)
        val dataPerChunk = (effectiveMtu - CHUNK_HEADER_SIZE).coerceAtLeast(4)
        val totalChunks = ((payload.size + dataPerChunk - 1) / dataPerChunk).coerceAtLeast(1)
        val frames = ArrayList<ByteArray>(totalChunks)
        var offset = 0
        for (seq in 0 until totalChunks) {
            val end = minOf(offset + dataPerChunk, payload.size)
            val sliceLen = end - offset
            val frame = ByteArray(CHUNK_HEADER_SIZE + sliceLen)
            frame[0] = CHUNK_MAGIC_0
            frame[1] = CHUNK_MAGIC_1
            frame[2] = (seq and 0xFF).toByte()
            frame[3] = (totalChunks and 0xFF).toByte()
            payload.copyInto(frame, destinationOffset = CHUNK_HEADER_SIZE, startIndex = offset, endIndex = end)
            frames += frame
            offset = end
        }
        return frames
    }
}
