package com.xt5recipe.app.camera.transport

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.xt5recipe.app.camera.CameraTransport
import com.xt5recipe.app.camera.protocol.FujifilmBleProtocol
import com.xt5recipe.app.camera.protocol.FujifilmPtpProtocol
import com.xt5recipe.app.camera.protocol.toHexString
import com.xt5recipe.app.domain.model.BleGattProfileSummary
import com.xt5recipe.app.domain.model.CameraDeviceInfo
import com.xt5recipe.app.domain.model.CameraExposureSettings
import java.io.ByteArrayOutputStream
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.DRangePriority
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.DynamicRange
import com.xt5recipe.app.domain.model.EffectStrength
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.GrainRoughness
import com.xt5recipe.app.domain.model.GrainSize
import com.xt5recipe.app.domain.model.LogDirection
import com.xt5recipe.app.domain.model.ProtocolLogEntry
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeCategory
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TransportType
import com.xt5recipe.app.domain.model.WhiteBalanceMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Realistic in-memory Fujifilm X-T5 (Firmware 4.10) simulator transport.
 * Pre-populates C1–C7 with authentic recipes, simulates BLE/PTP latencies (120–250 ms),
 * emits real TX/RX hex traffic from [FujifilmPtpProtocol] and [FujifilmBleProtocol],
 * exposes realistic GATT services for the GATT Inspector, and persists slot writes in memory.
 */
class DemoXT5Transport : CameraTransport {

    override val type: TransportType = TransportType.DEMO_XT5

    private val _logs = MutableSharedFlow<ProtocolLogEntry>(extraBufferCapacity = 128)
    override val logs: Flow<ProtocolLogEntry> = _logs.asSharedFlow()

    private val _discoveredGattServices = MutableStateFlow<List<BleGattProfileSummary>>(emptyList())
    override val discoveredGattServices: StateFlow<List<BleGattProfileSummary>> =
        _discoveredGattServices.asStateFlow()

    private val simMutex = Mutex()
    private val txCounter = AtomicInteger(0)
    private var isConnected: Boolean = false
    private var currentExposure: CameraExposureSettings = CameraExposureSettings()
    private var liveFrameCounter: Int = 0

    override val supportsLiveView: Boolean = true
    override val supportsManualExposure: Boolean = true

    private val slotStore = ConcurrentHashMap<CameraSlot, SlotAssignment>().apply {
        defaultSlotRecipes().forEach { (slot, recipe) ->
            put(slot, SlotAssignment(slot = slot, recipe = recipe))
        }
    }

    override suspend fun scanDevices(timeoutMs: Long): List<DiscoveredCamera> {
        log(LogDirection.INFO, "Demo X-T5 simülatörü taranıyor...")
        delay(140L)
        val camera = DEMO_CAMERA
        log(LogDirection.INFO, "Simüle edilen kamera hazır: ${camera.name} (${camera.address})")
        return listOf(camera)
    }

