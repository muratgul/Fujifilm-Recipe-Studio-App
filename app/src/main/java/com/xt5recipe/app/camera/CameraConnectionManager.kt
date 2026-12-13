package com.xt5recipe.app.camera

import android.content.Context
import com.xt5recipe.app.camera.transport.DemoXT5Transport
import com.xt5recipe.app.camera.transport.FujifilmBleTransport
import com.xt5recipe.app.camera.transport.FujifilmUsbPtpTransport
import com.xt5recipe.app.camera.transport.FujifilmWifiPtpIpTransport
import com.xt5recipe.app.domain.model.CameraDeviceInfo
import com.xt5recipe.app.domain.model.CameraExposureSettings
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.ConnectionState
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.LogDirection
import com.xt5recipe.app.domain.model.ProtocolLogEntry
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RemoteControlState
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TimelapseState
import com.xt5recipe.app.domain.model.TransportType
import com.xt5recipe.app.ui.theme.AppThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class RememberedCamera(
    val name: String,
    val address: String,
    val transport: TransportType
) {
    fun toDiscoveredCamera(): DiscoveredCamera = DiscoveredCamera(
        id = "remembered-${transport.name.lowercase()}-$address",
        name = name,
        address = address,
        transport = transport,
        rssi = null,
        isFujifilmLikely = true,
        subtitle = "Hatırlanan Kamera (${transport.shortLabel})"
    )
}

/**
 * Unified coordinator for all Fujifilm X-T5 transports (BLE, Wi-Fi PTP/IP, USB-C OTG, Demo X-T5).
 * Exposes reactive connection state, discovered devices, synced C1–C7 slots, remembered camera
 * auto-reconnect, and a capped protocol log stream (last 200 entries).
 */
