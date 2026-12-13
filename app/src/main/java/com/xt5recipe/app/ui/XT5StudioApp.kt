package com.xt5recipe.app.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.xt5recipe.app.domain.model.ConnectionState
import com.xt5recipe.app.domain.model.RecipeDiffCalculator
import com.xt5recipe.app.ui.components.AppSettingsSheet
import com.xt5recipe.app.ui.components.ConnectionGuideSheet
import com.xt5recipe.app.ui.components.GlobalAppTopBar
import com.xt5recipe.app.ui.components.QuickConnectBottomSheet
import com.xt5recipe.app.ui.components.RecipeDiffSheet
import com.xt5recipe.app.ui.components.RecipeFoldersSheet
import com.xt5recipe.app.ui.components.RecipeTextImportSheet
import com.xt5recipe.app.ui.components.SlotPickerBottomSheet
import com.xt5recipe.app.ui.screens.CameraScreen
import com.xt5recipe.app.ui.screens.EditorScreen
import com.xt5recipe.app.ui.screens.LibraryScreen
import com.xt5recipe.app.ui.screens.MyRecipesScreen
import com.xt5recipe.app.ui.screens.RemoteControlScreen
import com.xt5recipe.app.ui.share.RecipeShareCardGenerator
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.XT5StudioTheme

