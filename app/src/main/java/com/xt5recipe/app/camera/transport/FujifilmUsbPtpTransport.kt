package com.xt5recipe.app.camera.transport

import android.app.PendingIntent
import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import com.xt5recipe.app.camera.CameraTransport
import com.xt5recipe.app.camera.protocol.FujifilmPtpProtocol
import com.xt5recipe.app.camera.protocol.toHexString
import com.xt5recipe.app.domain.model.BleGattProfileSummary
import com.xt5recipe.app.domain.model.CameraDeviceInfo
import com.xt5recipe.app.domain.model.CameraExposureSettings
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.LogDirection
import com.xt5recipe.app.domain.model.ProtocolLogEntry
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TransportType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Android USB Host OTG PTP transport for Fujifilm X-T5 (Vendor ID 0x04CB / 1227).
 * Uses Bulk-IN and Bulk-OUT endpoints on the Still Image (0x06) or vendor PTP interface
 * to execute ISO 15740 PTP transactions for C1–C7 custom recipe registers (0xD18C..0xD1A1).
 */
class FujifilmUsbPtpTransport(
    private val context: Context
) : CameraTransport {

    override val type: TransportType = TransportType.USB_OTG_PTP
    override val supportsLiveView: Boolean = true
    override val supportsManualExposure: Boolean = true

    private val _logs = MutableSharedFlow<ProtocolLogEntry>(extraBufferCapacity = 128)
    override val logs: Flow<ProtocolLogEntry> = _logs.asSharedFlow()

    private val _discoveredGattServices = MutableStateFlow<List<BleGattProfileSummary>>(emptyList())
    override val discoveredGattServices: StateFlow<List<BleGattProfileSummary>> =
        _discoveredGattServices.asStateFlow()

    private val ioMutex = Mutex()
    private val txCounter = AtomicInteger(0)

    private var usbConnection: UsbDeviceConnection? = null
    private var claimedInterface: UsbInterface? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var sessionOpen: Boolean = false

    private fun usbManager(): UsbManager? =
        context.getSystemService(UsbManager::class.java)

    /**
     * Returns the first attached Fujifilm USB device (VID 0x04CB) or PTP Still-Image device.
     */
    fun findConnectedFujifilmUsbDevice(): UsbDevice? {
        val manager = usbManager() ?: return null
        val devices = manager.deviceList?.values.orEmpty()
        return devices.firstOrNull { it.vendorId == FUJIFILM_USB_VENDOR_ID }
            ?: devices.firstOrNull(::hasPtpInterface)
    }

    fun hasUsbPermission(device: UsbDevice): Boolean =
        usbManager()?.hasPermission(device) == true

    fun requestUsbPermission(device: UsbDevice, pendingIntent: PendingIntent) {
        val manager = usbManager() ?: return
        log(
            LogDirection.INFO,
            "USB OTG erişim izni isteniyor: ${device.productName ?: device.deviceName} " +
                "(VID=0x%04X, PID=0x%04X)".format(device.vendorId, device.productId)
        )
        manager.requestPermission(device, pendingIntent)
    }

    override suspend fun scanDevices(timeoutMs: Long): List<DiscoveredCamera> =
        withContext(Dispatchers.IO) {
            val manager = usbManager()
            if (manager == null) {
                log(LogDirection.WARN, "USB Host servisi (UsbManager) bu cihazda kullanılamıyor.")
                return@withContext emptyList()
            }

            val allDevices = manager.deviceList?.values.orEmpty()
            val candidates = allDevices.filter { device ->
                device.vendorId == FUJIFILM_USB_VENDOR_ID || hasPtpInterface(device)
            }

            val mapped = candidates.map { device ->
                val isFuji = device.vendorId == FUJIFILM_USB_VENDOR_ID
                val permitted = manager.hasPermission(device)
                val name = device.productName?.takeIf { it.isNotBlank() }
                    ?: if (isFuji) "Fujifilm X-T5 (USB-C OTG)" else "USB PTP Kamera"
                val permNote = if (permitted) "İzin Hazır" else "USB İzni Gerekli"
                DiscoveredCamera(
                    id = "usb-${device.deviceId}",
                    name = name,
                    address = device.deviceName,
                    transport = TransportType.USB_OTG_PTP,
                    rssi = null,
                    isFujifilmLikely = isFuji,
                    subtitle = "VID: 0x%04X PID: 0x%04X • %s"
                        .format(device.vendorId, device.productId, permNote)
                )
            }

            log(
                LogDirection.INFO,
                "USB-C OTG taraması: ${allDevices.size} USB aygıtından ${mapped.size} PTP/Fujifilm adayı bulundu."
            )
            mapped
        }

    override suspend fun connect(camera: DiscoveredCamera): Result<CameraDeviceInfo> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                closeUsbInternal()
                val manager = usbManager() ?: return@withContext Result.failure(
                    IllegalStateException("USB Host servisi bulunamadı.")
                )

                val device = manager.deviceList?.values?.firstOrNull {
                    it.deviceName == camera.address || "usb-${it.deviceId}" == camera.id
                } ?: findConnectedFujifilmUsbDevice()
                    ?: return@withContext Result.failure(
                        IllegalStateException(
                            "USB-C OTG üzerinden bağlı Fujifilm kamera bulunamadı. " +
                                "Kabloyu kontrol edin ve kamerada Bağlantı Modunu 'USB RAW CONV./BACKUP RESTORE' yapın."
                        )
                    )

                if (!manager.hasPermission(device)) {
                    log(
                        LogDirection.WARN,
                        "USB cihaz izni henüz onaylanmadı: ${device.deviceName}"
                    )
                    return@withContext Result.failure(
                        SecurityException(
                            "USB-C OTG cihaz erişim izni verilmedi. Lütfen USB izin istemini onaylayıp tekrar deneyin."
                        )
                    )
                }

                val endpoints = findBulkEndpoints(device)
                    ?: return@withContext Result.failure(
                        IllegalStateException(
                            "USB PTP Bulk-IN / Bulk-OUT uç noktaları bulunamadı. " +
                                "Kameranın 'USB CARD READER' yerine 'USB RAW CONV./BACKUP RESTORE' modunda olduğundan emin olun."
                        )
                    )

                val (usbInterface, epIn, epOut) = endpoints
                val connection = manager.openDevice(device)
                    ?: return@withContext Result.failure(
                        IllegalStateException("USB cihaz bağlantısı açılamadı (openDevice null).")
                    )

                if (!connection.claimInterface(usbInterface, true)) {
                    connection.close()
                    return@withContext Result.failure(
                        IllegalStateException("USB PTP arayüzü (interface #${usbInterface.id}) alınamadı.")
                    )
                }

                usbConnection = connection
                claimedInterface = usbInterface
                endpointIn = epIn
                endpointOut = epOut
                txCounter.set(0)

                try {
                    log(
                        LogDirection.INFO,
                        "USB PTP arayüzü alındı (if=${usbInterface.id}, class=0x%02X, " +
                            "IN=${epIn.maxPacketSize}B, OUT=${epOut.maxPacketSize}B)"
                                .format(usbInterface.interfaceClass)
                    )

                    val (openResp, _) = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_OPEN_SESSION,
                        params = intArrayOf(1)
                    )
                    if (openResp.code != FujifilmPtpProtocol.RESP_OK &&
                        openResp.code != FujifilmPtpProtocol.RESP_SESSION_ALREADY_OPEN
                    ) {
                        throw IllegalStateException(
                            "USB PTP OpenSession başarısız: " +
                                FujifilmPtpProtocol.responseCodeName(openResp.code)
                        )
                    }
                    sessionOpen = true

                    val (_, devInfoBytes) = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_GET_DEVICE_INFO
                    )
                    val parsedInfo = FujifilmPtpProtocol.parseDeviceInfo(devInfoBytes)
                    val model = parsedInfo?.model?.takeIf { it.isNotBlank() }
                        ?: device.productName?.takeIf { it.isNotBlank() }
                        ?: camera.name
                    val firmware = parsedInfo?.deviceVersion?.takeIf { it.isNotBlank() } ?: "USB PTP"
                    val serial = parsedInfo?.serialNumber?.takeIf { it.isNotBlank() }
                        ?: (device.serialNumber ?: device.deviceName)

                    if (parsedInfo != null) {
                        val vendorOps = parsedInfo.operationsSupported
                            .filter { it >= 0x9000 }
                            .sorted()
                            .joinToString(", ") { "0x%04X".format(it) }
                        val vendorProps = parsedInfo.devicePropertiesSupported
                            .filter { it >= 0xD000 }
                            .sorted()
                            .joinToString(", ") { "0x%04X".format(it) }
                        if (vendorOps.isNotEmpty()) {
                            log(LogDirection.INFO, "X-T5 Vendor Ops (${parsedInfo.operationsSupported.size}): $vendorOps")
                        }
                        if (vendorProps.isNotEmpty()) {
                            log(LogDirection.INFO, "X-T5 Vendor Props (${parsedInfo.devicePropertiesSupported.size}): $vendorProps")
                        }
                        if (parsedInfo.devicePropertiesSupported.isNotEmpty() &&
                            FujifilmPtpProtocol.PROP_CUSTOM_SLOT_CURSOR !in parsedInfo.devicePropertiesSupported
                        ) {
                            log(
                                LogDirection.WARN,
                                "DeviceInfo içinde 0xD18C özelliği listelenmedi — kamerada 'USB RAW CONV./BACKUP RESTORE' modu aktif olmayabilir."
                            )
                        }
                    }

                    log(
                        LogDirection.INFO,
                        "USB-C PTP bağlı: $model | FW=$firmware | S/N=$serial"
                    )

                    Result.success(
                        CameraDeviceInfo(
                            modelName = model,
                            firmwareVersion = firmware,
                            serialNumber = serial,
                            transport = TransportType.USB_OTG_PTP,
                            batteryPercent = null,
                            supportedSlotCount = 7
                        )
                    )
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "USB-C PTP bağlantı hatası: ${e.message}")
                    closeUsbInternal()
                    Result.failure(e)
                }
            }
        }

    override suspend fun disconnect() {
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (sessionOpen && usbConnection != null) {
                    try {
                        executeTransactionWithRetry(FujifilmPtpProtocol.OP_CLOSE_SESSION)
                    } catch (_: Exception) {
                    }
                }
                if (usbConnection != null) {
                    log(LogDirection.INFO, "USB-C OTG PTP bağlantısı kapatıldı.")
                }
                closeUsbInternal()
            }
        }
    }

    override suspend fun readAllSlots(): Result<Map<CameraSlot, SlotAssignment>> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) {
                    return@withContext Result.failure(
                        IllegalStateException("Aktif USB-C PTP oturumu açık değil.")
                    )
                }
                try {
                    val result = linkedMapOf<CameraSlot, SlotAssignment>()
                    for (slot in CameraSlot.entries) {
                        result[slot] = readSlotInternal(slot)
                    }
                    Result.success(result)
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "USB PTP tüm slot okuma hatası: ${e.message}")
                    Result.failure(e)
                }
            }
        }

    override suspend fun readSlot(slot: CameraSlot): Result<SlotAssignment> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) {
                    return@withContext Result.failure(
                        IllegalStateException("Aktif USB-C PTP oturumu açık değil.")
                    )
                }
                try {
                    Result.success(readSlotInternal(slot))
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "USB PTP ${slot.code} okuma hatası: ${e.message}")
                    Result.failure(e)
                }
            }
        }

    override suspend fun writeSlot(slot: CameraSlot, recipe: Recipe): Result<SlotAssignment> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) {
                    return@withContext Result.failure(
                        IllegalStateException("Aktif USB-C PTP oturumu açık değil.")
                    )
                }
                try {
                    selectSlotCursor(slot)
                    val propMap = FujifilmPtpProtocol.encodeRecipeToPropertyMap(recipe)
                    for ((propCode, payload) in propMap) {
                        setDevicePropValue(propCode, payload)
                    }
                    val written = recipe.copy(name = recipe.cameraSlotSafeName())
                    log(LogDirection.INFO, "USB PTP ${slot.code} kaydedildi: '${written.name}'")
                    Result.success(SlotAssignment(slot = slot, recipe = written))
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "USB PTP ${slot.code} yazma hatası: ${e.message}")
                    Result.failure(e)
                }
            }
        }

    private suspend fun readSlotInternal(slot: CameraSlot): SlotAssignment {
        selectSlotCursor(slot)
        val props = LinkedHashMap<Int, ByteArray>(FujifilmPtpProtocol.ALL_SLOT_RECIPE_PROPERTIES.size)
        for (propCode in FujifilmPtpProtocol.ALL_SLOT_RECIPE_PROPERTIES) {
            val value = getDevicePropValue(propCode)
            if (value != null) {
                props[propCode] = value
            }
        }
        return SlotAssignment(
            slot = slot,
            recipe = FujifilmPtpProtocol.decodeRecipeFromPropertyMap(slot, props)
        )
    }

    override suspend fun triggerShutterCapture(): Result<Unit> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Aktif USB-C PTP oturumu yok."))
                try {
                    val (resp, _) = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_INITIATE_CAPTURE,
                        params = intArrayOf(0, 0)
                    )
                    if (resp.code == FujifilmPtpProtocol.RESP_OK) {
                        log(LogDirection.INFO, "USB-C PTP fotoğraf çekimi tetiklendi (0x100E).")
                        Result.success(Unit)
                    } else {
                        Result.failure(IllegalStateException("Çekim reddedildi: ${FujifilmPtpProtocol.responseCodeName(resp.code)} (Kameranın USB Modunu 'USB Tether Shooting' yapın)."))
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

    override suspend fun readExposureSettings(): Result<CameraExposureSettings> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Aktif USB-C PTP oturumu yok."))
                try {
                    val isoRaw = getDevicePropValue(FujifilmPtpProtocol.PROP_EXPOSURE_INDEX)?.let { FujifilmPtpProtocol.decodeUInt16Le(it) }
                    val fRaw = getDevicePropValue(FujifilmPtpProtocol.PROP_F_NUMBER)?.let { FujifilmPtpProtocol.decodeUInt16Le(it) }
                    val expRaw = getDevicePropValue(FujifilmPtpProtocol.PROP_EXPOSURE_TIME)?.let { FujifilmPtpProtocol.decodeUInt32Le(it) }
                    val evRaw = getDevicePropValue(FujifilmPtpProtocol.PROP_EXPOSURE_BIAS)?.let { FujifilmPtpProtocol.decodeInt16Le(it) }
                    val simRaw = getDevicePropValue(FujifilmPtpProtocol.PROP_FILM_SIMULATION)?.let { FujifilmPtpProtocol.decodeUInt16Le(it) }
                    Result.success(
                        CameraExposureSettings(
                            iso = if (isoRaw == null || isoRaw == 0xFFFF) 0 else isoRaw,
                            apertureF100 = fRaw ?: 280,
                            shutterSpeedUs = if (expRaw != null && expRaw > 0) expRaw * 100L else 8000L,
                            exposureBiasMilliEv = evRaw ?: 0,
                            filmSimulation = simRaw?.let { FilmSimulation.fromPtpCode(it) } ?: FilmSimulation.CLASSIC_CHROME
                        )
                    )
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

    override suspend fun applyExposureSettings(settings: CameraExposureSettings): Result<CameraExposureSettings> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Aktif USB-C PTP oturumu yok."))
                try {
                    val isoVal = if (settings.iso <= 0) 0xFFFF else settings.iso
                    runCatching { setDevicePropValue(FujifilmPtpProtocol.PROP_EXPOSURE_INDEX, FujifilmPtpProtocol.encodeUInt16Le(isoVal)) }
                    runCatching { setDevicePropValue(FujifilmPtpProtocol.PROP_F_NUMBER, FujifilmPtpProtocol.encodeUInt16Le(settings.apertureF100)) }
                    runCatching { setDevicePropValue(FujifilmPtpProtocol.PROP_EXPOSURE_TIME, FujifilmPtpProtocol.encodeUInt32Le((settings.shutterSpeedUs / 100L).coerceAtLeast(1L).toInt())) }
                    runCatching { setDevicePropValue(FujifilmPtpProtocol.PROP_EXPOSURE_BIAS, FujifilmPtpProtocol.encodeInt16Le(settings.exposureBiasMilliEv)) }
                    runCatching { setDevicePropValue(FujifilmPtpProtocol.PROP_FILM_SIMULATION, FujifilmPtpProtocol.encodeUInt16Le(settings.filmSimulation.ptpCode)) }
                    Result.success(settings)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

    override suspend fun fetchLiveViewFrame(): Result<ByteArray?> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Aktif USB-C PTP oturumu yok."))
                try {
                    val (resp, data) = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_FUJI_GET_LIVE_VIEW
                    )
                    if (resp.code == FujifilmPtpProtocol.RESP_OK && data.isNotEmpty()) {
                        Result.success(FujifilmPtpProtocol.extractJpegSlice(data))
                    } else {
                        Result.success(null)
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

    private suspend fun selectSlotCursor(slot: CameraSlot) {
        val (resp, _) = executeTransactionWithRetry(
            opCode = FujifilmPtpProtocol.OP_SET_DEVICE_PROP_VALUE,
            params = intArrayOf(FujifilmPtpProtocol.PROP_CUSTOM_SLOT_CURSOR),
            outgoingData = FujifilmPtpProtocol.encodeUInt16Le(slot.index)
        )
        if (resp.code != FujifilmPtpProtocol.RESP_OK) {
            val extraHint = if (resp.code == FujifilmPtpProtocol.RESP_OPERATION_NOT_SUPPORTED ||
                resp.code == FujifilmPtpProtocol.RESP_DEVICE_PROP_NOT_SUPPORTED
            ) {
                " — Kamerada Ayarlar > Bağlantı Ayarı > USB Modu'nu 'USB RAW CONV./BACKUP RESTORE' olarak değiştirin."
            } else {
                ""
            }
            throw IllegalStateException(
                "Slot seçimi (0xD18C -> ${slot.code}) reddedildi: " +
                    FujifilmPtpProtocol.responseCodeName(resp.code) + extraHint
            )
        }
    }

    private suspend fun getDevicePropValue(propCode: Int): ByteArray? {
        val (resp, data) = executeTransactionWithRetry(
            opCode = FujifilmPtpProtocol.OP_GET_DEVICE_PROP_VALUE,
            params = intArrayOf(propCode)
        )
        return when (resp.code) {
            FujifilmPtpProtocol.RESP_OK -> data
            FujifilmPtpProtocol.RESP_DEVICE_PROP_NOT_SUPPORTED,
            FujifilmPtpProtocol.RESP_OPERATION_NOT_SUPPORTED -> {
                log(
                    LogDirection.WARN,
                    "USB PTP ${FujifilmPtpProtocol.propertyName(propCode)} (0x%04X) desteklenmiyor."
                        .format(propCode)
                )
                null
            }
            else -> throw IllegalStateException(
                "GetDevicePropValue(0x%04X) hatası: %s"
                    .format(propCode, FujifilmPtpProtocol.responseCodeName(resp.code))
            )
        }
    }

    private suspend fun setDevicePropValue(propCode: Int, payload: ByteArray) {
        val (resp, _) = executeTransactionWithRetry(
            opCode = FujifilmPtpProtocol.OP_SET_DEVICE_PROP_VALUE,
            params = intArrayOf(propCode),
            outgoingData = payload
        )
        if (resp.code != FujifilmPtpProtocol.RESP_OK) {
            throw IllegalStateException(
                "SetDevicePropValue(${FujifilmPtpProtocol.propertyName(propCode)} / 0x%04X) reddedildi: %s"
                    .format(propCode, FujifilmPtpProtocol.responseCodeName(resp.code))
            )
        }
    }

    private suspend fun executeTransactionWithRetry(
        opCode: Int,
        params: IntArray = IntArray(0),
        outgoingData: ByteArray? = null
    ): Pair<FujifilmPtpProtocol.UsbPtpPacket, ByteArray> {
        repeat(MAX_BUSY_RETRIES) { attempt ->
            val res = executeSingleUsbPtpTransaction(opCode, params, outgoingData)
            if (res.first.code != FujifilmPtpProtocol.RESP_DEVICE_BUSY ||
                attempt == MAX_BUSY_RETRIES - 1
            ) {
                return res
            }
            log(LogDirection.WARN, "USB PTP DeviceBusy, yeniden deneniyor...")
            delay(150L * (attempt + 1))
        }
        throw IllegalStateException("USB PTP işlem zaman aşımı")
    }

    private fun executeSingleUsbPtpTransaction(
        opCode: Int,
        params: IntArray,
        outgoingData: ByteArray?
    ): Pair<FujifilmPtpProtocol.UsbPtpPacket, ByteArray> {
        val conn = usbConnection ?: throw IllegalStateException("USB bağlantısı yok")
        val epIn = endpointIn ?: throw IllegalStateException("USB Bulk-IN endpoint yok")
        val epOut = endpointOut ?: throw IllegalStateException("USB Bulk-OUT endpoint yok")

        val txId = txCounter.incrementAndGet()
        val cmdBytes = FujifilmPtpProtocol.buildUsbCommandPacket(opCode, txId, *params)
        val paramDesc = params.joinToString(", ") { "0x%04X".format(it) }
        log(
            LogDirection.TX,
            "USB PTP ${FujifilmPtpProtocol.operationName(opCode)} [$paramDesc] tx=$txId",
            cmdBytes.toHexString()
        )
        bulkWriteAll(conn, epOut, cmdBytes)

        if (outgoingData != null) {
            val dataContainer = FujifilmPtpProtocol.buildUsbDataPacket(opCode, txId, outgoingData)
            log(
                LogDirection.TX,
                "USB PTP DataOut (${outgoingData.size} B) tx=$txId",
                dataContainer.toHexString()
            )
            bulkWriteAll(conn, epOut, dataContainer)
        }

        val buffer = ByteArrayOutputStream()
        val scratch = ByteArray(maxOf(epIn.maxPacketSize, BULK_READ_CHUNK_SIZE))
        var incomingData = ByteArray(0)

        while (true) {
            val container = readNextContainer(conn, epIn, buffer, scratch)
            when (container.type) {
                FujifilmPtpProtocol.CONTAINER_TYPE_DATA -> {
                    incomingData = container.payload
                }
                FujifilmPtpProtocol.CONTAINER_TYPE_RESPONSE -> {
                    log(
                        LogDirection.RX,
                        "USB PTP Resp=${FujifilmPtpProtocol.responseCodeName(container.code)} " +
                            "tx=${container.transactionId} (${incomingData.size} B)",
                        if (incomingData.isNotEmpty()) {
                            incomingData.toHexString()
                        } else {
                            FujifilmPtpProtocol.buildUsbResponsePacket(
                                container.code,
                                container.transactionId,
                                *container.params.toIntArray()
                            ).toHexString()
                        }
                    )
                    return container to incomingData
                }
                FujifilmPtpProtocol.CONTAINER_TYPE_EVENT -> {
                    log(
                        LogDirection.INFO,
                        "USB PTP Event 0x%04X".format(container.code),
                        container.payload.toHexString()
                    )
                }
                else -> {
                    throw IllegalStateException("Beklenmeyen USB PTP konteyner tipi: ${container.type}")
                }
            }
        }
    }

    private fun bulkWriteAll(conn: UsbDeviceConnection, epOut: UsbEndpoint, data: ByteArray) {
        var offset = 0
        while (offset < data.size) {
            val chunkLen = minOf(data.size - offset, BULK_WRITE_CHUNK_SIZE)
            val slice = if (offset == 0 && chunkLen == data.size) {
                data
            } else {
                data.copyOfRange(offset, offset + chunkLen)
            }
            val written = conn.bulkTransfer(epOut, slice, slice.size, USB_TRANSFER_TIMEOUT_MS)
            if (written <= 0) {
                throw IllegalStateException(
                    "USB bulkTransfer yazma başarısız (written=$written, offset=$offset/${data.size})"
                )
            }
            offset += written
        }
    }

    private fun readNextContainer(
        conn: UsbDeviceConnection,
        epIn: UsbEndpoint,
        accumulator: ByteArrayOutputStream,
        scratch: ByteArray
    ): FujifilmPtpProtocol.UsbPtpPacket {
        while (accumulator.size() < FujifilmPtpProtocol.USB_HEADER_SIZE) {
            val read = conn.bulkTransfer(epIn, scratch, scratch.size, USB_TRANSFER_TIMEOUT_MS)
            if (read <= 0) {
                throw IllegalStateException("USB bulkTransfer okuma hatası / zaman aşımı (read=$read)")
            }
            accumulator.write(scratch, 0, read)
        }

        var current = accumulator.toByteArray()
        val containerLen = FujifilmPtpProtocol.decodeUInt32Le(current, 0)
        if (containerLen < FujifilmPtpProtocol.USB_HEADER_SIZE || containerLen > MAX_CONTAINER_BYTES) {
            throw IllegalStateException("Geçersiz USB PTP konteyner uzunluğu: $containerLen")
        }

        while (accumulator.size() < containerLen) {
            val read = conn.bulkTransfer(epIn, scratch, scratch.size, USB_TRANSFER_TIMEOUT_MS)
            if (read <= 0) {
                throw IllegalStateException(
                    "USB PTP veri devamı okunamadı (${accumulator.size()}/$containerLen B)"
                )
            }
            accumulator.write(scratch, 0, read)
        }

        current = accumulator.toByteArray()
        val containerBytes = current.copyOfRange(0, containerLen)
        accumulator.reset()
        if (current.size > containerLen) {
            accumulator.write(current, containerLen, current.size - containerLen)
        }

        return FujifilmPtpProtocol.parseUsbPacket(containerBytes)
            ?: throw IllegalStateException("USB PTP paketi çözümlenemedi")
    }

    private fun hasPtpInterface(device: UsbDevice): Boolean {
        for (i in 0 until device.interfaceCount) {
            val intf = device.getInterface(i)
            if (intf.interfaceClass == UsbConstants.USB_CLASS_STILL_IMAGE) return true
        }
        return false
    }

    private fun findBulkEndpoints(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint>? {
        val candidates = (0 until device.interfaceCount).map { device.getInterface(it) }
        val sorted = candidates.sortedBy { intf ->
            when (intf.interfaceClass) {
                UsbConstants.USB_CLASS_STILL_IMAGE -> 0
                UsbConstants.USB_CLASS_VENDOR_SPEC -> 1
                else -> 2
            }
        }
        for (intf in sorted) {
            var bulkIn: UsbEndpoint? = null
            var bulkOut: UsbEndpoint? = null
            for (j in 0 until intf.endpointCount) {
                val ep = intf.getEndpoint(j)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN && bulkIn == null) {
                        bulkIn = ep
                    } else if (ep.direction == UsbConstants.USB_DIR_OUT && bulkOut == null) {
                        bulkOut = ep
                    }
                }
            }
            if (bulkIn != null && bulkOut != null) {
                return Triple(intf, bulkIn, bulkOut)
            }
        }
        return null
    }

    private fun isConnectedInternal(): Boolean =
        sessionOpen && usbConnection != null && endpointIn != null && endpointOut != null

    private fun closeUsbInternal() {
        sessionOpen = false
        val conn = usbConnection
        val intf = claimedInterface
        usbConnection = null
        claimedInterface = null
        endpointIn = null
        endpointOut = null
        if (conn != null) {
            if (intf != null) {
                try {
                    conn.releaseInterface(intf)
                } catch (_: Exception) {
                }
            }
            try {
                conn.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun log(direction: LogDirection, message: String, hexPayload: String? = null) {
        _logs.tryEmit(
            ProtocolLogEntry(
                direction = direction,
                transport = TransportType.USB_OTG_PTP,
                message = message,
                hexPayload = hexPayload
            )
        )
    }

    companion object {
        const val FUJIFILM_USB_VENDOR_ID = 0x04CB // 1227 decimal
        private const val USB_TRANSFER_TIMEOUT_MS = 5_000
        private const val BULK_READ_CHUNK_SIZE = 16_384
        private const val BULK_WRITE_CHUNK_SIZE = 16_384
        private const val MAX_CONTAINER_BYTES = 4 * 1024 * 1024
        private const val MAX_BUSY_RETRIES = 3
    }
}