class CameraConnectionManager(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val bleTransport = FujifilmBleTransport(context.applicationContext)
    val wifiTransport = FujifilmWifiPtpIpTransport()
    val usbTransport = FujifilmUsbPtpTransport(context.applicationContext)
    val demoTransport = DemoXT5Transport()

    private val _selectedTransport = MutableStateFlow(TransportType.BLUETOOTH_LE)
    val selectedTransport: StateFlow<TransportType> = _selectedTransport.asStateFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _discoveredCameras = MutableStateFlow<List<DiscoveredCamera>>(emptyList())
    val discoveredCameras: StateFlow<List<DiscoveredCamera>> = _discoveredCameras.asStateFlow()

    private val _cameraSlots = MutableStateFlow<Map<CameraSlot, SlotAssignment>>(emptyMap())
    val cameraSlots: StateFlow<Map<CameraSlot, SlotAssignment>> = _cameraSlots.asStateFlow()

    private val _protocolLogs = MutableStateFlow<List<ProtocolLogEntry>>(emptyList())
    val protocolLogs: StateFlow<List<ProtocolLogEntry>> = _protocolLogs.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _rememberedCamera = MutableStateFlow(loadRememberedCamera())
    val rememberedCamera: StateFlow<RememberedCamera?> = _rememberedCamera.asStateFlow()

    private val _autoConnectEnabled = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CONNECT, true))
    val autoConnectEnabled: StateFlow<Boolean> = _autoConnectEnabled.asStateFlow()

    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _remoteState = MutableStateFlow(RemoteControlState())
    val remoteState: StateFlow<RemoteControlState> = _remoteState.asStateFlow()

    private var liveViewJob: Job? = null
    private var timelapseJob: Job? = null
    private var bulbJob: Job? = null
    private var selfTimerJob: Job? = null

    @Volatile
    private var autoConnectAttempted = false

    private val operationMutex = Mutex()

    @Volatile
    private var activeTransport: CameraTransport? = null

    init {
        scope.launch {
            merge(
                bleTransport.logs,
                wifiTransport.logs,
                usbTransport.logs,
                demoTransport.logs
            ).collect { entry ->
                appendLog(entry)
            }
        }
        scope.launch {
            bleTransport.unexpectedDisconnects.collect { reason ->
                if (activeTransport === bleTransport && _connectionState.value is ConnectionState.Connected) {
                    activeTransport = null
                    _connectionState.value = ConnectionState.Error(
                        message = reason,
                        transport = TransportType.BLUETOOTH_LE
                    )
                }
            }
        }
    }

    fun selectTransport(type: TransportType) {
        if (_selectedTransport.value == type) return
        _selectedTransport.value = type
        _discoveredCameras.value = emptyList()

        val previous = activeTransport
        if (previous != null && previous.type != type) {
            activeTransport = null
            _connectionState.value = ConnectionState.Disconnected
            _cameraSlots.value = emptyMap()
            scope.launch {
                operationMutex.withLock {
                    previous.disconnect()
                }
            }
        } else if (_connectionState.value is ConnectionState.Error) {
            _connectionState.value = ConnectionState.Disconnected
        }

        appendLog(
            ProtocolLogEntry(
                direction = LogDirection.INFO,
                transport = type,
                message = "Bağlantı türü seçildi: ${type.labelTr}"
            )
        )
    }

    suspend fun scanForCameras(): List<DiscoveredCamera> = operationMutex.withLock {
        val type = _selectedTransport.value
        val transport = transportFor(type)
        val wasConnected = _connectionState.value is ConnectionState.Connected

        _isBusy.value = true
        if (!wasConnected) {
            _connectionState.value = ConnectionState.Scanning(type)
        }

        return@withLock try {
            val found = transport.scanDevices()
            _discoveredCameras.value = found
            if (!wasConnected && _connectionState.value is ConnectionState.Scanning) {
                _connectionState.value = ConnectionState.Disconnected
            }
            found
        } catch (e: Exception) {
            appendLog(
                ProtocolLogEntry(
                    direction = LogDirection.ERROR,
                    transport = type,
                    message = "Tarama hatası: ${e.message}"
                )
            )
            if (!wasConnected) {
                _connectionState.value = ConnectionState.Error(
                    message = e.message ?: "Kamera taraması başarısız.",
                    transport = type
                )
            }
            emptyList()
        } finally {
            _isBusy.value = false
        }
    }

    suspend fun connectToCamera(camera: DiscoveredCamera): Result<CameraDeviceInfo> =
        operationMutex.withLock {
            _isBusy.value = true
            try {
                val previous = activeTransport
                if (previous != null) {
                    previous.disconnect()
                    activeTransport = null
                    _cameraSlots.value = emptyMap()
                }

                _selectedTransport.value = camera.transport
                val transport = transportFor(camera.transport)
                _connectionState.value = ConnectionState.Connecting(
                    camera = camera,
                    stepMessage = "${camera.transport.shortLabel} bağlantısı kuruluyor..."
                )

                val connectResult = transport.connect(camera)
                if (connectResult.isFailure) {
                    val err = connectResult.exceptionOrNull()
                        ?: IllegalStateException("Kamera bağlantısı kurulamadı.")
                    _connectionState.value = ConnectionState.Error(
                        message = err.message ?: "Kamera bağlantısı kurulamadı.",
                        transport = camera.transport
                    )
                    return@withLock Result.failure(err)
                }

                val info = connectResult.getOrThrow()
                activeTransport = transport
                if (camera.transport != TransportType.DEMO_XT5) {
                    saveRememberedCamera(
                        RememberedCamera(
                            name = info.modelName.ifBlank { camera.name },
                            address = camera.address,
                            transport = camera.transport
                        )
                    )
                }
                _connectionState.value = ConnectionState.Connected(
                    camera = camera,
                    info = info,
                    gattServices = transport.discoveredGattServices.value
                )

                val initialExposure = if (transport.supportsManualExposure) {
                    transport.readExposureSettings().getOrDefault(CameraExposureSettings())
                } else {
                    CameraExposureSettings()
                }
                _remoteState.update {
                    it.copy(
                        supportsLiveView = transport.supportsLiveView,
                        supportsManualExposure = transport.supportsManualExposure,
                        exposure = initialExposure,
                        statusHint = if (transport.supportsLiveView) {
                            "${info.modelName} canlı izleme ve manuel kontrole hazır."
                        } else {
                            "${info.modelName} BLE deklanşör, Bulb ve Timelapse kumandasına hazır."
                        }
                    )
                }

                // Automatically sync C1–C7 slots on all real & demo transports right after connect
                val slotsResult = transport.readAllSlots()
                slotsResult.onSuccess { slots ->
                    _cameraSlots.value = slots
                }.onFailure { err ->
                    appendLog(
                        ProtocolLogEntry(
                            direction = LogDirection.WARN,
                            transport = camera.transport,
                            message = "Bağlantı kuruldu ancak slotlar otomatik okunamadı: ${err.message}"
                        )
                    )
                }

                Result.success(info)
            } finally {
                _isBusy.value = false
            }
        }

    /**
     * One-tap connect to the realistic Fujifilm X-T5 (FW 4.10) local simulator with all 7 slots.
     */
    suspend fun connectDemoXT5(): Result<CameraDeviceInfo> {
        val demoCamera = DemoXT5Transport.DEMO_CAMERA
        _discoveredCameras.value = listOf(demoCamera)
        return connectToCamera(demoCamera)
    }

    suspend fun disconnect() {
        stopAllRemoteJobs()
        operationMutex.withLock {
            _isBusy.value = true
            try {
                activeTransport?.disconnect()
                activeTransport = null
                _cameraSlots.value = emptyMap()
                _connectionState.value = ConnectionState.Disconnected
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun refreshAllSlots(): Result<Map<CameraSlot, SlotAssignment>> =
        operationMutex.withLock {
            val transport = activeTransport
                ?: return@withLock Result.failure(IllegalStateException("Bağlı bir kamera yok."))

            _isBusy.value = true
            return@withLock try {
                val res = transport.readAllSlots()
                res.onSuccess { slots ->
                    _cameraSlots.value = slots
                    appendLog(
                        ProtocolLogEntry(
                            direction = LogDirection.INFO,
                            transport = transport.type,
                            message = "${slots.size} özel slot (C1–C7) kameradan yenilendi."
                        )
                    )
                }
                res
            } finally {
                _isBusy.value = false
            }
        }

    suspend fun writeRecipeToSlot(slot: CameraSlot, recipe: Recipe): Result<SlotAssignment> =
        operationMutex.withLock {
            val transport = activeTransport
                ?: return@withLock Result.failure(IllegalStateException("Bağlı bir kamera yok."))

            _isBusy.value = true
            return@withLock try {
                val res = transport.writeSlot(slot, recipe)
                res.onSuccess { updated ->
                    _cameraSlots.update { current -> current + (slot to updated) }
                    appendLog(
                        ProtocolLogEntry(
                            direction = LogDirection.INFO,
                            transport = transport.type,
                            message = "${slot.code} slotuna '${updated.recipe.name}' yazıldı."
                        )
                    )
                }
                res
            } finally {
                _isBusy.value = false
            }
        }

    suspend fun restoreAllSlots(slots: Map<CameraSlot, SlotAssignment>): Result<Int> =
        operationMutex.withLock {
            val transport = activeTransport
                ?: return@withLock Result.failure(IllegalStateException("Bağlı bir kamera yok."))

            if (slots.isEmpty()) {
                return@withLock Result.success(0)
            }

            _isBusy.value = true
            return@withLock try {
                var writtenCount = 0
                val sorted = slots.entries.sortedBy { it.key.index }
                for ((slot, assignment) in sorted) {
                    val res = transport.writeSlot(slot, assignment.recipe)
                    if (res.isFailure) {
                        val err = res.exceptionOrNull()
                            ?: IllegalStateException("${slot.code} geri yüklenemedi.")
                        appendLog(
                            ProtocolLogEntry(
                                direction = LogDirection.ERROR,
                                transport = transport.type,
                                message = "Yedek geri yükleme ${slot.code} aşamasında durdu: ${err.message}"
                            )
                        )
                        return@withLock Result.failure(err)
                    }
                    val updated = res.getOrThrow()
                    _cameraSlots.update { current -> current + (slot to updated) }
                    writtenCount++
                }
                appendLog(
                    ProtocolLogEntry(
                        direction = LogDirection.INFO,
                        transport = transport.type,
                        message = "Tüm yedek geri yüklendi ($writtenCount/${sorted.size} slot)."
                    )
                )
                Result.success(writtenCount)
            } finally {
                _isBusy.value = false
            }
        }

    suspend fun triggerBleWifiHandoff(): Result<Unit> = operationMutex.withLock {
        _isBusy.value = true
        try {
            bleTransport.triggerWifiHandoff()
        } finally {
            _isBusy.value = false
        }
    }

    fun setAutoConnectEnabled(enabled: Boolean) {
        _autoConnectEnabled.value = enabled
        prefs.edit().putBoolean(KEY_AUTO_CONNECT, enabled).apply()
    }

    fun forgetRememberedCamera() {
        _rememberedCamera.value = null
        prefs.edit()
            .remove(KEY_CAM_NAME)
            .remove(KEY_CAM_ADDR)
            .remove(KEY_CAM_TRANSPORT)
            .apply()
    }

    fun tryAutoConnectRemembered() {
        if (autoConnectAttempted) return
        if (!_autoConnectEnabled.value) return
        if (_connectionState.value !is ConnectionState.Disconnected) return
        val remembered = _rememberedCamera.value ?: return
        if (remembered.transport != TransportType.BLUETOOTH_LE) return
        if (!bleTransport.hasBleConnectPermission()) return
        autoConnectAttempted = true
        scope.launch {
            appendLog(
                ProtocolLogEntry(
                    direction = LogDirection.INFO,
                    transport = remembered.transport,
                    message = "Hatırlanan kamera (${remembered.name}) ile otomatik bağlantı deneniyor..."
                )
            )
            connectToCamera(remembered.toDiscoveredCamera())
        }
    }

    private fun saveRememberedCamera(cam: RememberedCamera) {
        _rememberedCamera.value = cam
        prefs.edit()
            .putString(KEY_CAM_NAME, cam.name)
            .putString(KEY_CAM_ADDR, cam.address)
            .putString(KEY_CAM_TRANSPORT, cam.transport.name)
            .apply()
    }

    private fun loadRememberedCamera(): RememberedCamera? {
        val name = prefs.getString(KEY_CAM_NAME, null) ?: return null
        val addr = prefs.getString(KEY_CAM_ADDR, null) ?: return null
        val trName = prefs.getString(KEY_CAM_TRANSPORT, null) ?: return null
        val tr = runCatching { TransportType.valueOf(trName) }.getOrNull() ?: return null
        return RememberedCamera(name = name, address = addr, transport = tr)
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    // -------------------------------------------------------------------------
    // Remote Camera Control: Live View, Manual Exposure, Shutter, Bulb, Timelapse
    // -------------------------------------------------------------------------

    fun setSelfTimerSeconds(seconds: Int) {
        _remoteState.update { it.copy(selfTimerSeconds = seconds.coerceIn(0, 10)) }
    }

    fun toggleGridOverlay() {
        _remoteState.update { it.copy(showGridOverlay = !it.showGridOverlay) }
    }

    fun updateTimelapseConfig(intervalSeconds: Int, totalShots: Int) {
        _remoteState.update {
            it.copy(
                timelapse = it.timelapse.copy(
                    intervalSeconds = intervalSeconds.coerceIn(1, 120),
                    totalShots = totalShots.coerceIn(2, 500)
                )
            )
        }
    }

    fun startLiveView() {
        val transport = activeTransport ?: return
        if (!transport.supportsLiveView) {
            _remoteState.update {
                it.copy(statusHint = "Canlı izleme için USB-C Kablo, Wi-Fi PTP/IP veya Demo Kamera kullanın.")
            }
            return
        }
        if (liveViewJob?.isActive == true) return
        _remoteState.update { it.copy(isLiveViewActive = true, statusHint = "Canlı izleme başlatıldı.") }
        liveViewJob = scope.launch {
            var frameCount = 0
            var windowStart = System.currentTimeMillis()
            while (isActive && activeTransport === transport) {
                val frameResult = transport.fetchLiveViewFrame()
                frameResult.onSuccess { bytes ->
                    if (bytes != null && bytes.isNotEmpty()) {
                        frameCount++
                        val now = System.currentTimeMillis()
                        val elapsed = now - windowStart
                        var fps = _remoteState.value.liveViewFps
                        if (elapsed >= 1000L) {
                            fps = frameCount * 1000f / elapsed.toFloat()
                            frameCount = 0
                            windowStart = now
                        }
                        _remoteState.update {
                            it.copy(
                                liveViewFrameBytes = bytes,
                                liveViewFps = fps,
                                statusHint = null
                            )
                        }
                    }
                }.onFailure { err ->
                    _remoteState.update {
                        it.copy(statusHint = "Canlı izleme karesi alınamadı: ${err.message}")
                    }
                    delay(500L)
                }
                delay(75L)
            }
            _remoteState.update { it.copy(isLiveViewActive = false, liveViewFps = 0f) }
        }
    }

    fun stopLiveView() {
        liveViewJob?.cancel()
        liveViewJob = null
        _remoteState.update { it.copy(isLiveViewActive = false, liveViewFps = 0f) }
    }

    suspend fun triggerHalfPress(pressed: Boolean): Result<Unit> {
        val transport = activeTransport
            ?: return Result.failure(IllegalStateException("Bağlı kamera yok."))
        _remoteState.update { it.copy(isHalfPressed = pressed) }
        val res = transport.triggerHalfPress(pressed)
        res.onFailure { err ->
            _remoteState.update { it.copy(isHalfPressed = false, statusHint = err.message) }
        }
        return res
    }

    fun triggerRemoteCapture(onDone: (Result<Unit>) -> Unit = {}) {
        val transport = activeTransport
        if (transport == null) {
            onDone(Result.failure(IllegalStateException("Önce bir kameraya bağlanın.")))
            return
        }
        if (selfTimerJob?.isActive == true) {
            selfTimerJob?.cancel()
            _remoteState.update { it.copy(selfTimerRemainingSec = 0) }
            return
        }
        val timerSec = _remoteState.value.selfTimerSeconds
        selfTimerJob = scope.launch {
            if (timerSec > 0) {
                for (rem in timerSec downTo 1) {
                    _remoteState.update { it.copy(selfTimerRemainingSec = rem) }
                    delay(1000L)
                }
                _remoteState.update { it.copy(selfTimerRemainingSec = 0) }
            }
            _remoteState.update { it.copy(isCapturing = true) }
            val result = transport.triggerShutterCapture()
            _remoteState.update { state ->
                state.copy(
                    isCapturing = false,
                    shotsTakenInSession = if (result.isSuccess) state.shotsTakenInSession + 1 else state.shotsTakenInSession,
                    statusHint = result.fold(
                        onSuccess = { "Fotoğraf çekildi (#${state.shotsTakenInSession + 1})." },
                        onFailure = { it.message ?: "Çekim başarısız." }
                    )
                )
            }
            onDone(result)
        }
    }

    fun toggleBulbExposure(onResult: (Result<Unit>) -> Unit = {}) {
        val transport = activeTransport
        if (transport == null) {
            onResult(Result.failure(IllegalStateException("Önce bir kameraya bağlanın.")))
            return
        }
        val currentlyOpen = _remoteState.value.isBulbOpen
        scope.launch {
            if (!currentlyOpen) {
                val res = transport.setBulbExposure(true)
                if (res.isSuccess) {
                    _remoteState.update { it.copy(isBulbOpen = true, bulbElapsedSec = 0, statusHint = "Bulb pozlama açık...") }
                    bulbJob?.cancel()
                    bulbJob = scope.launch {
                        while (isActive && _remoteState.value.isBulbOpen) {
                            delay(1000L)
                            _remoteState.update { it.copy(bulbElapsedSec = it.bulbElapsedSec + 1) }
                        }
                    }
                } else {
                    _remoteState.update { it.copy(statusHint = res.exceptionOrNull()?.message) }
                }
                onResult(res)
            } else {
                bulbJob?.cancel()
                bulbJob = null
                val res = transport.setBulbExposure(false)
                val sec = _remoteState.value.bulbElapsedSec
                _remoteState.update {
                    it.copy(
                        isBulbOpen = false,
                        bulbElapsedSec = 0,
                        shotsTakenInSession = if (res.isSuccess) it.shotsTakenInSession + 1 else it.shotsTakenInSession,
                        statusHint = "Bulb pozlama tamamlandı (${sec}sn)."
                    )
                }
                onResult(res)
            }
        }
    }

    fun applyManualExposure(settings: CameraExposureSettings) {
        val transport = activeTransport ?: return
        _remoteState.update { it.copy(exposure = settings) }
        if (!transport.supportsManualExposure) return
        scope.launch {
            transport.applyExposureSettings(settings).onFailure { err ->
                _remoteState.update { it.copy(statusHint = "Pozlama ayarı uygulanamadı: ${err.message}") }
            }
        }
    }

    fun startTimelapse() {
        val transport = activeTransport ?: return
        if (timelapseJob?.isActive == true) return
        val cfg = _remoteState.value.timelapse
        _remoteState.update {
            it.copy(
                timelapse = cfg.copy(isRunning = true, completedShots = 0, nextShotCountdownSec = 0),
                statusHint = "Timelapse başladı (${cfg.totalShots} kare, ${cfg.intervalSeconds}sn aralık)."
            )
        }
        timelapseJob = scope.launch {
            for (shot in 1..cfg.totalShots) {
                if (!isActive || activeTransport !== transport) break
                _remoteState.update { it.copy(isCapturing = true) }
                val res = transport.triggerShutterCapture()
                _remoteState.update { state ->
                    state.copy(
                        isCapturing = false,
                        shotsTakenInSession = if (res.isSuccess) state.shotsTakenInSession + 1 else state.shotsTakenInSession,
                        timelapse = state.timelapse.copy(completedShots = shot)
                    )
                }
                if (res.isFailure) {
                    _remoteState.update {
                        it.copy(
                            statusHint = "Timelapse durduruldu: ${res.exceptionOrNull()?.message}",
                            timelapse = it.timelapse.copy(isRunning = false, nextShotCountdownSec = 0)
                        )
                    }
                    return@launch
                }
                if (shot < cfg.totalShots) {
                    for (rem in cfg.intervalSeconds downTo 1) {
                        if (!isActive) break
                        _remoteState.update {
                            it.copy(timelapse = it.timelapse.copy(nextShotCountdownSec = rem))
                        }
                        delay(1000L)
                    }
                }
            }
            _remoteState.update {
                it.copy(
                    statusHint = "Timelapse tamamlandı (${it.timelapse.completedShots}/${cfg.totalShots} kare).",
                    timelapse = it.timelapse.copy(isRunning = false, nextShotCountdownSec = 0)
                )
            }
        }
    }

    fun stopTimelapse() {
        timelapseJob?.cancel()
        timelapseJob = null
        _remoteState.update {
            it.copy(
                timelapse = it.timelapse.copy(isRunning = false, nextShotCountdownSec = 0),
                statusHint = "Timelapse durduruldu."
            )
        }
    }

    private fun stopAllRemoteJobs() {
        liveViewJob?.cancel()
        liveViewJob = null
        timelapseJob?.cancel()
        timelapseJob = null
        bulbJob?.cancel()
        bulbJob = null
        selfTimerJob?.cancel()
        selfTimerJob = null
        _remoteState.value = RemoteControlState()
    }

    private fun loadThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, AppThemeMode.DARK.name)
        return runCatching { AppThemeMode.valueOf(raw ?: AppThemeMode.DARK.name) }
            .getOrDefault(AppThemeMode.DARK)
    }

    fun clearLogs() {
        _protocolLogs.value = emptyList()
    }

    fun logInfo(message: String) {
        appendLog(
            ProtocolLogEntry(
                direction = LogDirection.INFO,
                transport = _selectedTransport.value,
                message = message
            )
        )
    }

    private fun transportFor(type: TransportType): CameraTransport = when (type) {
        TransportType.BLUETOOTH_LE -> bleTransport
        TransportType.WIFI_PTP_IP -> wifiTransport
        TransportType.USB_OTG_PTP -> usbTransport
        TransportType.DEMO_XT5 -> demoTransport
    }

    private fun appendLog(entry: ProtocolLogEntry) {
        _protocolLogs.update { current ->
            val updated = current + entry
            if (updated.size > MAX_LOG_ENTRIES) {
                updated.takeLast(MAX_LOG_ENTRIES)
            } else {
                updated
            }
        }
    }

    companion object {
        private const val MAX_LOG_ENTRIES = 200
        private const val PREFS_NAME = "xt5_camera_prefs"
        private const val KEY_AUTO_CONNECT = "auto_connect_enabled"
        private const val KEY_CAM_NAME = "remembered_cam_name"
        private const val KEY_CAM_ADDR = "remembered_cam_addr"
        private const val KEY_CAM_TRANSPORT = "remembered_cam_transport"
        private const val KEY_THEME_MODE = "app_theme_mode"
    }
}
