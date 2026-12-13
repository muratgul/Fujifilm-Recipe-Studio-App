package com.xt5recipe.app.camera.transport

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
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/**
 * TCP PTP/IP transport (default 192.168.0.1:55740) for Fujifilm X-T5 wireless camera connection
 * after Wi-Fi AP / BLE handoff.
 */
class FujifilmWifiPtpIpTransport(
    private val defaultHost: String = DEFAULT_HOST,
    private val defaultPort: Int = FujifilmPtpProtocol.PTPIP_PORT
) : CameraTransport {

    override val type: TransportType = TransportType.WIFI_PTP_IP
    override val supportsLiveView: Boolean = true
    override val supportsManualExposure: Boolean = true

    private val _logs = MutableSharedFlow<ProtocolLogEntry>(extraBufferCapacity = 128)
    override val logs: Flow<ProtocolLogEntry> = _logs.asSharedFlow()

    private val _discoveredGattServices = MutableStateFlow<List<BleGattProfileSummary>>(emptyList())
    override val discoveredGattServices: StateFlow<List<BleGattProfileSummary>> =
        _discoveredGattServices.asStateFlow()

    private val ioMutex = Mutex()
    private val txCounter = AtomicInteger(0)

    private var commandSocket: Socket? = null
    private var commandInput: BufferedInputStream? = null
    private var commandOutput: BufferedOutputStream? = null
    private var eventSocket: Socket? = null
    private var sessionOpen: Boolean = false

    override suspend fun scanDevices(timeoutMs: Long): List<DiscoveredCamera> =
        withContext(Dispatchers.IO) {
            val probeTimeout = timeoutMs.coerceIn(500L, 2500L).toInt()
            log(LogDirection.INFO, "Wi-Fi PTP/IP hedefi taranıyor: $defaultHost:$defaultPort...")
            val reachable = probeEndpoint(defaultHost, defaultPort, probeTimeout)
            val subtitle = if (reachable) {
                "$defaultHost:$defaultPort erişilebilir — PTP/IP hazır"
            } else {
                "Kameranın Wi-Fi ağına bağlanın ($defaultHost:$defaultPort)"
            }
            log(
                if (reachable) LogDirection.INFO else LogDirection.WARN,
                "Wi-Fi PTP/IP tarama sonucu ($defaultHost:$defaultPort): " +
                    if (reachable) "Erişilebilir" else "Yanıt yok (manuel bağlanmayı deneyebilirsiniz)"
            )
            listOf(
                DiscoveredCamera(
                    id = "wifi-$defaultHost-$defaultPort",
                    name = "Fujifilm X-T5 (Wi-Fi PTP/IP)",
                    address = "$defaultHost:$defaultPort",
                    transport = TransportType.WIFI_PTP_IP,
                    rssi = null,
                    isFujifilmLikely = true,
                    subtitle = subtitle
                )
            )
        }

    override suspend fun connect(camera: DiscoveredCamera): Result<CameraDeviceInfo> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                closeSocketsInternal()
                val (host, port) = parseHostPort(camera.address)
                try {
                    log(LogDirection.INFO, "TCP PTP/IP bağlantısı açılıyor: $host:$port...")
                    val socket = Socket()
                    socket.tcpNoDelay = true
                    socket.soTimeout = SOCKET_IO_TIMEOUT_MS
                    socket.connect(InetSocketAddress(host, port), SOCKET_CONNECT_TIMEOUT_MS)

                    val input = BufferedInputStream(socket.getInputStream())
                    val output = BufferedOutputStream(socket.getOutputStream())
                    commandSocket = socket
                    commandInput = input
                    commandOutput = output
                    txCounter.set(0)

                    // 1. PTP/IP InitCommandRequest -> InitCommandAck
                    val initReq = FujifilmPtpProtocol.buildPtpIpInitCommandRequest(
                        clientGuid = CLIENT_GUID,
                        friendlyName = "XT5 Recipe Studio"
                    )
                    log(LogDirection.TX, "PTP/IP InitCommandRequest", initReq.toHexString())
                    output.write(initReq)
                    output.flush()

                    val ackPacket = FujifilmPtpProtocol.readPtpIpPacket(input)
                    log(
                        LogDirection.RX,
                        "PTP/IP InitYanıt (type=0x%X, len=%d)".format(ackPacket.packetType, ackPacket.length),
                        ackPacket.body.toHexString()
                    )
                    if (ackPacket.packetType == FujifilmPtpProtocol.PTPIP_INIT_FAIL) {
                        val failReason = if (ackPacket.body.size >= 4) {
                            FujifilmPtpProtocol.decodeUInt32Le(ackPacket.body, 0)
                        } else {
                            -1
                        }
                        throw IllegalStateException(
                            "Kamera PTP/IP bağlantısını reddetti (InitFail reason=0x%X). " +
                                "Kamera ekranında Wi-Fi eşleştirme onayını kontrol edin.".format(failReason)
                        )
                    }
                    val initAck = FujifilmPtpProtocol.parsePtpIpInitAck(ackPacket)
                        ?: throw IllegalStateException("Geçersiz PTP/IP InitCommandAck yanıtı.")

                    log(
                        LogDirection.INFO,
                        "PTP/IP El Sıkışma OK: conn=#${initAck.connectionNumber}, kamera='${initAck.cameraName}'"
                    )

                    // 2. Optional PTP/IP Event Channel (some Fujifilm firmwares require it)
                    openEventChannelSafely(host, port, initAck.connectionNumber)

                    // 3. OpenSession (0x1002)
                    val openSessionRes = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_OPEN_SESSION,
                        params = intArrayOf(1)
                    )
                    if (openSessionRes.first.responseCode != FujifilmPtpProtocol.RESP_OK &&
                        openSessionRes.first.responseCode != FujifilmPtpProtocol.RESP_SESSION_ALREADY_OPEN
                    ) {
                        throw IllegalStateException(
                            "PTP OpenSession başarısız: " +
                                FujifilmPtpProtocol.responseCodeName(openSessionRes.first.responseCode)
                        )
                    }
                    sessionOpen = true

                    // 4. GetDeviceInfo (0x1001)
                    val (_, deviceInfoBytes) = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_GET_DEVICE_INFO
                    )
                    val parsedInfo = FujifilmPtpProtocol.parseDeviceInfo(deviceInfoBytes)
                    val model = parsedInfo?.model?.takeIf { it.isNotBlank() }
                        ?: initAck.cameraName.ifBlank { camera.name }
                    val firmware = parsedInfo?.deviceVersion?.takeIf { it.isNotBlank() } ?: "Wi-Fi PTP/IP"
                    val serial = parsedInfo?.serialNumber?.takeIf { it.isNotBlank() } ?: host

                    log(
                        LogDirection.INFO,
                        "Wi-Fi PTP/IP bağlı: $model | FW=$firmware | S/N=$serial"
                    )

                    Result.success(
                        CameraDeviceInfo(
                            modelName = model,
                            firmwareVersion = firmware,
                            serialNumber = serial,
                            transport = TransportType.WIFI_PTP_IP,
                            batteryPercent = null,
                            supportedSlotCount = 7
                        )
                    )
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "Wi-Fi PTP/IP bağlantı hatası: ${e.message}")
                    closeSocketsInternal()
                    Result.failure(e)
                }
            }
        }

    override suspend fun disconnect() {
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (sessionOpen && commandOutput != null) {
                    try {
                        executeTransactionWithRetry(FujifilmPtpProtocol.OP_CLOSE_SESSION)
                    } catch (_: Exception) {
                    }
                }
                if (commandSocket != null) {
                    log(LogDirection.INFO, "Wi-Fi PTP/IP bağlantısı kapatıldı.")
                }
                closeSocketsInternal()
            }
        }
    }

    override suspend fun readAllSlots(): Result<Map<CameraSlot, SlotAssignment>> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) {
                    return@withContext Result.failure(
                        IllegalStateException("Wi-Fi PTP/IP oturumu açık değil.")
                    )
                }
                try {
                    val map = linkedMapOf<CameraSlot, SlotAssignment>()
                    for (slot in CameraSlot.entries) {
                        map[slot] = readSlotInternal(slot)
                    }
                    Result.success(map)
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "Wi-Fi PTP/IP tüm slot okuma hatası: ${e.message}")
                    Result.failure(e)
                }
            }
        }

    override suspend fun readSlot(slot: CameraSlot): Result<SlotAssignment> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) {
                    return@withContext Result.failure(
                        IllegalStateException("Wi-Fi PTP/IP oturumu açık değil.")
                    )
                }
                try {
                    Result.success(readSlotInternal(slot))
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "Wi-Fi PTP/IP ${slot.code} okuma hatası: ${e.message}")
                    Result.failure(e)
                }
            }
        }

    override suspend fun writeSlot(slot: CameraSlot, recipe: Recipe): Result<SlotAssignment> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) {
                    return@withContext Result.failure(
                        IllegalStateException("Wi-Fi PTP/IP oturumu açık değil.")
                    )
                }
                try {
                    selectSlotCursor(slot)
                    val propMap = FujifilmPtpProtocol.encodeRecipeToPropertyMap(recipe)
                    for ((propCode, payload) in propMap) {
                        setDevicePropValue(propCode, payload)
                    }
                    val written = recipe.copy(name = recipe.cameraSlotSafeName())
                    log(
                        LogDirection.INFO,
                        "Wi-Fi PTP/IP ${slot.code} güncellendi: '${written.name}'"
                    )
                    Result.success(SlotAssignment(slot = slot, recipe = written))
                } catch (e: Exception) {
                    log(LogDirection.ERROR, "Wi-Fi PTP/IP ${slot.code} yazma hatası: ${e.message}")
                    Result.failure(e)
                }
            }
        }

    private suspend fun readSlotInternal(slot: CameraSlot): SlotAssignment {
        selectSlotCursor(slot)
        val props = LinkedHashMap<Int, ByteArray>(FujifilmPtpProtocol.ALL_SLOT_RECIPE_PROPERTIES.size)
        for (propCode in FujifilmPtpProtocol.ALL_SLOT_RECIPE_PROPERTIES) {
            val valueBytes = getDevicePropValue(propCode)
            if (valueBytes != null) {
                props[propCode] = valueBytes
            }
        }
        val recipe = FujifilmPtpProtocol.decodeRecipeFromPropertyMap(slot, props)
        return SlotAssignment(slot = slot, recipe = recipe)
    }

    override suspend fun triggerShutterCapture(): Result<Unit> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Wi-Fi PTP/IP oturumu açık değil."))
                try {
                    val (resp, _) = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_INITIATE_CAPTURE,
                        params = intArrayOf(0, 0)
                    )
                    if (resp.responseCode == FujifilmPtpProtocol.RESP_OK) {
                        log(LogDirection.INFO, "Wi-Fi PTP/IP fotoğraf çekimi tetiklendi (0x100E).")
                        Result.success(Unit)
                    } else {
                        Result.failure(IllegalStateException("Çekim reddedildi: ${FujifilmPtpProtocol.responseCodeName(resp.responseCode)}"))
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

    override suspend fun readExposureSettings(): Result<CameraExposureSettings> =
        ioMutex.withLock {
            withContext(Dispatchers.IO) {
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Wi-Fi PTP/IP oturumu açık değil."))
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
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Wi-Fi PTP/IP oturumu açık değil."))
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
                if (!isConnectedInternal()) return@withContext Result.failure(IllegalStateException("Wi-Fi PTP/IP oturumu açık değil."))
                try {
                    val (resp, data) = executeTransactionWithRetry(
                        opCode = FujifilmPtpProtocol.OP_FUJI_GET_LIVE_VIEW
                    )
                    if (resp.responseCode == FujifilmPtpProtocol.RESP_OK && data.isNotEmpty()) {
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
        setDevicePropValue(
            propCode = FujifilmPtpProtocol.PROP_CUSTOM_SLOT_CURSOR,
            payload = FujifilmPtpProtocol.encodeUInt16Le(slot.index)
        )
    }

    private suspend fun getDevicePropValue(propCode: Int): ByteArray? {
        val (resp, data) = executeTransactionWithRetry(
            opCode = FujifilmPtpProtocol.OP_GET_DEVICE_PROP_VALUE,
            params = intArrayOf(propCode)
        )
        return when (resp.responseCode) {
            FujifilmPtpProtocol.RESP_OK -> data
            FujifilmPtpProtocol.RESP_DEVICE_PROP_NOT_SUPPORTED,
            FujifilmPtpProtocol.RESP_OPERATION_NOT_SUPPORTED -> {
                log(
                    LogDirection.WARN,
                    "Kamera ${FujifilmPtpProtocol.propertyName(propCode)} (0x%04X) özelliğini desteklemedi: %s"
                        .format(propCode, FujifilmPtpProtocol.responseCodeName(resp.responseCode))
                )
                null
            }
            else -> throw IllegalStateException(
                "GetDevicePropValue(0x%04X) hatası: %s"
                    .format(propCode, FujifilmPtpProtocol.responseCodeName(resp.responseCode))
            )
        }
    }

    private suspend fun setDevicePropValue(propCode: Int, payload: ByteArray) {
        val (resp, _) = executeTransactionWithRetry(
            opCode = FujifilmPtpProtocol.OP_SET_DEVICE_PROP_VALUE,
            params = intArrayOf(propCode),
            outgoingData = payload
        )
        if (resp.responseCode != FujifilmPtpProtocol.RESP_OK) {
            throw IllegalStateException(
                "SetDevicePropValue(${FujifilmPtpProtocol.propertyName(propCode)} / 0x%04X) reddedildi: %s"
                    .format(propCode, FujifilmPtpProtocol.responseCodeName(resp.responseCode))
            )
        }
    }

    private suspend fun executeTransactionWithRetry(
        opCode: Int,
        params: IntArray = IntArray(0),
        outgoingData: ByteArray? = null
    ): Pair<FujifilmPtpProtocol.PtpIpCmdResponse, ByteArray> {
        repeat(MAX_BUSY_RETRIES) { attempt ->
            val result = executeSingleTransaction(opCode, params, outgoingData)
            if (result.first.responseCode != FujifilmPtpProtocol.RESP_DEVICE_BUSY ||
                attempt == MAX_BUSY_RETRIES - 1
            ) {
                return result
            }
            log(LogDirection.WARN, "Kamera meşgul (DeviceBusy), yeniden deneniyor...")
            delay(150L * (attempt + 1))
        }
        throw IllegalStateException("PTP/IP işlem zaman aşımı")
    }

    private fun executeSingleTransaction(
        opCode: Int,
        params: IntArray,
        outgoingData: ByteArray?
    ): Pair<FujifilmPtpProtocol.PtpIpCmdResponse, ByteArray> {
        val input = commandInput ?: throw IllegalStateException("PTP/IP okuma akışı kapalı")
        val output = commandOutput ?: throw IllegalStateException("PTP/IP yazma akışı kapalı")

        val txId = txCounter.incrementAndGet()
        val cmdBytes = FujifilmPtpProtocol.buildPtpIpCmdRequest(
            opCode = opCode,
            transactionId = txId,
            hasDataToSend = outgoingData != null,
            params = params
        )
        val paramSummary = params.joinToString(", ") { "0x%04X".format(it) }
        log(
            LogDirection.TX,
            "PTP/IP ${FujifilmPtpProtocol.operationName(opCode)} [$paramSummary] tx=$txId",
            cmdBytes.toHexString()
        )
        output.write(cmdBytes)

        if (outgoingData != null) {
            val startPkt = FujifilmPtpProtocol.buildPtpIpStartData(txId, outgoingData.size.toLong())
            val endPkt = FujifilmPtpProtocol.buildPtpIpEndData(txId, outgoingData)
            log(
                LogDirection.TX,
                "PTP/IP DataOut (${outgoingData.size} B) tx=$txId",
                outgoingData.toHexString()
            )
            output.write(startPkt)
            output.write(endPkt)
        }
        output.flush()

        val incomingData = ByteArrayOutputStream()
        while (true) {
            val packet = FujifilmPtpProtocol.readPtpIpPacket(input)
            when (packet.packetType) {
                FujifilmPtpProtocol.PTPIP_START_DATA -> {
                    // 4-byte txId + 8-byte totalLen
                }
                FujifilmPtpProtocol.PTPIP_DATA,
                FujifilmPtpProtocol.PTPIP_END_DATA -> {
                    if (packet.body.size > 4) {
                        incomingData.write(packet.body, 4, packet.body.size - 4)
                    }
                }
                FujifilmPtpProtocol.PTPIP_CMD_RESPONSE -> {
                    val cmdResp = FujifilmPtpProtocol.parsePtpIpCmdResponse(packet)
                        ?: throw IllegalStateException("Geçersiz PTP/IP CmdResponse")
                    val rxBytes = incomingData.toByteArray()
                    log(
                        LogDirection.RX,
                        "PTP/IP Resp=${FujifilmPtpProtocol.responseCodeName(cmdResp.responseCode)} " +
                            "tx=${cmdResp.transactionId} (${rxBytes.size} B)",
                        if (rxBytes.isNotEmpty()) rxBytes.toHexString() else packet.body.toHexString()
                    )
                    return cmdResp to rxBytes
                }
                FujifilmPtpProtocol.PTPIP_PING -> {
                    val pong = ByteBuffer.allocate(8)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .putInt(8)
                        .putInt(FujifilmPtpProtocol.PTPIP_PONG)
                        .array()
                    output.write(pong)
                    output.flush()
                }
                FujifilmPtpProtocol.PTPIP_EVENT -> {
                    log(LogDirection.INFO, "PTP/IP Kamera Olayı", packet.body.toHexString())
                }
                else -> {
                    log(
                        LogDirection.WARN,
                        "Beklenmeyen PTP/IP paket tipi: 0x%X".format(packet.packetType),
                        packet.body.toHexString()
                    )
                }
            }
        }
    }

    private fun openEventChannelSafely(host: String, port: Int, connectionNumber: Int) {
        try {
            val evSock = Socket()
            evSock.tcpNoDelay = true
            evSock.soTimeout = 1500
            evSock.connect(InetSocketAddress(host, port), 1500)
            val evOut = BufferedOutputStream(evSock.getOutputStream())
            val evIn = BufferedInputStream(evSock.getInputStream())
            val req = FujifilmPtpProtocol.buildPtpIpInitEventRequest(connectionNumber)
            evOut.write(req)
            evOut.flush()
            val ack = FujifilmPtpProtocol.readPtpIpPacket(evIn)
            if (ack.packetType == FujifilmPtpProtocol.PTPIP_INIT_EVENT_ACK) {
                eventSocket = evSock
                log(LogDirection.INFO, "PTP/IP Event kanalı açıldı.")
            } else {
                evSock.close()
            }
        } catch (_: Exception) {
            // Single-socket PTP/IP servers ignore or reject secondary event channel; safe to continue
        }
    }

    private fun probeEndpoint(host: String, port: Int, timeoutMs: Int): Boolean =
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }

    private fun parseHostPort(address: String): Pair<String, Int> {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return defaultHost to defaultPort
        val colonIdx = trimmed.lastIndexOf(':')
        return if (colonIdx > 0 && colonIdx < trimmed.length - 1) {
            val host = trimmed.substring(0, colonIdx)
            val port = trimmed.substring(colonIdx + 1).toIntOrNull() ?: defaultPort
            host to port
        } else {
            trimmed to defaultPort
        }
    }

    private fun isConnectedInternal(): Boolean =
        sessionOpen && commandSocket?.isConnected == true && commandSocket?.isClosed == false

    private fun closeSocketsInternal() {
        sessionOpen = false
        try {
            commandInput?.close()
        } catch (_: Exception) {
        }
        try {
            commandOutput?.close()
        } catch (_: Exception) {
        }
        try {
            commandSocket?.close()
        } catch (_: Exception) {
        }
        try {
            eventSocket?.close()
        } catch (_: Exception) {
        }
        commandInput = null
        commandOutput = null
        commandSocket = null
        eventSocket = null
    }

    private fun log(direction: LogDirection, message: String, hexPayload: String? = null) {
        _logs.tryEmit(
            ProtocolLogEntry(
                direction = direction,
                transport = TransportType.WIFI_PTP_IP,
                message = message,
                hexPayload = hexPayload
            )
        )
    }

    companion object {
        const val DEFAULT_HOST = "192.168.0.1"
        private const val SOCKET_CONNECT_TIMEOUT_MS = 5_000
        private const val SOCKET_IO_TIMEOUT_MS = 6_000
        private const val MAX_BUSY_RETRIES = 3

        private val CLIENT_GUID: ByteArray = run {
            val uuid = UUID.fromString("58543552-6563-6970-6553-747564696f01")
            ByteBuffer.allocate(16)
                .order(ByteOrder.BIG_ENDIAN)
                .putLong(uuid.mostSignificantBits)
                .putLong(uuid.leastSignificantBits)
                .array()
        }
    }
}