@Composable
fun XT5StudioApp(
    viewModel: MainViewModel,
    onRequestBlePermissions: () -> Unit
) {
    val themeMode by viewModel.themeMode.collectAsState()

    XT5StudioTheme(themeMode = themeMode) {
        val context = LocalContext.current
        val activeTab by viewModel.activeTab.collectAsState()
        val selectedTransport by viewModel.selectedTransport.collectAsState()
        val connectionState by viewModel.connectionState.collectAsState()
        val discoveredCameras by viewModel.discoveredCameras.collectAsState()
        val cameraSlots by viewModel.cameraSlots.collectAsState()
        val selectedSlot by viewModel.selectedSlot.collectAsState()
        val userRecipes by viewModel.userRecipes.collectAsState()
        val backups by viewModel.backupUiModels.collectAsState()
        val protocolLogs by viewModel.protocolLogs.collectAsState()
        val isBusy by viewModel.isBusy.collectAsState()
        val hasBlePermissions by viewModel.hasBlePermissions.collectAsState()
        val editingRecipe by viewModel.editingRecipe.collectAsState()
        val recipeAwaitingSlotPick by viewModel.recipeAwaitingSlotPick.collectAsState()
        val pendingSlotWrite by viewModel.pendingSlotWrite.collectAsState()
        val rememberedCamera by viewModel.rememberedCamera.collectAsState()
        val autoConnectEnabled by viewModel.autoConnectEnabled.collectAsState()
        val remoteState by viewModel.remoteState.collectAsState()
        val recipeFolders by viewModel.recipeFolders.collectAsState()

        var showQuickConnectSheet by remember { mutableStateOf(false) }
        var showGuideSheet by remember { mutableStateOf(false) }
        var showSettingsSheet by remember { mutableStateOf(false) }
        var showTextImportSheet by remember { mutableStateOf(false) }
        var showFoldersSheet by remember { mutableStateOf(false) }

        val photoPickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            runCatching {
                var displayName = "Fotoğraf Tarifi"
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        c.getString(0)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                    }
                }
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    viewModel.importRecipeFromPhotoBytes(bytes, displayName)
                } else {
                    viewModel.showInfoToast("Seçilen dosya okunamadı.")
                }
            }.onFailure { err ->
                viewModel.showInfoToast("Dosya okuma hatası: ${err.message}")
            }
        }

        val isCameraConnected = connectionState is ConnectionState.Connected
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(Unit) {
            viewModel.snackbarMessages.collect { message ->
                snackbarHostState.showSnackbar(message)
            }
        }

        Scaffold(
            containerColor = DarkroomColors.Background,
            topBar = {
                GlobalAppTopBar(
                    title = "Fuji Studio",
                    connectionState = connectionState,
                    slotCount = cameraSlots.size,
                    onOpenQuickConnect = { showQuickConnectSheet = true },
                    onOpenGuide = { showGuideSheet = true },
                    onOpenSettings = { showSettingsSheet = true }
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = DarkroomColors.SurfaceElevated,
                        contentColor = DarkroomColors.TextPrimary,
                        actionColor = DarkroomColors.FujiGreen,
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            bottomBar = {
                Column {
                    HorizontalDivider(color = DarkroomColors.Border, thickness = 1.dp)
                    NavigationBar(
                        containerColor = DarkroomColors.Surface,
                        tonalElevation = 0.dp
                    ) {
                        val tabs = listOf(
                            Triple(AppTab.CAMERA, "Makine", Icons.Rounded.CameraAlt),
                            Triple(AppTab.REMOTE, "Kumanda", Icons.Rounded.Camera),
                            Triple(AppTab.MY_RECIPES, "Tariflerim", Icons.Rounded.CollectionsBookmark),
                            Triple(AppTab.LIBRARY, "Kütüphane", Icons.Rounded.AutoAwesome),
                            Triple(AppTab.EDITOR, "Editör", Icons.Rounded.Tune)
                        )
                        tabs.forEach { (tab, label, icon) ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(text = label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = DarkroomColors.FujiGreen,
                                    selectedTextColor = DarkroomColors.FujiGreen,
                                    unselectedIconColor = DarkroomColors.TextMuted,
                                    unselectedTextColor = DarkroomColors.TextMuted,
                                    indicatorColor = DarkroomColors.FujiGreenContainer
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(DarkroomColors.Background)
                    .padding(innerPadding)
            ) {
                when (activeTab) {
                    AppTab.CAMERA -> CameraScreen(
                        selectedTransport = selectedTransport,
                        connectionState = connectionState,
                        discoveredCameras = discoveredCameras,
                        cameraSlots = cameraSlots,
                        selectedSlot = selectedSlot,
                        userRecipes = userRecipes,
                        backups = backups,
                        protocolLogs = protocolLogs,
                        isBusy = isBusy,
                        hasBlePermissions = hasBlePermissions,
                        onSelectTransport = viewModel::selectTransport,
                        onRequestBlePermissions = onRequestBlePermissions,
                        onScanCameras = viewModel::scanCameras,
                        onConnectCamera = viewModel::connectCamera,
                        onConnectDemo = viewModel::connectDemoXT5,
                        onDisconnect = viewModel::disconnectCamera,
                        onSelectSlot = viewModel::selectSlot,
                        onRefreshSlots = viewModel::refreshAllSlots,
                        onRequestWriteRecipeToSlot = viewModel::writeRecipeToSlot,
                        onSaveSlotToMyRecipes = viewModel::saveCameraSlotToMyRecipes,
                        onCreateBackup = viewModel::createCameraBackup,
                        onRestoreBackup = viewModel::restoreCameraBackup,
                        onDeleteBackup = viewModel::deleteCameraBackup,
                        onClearLogs = viewModel::clearLogs,
                        onTriggerBleWifiHandoff = viewModel::triggerBleWifiHandoff,
                        onCopyDiagnostics = viewModel::showInfoToast
                    )

                    AppTab.REMOTE -> RemoteControlScreen(
                        connectionState = connectionState,
                        remoteState = remoteState,
                        onOpenQuickConnect = { showQuickConnectSheet = true },
                        onConnectDemo = viewModel::connectDemoXT5,
                        onTriggerWifiHandoff = viewModel::triggerBleWifiHandoff,
                        onStartLiveView = viewModel::startLiveView,
                        onStopLiveView = viewModel::stopLiveView,
                        onToggleGrid = viewModel::toggleGridOverlay,
                        onHalfPress = viewModel::triggerHalfPress,
                        onShutterCapture = viewModel::triggerRemoteCapture,
                        onToggleBulb = viewModel::toggleBulbExposure,
                        onSelectSelfTimer = viewModel::setSelfTimerSeconds,
                        onApplyExposure = viewModel::applyManualExposure,
                        onUpdateTimelapseConfig = viewModel::updateTimelapseConfig,
                        onStartTimelapse = viewModel::startTimelapse,
                        onStopTimelapse = viewModel::stopTimelapse
                    )

                    AppTab.MY_RECIPES -> MyRecipesScreen(
                        recipes = userRecipes,
                        isCameraConnected = isCameraConnected,
                        cameraSlots = cameraSlots,
                        onCreateNew = viewModel::openNewRecipeEditor,
                        onEditRecipe = viewModel::openRecipeInEditor,
                        onDuplicateRecipe = viewModel::duplicateRecipe,
                        onDeleteRecipe = viewModel::deleteRecipe,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onSendToCamera = viewModel::startSendRecipeToCamera,
                        onSendToSlot = null,
                        onExportJson = viewModel::exportRecipeJson,
                        onImportJson = viewModel::importRecipesFromJson,
                        folderCount = recipeFolders.size,
                        onOpenFolders = { showFoldersSheet = true },
                        onOpenTextImport = { showTextImportSheet = true },
                        onOpenPhotoImport = {
                            photoPickerLauncher.launch(arrayOf("image/jpeg", "image/*", "*/*"))
                        },
                        onShareCard = { recipe ->
                            RecipeShareCardGenerator.shareRecipeCard(context, recipe)
                                .onFailure { err ->
                                    viewModel.showInfoToast("Kart paylaşılamadı: ${err.message}")
                                }
                        }
                    )

                    AppTab.LIBRARY -> LibraryScreen(
                        libraryRecipes = viewModel.curatedLibrary,
                        isCameraConnected = isCameraConnected,
                        onSaveToMyRecipes = viewModel::copyLibraryRecipeToMyRecipes,
                        onSendToCamera = viewModel::startSendRecipeToCamera,
                        onEditCopy = viewModel::openLibraryCopyInEditor
                    )

                    AppTab.EDITOR -> EditorScreen(
                        initialRecipe = editingRecipe,
                        isCameraConnected = isCameraConnected,
                        onSaveRecipe = { recipe ->
                            viewModel.saveRecipe(recipe, alsoSendToCamera = false)
                        },
                        onSaveAndSendToCamera = { recipe ->
                            viewModel.saveRecipe(recipe, alsoSendToCamera = true)
                        },
                        onCancel = {
                            viewModel.selectTab(AppTab.MY_RECIPES)
                        }
                    )
                }
            }
        }

        // Global Quick Connect Bottom Sheet
        if (showQuickConnectSheet) {
            QuickConnectBottomSheet(
                selectedTransport = selectedTransport,
                connectionState = connectionState,
                discoveredCameras = discoveredCameras,
                rememberedCamera = rememberedCamera,
                autoConnectEnabled = autoConnectEnabled,
                isBusy = isBusy,
                hasBlePermissions = hasBlePermissions,
                onSelectTransport = viewModel::selectTransport,
                onToggleAutoConnect = viewModel::setAutoConnectEnabled,
                onConnectRemembered = viewModel::connectRememberedCamera,
                onForgetRemembered = viewModel::forgetRememberedCamera,
                onRequestBlePermissions = onRequestBlePermissions,
                onScan = viewModel::scanCameras,
                onConnect = viewModel::connectCamera,
                onConnectDemo = viewModel::connectDemoXT5,
                onDisconnect = viewModel::disconnectCamera,
                onRefreshSlots = viewModel::refreshAllSlots,
                onOpenGuide = {
                    showQuickConnectSheet = false
                    showGuideSheet = true
                },
                onDismiss = { showQuickConnectSheet = false }
            )
        }

        // Global Connection Guide Sheet
        if (showGuideSheet) {
            ConnectionGuideSheet(
                onDismiss = { showGuideSheet = false }
            )
        }

        // Global App Settings Sheet
        if (showSettingsSheet) {
            AppSettingsSheet(
                themeMode = themeMode,
                autoConnectEnabled = autoConnectEnabled,
                rememberedCamera = rememberedCamera,
                onSelectThemeMode = viewModel::setThemeMode,
                onToggleAutoConnect = viewModel::setAutoConnectEnabled,
                onForgetRemembered = viewModel::forgetRememberedCamera,
                onOpenGuide = { showGuideSheet = true },
                onDismiss = { showSettingsSheet = false }
            )
        }

        // Global Recipe Text Import Sheet
        if (showTextImportSheet) {
            RecipeTextImportSheet(
                onImportText = { raw, openInEditor ->
                    viewModel.importRecipeFromText(raw, openInEditor)
                },
                onDismiss = { showTextImportSheet = false }
            )
        }

        // Global 7-Slot C1–C7 Folders Sheet
        if (showFoldersSheet) {
            RecipeFoldersSheet(
                folders = recipeFolders,
                cameraSlots = cameraSlots,
                isCameraConnected = isCameraConnected,
                isBusy = isBusy,
                onCreateFromCameraSlots = viewModel::saveCurrentCameraSlotsAsFolder,
                onApplyFolder = viewModel::applyFolderToCamera,
                onDeleteFolder = viewModel::deleteFolder,
                onDismiss = { showFoldersSheet = false }
            )
        }

        // Global Slot Picker for sending recipes from MyRecipes / Library / Editor
        val awaitingRecipe = recipeAwaitingSlotPick
        if (awaitingRecipe != null) {
            SlotPickerBottomSheet(
                recipe = awaitingRecipe,
                isCameraConnected = isCameraConnected,
                cameraSlots = cameraSlots,
                onSelectSlot = { slot ->
                    viewModel.selectSlotForPendingRecipe(slot, awaitingRecipe)
                },
                onDismiss = viewModel::dismissSlotPicker
            )
        }

        // Global Diff Confirmation Sheet before writing to X-T5 slot
        val pendingWrite = pendingSlotWrite
        if (pendingWrite != null) {
            val currentSlotRecipe = cameraSlots[pendingWrite.slot]?.recipe
            val diffs = remember(currentSlotRecipe, pendingWrite.recipe) {
                RecipeDiffCalculator.computeDiff(currentSlotRecipe, pendingWrite.recipe)
            }
            RecipeDiffSheet(
                slot = pendingWrite.slot,
                currentRecipe = currentSlotRecipe,
                targetRecipe = pendingWrite.recipe,
                diffs = diffs,
                isWriting = isBusy,
                onConfirmWrite = viewModel::confirmPendingSlotWrite,
                onDismiss = viewModel::dismissPendingSlotWrite
            )
        }
    }
}
