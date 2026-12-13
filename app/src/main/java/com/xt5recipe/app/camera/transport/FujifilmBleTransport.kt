package com.xt5recipe.app.camera.transport

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.xt5recipe.app.camera.CameraTransport
import com.xt5recipe.app.camera.protocol.FujifilmBleProtocol
import com.xt5recipe.app.camera.protocol.XT5BleBackupCodec
import com.xt5recipe.app.camera.protocol.toHexString
import com.xt5recipe.app.domain.model.BleGattProfileSummary
import com.xt5recipe.app.domain.model.CameraDeviceInfo
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.LogDirection
import com.xt5recipe.app.domain.model.ProtocolLogEntry
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TransportType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure Bluetooth Low Energy (GATT) transport for Fujifilm X-T5 (FW 04.xx+).
 *
 * Implements the genuine reverse-engineered Fujifilm XApp BLE stack:
 * 1. OS BLE Bonding + Secure Pairing (`123d8f06`: read 4B from `f557d96b`, set byte[3]=0x20, write back,
 *    write client name `"XT5Studio"` to `85b9163e`), plus legacy `91f1de68` 4-byte token fallback.
 * 2. Full CCCD indication/notification subscriptions + automatic 7-byte `fujifilm_time_t` response
 *    on `b9bfd37f` when `f9150137` notifies.
 * 3. Pure-BLE Equipment Status & Camera Settings Backup download via `SVC_SHUTTER` (`6514eb81`) and
 *    `SVC_FILES` (`af854c2e`: `7f3400fe` max chunk size -> `c922ac69` FileInfo -> `ac0c799a` FileChunk stream).
 */