    override suspend fun connect(camera: DiscoveredCamera): Result<CameraDeviceInfo> =
        simMutex.withLock {
            log(LogDirection.INFO, "Demo X-T5 bağlantısı başlatılıyor (BLE + PTP/IP Hibrit Simülasyon)...")
            delay(130L)

            // Simulate BLE MTU + GATT discovery
            val gattServices = DEMO_GATT_SERVICES
            _discoveredGattServices.value = gattServices
            log(
                LogDirection.INFO,
                "BLE GATT keşfi OK: MTU=247, ${gattServices.size} servis (91f1de68-dff6-466e-8b65-ff13b0f16fb8)"
            )

            // Simulate PTP OpenSession (0x1002)
            val txOpen = txCounter.incrementAndGet()
            val openCmd = FujifilmPtpProtocol.buildUsbCommandPacket(
                FujifilmPtpProtocol.OP_OPEN_SESSION,
                txOpen,
                1
            )
            log(LogDirection.TX, "PTP OpenSession (0x1002) tx=$txOpen", openCmd.toHexString())
            delay(120L)
            val openResp = FujifilmPtpProtocol.buildUsbResponsePacket(
                FujifilmPtpProtocol.RESP_OK,
                txOpen
            )
            log(LogDirection.RX, "PTP Resp=OK (0x2001) tx=$txOpen", openResp.toHexString())

            // Simulate PTP GetDeviceInfo (0x1001)
            val txInfo = txCounter.incrementAndGet()
            val infoCmd = FujifilmPtpProtocol.buildUsbCommandPacket(
                FujifilmPtpProtocol.OP_GET_DEVICE_INFO,
                txInfo
            )
            log(LogDirection.TX, "PTP GetDeviceInfo (0x1001) tx=$txInfo", infoCmd.toHexString())
            delay(140L)
            val deviceInfoDataset = FujifilmPtpProtocol.buildDeviceInfoDataset(
                manufacturer = "FUJIFILM",
                model = "X-T5",
                deviceVersion = "4.10",
                serialNumber = "3A004912"
            )
            val parsedInfo = FujifilmPtpProtocol.parseDeviceInfo(deviceInfoDataset)
            log(
                LogDirection.RX,
                "PTP DeviceInfo (${deviceInfoDataset.size} B): ${parsedInfo?.manufacturer} ${parsedInfo?.model} FW ${parsedInfo?.deviceVersion}",
                deviceInfoDataset.copyOfRange(0, minOf(48, deviceInfoDataset.size)).toHexString()
            )

            isConnected = true
            val fullModel = if (parsedInfo != null) {
                "${parsedInfo.manufacturer} ${parsedInfo.model}".trim()
            } else {
                "FUJIFILM X-T5"
            }
            Result.success(
                CameraDeviceInfo(
                    modelName = fullModel,
                    firmwareVersion = parsedInfo?.deviceVersion ?: "4.10",
                    serialNumber = parsedInfo?.serialNumber ?: "3A004912",
                    transport = TransportType.DEMO_XT5,
                    batteryPercent = 84,
                    supportedSlotCount = 7
                )
            )
        }

    override suspend fun disconnect() {
        simMutex.withLock {
            if (!isConnected) return
            val txClose = txCounter.incrementAndGet()
            val closeCmd = FujifilmPtpProtocol.buildUsbCommandPacket(
                FujifilmPtpProtocol.OP_CLOSE_SESSION,
                txClose
            )
            log(LogDirection.TX, "PTP CloseSession (0x1003) tx=$txClose", closeCmd.toHexString())
            delay(120L)
            isConnected = false
            _discoveredGattServices.value = emptyList()
            log(LogDirection.INFO, "Demo X-T5 bağlantısı kapatıldı.")
        }
    }

    override suspend fun readAllSlots(): Result<Map<CameraSlot, SlotAssignment>> =
        simMutex.withLock {
            if (!isConnected) {
                return Result.failure(IllegalStateException("Demo X-T5 bağlı değil."))
            }
            val result = linkedMapOf<CameraSlot, SlotAssignment>()
            for (slot in CameraSlot.entries) {
                result[slot] = readSlotInternal(slot)
            }
            Result.success(result)
        }

    override suspend fun readSlot(slot: CameraSlot): Result<SlotAssignment> =
        simMutex.withLock {
            if (!isConnected) {
                return Result.failure(IllegalStateException("Demo X-T5 bağlı değil."))
            }
            Result.success(readSlotInternal(slot))
        }

