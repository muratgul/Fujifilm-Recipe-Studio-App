package com.xt5recipe.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.xt5recipe.app.camera.CameraConnectionManager
import com.xt5recipe.app.camera.RememberedCamera
import com.xt5recipe.app.data.importer.FujiPhotoExifParser
import com.xt5recipe.app.data.importer.RecipeTextParser
import com.xt5recipe.app.data.repository.CameraBackupSummary
import com.xt5recipe.app.data.repository.RecipeRepository
import com.xt5recipe.app.domain.model.CameraExposureSettings
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.ConnectionState
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.ProtocolLogEntry
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeFolder
import com.xt5recipe.app.domain.model.RemoteControlState
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TransportType
import com.xt5recipe.app.ui.screens.CameraBackupUiModel
import com.xt5recipe.app.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val route: String, val labelTr: String) {
    CAMERA("camera", "Makine"),
    REMOTE("remote", "Kumanda"),
    MY_RECIPES("my_recipes", "Tariflerim"),
    LIBRARY("library", "Kütüphane"),
    EDITOR("editor", "Editör")
}

data class PendingSlotWrite(
    val slot: CameraSlot,
    val recipe: Recipe
)

class MainViewModel(
    private val repository: RecipeRepository,
    val connectionManager: CameraConnectionManager
) : ViewModel() {

    val selectedTransport: StateFlow<TransportType> = connectionManager.selectedTransport
    val connectionState: StateFlow<ConnectionState> = connectionManager.connectionState
    val discoveredCameras: StateFlow<List<DiscoveredCamera>> = connectionManager.discoveredCameras
    val cameraSlots: StateFlow<Map<CameraSlot, SlotAssignment>> = connectionManager.cameraSlots
    val protocolLogs: StateFlow<List<ProtocolLogEntry>> = connectionManager.protocolLogs
    val isBusy: StateFlow<Boolean> = connectionManager.isBusy
    val rememberedCamera: StateFlow<RememberedCamera?> = connectionManager.rememberedCamera
    val autoConnectEnabled: StateFlow<Boolean> = connectionManager.autoConnectEnabled
    val themeMode: StateFlow<AppThemeMode> = connectionManager.themeMode
    val remoteState: StateFlow<RemoteControlState> = connectionManager.remoteState
    val recipeFolders: StateFlow<List<RecipeFolder>> = repository.recipeFolders

    val userRecipes: StateFlow<List<Recipe>> = repository.userRecipes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val curatedLibrary: List<Recipe> = repository.curatedLibrary

    private val rawBackups: StateFlow<List<CameraBackupSummary>> = repository.cameraBackups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backupUiModels: StateFlow<List<CameraBackupUiModel>> = rawBackups
        .map { list ->
            list.map { item ->
                CameraBackupUiModel(
                    id = item.id,
                    label = item.label,
                    cameraModel = item.cameraModel,
                    createdAt = item.createdAt,
                    slotCount = item.slots.size
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeTab = MutableStateFlow(AppTab.CAMERA)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _selectedSlot = MutableStateFlow(CameraSlot.C1)
    val selectedSlot: StateFlow<CameraSlot> = _selectedSlot.asStateFlow()

    private val _editingRecipe = MutableStateFlow<Recipe?>(null)
    val editingRecipe: StateFlow<Recipe?> = _editingRecipe.asStateFlow()

    private val _hasBlePermissions = MutableStateFlow(false)
    val hasBlePermissions: StateFlow<Boolean> = _hasBlePermissions.asStateFlow()

    /**
     * When non-null, shows a global Slot Picker sheet (C1–C7) so the user can send any recipe
     * from Library, My Recipes, or Editor directly to their X-T5.
     */
    private val _recipeAwaitingSlotPick = MutableStateFlow<Recipe?>(null)
    val recipeAwaitingSlotPick: StateFlow<Recipe?> = _recipeAwaitingSlotPick.asStateFlow()

    /**
     * When non-null, shows a global Diff confirmation sheet before writing to the X-T5 slot.
     */
    private val _pendingSlotWrite = MutableStateFlow<PendingSlotWrite?>(null)
    val pendingSlotWrite: StateFlow<PendingSlotWrite?> = _pendingSlotWrite.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _usbPermissionRequests = MutableSharedFlow<DiscoveredCamera>(extraBufferCapacity = 4)
    val usbPermissionRequests: SharedFlow<DiscoveredCamera> = _usbPermissionRequests.asSharedFlow()

    fun updateBlePermissionState(granted: Boolean) {
        _hasBlePermissions.value = granted
        if (granted) {
            connectionManager.tryAutoConnectRemembered()
        }
    }

    fun setAutoConnectEnabled(enabled: Boolean) {
        connectionManager.setAutoConnectEnabled(enabled)
        emitMessage(if (enabled) "Otomatik Bluetooth bağlantısı açıldı." else "Otomatik Bluetooth bağlantısı kapatıldı.")
    }

    fun setThemeMode(mode: AppThemeMode) {
        connectionManager.setThemeMode(mode)
    }

    fun startLiveView() = connectionManager.startLiveView()
    fun stopLiveView() = connectionManager.stopLiveView()
    fun toggleGridOverlay() = connectionManager.toggleGridOverlay()
    fun setSelfTimerSeconds(seconds: Int) = connectionManager.setSelfTimerSeconds(seconds)
    fun updateTimelapseConfig(intervalSec: Int, totalShots: Int) =
        connectionManager.updateTimelapseConfig(intervalSec, totalShots)
    fun startTimelapse() = connectionManager.startTimelapse()
    fun stopTimelapse() = connectionManager.stopTimelapse()
    fun applyManualExposure(settings: CameraExposureSettings) =
        connectionManager.applyManualExposure(settings)

    fun triggerHalfPress(pressed: Boolean) {
        viewModelScope.launch {
            connectionManager.triggerHalfPress(pressed).onFailure { err ->
                emitMessage(err.message ?: "AF komutu başarısız.")
            }
        }
    }

    fun triggerRemoteCapture() {
        connectionManager.triggerRemoteCapture { res ->
            res.onFailure { err ->
                emitMessage(err.message ?: "Fotoğraf çekimi başarısız.")
            }
        }
    }

    fun toggleBulbExposure() {
        connectionManager.toggleBulbExposure { res ->
            res.onFailure { err ->
                emitMessage(err.message ?: "Bulb komutu başarısız.")
            }
        }
    }

    fun forgetRememberedCamera() {
        connectionManager.forgetRememberedCamera()
        emitMessage("Hatırlanan kamera kaydı silindi.")
    }

    fun connectRememberedCamera() {
        val remembered = rememberedCamera.value ?: return
        connectCamera(remembered.toDiscoveredCamera())
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun selectSlot(slot: CameraSlot) {
        _selectedSlot.value = slot
    }

    fun selectTransport(type: TransportType) {
        connectionManager.selectTransport(type)
    }

    fun scanCameras() {
        viewModelScope.launch {
            val found = connectionManager.scanForCameras()
            if (found.isEmpty()) {
                emitMessage("${selectedTransport.value.shortLabel} taramasında cihaz bulunamadı.")
            } else {
                emitMessage("${found.size} cihaz bulundu.")
            }
        }
    }

    fun connectCamera(camera: DiscoveredCamera) {
        if (camera.transport == TransportType.USB_OTG_PTP) {
            val usbDevice = connectionManager.usbTransport.findConnectedFujifilmUsbDevice()
            if (usbDevice != null && !connectionManager.usbTransport.hasUsbPermission(usbDevice)) {
                emitMessage("USB-C OTG izni isteniyor — lütfen ekrandaki onay penceresini kabul edin.")
                _usbPermissionRequests.tryEmit(camera)
                return
            }
        }
        viewModelScope.launch {
            connectionManager.connectToCamera(camera)
                .onSuccess { info ->
                    emitMessage("${info.modelName} bağlandı (${info.transport.shortLabel}).")
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "Kamera bağlantısı başarısız.")
                }
        }
    }

    fun triggerBleWifiHandoff() {
        viewModelScope.launch {
            connectionManager.triggerBleWifiHandoff()
                .onSuccess {
                    emitMessage("BLE Wi-Fi tetik komutu gönderildi. Telefonu X-T5 Wi-Fi ağına bağlayıp Wi-Fi sekmesine geçin.")
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "BLE Wi-Fi geçiş komutu gönderilemedi.")
                }
        }
    }

    fun showInfoToast(message: String) {
        emitMessage(message)
    }

    fun connectDemoXT5() {
        viewModelScope.launch {
            connectionManager.connectDemoXT5()
                .onSuccess { info ->
                    emitMessage("${info.modelName} Demo bağlandı — C1–C7 slotları yüklendi.")
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "Demo bağlantısı kurulamadı.")
                }
        }
    }

    fun disconnectCamera() {
        viewModelScope.launch {
            connectionManager.disconnect()
            emitMessage("Kamera bağlantısı kesildi.")
        }
    }

    fun refreshAllSlots() {
        viewModelScope.launch {
            connectionManager.refreshAllSlots()
                .onSuccess { slots ->
                    emitMessage("${slots.size} slot kameradan okundu.")
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "Slotlar okunamadı.")
                }
        }
    }

    fun writeRecipeToSlot(slot: CameraSlot, recipe: Recipe) {
        viewModelScope.launch {
            connectionManager.writeRecipeToSlot(slot, recipe)
                .onSuccess { updated ->
                    _selectedSlot.value = slot
                    _pendingSlotWrite.value = null
                    emitMessage("${slot.code} slotuna '${updated.recipe.name}' aktarıldı.")
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "${slot.code} slotuna yazılamadı.")
                }
        }
    }

    fun startSendRecipeToCamera(recipe: Recipe) {
        if (connectionState.value !is ConnectionState.Connected) {
            emitMessage("Önce Makine sekmesinden X-T5'e bağlanın (veya Demo Modu başlatın).")
            _activeTab.value = AppTab.CAMERA
            return
        }
        _recipeAwaitingSlotPick.value = recipe
    }

    fun dismissSlotPicker() {
        _recipeAwaitingSlotPick.value = null
    }

    fun selectSlotForPendingRecipe(slot: CameraSlot, recipe: Recipe) {
        _recipeAwaitingSlotPick.value = null
        _pendingSlotWrite.value = PendingSlotWrite(slot = slot, recipe = recipe)
    }

    fun dismissPendingSlotWrite() {
        _pendingSlotWrite.value = null
    }

    fun confirmPendingSlotWrite() {
        val pending = _pendingSlotWrite.value ?: return
        writeRecipeToSlot(pending.slot, pending.recipe)
    }

    fun openNewRecipeEditor() {
        _editingRecipe.value = null
        _activeTab.value = AppTab.EDITOR
    }

    fun openRecipeInEditor(recipe: Recipe) {
        _editingRecipe.value = recipe
        _activeTab.value = AppTab.EDITOR
    }

    fun openLibraryCopyInEditor(libraryRecipe: Recipe) {
        val copy = libraryRecipe.copy(
            id = java.util.UUID.randomUUID().toString(),
            name = "${libraryRecipe.name} Özel",
            isBuiltIn = false,
            isFavorite = false
        )
        _editingRecipe.value = copy
        _activeTab.value = AppTab.EDITOR
    }

    fun saveRecipe(recipe: Recipe, alsoSendToCamera: Boolean = false) {
        viewModelScope.launch {
            repository.saveRecipe(recipe)
            _editingRecipe.value = recipe
            emitMessage("'${recipe.name}' Tariflerim'e kaydedildi.")
            if (alsoSendToCamera) {
                startSendRecipeToCamera(recipe)
            } else {
                _activeTab.value = AppTab.MY_RECIPES
            }
        }
    }

    fun saveCameraSlotToMyRecipes(recipe: Recipe) {
        viewModelScope.launch {
            val savedCopy = recipe.copy(
                id = java.util.UUID.randomUUID().toString(),
                isBuiltIn = false,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.saveRecipe(savedCopy)
            emitMessage("'${savedCopy.name}' kameradan Tariflerim'e kaydedildi.")
        }
    }

    fun copyLibraryRecipeToMyRecipes(libraryRecipe: Recipe) {
        viewModelScope.launch {
            repository.copyFromLibraryToUser(libraryRecipe)
            emitMessage("'${libraryRecipe.name}' Tariflerim'e eklendi.")
        }
    }

    fun duplicateRecipe(recipe: Recipe) {
        viewModelScope.launch {
            val copy = repository.duplicateRecipe(recipe)
            emitMessage("'${copy.name}' oluşturuldu.")
        }
    }

    fun deleteRecipe(recipe: Recipe) {
        viewModelScope.launch {
            repository.deleteRecipe(recipe.id)
            emitMessage("'${recipe.name}' silindi.")
        }
    }

    fun toggleFavorite(recipe: Recipe) {
        viewModelScope.launch {
            repository.toggleFavorite(recipe.id, recipe.isFavorite)
        }
    }

    fun exportRecipeJson(recipe: Recipe): String = repository.exportRecipeJson(recipe)

    fun importRecipesFromJson(json: String) {
        viewModelScope.launch {
            repository.importRecipesFromJson(json)
                .onSuccess { imported ->
                    imported.forEach { repository.saveRecipe(it) }
                    emitMessage("${imported.size} tarif JSON'dan içe aktarıldı.")
                }
                .onFailure { err ->
                    emitMessage("JSON içe aktarma hatası: ${err.message}")
                }
        }
    }

    fun importRecipeFromText(rawText: String, openInEditor: Boolean = false) {
        viewModelScope.launch {
            RecipeTextParser.parse(rawText)
                .onSuccess { parsed ->
                    repository.saveRecipe(parsed.recipe)
                    emitMessage("'${parsed.recipe.name}' (${parsed.matchedFields.size} ayar) metinden içe aktarıldı.")
                    if (openInEditor) {
                        _editingRecipe.value = parsed.recipe
                        _activeTab.value = AppTab.EDITOR
                    }
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "Metin ayrıştırılamadı.")
                }
        }
    }

    fun importRecipeFromPhotoBytes(bytes: ByteArray, fileName: String) {
        viewModelScope.launch {
            FujiPhotoExifParser.parseBytes(bytes, fileName)
                .onSuccess { res ->
                    repository.saveRecipe(res.recipe)
                    val camNote = res.cameraModel?.let { " ($it)" }.orEmpty()
                    emitMessage("'${res.recipe.name}'$camNote fotoğraftan içe aktarıldı.")
                    _editingRecipe.value = res.recipe
                    _activeTab.value = AppTab.EDITOR
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "Fotoğraftan Fujifilm EXIF verisi okunamadı.")
                }
        }
    }

    fun saveCurrentCameraSlotsAsFolder(name: String, description: String = "") {
        val slots = cameraSlots.value
        if (slots.isEmpty()) {
            emitMessage("Klasör oluşturmak için önce kameradan C1–C7 slotlarını okuyun.")
            return
        }
        val folder = RecipeFolder(
            name = name.trim().ifEmpty { "X-T5 Slot Seti" },
            description = description.trim(),
            slots = slots.mapValues { it.value.recipe }
        )
        repository.saveFolder(folder)
        emitMessage("'${folder.name}' klasörü kaydedildi (${folder.filledSlotCount} slot).")
    }

    fun saveCustomFolder(name: String, description: String, slots: Map<CameraSlot, Recipe>) {
        if (slots.isEmpty()) {
            emitMessage("Klasörde en az 1 slot dolu olmalıdır.")
            return
        }
        val folder = RecipeFolder(
            name = name.trim().ifEmpty { "Yeni Slot Seti" },
            description = description.trim(),
            slots = slots
        )
        repository.saveFolder(folder)
        emitMessage("'${folder.name}' klasörü oluşturuldu (${folder.filledSlotCount} slot).")
    }

    fun deleteFolder(folderId: String) {
        repository.deleteFolder(folderId)
        emitMessage("Slot klasörü silindi.")
    }

    fun applyFolderToCamera(folder: RecipeFolder) {
        if (connectionState.value !is ConnectionState.Connected) {
            emitMessage("Klasörü yüklemek için önce X-T5'e bağlanın.")
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val assignments = folder.slots.mapValues { (slot, recipe) ->
                SlotAssignment(slot = slot, recipe = recipe, lastSyncedAt = now)
            }
            connectionManager.restoreAllSlots(assignments)
                .onSuccess { count ->
                    emitMessage("'${folder.name}' seti X-T5'e yüklendi ($count slot).")
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "Klasör kameraya yüklenemedi.")
                }
        }
    }

    fun createCameraBackup(label: String) {
        viewModelScope.launch {
            val slots = cameraSlots.value
            if (slots.isEmpty()) {
                emitMessage("Yedeklenecek kamera slotu bulunamadı. Önce slotları okuyun.")
                return@launch
            }
            val modelName = (connectionState.value as? ConnectionState.Connected)
                ?.info?.modelName ?: "FUJIFILM X-T5"
            repository.saveCameraBackup(label = label, cameraModel = modelName, slots = slots)
            emitMessage("'$label' yedeği kaydedildi (${slots.size} slot).")
        }
    }

    fun restoreCameraBackup(backupId: String) {
        viewModelScope.launch {
            val backup = rawBackups.value.firstOrNull { it.id == backupId }
            if (backup == null) {
                emitMessage("Seçilen yedek bulunamadı.")
                return@launch
            }
            connectionManager.restoreAllSlots(backup.slots)
                .onSuccess { count ->
                    emitMessage("'${backup.label}' geri yüklendi ($count slot).")
                }
                .onFailure { err ->
                    emitMessage(err.message ?: "Yedek geri yüklenemedi.")
                }
        }
    }

    fun deleteCameraBackup(backupId: String) {
        viewModelScope.launch {
            repository.deleteBackup(backupId)
            emitMessage("Yedek silindi.")
        }
    }

    fun clearLogs() {
        connectionManager.clearLogs()
    }

    fun onUsbCameraAttached() {
        connectionManager.logInfo("USB-C Fujifilm cihazı algılandı. USB-C OTG modu seçiliyor...")
        connectionManager.selectTransport(TransportType.USB_OTG_PTP)
        _activeTab.value = AppTab.CAMERA
        scanCameras()
    }

    private fun emitMessage(text: String) {
        _snackbarMessages.tryEmit(text)
    }

    class Factory(
        private val repository: RecipeRepository,
        private val connectionManager: CameraConnectionManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, connectionManager) as T
        }
    }
}