class FujifilmBleTransport(
    private val context: Context
) : CameraTransport {

    override val type: TransportType = TransportType.BLUETOOTH_LE

    private val _logs = MutableSharedFlow<ProtocolLogEntry>(extraBufferCapacity = 256)
    override val logs: Flow<ProtocolLogEntry> = _logs.asSharedFlow()

    private val _unexpectedDisconnects = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val unexpectedDisconnects: Flow<String> = _unexpectedDisconnects.asSharedFlow()

    private val _discoveredGattServices = MutableStateFlow<List<BleGattProfileSummary>>(emptyList())
    override val discoveredGattServices: StateFlow<List<BleGattProfileSummary>> =
        _discoveredGattServices.asStateFlow()

    private val transportScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionMutex = Mutex()
    private val gattIoMutex = Mutex()

    private val scannedTokens = ConcurrentHashMap<String, ByteArray>()
    private val cachedSlots = ConcurrentHashMap<CameraSlot, SlotAssignment>()

    @Volatile
    private var lastRawBackupBytes: ByteArray? = null

    @Volatile
    private var connectedAtMs: Long = 0L

    @Volatile
    private var isSecureSession: Boolean = true

    @Volatile
    private var cachedWifiSsid: String? = null

    @Volatile
    private var cachedWifiPassword: String? = null

    @Volatile
    private var bluetoothGatt: BluetoothGatt? = null

    @Volatile
    private var negotiatedMtu: Int = DEFAULT_MTU

    @Volatile
    private var connectedCamera: DiscoveredCamera? = null

    @Volatile
    private var pendingConnectDeferred: CompletableDeferred<Result<Unit>>? = null

    @Volatile
    private var pendingConnectStatus: Int = BluetoothGatt.GATT_SUCCESS

    @Volatile
    private var pendingWriteDeferred: CompletableDeferred<Int>? = null

    @Volatile
    private var pendingDescriptorDeferred: CompletableDeferred<Int>? = null

    @Volatile
    private var pendingReadDeferred: CompletableDeferred<Pair<Int, ByteArray>>? = null

    private val pendingTimeSync = AtomicBoolean(false)
    private val prepStatusChannel = Channel<Pair<UUID, ByteArray>>(capacity = 16)
    private val backupNoticeChannel = Channel<FujifilmBleProtocol.BleBackupNotice>(capacity = 64)

    private fun bluetoothAdapter(): BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    private fun tokenPrefs() =
        context.getSharedPreferences("xt5_ble_tokens", Context.MODE_PRIVATE)

    fun hasBleScanPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }

    fun hasBleConnectPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    override suspend fun scanDevices(timeoutMs: Long): List<DiscoveredCamera> =
        withContext(Dispatchers.IO) {
            val adapter = bluetoothAdapter()
            if (adapter == null || !adapter.isEnabled) {
                log(LogDirection.WARN, "Bluetooth adaptörü kapalı veya desteklenmiyor.")
                return@withContext emptyList()
            }
            if (!hasBleScanPermission()) {
                log(LogDirection.ERROR, "BLE taraması için BLUETOOTH_SCAN / Konum izni verilmedi.")
                return@withContext emptyList()
            }

            val scanner = adapter.bluetoothLeScanner
            if (scanner == null) {
                log(LogDirection.ERROR, "Android BLE Scanner başlatılamadı.")
                return@withContext emptyList()
            }

            val found = ConcurrentHashMap<String, DiscoveredCamera>()

            // Also include already-bonded Fujifilm cameras in case camera is in standby/connected mode
            includeBondedFujifilmDevices(adapter, found)

            val scanCallback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    handleScanResult(result, found)
                }

                override fun onBatchScanResults(results: MutableList<ScanResult>) {
                    results.forEach { handleScanResult(it, found) }
                }

                override fun onScanFailed(errorCode: Int) {
                    log(LogDirection.ERROR, "BLE tarama hatası (kod=$errorCode)")
                }
            }

            log(LogDirection.INFO, "BLE taraması başlatılıyor (${timeoutMs} ms)...")
            val started = startLeScanSafely(scanner, scanCallback)
            if (!started) return@withContext found.values.toList()

            try {
                delay(timeoutMs.coerceIn(1000L, 20_000L))
            } finally {
                stopLeScanSafely(scanner, scanCallback)
            }

            val sorted = found.values.sortedWith(
                compareByDescending<DiscoveredCamera> { it.isFujifilmLikely }
                    .thenByDescending { it.rssi ?: Int.MIN_VALUE }
                    .thenBy { it.name }
            )
            log(
                LogDirection.INFO,
                "BLE taraması tamamlandı: ${sorted.size} cihaz bulundu " +
                    "(${sorted.count { it.isFujifilmLikely }} Fujifilm adayı)."
            )
            sorted
        }

    @SuppressLint("MissingPermission")
    private fun includeBondedFujifilmDevices(
        adapter: BluetoothAdapter,
        found: ConcurrentHashMap<String, DiscoveredCamera>
    ) {
        if (!hasBleConnectPermission()) return
        runCatching {
            adapter.bondedDevices?.forEach { dev ->
                val name = dev.name?.takeIf { it.isNotBlank() } ?: return@forEach
                val addr = dev.address ?: return@forEach
                if (FujifilmBleProtocol.isLikelyFujifilmDevice(name, emptySet())) {
                    found.putIfAbsent(
                        addr,
                        DiscoveredCamera(
                            id = "ble-$addr",
                            name = name,
                            address = addr,
                            transport = TransportType.BLUETOOTH_LE,
                            rssi = null,
                            isFujifilmLikely = true,
                            subtitle = "Eşleşmiş Fujifilm Kamera (Bonded)"
                        )
                    )
                }
            }
        }
    }

    private fun handleScanResult(
        result: ScanResult,
        found: ConcurrentHashMap<String, DiscoveredCamera>
    ) {
        val device = result.device ?: return
        val address = device.address ?: return
        val record = result.scanRecord

        val serviceUuids: List<UUID> = record?.serviceUuids?.map { it.uuid }.orEmpty()
        val manufacturerIds = LinkedHashSet<Int>()
        record?.manufacturerSpecificData?.let { sparse ->
            for (i in 0 until sparse.size()) {
                val mfgId = sparse.keyAt(i)
                manufacturerIds += mfgId
                val mfgBytes = sparse.valueAt(i)
                val token = FujifilmBleProtocol.extractAdvertisingToken(mfgBytes)
                if (token != null && token.size == 4) {
                    scannedTokens[address] = token
                    saveTokenForAddress(address, token)
                }
            }
        }

        val advertisedName = record?.deviceName?.takeIf { it.isNotBlank() }
            ?: safeReadDeviceName(device)?.takeIf { it.isNotBlank() }
        val hasFujiService = serviceUuids.any { it in FujifilmBleProtocol.FUJI_KNOWN_SERVICE_UUIDS }
        if (advertisedName == null && !hasFujiService) return

        val displayName = advertisedName ?: "FUJIFILM Camera"
        val isFuji = FujifilmBleProtocol.isLikelyFujifilmDevice(
            name = displayName,
            manufacturerIds = manufacturerIds,
            serviceUuids = serviceUuids
        )
        val bonded = safeReadBondState(device) == BluetoothDevice.BOND_BONDED
        val subtitleParts = buildList {
            if (isFuji) add("Fujifilm") else add("BLE Cihaz")
            if (bonded) add("Eşleşmiş")
            if (scannedTokens.containsKey(address)) add("Eşleşme Modu Aktif")
            if (manufacturerIds.isNotEmpty()) {
                add("Mfg: " + manufacturerIds.joinToString(",") { "0x%04X".format(it and 0xFFFF) })
            }
        }

        found[address] = DiscoveredCamera(
            id = "ble-$address",
            name = displayName,
            address = address,
            transport = TransportType.BLUETOOTH_LE,
            rssi = result.rssi,
            isFujifilmLikely = isFuji,
            subtitle = subtitleParts.joinToString(" • ")
        )
    }

    override suspend fun connect(camera: DiscoveredCamera): Result<CameraDeviceInfo> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                val adapter = bluetoothAdapter()
                if (adapter == null || !adapter.isEnabled) {
                    return@withContext Result.failure(IllegalStateException("Bluetooth adaptörü kapalı."))
                }
                if (!hasBleConnectPermission()) {
                    return@withContext Result.failure(SecurityException("BLUETOOTH_CONNECT izni verilmedi."))
                }

                closeGattInternal()

                val remoteDevice = try {
                    adapter.getRemoteDevice(camera.address)
                } catch (e: IllegalArgumentException) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Geçersiz BLE MAC adresi: ${camera.address}", e)
                    )
                }

                // Step 1: Connect GATT first (with automatic retry on Android GATT status 133),
                // negotiate MTU 517, and discover services BEFORE bonding (matches Fujifilm XApp flow).
                val initialBond = safeReadBondState(remoteDevice)
                log(
                    LogDirection.INFO,
                    "BLE bağlantı başlatılıyor: ${camera.name} (${camera.address}) | Bond=$initialBond"
                )
                connectedCamera = camera
                var gatt: BluetoothGatt? = null
                var lastConnectError = "BLE bağlantı ve GATT keşfi başarısız."

                for (attempt in 0..MAX_133_RETRIES) {
                    if (attempt > 0) {
                        log(LogDirection.WARN, "GATT status=133 yeniden deneniyor ($attempt/$MAX_133_RETRIES)...")
                        delay(RETRY_133_DELAY_MS)
                    }
                    val readyDeferred = CompletableDeferred<Result<Unit>>()
                    pendingConnectDeferred = readyDeferred
                    pendingConnectStatus = BluetoothGatt.GATT_SUCCESS
                    negotiatedMtu = DEFAULT_MTU

                    val candidate = connectGattSafely(remoteDevice)
                    if (candidate == null) {
                        pendingConnectDeferred = null
                        return@withContext Result.failure(
                            IllegalStateException("BluetoothGatt bağlantısı başlatılamadı.")
                        )
                    }
                    bluetoothGatt = candidate

                    val connectResult = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
                        readyDeferred.await()
                    }
                    pendingConnectDeferred = null

                    if (connectResult != null && connectResult.isSuccess) {
                        gatt = candidate
                        break
                    }

                    lastConnectError = connectResult?.exceptionOrNull()?.message
                        ?: "BLE bağlantı ve GATT keşfi zaman aşımına uğradı."
                    val shouldRetry133 = pendingConnectStatus == GATT_ERROR_133 && attempt < MAX_133_RETRIES
                    closeGattInternal()
                    if (!shouldRetry133) {
                        log(LogDirection.ERROR, lastConnectError)
                        return@withContext Result.failure(IllegalStateException(lastConnectError))
                    }
                }

                val activeGatt = gatt
                    ?: return@withContext Result.failure(IllegalStateException(lastConnectError))

                // Step 2: Execute Fujifilm X-T5 BLE Pairing Handshake (Secure 123d8f06 or Legacy 91f1de68)
                val handshakeRes = performFujifilmHandshake(activeGatt, remoteDevice)
                if (handshakeRes.isFailure) {
                    val err = handshakeRes.exceptionOrNull()!!
                    log(LogDirection.ERROR, "X-T5 BLE el sıkışma hatası: ${err.message}")
                    closeGattInternal()
                    return@withContext Result.failure(err)
                }

                // Step 3: Subscribe to all X-T5 Indications & Notifications, write default geotag interval (0A 00),
                // and send the 23-byte geotag keepalive + time sync packet to keep the BLE session alive!
                subscribeToFujifilmNotifications(activeGatt, isSecureSession)
                if (isSecureSession) {
                    activeGatt.getService(FujifilmBleProtocol.FUJI_NOTX_SERVICE_UUID)
                        ?.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_GEOTAG_INTERVAL_UUID)
                        ?.let { geoIntChar ->
                            val st = writeCharacteristicAndAwait(
                                activeGatt,
                                geoIntChar,
                                FujifilmBleProtocol.DEFAULT_GEOTAG_INTERVAL_BYTES,
                                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                            )
                            log(
                                LogDirection.TX,
                                "Geotag aralığı (c95d91ae) yazıldı: status=$st",
                                FujifilmBleProtocol.DEFAULT_GEOTAG_INTERVAL_BYTES.toHexString()
                            )
                        }
                }
                sendGeotagKeepalive(activeGatt)
                connectedAtMs = System.currentTimeMillis()

                // Verify the BLE link is still alive after handshake & subscriptions!
                if (bluetoothGatt !== activeGatt) {
                    return@withContext Result.failure(
                        IllegalStateException("X-T5 el sıkışma sırasında BLE bağlantısını kapattı. Lütfen tekrar deneyin.")
                    )
                }

                // Step 4: Read Camera Info, Firmware, Lens, and Wi-Fi credentials
                val friendlyName = readStringCharacteristic(
                    activeGatt,
                    FujifilmBleProtocol.GENERIC_ACCESS_SERVICE_UUID,
                    FujifilmBleProtocol.CHAR_DEVICE_NAME_UUID
                )
                val modelCode = readStringCharacteristic(
                    activeGatt,
                    FujifilmBleProtocol.DEVICE_INFORMATION_SERVICE_UUID,
                    FujifilmBleProtocol.CHAR_MODEL_NUMBER_UUID
                )
                val firmware = readStringCharacteristic(
                    activeGatt,
                    FujifilmBleProtocol.DEVICE_INFORMATION_SERVICE_UUID,
                    FujifilmBleProtocol.CHAR_FIRMWARE_REV_UUID
                ) ?: "04.xx"
                val serial = readStringCharacteristic(
                    activeGatt,
                    FujifilmBleProtocol.DEVICE_INFORMATION_SERVICE_UUID,
                    FujifilmBleProtocol.CHAR_SERIAL_NUMBER_UUID
                ) ?: camera.address
                val lensName = readStringCharacteristic(
                    activeGatt,
                    FujifilmBleProtocol.FUJI_LENS_SERVICE_UUID,
                    FujifilmBleProtocol.FUJI_CHAR_LENS_NAME_UUID
                )
                cachedWifiSsid = readStringCharacteristic(
                    activeGatt,
                    FujifilmBleProtocol.FUJI_NOTX_SERVICE_UUID,
                    FujifilmBleProtocol.FUJI_CHAR_CONTROL_NOTIFY_UUID
                )
                cachedWifiPassword = readStringCharacteristic(
                    activeGatt,
                    FujifilmBleProtocol.FUJI_NOTX_SERVICE_UUID,
                    FujifilmBleProtocol.FUJI_CHAR_WIFI_PASSWORD_UUID
                )
                val battery = readBatteryLevel(activeGatt)

                val displayModel = buildString {
                    append(friendlyName?.takeIf { it.isNotBlank() } ?: "FUJIFILM X-T5")
                    if (!lensName.isNullOrBlank()) {
                        append(" • ")
                        append(lensName)
                    } else if (!modelCode.isNullOrBlank() && friendlyName != modelCode) {
                        append(" ($modelCode)")
                    }
                }

                log(
                    LogDirection.INFO,
                    "X-T5 Secure BLE hazır: $displayModel | FW=$firmware | MTU=$negotiatedMtu | " +
                        "SVC_FILES=${activeGatt.getService(FujifilmBleProtocol.FUJI_FILES_SERVICE_UUID) != null} | " +
                        "SSID=${cachedWifiSsid ?: "-"}"
                )

                Result.success(
                    CameraDeviceInfo(
                        modelName = displayModel,
                        firmwareVersion = firmware,
                        serialNumber = serial,
                        transport = TransportType.BLUETOOTH_LE,
                        batteryPercent = battery,
                        supportedSlotCount = 7
                    )
                )
            }
        }

    /**
     * Executes the exact Fujifilm X-T5 Secure Pairing (`123d8f06-...`) or Legacy (`91f1de68-...`) handshake
     * from `libfuji/lib/bluetooth.c`.
     */
    private suspend fun performFujifilmHandshake(
        gatt: BluetoothGatt,
        remoteDevice: BluetoothDevice
    ): Result<Unit> {
        val legacyPairSvc = gatt.getService(FujifilmBleProtocol.FUJI_PRIMARY_SERVICE_UUID)
        val securePairSvc = gatt.getService(FujifilmBleProtocol.FUJI_SECURE_PAIR_SERVICE_UUID)

        if (securePairSvc != null && legacyPairSvc == null) {
            isSecureSession = true
            val initialBond = safeReadBondState(remoteDevice)
            log(LogDirection.INFO, "X-T5 Secure BLE servisi bulundu (123d8f06, bond=$initialBond)...")

            // Bond AFTER service discovery if not yet bonded
            if (initialBond != BluetoothDevice.BOND_BONDED) {
                val bonded = ensureDeviceBonded(remoteDevice)
                if (!bonded && safeReadBondState(remoteDevice) != BluetoothDevice.BOND_BONDED) {
                    return Result.failure(
                        IllegalStateException(
                            "Bluetooth eşleştirme onaylanmadı. Telefon ve kamera ekranındaki eşleştirme kodunu onaylayıp tekrar deneyin."
                        )
                    )
                }
            }

            val statusChar = securePairSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_SECURE_STATUS_UUID)
                ?: return Result.failure(IllegalStateException("Secure status karakteristiği (f557d96b) bulunamadı."))

            val statusBytes = readCharacteristicBytesDirect(gatt, statusChar)
            if (statusBytes == null || statusBytes.size < 4) {
                return Result.failure(IllegalStateException("Secure status (f557d96b) okunamadı."))
            }
            log(LogDirection.RX, "SecureStatus (f557d96b) okundu", statusBytes.toHexString())

            // Always write back status[0..2] + 0x20 with response (matches XApp Secure handshake)
            val ack = statusBytes.copyOfRange(0, 3) + byteArrayOf(0x20)
            log(LogDirection.TX, "SecureStatus ACK yazılıyor", ack.toHexString())
            val ackStatus = writeCharacteristicAndAwait(
                gatt,
                statusChar,
                ack,
                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )
            if (ackStatus != BluetoothGatt.GATT_SUCCESS) {
                return Result.failure(
                    IllegalStateException("SecureStatus ACK reddedildi (GATT status=$ackStatus). Eski Bluetooth eşleşmesini kaldırıp tekrar eşleştirin.")
                )
            }

            if (bluetoothGatt !== gatt) {
                return Result.failure(IllegalStateException("X-T5 el sıkışma sırasında bağlantıyı kapattı."))
            }

            val idenChar = securePairSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_IDEN_UUID)
            if (idenChar != null) {
                val nameBytes = CLIENT_IDENTIFIER.toByteArray(Charsets.UTF_8)
                log(LogDirection.TX, "İstemci kimliği (85b9163e) yazılıyor: $CLIENT_IDENTIFIER", nameBytes.toHexString())
                val idenRes = writeCharacteristicAndAwait(
                    gatt,
                    idenChar,
                    nameBytes,
                    forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
                log(LogDirection.INFO, "İstemci kimliği yazma sonucu: status=$idenRes")
            }

            return Result.success(Unit)
        } else if (legacyPairSvc != null) {
            isSecureSession = false
            log(LogDirection.INFO, "Legacy Fujifilm Pairing servisi (91f1de68) kullanılıyor...")
            val pairChar = legacyPairSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_PAIRING_WRITE_UUID)
            val token = scannedTokens[remoteDevice.address] ?: loadTokenForAddress(remoteDevice.address)
            if (pairChar != null && token != null && token.size == 4) {
                log(LogDirection.TX, "BLE 4-byte eşleşme token yazılıyor", token.toHexString())
                val st = writeCharacteristicAndAwait(
                    gatt,
                    pairChar,
                    token,
                    forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
                if (st != BluetoothGatt.GATT_SUCCESS) {
                    return Result.failure(IllegalStateException("BLE token reddedildi (status=$st)."))
                }
            }
            val idenChar = legacyPairSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_IDEN_UUID)
            if (idenChar != null) {
                val clientBytes = CLIENT_IDENTIFIER.toByteArray(Charsets.UTF_8)
                writeCharacteristicAndAwait(
                    gatt,
                    idenChar,
                    clientBytes,
                    forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
            }
            return Result.success(Unit)
        }

        log(LogDirection.WARN, "Bilinen Fujifilm eşleşme servisi bulunamadı; doğrudan devam ediliyor.")
        return Result.success(Unit)
    }

    private suspend fun completeSecureStatusAck(
        gatt: BluetoothGatt,
        securePairSvc: android.bluetooth.BluetoothGattService,
        statusChar: BluetoothGattCharacteristic,
        readStatus: ByteArray
    ): Result<Unit> {
        log(LogDirection.RX, "SecureStatus (f557d96b) okundu", readStatus.toHexString())

        val ack = readStatus.copyOf(4)
        ack[3] = 0x20.toByte()
        log(
            LogDirection.TX,
            "SecureStatus ACK yazılıyor (byte[3]=0x20, props=${formatCharProps(statusChar.properties)})",
            ack.toHexString()
        )
        var ackRes = writeCharacteristicAndAwait(gatt, statusChar, ack)
        if (ackRes != BluetoothGatt.GATT_SUCCESS &&
            (statusChar.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
        ) {
            log(LogDirection.WARN, "SecureStatus DEFAULT yazma başarısız (status=$ackRes), NO_RESPONSE deneniyor...")
            ackRes = writeCharacteristicAndAwait(
                gatt,
                statusChar,
                ack,
                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            )
        }
        if (ackRes != BluetoothGatt.GATT_SUCCESS) {
            log(
                LogDirection.WARN,
                "SecureStatus ACK uyarısı (status=$ackRes) — zaten eşleşmiş/farklı modda olabilir, bağlantı devam ettiriliyor."
            )
        }

        val idenChar = securePairSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_IDEN_UUID)
        if (idenChar != null) {
            val nameBytes = CLIENT_IDENTIFIER.toByteArray(Charsets.UTF_8)
            log(
                LogDirection.TX,
                "İstemci kimliği (85b9163e, props=${formatCharProps(idenChar.properties)}) yazılıyor: $CLIENT_IDENTIFIER",
                nameBytes.toHexString()
            )
            val idenRes = writeCharacteristicAndAwait(gatt, idenChar, nameBytes)
            log(LogDirection.INFO, "İstemci kimliği yazma sonucu: status=$idenRes")
        }
        return Result.success(Unit)
    }

    @SuppressLint("MissingPermission")
    private suspend fun ensureDeviceBonded(device: BluetoothDevice): Boolean {
        if (!hasBleConnectPermission()) return false
        if (safeReadBondState(device) == BluetoothDevice.BOND_BONDED) return true

        val bondDeferred = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                val target: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (target?.address != device.address) return
                when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE)) {
                    BluetoothDevice.BOND_BONDED -> bondDeferred.complete(true)
                    BluetoothDevice.BOND_NONE -> {
                        val prev = intent.getIntExtra(
                            BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE,
                            BluetoothDevice.BOND_NONE
                        )
                        if (prev == BluetoothDevice.BOND_BONDING) {
                            bondDeferred.complete(false)
                        }
                    }
                }
            }
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )

        return try {
            val started = runCatching { device.createBond() }.getOrDefault(false)
            log(
                LogDirection.INFO,
                "OS Bluetooth Bond isteği gönderildi (started=$started) — telefon/kamera ekranındaki 'Eşleştir' onayını kabul edin."
            )
            if (!started && safeReadBondState(device) != BluetoothDevice.BOND_BONDING) {
                false
            } else {
                val ok = withTimeoutOrNull(25_000L) { bondDeferred.await() } ?: false
                log(LogDirection.INFO, "OS Bluetooth Bond sonucu: bonded=$ok")
                ok
            }
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    override suspend fun disconnect() {
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                if (bluetoothGatt != null) {
                    log(LogDirection.INFO, "BLE GATT bağlantısı kapatılıyor.")
                }
                closeGattInternal()
            }
        }
    }

    /**
     * Downloads the X-T5's compressed `backup.dat` over pure Bluetooth LE (`SVC_FILES` `af854c2e`),
     * decompresses it with zlib, and decodes all 7 real C1–C7 recipes using [XT5BleBackupCodec].
     */
    override suspend fun readAllSlots(): Result<Map<CameraSlot, SlotAssignment>> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                val gatt = bluetoothGatt
                    ?: return@withContext Result.failure(IllegalStateException("Aktif BLE bağlantısı yok."))
                if (!hasBleConnectPermission()) {
                    return@withContext Result.failure(SecurityException("BLUETOOTH_CONNECT izni eksik."))
                }

                flushPendingTimeSyncIfNeeded(gatt)

                val nativeBytes = downloadNativeBackupInternal(gatt)
                    .getOrElse { return@withContext Result.failure(it) }

                lastRawBackupBytes = nativeBytes

                val decoded = XT5BleBackupCodec.decodeAllSlots(nativeBytes)
                    .getOrElse { return@withContext Result.failure(it) }

                log(
                    LogDirection.INFO,
                    "X-T5 BLE yedeği çözüldü (${decoded.model}, ${nativeBytes.size} B native, firstRecord=0x%X): "
                        .format(decoded.firstRecord) +
                        decoded.slots.entries.joinToString(", ") { "${it.key.code}=${it.value.name}" }
                )

                val now = System.currentTimeMillis()
                val assignments = linkedMapOf<CameraSlot, SlotAssignment>()
                decoded.slots.forEach { (slot, recipe) ->
                    val assigned = SlotAssignment(slot = slot, recipe = recipe, lastSyncedAt = now)
                    assignments[slot] = assigned
                    cachedSlots[slot] = assigned
                }

                Result.success(assignments)
            }
        }

    override suspend fun readSlot(slot: CameraSlot): Result<SlotAssignment> {
        cachedSlots[slot]?.let { return Result.success(it) }
        return readAllSlots().mapCatching { map ->
            map[slot] ?: throw IllegalStateException("${slot.code} verisi bulunamadı.")
        }
    }

    /**
     * Patches the target C1–C7 slot in the X-T5 native backup (with rebased 32-bit additive checksum),
     * re-compresses with zlib, and uploads it back to the camera over pure Bluetooth LE (`SVC_FILES`).
     */
    override suspend fun writeSlot(slot: CameraSlot, recipe: Recipe): Result<SlotAssignment> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                val gatt = bluetoothGatt
                    ?: return@withContext Result.failure(IllegalStateException("Aktif BLE bağlantısı yok."))
                if (!hasBleConnectPermission()) {
                    return@withContext Result.failure(SecurityException("BLUETOOTH_CONNECT izni eksik."))
                }

                val baseNative = lastRawBackupBytes ?: downloadNativeBackupInternal(gatt)
                    .getOrElse { return@withContext Result.failure(it) }

                val patchedNative = XT5BleBackupCodec.patchSlot(baseNative, slot, recipe)
                    .getOrElse { return@withContext Result.failure(it) }

                val compressed = FujifilmBleProtocol.compressBleBackupForRestore(patchedNative)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Güncellenmiş yedek Bluetooth paket boyutuna sıkıştırılamadı.")
                    )

                val plan = FujifilmBleProtocol.buildBleRestorePlan(compressed)
                    ?: return@withContext Result.failure(
                        IllegalStateException("Bluetooth geri yükleme paket planı oluşturulamadı.")
                    )

                uploadNativeBackupInternal(gatt, plan)
                    .getOrElse { return@withContext Result.failure(it) }

                lastRawBackupBytes = patchedNative
                val decoded = XT5BleBackupCodec.decodeAllSlots(patchedNative).getOrNull()
                val syncedRecipe = decoded?.slots?.get(slot) ?: recipe.copy(name = recipe.cameraSlotSafeName())
                val assignment = SlotAssignment(
                    slot = slot,
                    recipe = syncedRecipe,
                    lastSyncedAt = System.currentTimeMillis()
                )
                cachedSlots[slot] = assignment

                log(
                    LogDirection.INFO,
                    "Saf BLE ile ${slot.code} slotuna '${syncedRecipe.name}' başarıyla yazıldı (${plan.frames.size} paket)."
                )
                Result.success(assignment)
            }
        }

    private suspend fun downloadNativeBackupInternal(gatt: BluetoothGatt): Result<ByteArray> {
        val filesSvc = gatt.getService(FujifilmBleProtocol.FUJI_FILES_SERVICE_UUID)
        val shutterSvc = gatt.getService(FujifilmBleProtocol.FUJI_SHUTTER_SERVICE_UUID)
        if (filesSvc == null || shutterSvc == null) {
            return Result.failure(
                IllegalStateException("X-T5 SVC_FILES (af854c2e) veya SVC_SHUTTER (6514eb81) servisi bulunamadı.")
            )
        }

        val prepCtrlChar = shutterSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_BACKUPS_READ_COMMAND_UUID)
        val controlChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_STATUS_UUID)
        val transferWordChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_MAX_CHUNK_SIZE_UUID)
        val fileInfoChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_FILEINFO_UUID)
        val fileDataChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_FILECHUNK_UUID)
        val modeChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_MODE_UUID)

        if (prepCtrlChar == null || controlChar == null || transferWordChar == null ||
            fileInfoChar == null || fileDataChar == null || modeChar == null
        ) {
            return Result.failure(IllegalStateException("X-T5 BLE yedekleme karakteristikleri eksik."))
        }

        // 1. Minimum connection settling time (1.5s after handshake) & high transfer priority
        val elapsed = System.currentTimeMillis() - connectedAtMs
        if (elapsed in 0 until 1500L) {
            delay(1500L - elapsed)
        }
        requestConnectionPrioritySafely(gatt, BluetoothGatt.CONNECTION_PRIORITY_HIGH)

        try {
            // Drain stale notifications
            while (prepStatusChannel.tryReceive().isSuccess) { /* drain */ }
            while (backupNoticeChannel.tryReceive().isSuccess) { /* drain */ }

            // 2. Subscribe to SVC_FILES notification (2e27ed9f) & download preparation status (11438c83)
            subscribeSingle(gatt, FujifilmBleProtocol.FUJI_FILES_SERVICE_UUID, FujifilmBleProtocol.FUJI_CHAR_FILES_NOTIFY_UUID, preferIndication = false)
            subscribeSingle(gatt, FujifilmBleProtocol.FUJI_CONF_SERVICE_UUID, FujifilmBleProtocol.FUJI_CHAR_BACKUP_PREP_STATUS_UUID, preferIndication = false)

            // 3. Request backup preparation on f14e7a88 -> wait for [01, 00] on 11438c83
            val ready = requestBackupPreparation(
                gatt = gatt,
                label = "İndirme",
                controlChar = prepCtrlChar,
                statusUuid = FujifilmBleProtocol.FUJI_CHAR_BACKUP_PREP_STATUS_UUID
            )
            if (!ready) {
                return Result.failure(
                    IllegalStateException(
                        "X-T5 yedekleme için hazır yanıtı vermedi. Kameranın çekim ekranında (menüde değil) " +
                            "ve açık olduğundan emin olup tekrar deneyin."
                    )
                )
            }

            // 4. Write chunk size = 120 (78 00 00 00) to 7f3400fe
            val chunkSt = writeCharacteristicAndAwait(
                gatt,
                transferWordChar,
                FujifilmBleProtocol.BACKUP_CHUNK_SIZE_COMMAND,
                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )
            if (chunkSt != BluetoothGatt.GATT_SUCCESS) {
                return Result.failure(IllegalStateException("BLE paket boyutu yazılamadı (status=$chunkSt)."))
            }

            // 5. Write download command (00 00 00 00) to control (051dd980)
            val dlSt = writeCharacteristicAndAwait(
                gatt,
                controlChar,
                FujifilmBleProtocol.BACKUP_DOWNLOAD_COMMAND,
                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )
            if (dlSt != BluetoothGatt.GATT_SUCCESS) {
                return Result.failure(IllegalStateException("BLE yedek indirme başlatılamadı (status=$dlSt)."))
            }

            // 6. Notice-driven frame loop: wait 2e27ed9f notice -> read ac0c799a -> repeat until seq == 0xFFFF
            val compressedBuf = ByteArrayOutputStream(32 * 1024)
            var frameCount = 0
            while (frameCount < MAX_CHUNK_ITERATIONS) {
                val notice = withTimeoutOrNull(10_000L) { backupNoticeChannel.receive() }
                    ?: return Result.failure(IllegalStateException("BLE yedek paketi beklenirken zaman aşımı (paket #$frameCount)."))

                val rawFrame = readCharacteristicBytesDirect(gatt, fileDataChar)
                    ?: return Result.failure(IllegalStateException("BLE yedek paketi #$frameCount okunamadı."))

                val parsed = FujifilmBleProtocol.parseBleFileChunk(rawFrame)
                    ?: return Result.failure(IllegalStateException("Geçersiz BLE yedek paket başlığı (paket #$frameCount)."))

                compressedBuf.write(parsed.data, 0, parsed.size)
                frameCount++

                if (frameCount == 1 || frameCount % 40 == 0 || parsed.chunkCounter == FujifilmBleProtocol.BACKUP_TERMINAL_SEQUENCE) {
                    log(
                        LogDirection.INFO,
                        "BLE yedek indiriliyor: $frameCount paket • ${compressedBuf.size()} B (notice=${notice.state}/${notice.sequence})"
                    )
                }

                if (parsed.chunkCounter == FujifilmBleProtocol.BACKUP_TERMINAL_SEQUENCE) {
                    break
                }
            }

            // 7. Wait for metadata notice -> read 44-byte FileInfo (c922ac69)
            withTimeoutOrNull(8_000L) { backupNoticeChannel.receive() }
            val infoBytes = readCharacteristicBytesDirect(gatt, fileInfoChar)
                ?: return Result.failure(IllegalStateException("BLE yedek dosya bilgisi (c922ac69) okunamadı."))

            val fileInfo = FujifilmBleProtocol.parseBleFileInfo(infoBytes)
                ?: return Result.failure(IllegalStateException("Geçersiz BLE yedek dosya bilgisi."))

            log(
                LogDirection.RX,
                "BLE FileInfo: name='${fileInfo.fileName}', nativeSize=${fileInfo.fileSize} B, compressed=${compressedBuf.size()} B",
                infoBytes.toHexString()
            )

            // 8. Finish download session (03 00 to mode 68052e8a)
            writeCharacteristicAndAwait(
                gatt,
                modeChar,
                FujifilmBleProtocol.BACKUP_FINISH_COMMAND,
                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )

            // 9. Zlib inflate compressed payload -> native X-T5 backup
            val compressedBytes = compressedBuf.toByteArray()
            val nativeBytes = FujifilmBleProtocol.decompressBleBackup(compressedBytes, fileInfo.fileSize)
                ?: return Result.failure(
                    IllegalStateException(
                        "X-T5 yedek verisi açılamadı (zlib inflate hatası; sıkıştırılmış=${compressedBytes.size} B, beklenen=${fileInfo.fileSize} B)."
                    )
                )

            runCatching {
                val outDir = context.getExternalFilesDir(null) ?: context.filesDir
                File(outDir, "xt5_ble_backup_native.bin").writeBytes(nativeBytes)
            }

            return Result.success(nativeBytes)
        } finally {
            requestConnectionPrioritySafely(gatt, BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
        }
    }

    private suspend fun uploadNativeBackupInternal(
        gatt: BluetoothGatt,
        plan: FujifilmBleProtocol.BleRestorePlan
    ): Result<Unit> {
        val filesSvc = gatt.getService(FujifilmBleProtocol.FUJI_FILES_SERVICE_UUID)
        val shutterSvc = gatt.getService(FujifilmBleProtocol.FUJI_SHUTTER_SERVICE_UUID)
        if (filesSvc == null || shutterSvc == null) {
            return Result.failure(IllegalStateException("X-T5 SVC_FILES veya SVC_SHUTTER servisi bulunamadı."))
        }

        val restorePrepCtrl = shutterSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_BACKUPS_UPLOAD_COMMAND_UUID)
        val controlChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_STATUS_UUID)
        val transferWordChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_MAX_CHUNK_SIZE_UUID)
        val fileInfoChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_FILEINFO_UUID)
        val fileDataChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_FILECHUNK_UUID)
        val modeChar = filesSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_FILES_MODE_UUID)

        if (restorePrepCtrl == null || controlChar == null || transferWordChar == null ||
            fileInfoChar == null || fileDataChar == null || modeChar == null
        ) {
            return Result.failure(IllegalStateException("X-T5 BLE geri yükleme karakteristikleri eksik."))
        }

        requestConnectionPrioritySafely(gatt, BluetoothGatt.CONNECTION_PRIORITY_HIGH)
        try {
            while (prepStatusChannel.tryReceive().isSuccess) { /* drain */ }
            while (backupNoticeChannel.tryReceive().isSuccess) { /* drain */ }

            subscribeSingle(gatt, FujifilmBleProtocol.FUJI_FILES_SERVICE_UUID, FujifilmBleProtocol.FUJI_CHAR_FILES_NOTIFY_UUID, preferIndication = false)
            subscribeSingle(gatt, FujifilmBleProtocol.FUJI_CONF_SERVICE_UUID, FujifilmBleProtocol.FUJI_CHAR_BACKUP_READY_IND_UUID, preferIndication = false)

            // 1. Select restore mode (02 00 on 68052e8a) and let camera settle (1s)
            val modeSt = writeCharacteristicAndAwait(
                gatt,
                modeChar,
                FujifilmBleProtocol.BACKUP_RESTORE_MODE_COMMAND,
                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )
            if (modeSt != BluetoothGatt.GATT_SUCCESS) {
                return Result.failure(IllegalStateException("Kamera geri yükleme moduna alınamadı (status=$modeSt)."))
            }
            delay(1000L)

            // 2. Request restore preparation on f1897eb9 -> wait for [01, 00] on 4b3a413c
            val ready = requestBackupPreparation(
                gatt = gatt,
                label = "Yazma",
                controlChar = restorePrepCtrl,
                statusUuid = FujifilmBleProtocol.FUJI_CHAR_BACKUP_READY_IND_UUID
            )
            if (!ready) {
                return Result.failure(
                    IllegalStateException("X-T5 yazma hazırlığını onaylamadı. Kameranın çekim ekranında olduğundan emin olun.")
                )
            }

            // 3. Write chunk size = 120, start command (00 00 00 00), and 44-byte metadata
            writeCharacteristicAndAwait(gatt, transferWordChar, FujifilmBleProtocol.BACKUP_CHUNK_SIZE_COMMAND, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            writeCharacteristicAndAwait(gatt, controlChar, FujifilmBleProtocol.BACKUP_DOWNLOAD_COMMAND, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            val metaSt = writeCharacteristicAndAwait(gatt, fileInfoChar, plan.metadata, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            if (metaSt != BluetoothGatt.GATT_SUCCESS) {
                return Result.failure(IllegalStateException("Geri yükleme meta verisi yazılamadı (status=$metaSt)."))
            }

            // 4. Notice-driven upload loop
            plan.frames.forEachIndexed { idx, frame ->
                val notice = withTimeoutOrNull(10_000L) { backupNoticeChannel.receive() }
                    ?: return Result.failure(IllegalStateException("Yazma paketi #${idx + 1}/${plan.frames.size} için kamera hazır sinyali gelmedi."))
                val wrSt = writeCharacteristicAndAwait(gatt, fileDataChar, frame, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
                if (wrSt != BluetoothGatt.GATT_SUCCESS) {
                    return Result.failure(IllegalStateException("Yazma paketi #${idx + 1} başarısız (status=$wrSt)."))
                }
                if (idx == 0 || (idx + 1) % 40 == 0 || idx == plan.frames.lastIndex) {
                    log(
                        LogDirection.INFO,
                        "BLE reçete yazılıyor: ${idx + 1}/${plan.frames.size} paket (notice=${notice.state}/${notice.sequence})"
                    )
                }
            }

            // 5. Wait for camera completion notice -> send finish command (03 00)
            withTimeoutOrNull(10_000L) { backupNoticeChannel.receive() }
            writeCharacteristicAndAwait(gatt, modeChar, FujifilmBleProtocol.BACKUP_FINISH_COMMAND, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
            return Result.success(Unit)
        } finally {
            requestConnectionPrioritySafely(gatt, BluetoothGatt.CONNECTION_PRIORITY_BALANCED)
        }
    }

    private suspend fun requestBackupPreparation(
        gatt: BluetoothGatt,
        label: String,
        controlChar: BluetoothGattCharacteristic,
        statusUuid: UUID
    ): Boolean {
        val deadline = System.currentTimeMillis() + 25_000L
        var attempt = 0
        while (System.currentTimeMillis() < deadline) {
            attempt++
            log(LogDirection.TX, "BLE $label hazırlık isteği #$attempt (${controlChar.uuid})", FujifilmBleProtocol.BACKUP_PREP_COMMAND.toHexString())
            val st = writeCharacteristicAndAwait(
                gatt,
                controlChar,
                FujifilmBleProtocol.BACKUP_PREP_COMMAND,
                forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            )
            if (st != BluetoothGatt.GATT_SUCCESS) {
                log(LogDirection.WARN, "BLE $label hazırlık komutu reddedildi (status=$st)")
                return false
            }

            val waitUntil = minOf(deadline, System.currentTimeMillis() + 3_000L)
            while (System.currentTimeMillis() < waitUntil) {
                val remaining = (waitUntil - System.currentTimeMillis()).coerceAtLeast(50L)
                val msg = withTimeoutOrNull(remaining) { prepStatusChannel.receive() } ?: break
                if (msg.first != statusUuid) continue
                if (msg.second.contentEquals(FujifilmBleProtocol.BACKUP_PREP_READY)) {
                    log(LogDirection.INFO, "BLE $label hazır onayı alındı (01 00).")
                    return true
                }
                if (msg.second.contentEquals(FujifilmBleProtocol.BACKUP_PREP_NOT_READY)) {
                    log(LogDirection.INFO, "X-T5 henüz hazır değil (00 00); tekrar deneniyor...")
                    delay(1500L)
                    break
                }
            }
        }
        return false
    }

    private fun logPayloadDiagnostics(label: String, bytes: ByteArray) {
        val headHex = bytes.copyOfRange(0, minOf(64, bytes.size)).toHexString()
        val tailStart = maxOf(0, bytes.size - 32)
        val tailHex = bytes.copyOfRange(tailStart, bytes.size).toHexString()
        log(LogDirection.RX, "BLE $label İLK 64B (toplam=${bytes.size}B)", headHex)
        if (bytes.size > 64) {
            log(LogDirection.RX, "BLE $label SON 32B (@0x%04X)".format(tailStart), tailHex)
        }
        val strings = FujifilmBleProtocol.extractPrintableStringsWithOffsets(bytes, maxItems = 24)
        if (strings.isNotEmpty()) {
            log(
                LogDirection.INFO,
                "BLE $label içindeki metinler (${strings.size}): ${strings.joinToString(" | ")}"
            )
        }
    }

    /**
     * Sends the genuine X-T5 Wi-Fi SoftAP trigger (`04 00` on `600655e6-...`) and reports the
     * camera's Wi-Fi SSID & password read over BLE (`bf6dc9cf` / `e809256a`).
     */
    suspend fun triggerWifiHandoff(): Result<Unit> = sessionMutex.withLock {
        withContext(Dispatchers.IO) {
            val gatt = bluetoothGatt
                ?: return@withContext Result.failure(
                    IllegalStateException("Wi-Fi geçişi için aktif BLE bağlantısı gerekli.")
                )
            val shutterSvc = gatt.getService(FujifilmBleProtocol.FUJI_SHUTTER_SERVICE_UUID)
            val triggerChar = shutterSvc?.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_WIFI_TRIGGER_UUID)
                ?: return@withContext Result.failure(
                    IllegalStateException("X-T5 Wi-Fi tetik karakteristiği (600655e6) bulunamadı.")
                )

            // Depress shutter release first (matching libfuji/XApp behavior)
            shutterSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_SHUTTER_WRITE_UUID)?.let { sh ->
                writeCharacteristicAndAwait(gatt, sh, byteArrayOf(0x01, 0x00))
                writeCharacteristicAndAwait(gatt, sh, byteArrayOf(0x00, 0x00))
            }

            val payload = FujifilmBleProtocol.buildWifiTriggerCommand() // 04 00
            log(LogDirection.TX, "BLE X-T5 Wi-Fi SoftAP tetikleniyor (600655e6)", payload.toHexString())
            val status = writeCharacteristicAndAwait(gatt, triggerChar, payload)
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val ssidInfo = cachedWifiSsid?.let { "SSID: $it" } ?: "X-T5 Wi-Fi"
                val passInfo = cachedWifiPassword?.takeIf { it.isNotBlank() }?.let { " | Şifre: $it" }.orEmpty()
                log(LogDirection.INFO, "X-T5 Wi-Fi başlatıldı ($ssidInfo$passInfo) -> 192.168.0.1:55740")
                Result.success(Unit)
            } else {
                Result.failure(
                    IllegalStateException("X-T5 Wi-Fi tetik komutu reddedildi (GATT status=$status).")
                )
            }
        }
    }

    private suspend fun subscribeToFujifilmNotifications(gatt: BluetoothGatt, secure: Boolean) {
        if (!hasBleConnectPermission()) return
        val specs = if (secure) {
            FujifilmBleProtocol.XT5_HANDSHAKE_SUBSCRIPTIONS
        } else {
            FujifilmBleProtocol.LEGACY_HANDSHAKE_SUBSCRIPTIONS
        }
        for (spec in specs) {
            subscribeSingle(gatt, spec.serviceUuid, spec.charUuid, spec.preferIndication)
        }
    }

    private suspend fun sendGeotagKeepalive(gatt: BluetoothGatt) {
        val geoChar = gatt.getService(FujifilmBleProtocol.FUJI_GEOTAG_SERVICE_UUID)
            ?.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_GEOTAG_WRITE_UUID) ?: return
        val packet = FujifilmBleProtocol.buildGeotagKeepalivePacket()
        val st = writeCharacteristicAndAwait(
            gatt,
            geoChar,
            packet,
            forceWriteType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        )
        log(LogDirection.TX, "Geotag keepalive + zaman senkronu (0f36ec14): status=$st", packet.toHexString())
    }

    private suspend fun subscribeSingle(
        gatt: BluetoothGatt,
        serviceUuid: UUID,
        charUuid: UUID,
        preferIndication: Boolean
    ) {
        val char = gatt.getService(serviceUuid)?.getCharacteristic(charUuid) ?: return
        if (!isNotifiable(char)) return
        val enabled = setNotificationSafely(gatt, char, true)
        val cccd = char.getDescriptor(FujifilmBleProtocol.CCCD_UUID)
        if (enabled && cccd != null) {
            val props = char.properties
            val canIndicate = (props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
            val canNotify = (props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
            val value = when {
                preferIndication && canIndicate -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                canNotify -> BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                canIndicate -> BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                else -> return
            }
            writeDescriptorAndAwait(gatt, cccd, value)
        }
    }

    private suspend fun flushPendingTimeSyncIfNeeded(gatt: BluetoothGatt) {
        if (!pendingTimeSync.compareAndSet(true, false)) return
        val timeChar = gatt.getService(FujifilmBleProtocol.FUJI_TIME_SERVICE_UUID)
            ?.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_TIME_WRITE_UUID) ?: return
        val timeBytes = FujifilmBleProtocol.buildFujifilmTimeBytes()
        log(LogDirection.TX, "X-T5 Zaman Senkronu (b9bfd37f)", timeBytes.toHexString())
        val st = writeCharacteristicAndAwait(gatt, timeChar, timeBytes)
        log(LogDirection.INFO, "X-T5 Zaman Senkronu sonucu: status=$st")
    }

    private suspend fun readStringCharacteristic(
        gatt: BluetoothGatt,
        serviceUuid: UUID,
        charUuid: UUID
    ): String? {
        val char = gatt.getService(serviceUuid)?.getCharacteristic(charUuid) ?: return null
        val bytes = readCharacteristicBytesDirect(gatt, char) ?: return null
        return bytes.toString(Charsets.UTF_8).trimEnd('\u0000').trim().takeIf { it.isNotEmpty() }
    }

    private suspend fun readBatteryLevel(gatt: BluetoothGatt): Int? {
        val char = gatt.getService(FujifilmBleProtocol.BATTERY_SERVICE_UUID)
            ?.getCharacteristic(FujifilmBleProtocol.CHAR_BATTERY_LEVEL_UUID) ?: return null
        val bytes = readCharacteristicBytesDirect(gatt, char) ?: return null
        return bytes.firstOrNull()?.toInt()?.and(0xFF)
    }

    private suspend fun readCharacteristicBytesDirect(
        gatt: BluetoothGatt,
        char: BluetoothGattCharacteristic
    ): ByteArray? = gattIoMutex.withLock {
        if (!hasBleConnectPermission()) return null
        val deferred = CompletableDeferred<Pair<Int, ByteArray>>()
        pendingReadDeferred = deferred
        val initiated = readCharacteristicSafely(gatt, char)
        if (!initiated) {
            pendingReadDeferred = null
            return null
        }
        val result = withTimeoutOrNull(2500L) { deferred.await() }
        pendingReadDeferred = null
        return if (result != null && result.first == BluetoothGatt.GATT_SUCCESS) {
            result.second
        } else {
            if (result != null) {
                log(LogDirection.WARN, "GATT okuma hatası (${char.uuid}): status=${result.first}")
            }
            null
        }
    }

    private suspend fun writeCharacteristicAndAwait(
        gatt: BluetoothGatt,
        char: BluetoothGattCharacteristic,
        data: ByteArray,
        forceWriteType: Int? = null
    ): Int = gattIoMutex.withLock {
        val writeType = forceWriteType ?: if ((char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        val deferred = CompletableDeferred<Int>()
        pendingWriteDeferred = deferred
        val callCode = writeCharacteristicSafely(gatt, char, data, writeType)
        if (callCode != BluetoothStatusCodes.SUCCESS) {
            pendingWriteDeferred = null
            log(
                LogDirection.WARN,
                "writeCharacteristic çağrısı reddedildi (${char.uuid}, writeType=$writeType, props=${formatCharProps(char.properties)}): code=$callCode"
            )
            return callCode
        }
        val status = withTimeoutOrNull(3000L) { deferred.await() }
        pendingWriteDeferred = null
        if (status == null) {
            log(LogDirection.WARN, "writeCharacteristic callback zaman aşımı (${char.uuid})")
            return BluetoothGatt.GATT_FAILURE
        }
        return status
    }

    private suspend fun writeDescriptorAndAwait(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ): Int = gattIoMutex.withLock {
        val deferred = CompletableDeferred<Int>()
        pendingDescriptorDeferred = deferred
        val ok = writeDescriptorSafely(gatt, descriptor, value)
        if (!ok) {
            pendingDescriptorDeferred = null
            return BluetoothGatt.GATT_FAILURE
        }
        val status = withTimeoutOrNull(1800L) { deferred.await() }
        pendingDescriptorDeferred = null
        return status ?: BluetoothGatt.GATT_FAILURE
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                log(LogDirection.INFO, "BLE fiziksel bağlantı kuruldu; MTU $PREFERRED_MTU isteniyor...")
                val mtuRequested = requestMtuSafely(gatt, PREFERRED_MTU)
                if (!mtuRequested) {
                    if (!discoverServicesSafely(gatt)) {
                        pendingConnectDeferred?.complete(
                            Result.failure(IllegalStateException("GATT servis keşfi başlatılamadı."))
                        )
                    }
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                pendingConnectStatus = status
                val msg = "BLE bağlantısı kesildi (status=$status)."
                log(LogDirection.WARN, msg)
                pendingConnectDeferred?.complete(Result.failure(IllegalStateException(msg)))
                pendingWriteDeferred?.complete(BluetoothGatt.GATT_FAILURE)
                pendingDescriptorDeferred?.complete(BluetoothGatt.GATT_FAILURE)
                pendingReadDeferred?.complete(BluetoothGatt.GATT_FAILURE to ByteArray(0))
                if (bluetoothGatt === gatt) {
                    closeGattSafely(gatt)
                    bluetoothGatt = null
                    _unexpectedDisconnects.tryEmit(msg)
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            negotiatedMtu = if (status == BluetoothGatt.GATT_SUCCESS) mtu else DEFAULT_MTU
            log(LogDirection.INFO, "BLE MTU güncellendi: $negotiatedMtu (status=$status)")
            if (!discoverServicesSafely(gatt)) {
                pendingConnectDeferred?.complete(
                    Result.failure(IllegalStateException("GATT servis keşfi başlatılamadı."))
                )
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                pendingConnectDeferred?.complete(
                    Result.failure(IllegalStateException("GATT servis keşfi başarısız (status=$status)"))
                )
                return
            }

            val services = gatt.services.orEmpty()
            val summaries = services.map { service ->
                BleGattProfileSummary(
                    serviceUuid = service.uuid.toString(),
                    characteristicUuids = service.characteristics.orEmpty().map { ch ->
                        "${ch.uuid} [${formatCharProps(ch.properties)}]"
                    }
                )
            }
            _discoveredGattServices.value = summaries
            val totalChars = services.sumOf { it.characteristics.orEmpty().size }
            log(LogDirection.INFO, "GATT keşfi tamamlandı: ${summaries.size} servis, $totalChars karakteristik.")
            pendingConnectDeferred?.complete(Result.success(Unit))
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: ByteArray(0)
            pendingReadDeferred?.complete(status to value.copyOf())
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            pendingReadDeferred?.complete(status to value.copyOf())
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            pendingWriteDeferred?.complete(status)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            @Suppress("DEPRECATION")
            val value = characteristic.value ?: ByteArray(0)
            handleCharacteristicChanged(gatt, characteristic, value)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleCharacteristicChanged(gatt, characteristic, value)
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int
        ) {
            pendingDescriptorDeferred?.complete(status)
        }
    }

    private fun handleCharacteristicChanged(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ) {
        val copy = value.copyOf()
        val uuid = characteristic.uuid
        log(LogDirection.RX, "BLE Bildirim ($uuid)", copy.toHexString())

        if (uuid == FujifilmBleProtocol.FUJI_CHAR_NOT1_TIME_REQ_UUID) {
            pendingTimeSync.set(true)
            transportScope.launch {
                // Only flush asynchronously when sessionMutex is not locked by connect/read
                if (!sessionMutex.isLocked) {
                    flushPendingTimeSyncIfNeeded(gatt)
                }
            }
        }

        if (uuid == FujifilmBleProtocol.FUJI_CHAR_BACKUP_PREP_STATUS_UUID ||
            uuid == FujifilmBleProtocol.FUJI_CHAR_BACKUP_READY_IND_UUID ||
            uuid == FujifilmBleProtocol.FUJI_CHAR_STATUS_READY_IND_UUID
        ) {
            prepStatusChannel.trySend(uuid to copy)
        }

        if (uuid == FujifilmBleProtocol.FUJI_CHAR_FILES_NOTIFY_UUID) {
            FujifilmBleProtocol.parseBleBackupNotice(copy)?.let { notice ->
                backupNoticeChannel.trySend(notice)
            }
        }
    }

    private fun formatCharProps(props: Int): String {
        val flags = ArrayList<String>(5)
        if ((props and BluetoothGattCharacteristic.PROPERTY_READ) != 0) flags += "R"
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) flags += "W"
        if ((props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) flags += "WNR"
        if ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) flags += "N"
        if ((props and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) flags += "I"
        return flags.joinToString(",")
    }

    private fun isReadable(char: BluetoothGattCharacteristic): Boolean =
        (char.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0

    private fun isWritable(char: BluetoothGattCharacteristic): Boolean =
        (char.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0

    private fun isNotifiable(char: BluetoothGattCharacteristic): Boolean =
        (char.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or
            BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0

    private fun saveTokenForAddress(address: String, token: ByteArray) {
        tokenPrefs().edit().putString(address, token.toHexString("")).apply()
    }

    private fun loadTokenForAddress(address: String): ByteArray? {
        val hex = tokenPrefs().getString(address, null) ?: return null
        if (hex.length != 8) return null
        return runCatching {
            ByteArray(4) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        }.getOrNull()
    }

    private fun closeGattInternal() {
        val gatt = bluetoothGatt
        bluetoothGatt = null
        connectedCamera = null
        cachedSlots.clear()
        _discoveredGattServices.value = emptyList()
        pendingConnectDeferred?.cancel()
        pendingConnectDeferred = null
        if (gatt != null) {
            disconnectGattSafely(gatt)
            closeGattSafely(gatt)
        }
    }

    // -------------------------------------------------------------------------
    // Permission-Guarded Android BLE Wrappers
    // -------------------------------------------------------------------------

    @SuppressLint("MissingPermission")
    private fun startLeScanSafely(
        scanner: android.bluetooth.le.BluetoothLeScanner,
        callback: ScanCallback
    ): Boolean {
        if (!hasBleScanPermission()) return false
        return try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner.startScan(null, settings, callback)
            true
        } catch (e: SecurityException) {
            log(LogDirection.ERROR, "BLE tarama SecurityException: ${e.message}")
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopLeScanSafely(
        scanner: android.bluetooth.le.BluetoothLeScanner,
        callback: ScanCallback
    ) {
        if (!hasBleScanPermission()) return
        try {
            scanner.stopScan(callback)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeReadDeviceName(device: BluetoothDevice): String? {
        if (!hasBleConnectPermission()) return null
        return try {
            device.name
        } catch (_: SecurityException) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeReadBondState(device: BluetoothDevice): Int {
        if (!hasBleConnectPermission()) return BluetoothDevice.BOND_NONE
        return try {
            device.bondState
        } catch (_: SecurityException) {
            BluetoothDevice.BOND_NONE
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectGattSafely(device: BluetoothDevice): BluetoothGatt? {
        if (!hasBleConnectPermission()) return null
        return try {
            device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            log(LogDirection.ERROR, "GATT bağlanma SecurityException: ${e.message}")
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestMtuSafely(gatt: BluetoothGatt, mtu: Int): Boolean {
        if (!hasBleConnectPermission()) return false
        return try {
            gatt.requestMtu(mtu)
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun discoverServicesSafely(gatt: BluetoothGatt): Boolean {
        if (!hasBleConnectPermission()) return false
        return try {
            gatt.discoverServices()
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun setNotificationSafely(
        gatt: BluetoothGatt,
        char: BluetoothGattCharacteristic,
        enable: Boolean
    ): Boolean {
        if (!hasBleConnectPermission()) return false
        return try {
            gatt.setCharacteristicNotification(char, enable)
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun readCharacteristicSafely(
        gatt: BluetoothGatt,
        char: BluetoothGattCharacteristic
    ): Boolean {
        if (!hasBleConnectPermission()) return false
        return try {
            gatt.readCharacteristic(char)
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeCharacteristicSafely(
        gatt: BluetoothGatt,
        char: BluetoothGattCharacteristic,
        data: ByteArray,
        writeType: Int
    ): Int {
        if (!hasBleConnectPermission()) return BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(char, data, writeType)
            } else {
                @Suppress("DEPRECATION")
                run {
                    char.writeType = writeType
                    char.value = data
                    if (gatt.writeCharacteristic(char)) BluetoothStatusCodes.SUCCESS else BluetoothStatusCodes.ERROR_UNKNOWN
                }
            }
        } catch (_: SecurityException) {
            BluetoothStatusCodes.ERROR_MISSING_BLUETOOTH_CONNECT_PERMISSION
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeDescriptorSafely(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray
    ): Boolean {
        if (!hasBleConnectPermission()) return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run {
                    descriptor.value = value
                    gatt.writeDescriptor(descriptor)
                }
            }
        } catch (_: SecurityException) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    private fun disconnectGattSafely(gatt: BluetoothGatt) {
        if (!hasBleConnectPermission()) return
        try {
            gatt.disconnect()
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestConnectionPrioritySafely(gatt: BluetoothGatt, priority: Int) {
        if (!hasBleConnectPermission()) return
        try {
            gatt.requestConnectionPriority(priority)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattSafely(gatt: BluetoothGatt) {
        if (!hasBleConnectPermission()) return
        try {
            gatt.close()
        } catch (_: Exception) {
        }
    }

    override suspend fun triggerHalfPress(pressed: Boolean): Result<Unit> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                val cmd = if (pressed) FujifilmBleProtocol.SHUTTER_CMD_HALF_PRESS
                else FujifilmBleProtocol.SHUTTER_CMD_RELEASE
                writeShutterCommandInternal(cmd, if (pressed) "Yarım Deklanşör (AF)" else "Deklanşör Bırak")
            }
        }

    override suspend fun triggerShutterCapture(): Result<Unit> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                val press = writeShutterCommandInternal(
                    FujifilmBleProtocol.SHUTTER_CMD_FOCUS_AND_CAPTURE,
                    "Deklanşör Çekim (AF+Bas)"
                )
                if (press.isFailure) return@withContext press
                delay(180L)
                writeShutterCommandInternal(
                    FujifilmBleProtocol.SHUTTER_CMD_RELEASE,
                    "Deklanşör Bırak"
                )
            }
        }

    override suspend fun setBulbExposure(open: Boolean): Result<Unit> =
        sessionMutex.withLock {
            withContext(Dispatchers.IO) {
                val cmd = if (open) FujifilmBleProtocol.SHUTTER_CMD_FULL_PRESS
                else FujifilmBleProtocol.SHUTTER_CMD_RELEASE
                writeShutterCommandInternal(cmd, if (open) "Bulb Pozlama Başlat" else "Bulb Pozlama Bitir")
            }
        }

    private suspend fun writeShutterCommandInternal(payload: ByteArray, label: String): Result<Unit> {
        val gatt = bluetoothGatt
            ?: return Result.failure(IllegalStateException("Aktif Bluetooth bağlantısı yok."))
        val shutterSvc = gatt.getService(FujifilmBleProtocol.FUJI_SHUTTER_SERVICE_UUID)
            ?: return Result.failure(IllegalStateException("Kamera BLE Deklanşör servisini (6514eb81) sunmuyor."))
        val shutterChar = shutterSvc.getCharacteristic(FujifilmBleProtocol.FUJI_CHAR_SHUTTER_WRITE_UUID)
            ?: return Result.failure(IllegalStateException("Kamera BLE Deklanşör karakteristiği (7fcf49c6) bulunamadı."))

        log(LogDirection.TX, "BLE $label", payload.toHexString())
        val status = writeCharacteristicAndAwait(gatt, shutterChar, payload)
        return if (status == BluetoothGatt.GATT_SUCCESS) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("BLE deklanşör komutu başarısız (status=$status)."))
        }
    }

    private fun log(direction: LogDirection, message: String, hex: String? = null) {
        _logs.tryEmit(
            ProtocolLogEntry(
                direction = direction,
                transport = TransportType.BLUETOOTH_LE,
                message = message,
                hexPayload = hex
            )
        )
    }

    companion object {
        private const val DEFAULT_MTU = 23
        private const val PREFERRED_MTU = 517
        private const val CONNECT_TIMEOUT_MS = 18_000L
        private const val MAX_133_RETRIES = 2
        private const val RETRY_133_DELAY_MS = 500L
        private const val GATT_ERROR_133 = 133
        private const val CLIENT_IDENTIFIER = "XT5Studio"
        private const val MAX_CHUNK_ITERATIONS = 6000
    }
}