    override suspend fun writeSlot(slot: CameraSlot, recipe: Recipe): Result<SlotAssignment> =
        simMutex.withLock {
            if (!isConnected) {
                return Result.failure(IllegalStateException("Demo X-T5 bağlı değil."))
            }

            // 1. Select slot cursor 0xD18C
            val txCursor = txCounter.incrementAndGet()
            val cursorCmd = FujifilmPtpProtocol.buildUsbCommandPacket(
                FujifilmPtpProtocol.OP_SET_DEVICE_PROP_VALUE,
                txCursor,
                FujifilmPtpProtocol.PROP_CUSTOM_SLOT_CURSOR
            )
            val cursorPayload = FujifilmPtpProtocol.encodeUInt16Le(slot.index)
            log(
                LogDirection.TX,
                "PTP SetDevicePropValue(0xD18C -> ${slot.code}) tx=$txCursor",
                (cursorCmd + cursorPayload).toHexString()
            )
            delay(120L)

            // 2. Emit BLE compact write frames to showcase MTU chunking in Protocol Console
            val bleFrames = FujifilmBleProtocol.encodeBleSlotWriteFrames(
                slot = slot,
                recipe = recipe,
                mtuPayloadSize = 20
            )
            bleFrames.forEachIndexed { idx, frame ->
                log(
                    LogDirection.TX,
                    "BLE SlotWrite ${slot.code} Frame ${idx + 1}/${bleFrames.size}",
                    frame.toHexString()
                )
            }

            // 3. Encode & verify through PTP register map 0xD18D..0xD1A1
            val propMap = FujifilmPtpProtocol.encodeRecipeToPropertyMap(recipe)
            log(
                LogDirection.TX,
                "PTP SetDevicePropValue 0xD18D..0xD1A1 (${propMap.size} register)",
                propMap[FujifilmPtpProtocol.PROP_CUSTOM_SLOT_NAME]?.toHexString()
            )
            delay(180L)

            val txResp = txCounter.incrementAndGet()
            val okResp = FujifilmPtpProtocol.buildUsbResponsePacket(
                FujifilmPtpProtocol.RESP_OK,
                txResp
            )
            log(
                LogDirection.RX,
                "PTP Resp=OK (0x2001) • ${slot.code} güncellendi",
                okResp.toHexString()
            )

            val wireDecoded = FujifilmPtpProtocol.decodeRecipeFromPropertyMap(slot, propMap)
            val persistedRecipe = wireDecoded.copy(
                id = recipe.id,
                author = recipe.author,
                description = recipe.description,
                category = recipe.category,
                tags = recipe.tags,
                isFavorite = recipe.isFavorite,
                isoNote = recipe.isoNote,
                exposureCompNote = recipe.exposureCompNote
            )
            val updated = SlotAssignment(
                slot = slot,
                recipe = persistedRecipe,
                lastSyncedAt = System.currentTimeMillis(),
                isModifiedLocally = false
            )
            slotStore[slot] = updated
            Result.success(updated)
        }

    override suspend fun triggerHalfPress(pressed: Boolean): Result<Unit> = simMutex.withLock {
        if (!isConnected) return Result.failure(IllegalStateException("Demo kamera bağlı değil."))
        log(LogDirection.TX, if (pressed) "BLE Half-Press AF (02 00)" else "BLE Release (00 00)")
        Result.success(Unit)
    }

    override suspend fun triggerShutterCapture(): Result<Unit> = simMutex.withLock {
        if (!isConnected) return Result.failure(IllegalStateException("Demo kamera bağlı değil."))
        val tx = txCounter.incrementAndGet()
        log(LogDirection.TX, "PTP InitiateCapture (0x100E) tx=$tx • ${currentExposure.isoLabel} ${currentExposure.apertureLabel} ${currentExposure.shutterLabel}")
        delay(120L)
        log(LogDirection.RX, "PTP Resp=OK (0x2001) • Fotoğraf çekildi")
        Result.success(Unit)
    }

    override suspend fun setBulbExposure(open: Boolean): Result<Unit> = simMutex.withLock {
        if (!isConnected) return Result.failure(IllegalStateException("Demo kamera bağlı değil."))
        log(LogDirection.TX, if (open) "BLE Bulb START (01 00)" else "BLE Bulb STOP (00 00)")
        Result.success(Unit)
    }

    override suspend fun readExposureSettings(): Result<CameraExposureSettings> = simMutex.withLock {
        if (!isConnected) return Result.failure(IllegalStateException("Demo kamera bağlı değil."))
        Result.success(currentExposure)
    }

    override suspend fun applyExposureSettings(settings: CameraExposureSettings): Result<CameraExposureSettings> =
        simMutex.withLock {
            if (!isConnected) return Result.failure(IllegalStateException("Demo kamera bağlı değil."))
            currentExposure = settings
            log(
                LogDirection.TX,
                "PTP SetExposure: ${settings.isoLabel}, ${settings.apertureLabel}, ${settings.shutterLabel}, ${settings.evLabel}, ${settings.filmSimulation.shortCode}"
            )
            Result.success(currentExposure)
        }

    override suspend fun fetchLiveViewFrame(): Result<ByteArray?> = simMutex.withLock {
        if (!isConnected) return Result.failure(IllegalStateException("Demo kamera bağlı değil."))
        liveFrameCounter++
        val bytes = runCatching { renderSimulatedLiveViewJpeg(currentExposure, liveFrameCounter) }.getOrNull()
        Result.success(bytes)
    }

    private fun renderSimulatedLiveViewJpeg(exp: CameraExposureSettings, frame: Int): ByteArray {
        val w = 640
        val h = 426 // 3:2 Fujifilm aspect ratio
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val swatches = exp.filmSimulation.swatchHexes
        val topColor = (swatches.getOrNull(0) ?: 0xFF263849L).toInt()
        val midColor = (swatches.getOrNull(1) ?: 0xFF6B5344L).toInt()
        val botColor = (swatches.getOrNull(2) ?: 0xFF1F2429L).toInt()

        val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.65f, topColor, midColor, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h * 0.65f, skyPaint)

        val groundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, h * 0.60f, 0f, h.toFloat(), midColor, botColor, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, h * 0.60f, w.toFloat(), h.toFloat(), groundPaint)

        val phase = (frame % 120) / 120.0 * Math.PI * 2.0
        val sunX = w * 0.68f + (kotlin.math.cos(phase) * 16.0).toFloat()
        val sunY = h * 0.34f + (kotlin.math.sin(phase) * 8.0).toFloat()
        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 255, 236, 198)
        }
        canvas.drawCircle(sunX, sunY, 34f, sunPaint)

        val hillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 18, 22, 28)
        }
        val path = android.graphics.Path().apply {
            moveTo(0f, h * 0.68f)
            lineTo(w * 0.24f, h * 0.46f)
            lineTo(w * 0.48f, h * 0.62f)
            lineTo(w * 0.76f, h * 0.42f)
            lineTo(w.toFloat(), h * 0.64f)
            lineTo(w.toFloat(), h.toFloat())
            lineTo(0f, h.toFloat())
            close()
        }
        canvas.drawPath(path, hillPaint)

        val evShift = (exp.exposureBiasMilliEv / 3000f).coerceIn(-1f, 1f)
        if (evShift > 0.02f) {
            canvas.drawColor(Color.argb((evShift * 110).toInt(), 255, 255, 255))
        } else if (evShift < -0.02f) {
            canvas.drawColor(Color.argb((-evShift * 140).toInt(), 0, 0, 0))
        }

        if (exp.filmSimulation.isMonochrome) {
            canvas.drawColor(Color.argb(95, 25, 25, 25))
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 240, 240, 240)
            textSize = 18f
        }
        canvas.drawText("DEMO LIVE VIEW • ${exp.filmSimulation.shortCode}", 16f, 28f, textPaint)

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private suspend fun readSlotInternal(slot: CameraSlot): SlotAssignment {
        val current = slotStore[slot] ?: SlotAssignment(slot, defaultSlotRecipes().getValue(slot))

        // Emit authentic BLE read request + PTP cursor select + register read RX logs
        val bleReq = FujifilmBleProtocol.encodeBleSlotReadRequest(slot)
        log(LogDirection.TX, "BLE ReadSlot(${slot.code})", bleReq.toHexString())

        val txCursor = txCounter.incrementAndGet()
        val cursorCmd = FujifilmPtpProtocol.buildUsbCommandPacket(
            FujifilmPtpProtocol.OP_SET_DEVICE_PROP_VALUE,
            txCursor,
            FujifilmPtpProtocol.PROP_CUSTOM_SLOT_CURSOR
        )
        log(
            LogDirection.TX,
            "PTP SetDevicePropValue(0xD18C -> ${slot.code}) tx=$txCursor",
            cursorCmd.toHexString()
        )
        delay(130L)

        val propMap = FujifilmPtpProtocol.encodeRecipeToPropertyMap(current.recipe)
        val bleRespPayload = FujifilmBleProtocol.encodeBleSlotResponsePayload(slot, current.recipe)
        log(
            LogDirection.RX,
            "PTP/BLE ${slot.code} <- '${current.recipe.cameraSlotSafeName()}' (${current.recipe.filmSimulation.shortCode})",
            bleRespPayload.toHexString()
        )

        val decodedWire = FujifilmPtpProtocol.decodeRecipeFromPropertyMap(slot, propMap)
        val synced = current.copy(
            recipe = current.recipe.copy(
                filmSimulation = decodedWire.filmSimulation,
                highlightTone = decodedWire.highlightTone,
                shadowTone = decodedWire.shadowTone
            ),
            lastSyncedAt = System.currentTimeMillis(),
            isModifiedLocally = false
        )
        slotStore[slot] = synced
        return synced
    }

    private fun log(direction: LogDirection, message: String, hexPayload: String? = null) {
        _logs.tryEmit(
            ProtocolLogEntry(
                direction = direction,
                transport = TransportType.DEMO_XT5,
                message = message,
                hexPayload = hexPayload
            )
        )
    }

    companion object {
        val DEMO_CAMERA = DiscoveredCamera(
            id = "demo-xt5-fw410",
            name = "FUJIFILM X-T5 (Simülatör)",
            address = "DEMO:X-T5:FW4.10",
            transport = TransportType.DEMO_XT5,
            rssi = -42,
            isFujifilmLikely = true,
            subtitle = "FW 4.10 • Sanal BLE/PTP Hibrit Gövde • C1–C7 Hazır"
        )

        val DEMO_GATT_SERVICES = listOf(
            BleGattProfileSummary(
                serviceUuid = FujifilmBleProtocol.FUJI_PRIMARY_SERVICE_UUID.toString(),
                characteristicUuids = listOf(
                    FujifilmBleProtocol.FUJI_CHAR_PAIRING_WRITE_UUID.toString(),
                    FujifilmBleProtocol.FUJI_CHAR_PAIRING_NOTIFY_UUID.toString(),
                    FujifilmBleProtocol.FUJI_CHAR_CONTROL_NOTIFY_UUID.toString()
                )
            ),
            BleGattProfileSummary(
                serviceUuid = FujifilmBleProtocol.FUJI_WIFI_HANDOFF_SERVICE_UUID.toString(),
                characteristicUuids = listOf(
                    FujifilmBleProtocol.FUJI_CHAR_WIFI_TRIGGER_UUID.toString()
                )
            ),
            BleGattProfileSummary(
                serviceUuid = FujifilmBleProtocol.FUJI_SHUTTER_SERVICE_UUID.toString(),
                characteristicUuids = listOf(
                    FujifilmBleProtocol.FUJI_CHAR_SHUTTER_WRITE_UUID.toString(),
                    FujifilmBleProtocol.FUJI_CHAR_CAMERA_STATUS_UUID.toString()
                )
            ),
            BleGattProfileSummary(
                serviceUuid = FujifilmBleProtocol.DEVICE_INFORMATION_SERVICE_UUID.toString(),
                characteristicUuids = listOf(
                    FujifilmBleProtocol.CHAR_MODEL_NUMBER_UUID.toString(),
                    FujifilmBleProtocol.CHAR_SERIAL_NUMBER_UUID.toString(),
                    FujifilmBleProtocol.CHAR_FIRMWARE_REV_UUID.toString()
                )
            ),
            BleGattProfileSummary(
                serviceUuid = FujifilmBleProtocol.BATTERY_SERVICE_UUID.toString(),
                characteristicUuids = listOf(
                    FujifilmBleProtocol.CHAR_BATTERY_LEVEL_UUID.toString()
                )
            )
        )

        fun defaultSlotRecipes(): Map<CameraSlot, Recipe> = linkedMapOf(
            CameraSlot.C1 to Recipe(
                id = "demo-c1-reggies-portra",
                name = "Reggie's Portra",
                author = "Reggie Ballesteros",
                description = "Her ışıkta güvenilir sıcak Portra 400 estetiği.",
                category = RecipeCategory.DAILY,
                tags = listOf("Portra", "Günlük", "Sıcak"),
                filmSimulation = FilmSimulation.CLASSIC_CHROME,
                grainRoughness = GrainRoughness.WEAK,
                grainSize = GrainSize.SMALL,
                colorChromeEffect = EffectStrength.STRONG,
                colorChromeFxBlue = EffectStrength.WEAK,
                smoothSkinEffect = EffectStrength.OFF,
                whiteBalanceMode = WhiteBalanceMode.AUTO,
                whiteBalanceKelvin = 5500,
                wbShiftRed = 2,
                wbShiftBlue = -4,
                dynamicRange = DynamicRange.AUTO,
                dRangePriority = DRangePriority.OFF,
                highlightTone = -1.0f,
                shadowTone = -1.0f,
                color = 2,
                sharpness = -2,
                highIsoNr = -4,
                clarity = 0,
                isoNote = "Auto (Max 6400)",
                exposureCompNote = "+1/3 ile +2/3"
            ),
            CameraSlot.C2 to Recipe(
                id = "demo-c2-kodak-gold-200",
                name = "Kodak Gold 200",
                author = "Fuji X Weekly",
                description = "Altın saatler ve güneşli günler için sıcak nostaljik tonlar.",
                category = RecipeCategory.NOSTALGIC,
                tags = listOf("Kodak", "Altın Saat", "Güneşli"),
                filmSimulation = FilmSimulation.CLASSIC_CHROME,
                grainRoughness = GrainRoughness.STRONG,
                grainSize = GrainSize.SMALL,
                colorChromeEffect = EffectStrength.STRONG,
                colorChromeFxBlue = EffectStrength.WEAK,
                smoothSkinEffect = EffectStrength.OFF,
                whiteBalanceMode = WhiteBalanceMode.DAYLIGHT,
                whiteBalanceKelvin = 5500,
                wbShiftRed = 3,
                wbShiftBlue = -5,
                dynamicRange = DynamicRange.DR400,
                dRangePriority = DRangePriority.OFF,
                highlightTone = -1.5f,
                shadowTone = 0.5f,
                color = 3,
                sharpness = -1,
                highIsoNr = -4,
                clarity = -2,
                isoNote = "Auto (Min 500)",
                exposureCompNote = "+1/3 ile +1"
            ),
            CameraSlot.C3 to Recipe(
                id = "demo-c3-classic-cuban-neg",
                name = "Classic Cuban Neg",
                author = "Osan Bilgi",
                description = "Sokak ve mimari için yüksek kontrastlı sıcak negatif görünümü.",
                category = RecipeCategory.STREET,
                tags = listOf("Sokak", "Yüksek Kontrast", "Classic Neg"),
                filmSimulation = FilmSimulation.CLASSIC_NEG,
                grainRoughness = GrainRoughness.STRONG,
                grainSize = GrainSize.LARGE,
                colorChromeEffect = EffectStrength.STRONG,
                colorChromeFxBlue = EffectStrength.STRONG,
                smoothSkinEffect = EffectStrength.OFF,
                whiteBalanceMode = WhiteBalanceMode.AUTO,
                whiteBalanceKelvin = 5500,
                wbShiftRed = 4,
                wbShiftBlue = -5,
                dynamicRange = DynamicRange.DR400,
                dRangePriority = DRangePriority.OFF,
                highlightTone = -2.0f,
                shadowTone = 1.0f,
                color = 4,
                sharpness = 0,
                highIsoNr = -4,
                clarity = -3,
                isoNote = "Auto (Max 6400)",
                exposureCompNote = "0 ile +2/3"
            ),
            CameraSlot.C4 to Recipe(
                id = "demo-c4-reala-ace-daily",
                name = "Reala Ace Daily",
                author = "XT5 Studio",
                description = "X-T5 FW 4.00+ REALA ACE ile temiz ve doğal gündelik renkler.",
                category = RecipeCategory.DAILY,
                tags = listOf("REALA ACE", "Doğal", "Portre"),
                filmSimulation = FilmSimulation.REALA_ACE,
                grainRoughness = GrainRoughness.OFF,
                grainSize = GrainSize.SMALL,
                colorChromeEffect = EffectStrength.WEAK,
                colorChromeFxBlue = EffectStrength.OFF,
                smoothSkinEffect = EffectStrength.OFF,
                whiteBalanceMode = WhiteBalanceMode.AUTO_AMBIENCE,
                whiteBalanceKelvin = 5500,
                wbShiftRed = 1,
                wbShiftBlue = -1,
                dynamicRange = DynamicRange.DR200,
                dRangePriority = DRangePriority.OFF,
                highlightTone = -0.5f,
                shadowTone = -0.5f,
                color = 1,
                sharpness = 1,
                highIsoNr = -2,
                clarity = 1,
                isoNote = "Auto (Max 3200)",
                exposureCompNote = "0 ile +1/3"
            ),
            CameraSlot.C5 to Recipe(
                id = "demo-c5-ilford-hp5-plus",
                name = "Ilford HP5 Plus",
                author = "Fuji X Weekly",
                description = "Sarı filtreli ACROS ile klasik grenli sokak siyah-beyazı.",
                category = RecipeCategory.MONOCHROME,
                tags = listOf("ACROS", "Siyah-Beyaz", "Sokak"),
                filmSimulation = FilmSimulation.ACROS_YE,
                monochromaticColorWC = 0,
                monochromaticColorMG = 0,
                grainRoughness = GrainRoughness.STRONG,
                grainSize = GrainSize.LARGE,
                colorChromeEffect = EffectStrength.OFF,
                colorChromeFxBlue = EffectStrength.OFF,
                smoothSkinEffect = EffectStrength.OFF,
                whiteBalanceMode = WhiteBalanceMode.DAYLIGHT,
                whiteBalanceKelvin = 5500,
                wbShiftRed = 0,
                wbShiftBlue = 0,
                dynamicRange = DynamicRange.DR400,
                dRangePriority = DRangePriority.OFF,
                highlightTone = 0.0f,
                shadowTone = 2.0f,
                color = 0,
                sharpness = 1,
                highIsoNr = -4,
                clarity = 2,
                isoNote = "Auto (Max 12800)",
                exposureCompNote = "0 ile +1/3"
            ),
            CameraSlot.C6 to Recipe(
                id = "demo-c6-cinestill-800t",
                name = "CineStill 800T",
                author = "XT5 Studio",
                description = "Gece neon ışıkları için tungsten dengeli sinematik görünüm.",
                category = RecipeCategory.NIGHT,
                tags = listOf("Gece", "Sinematik", "Tungsten"),
                filmSimulation = FilmSimulation.ETERNA,
                grainRoughness = GrainRoughness.WEAK,
                grainSize = GrainSize.SMALL,
                colorChromeEffect = EffectStrength.STRONG,
                colorChromeFxBlue = EffectStrength.STRONG,
                smoothSkinEffect = EffectStrength.OFF,
                whiteBalanceMode = WhiteBalanceMode.KELVIN,
                whiteBalanceKelvin = 3200,
                wbShiftRed = -2,
                wbShiftBlue = 4,
                dynamicRange = DynamicRange.DR400,
                dRangePriority = DRangePriority.OFF,
                highlightTone = -1.0f,
                shadowTone = -1.5f,
                color = 1,
                sharpness = -2,
                highIsoNr = -4,
                clarity = -2,
                isoNote = "Auto (Max 6400)",
                exposureCompNote = "-1/3 ile 0"
            ),
            CameraSlot.C7 to Recipe(
                id = "demo-c7-nostalgic-print",
                name = "Nostalgic Print",
                author = "XT5 Studio",
                description = "1970'ler analog renkli baskı hissi veren sıcak kehribar profil.",
                category = RecipeCategory.NOSTALGIC,
                tags = listOf("Nostalgic Neg", "Analog", "Sıcak"),
                filmSimulation = FilmSimulation.NOSTALGIC_NEG,
                grainRoughness = GrainRoughness.WEAK,
                grainSize = GrainSize.LARGE,
                colorChromeEffect = EffectStrength.STRONG,
                colorChromeFxBlue = EffectStrength.WEAK,
                smoothSkinEffect = EffectStrength.OFF,
                whiteBalanceMode = WhiteBalanceMode.SHADE,
                whiteBalanceKelvin = 6500,
                wbShiftRed = 3,
                wbShiftBlue = -3,
                dynamicRange = DynamicRange.AUTO,
                dRangePriority = DRangePriority.OFF,
                highlightTone = -1.5f,
                shadowTone = 1.0f,
                color = 2,
                sharpness = -1,
                highIsoNr = -4,
                clarity = 0,
                isoNote = "Auto (Max 6400)",
                exposureCompNote = "+1/3 ile +2/3"
            )
        )
    }
}
