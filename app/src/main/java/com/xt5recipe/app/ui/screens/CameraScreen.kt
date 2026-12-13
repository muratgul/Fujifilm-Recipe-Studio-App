package com.xt5recipe.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xt5recipe.app.domain.model.BleGattProfileSummary
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.ConnectionState
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.LogDirection
import com.xt5recipe.app.domain.model.ProtocolLogEntry
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeDiffCalculator
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TransportType
import com.xt5recipe.app.ui.components.DarkroomCard
import com.xt5recipe.app.ui.components.DarkroomSectionHeader
import com.xt5recipe.app.ui.components.FilmSimulationBadge
import com.xt5recipe.app.ui.components.FilmSwatchBar
import com.xt5recipe.app.ui.components.RecipeDiffSheet
import com.xt5recipe.app.ui.components.RecipeFullSpecGrid
import com.xt5recipe.app.ui.components.SlotDialBadge
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.MonoReadoutSmallStyle
import com.xt5recipe.app.ui.theme.MonoReadoutStyle
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CameraBackupUiModel(
    val id: String,
    val label: String,
    val cameraModel: String,
    val createdAt: Long,
    val slotCount: Int
)

private val turkishLocale: Locale = Locale.forLanguageTag("tr-TR")
private val timeShortFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", turkishLocale).withZone(ZoneId.systemDefault())
private val backupDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", turkishLocale).withZone(ZoneId.systemDefault())
private val logTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss.SSS", turkishLocale).withZone(ZoneId.systemDefault())

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CameraScreen(
    selectedTransport: TransportType,
    connectionState: ConnectionState,
    discoveredCameras: List<DiscoveredCamera>,
    cameraSlots: Map<CameraSlot, SlotAssignment>,
    selectedSlot: CameraSlot,
    userRecipes: List<Recipe>,
    backups: List<CameraBackupUiModel>,
    protocolLogs: List<ProtocolLogEntry>,
    isBusy: Boolean,
    hasBlePermissions: Boolean,
    onSelectTransport: (TransportType) -> Unit,
    onRequestBlePermissions: () -> Unit,
    onScanCameras: () -> Unit,
    onConnectCamera: (DiscoveredCamera) -> Unit,
    onConnectDemo: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectSlot: (CameraSlot) -> Unit,
    onRefreshSlots: () -> Unit,
    onRequestWriteRecipeToSlot: (CameraSlot, Recipe) -> Unit,
    onSaveSlotToMyRecipes: (Recipe) -> Unit,
    onCreateBackup: (String) -> Unit,
    onRestoreBackup: (String) -> Unit,
    onDeleteBackup: (String) -> Unit,
    onClearLogs: () -> Unit,
    onTriggerBleWifiHandoff: () -> Unit = {},
    onCopyDiagnostics: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showConsoleSheet by remember { mutableStateOf(false) }
    var showRecipePickerSheet by remember { mutableStateOf(false) }
    var pendingDiffRecipe by remember { mutableStateOf<Recipe?>(null) }
    var writeSubmitted by remember { mutableStateOf(false) }
    var sawBusyDuringWrite by remember { mutableStateOf(false) }

    var showCreateBackupDialog by remember { mutableStateOf(false) }
    var pendingRestoreBackup by remember { mutableStateOf<CameraBackupUiModel?>(null) }

    // Keep Diff sheet open while write operation is active, then dismiss cleanly.
    LaunchedEffect(isBusy, writeSubmitted) {
        if (writeSubmitted) {
            if (isBusy) {
                sawBusyDuringWrite = true
            } else {
                if (!sawBusyDuringWrite) {
                    delay(180L)
                }
                if (!isBusy) {
                    pendingDiffRecipe = null
                    writeSubmitted = false
                    sawBusyDuringWrite = false
                }
            }
        }
    }

    val isConnected = connectionState is ConnectionState.Connected
    val connectedInfo = (connectionState as? ConnectionState.Connected)?.info
    val gattServices = (connectionState as? ConnectionState.Connected)?.gattServices.orEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkroomColors.Background)
    ) {
        // Top Darkroom Camera Header Bar
        CameraScreenTopBar(
            connectionState = connectionState,
            logCount = protocolLogs.size,
            onOpenConsole = { showConsoleSheet = true }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Connection Header Card
            item {
                ConnectionHeaderCard(
                    selectedTransport = selectedTransport,
                    connectionState = connectionState,
                    isBusy = isBusy,
                    hasBlePermissions = hasBlePermissions,
                    onSelectTransport = onSelectTransport,
                    onRequestBlePermissions = onRequestBlePermissions,
                    onScanCameras = onScanCameras,
                    onConnectDemo = onConnectDemo,
                    onDisconnect = onDisconnect,
                    onTriggerBleWifiHandoff = onTriggerBleWifiHandoff
                )
            }

            // 2. BLE / USB / Wi-Fi Discovery Card (when disconnected or scanning)
            if (!isConnected) {
                item {
                    DiscoveryAndSetupCard(
                        selectedTransport = selectedTransport,
                        isScanning = connectionState is ConnectionState.Scanning,
                        discoveredCameras = discoveredCameras,
                        isBusy = isBusy,
                        onConnectCamera = onConnectCamera
                    )
                }
            }

            // 3. C1-C7 Analog Slot Dial Selector Strip
            item {
                SlotDialSelectorCard(
                    cameraSlots = cameraSlots,
                    selectedSlot = selectedSlot,
                    isConnected = isConnected,
                    isBusy = isBusy,
                    onSelectSlot = onSelectSlot,
                    onRefreshSlots = onRefreshSlots,
                    onOpenBackupDialog = { showCreateBackupDialog = true }
                )
            }

            // 4. Active Slot Inspector Card
            item {
                ActiveSlotInspectorCard(
                    slot = selectedSlot,
                    assignment = cameraSlots[selectedSlot],
                    isConnected = isConnected,
                    isBusy = isBusy,
                    onSaveSlotToMyRecipes = onSaveSlotToMyRecipes,
                    onOpenRecipePicker = { showRecipePickerSheet = true }
                )
            }

            // 5. Backup History Card
            item {
                BackupHistoryCard(
                    backups = backups,
                    isConnected = isConnected,
                    isBusy = isBusy,
                    onRestoreRequest = { pendingRestoreBackup = it },
                    onDeleteBackup = onDeleteBackup
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // Recipe Picker Sheet for writing to selectedSlot
    if (showRecipePickerSheet) {
        SlotTargetRecipePickerSheet(
            slot = selectedSlot,
            recipes = userRecipes,
            onSelectRecipe = { chosen ->
                showRecipePickerSheet = false
                pendingDiffRecipe = chosen
            },
            onDismiss = { showRecipePickerSheet = false }
        )
    }

    // Diff Confirmation Sheet
    val targetRecipe = pendingDiffRecipe
    if (targetRecipe != null) {
        val currentSlotRecipe = cameraSlots[selectedSlot]?.recipe
        val diffs = remember(currentSlotRecipe, targetRecipe) {
            RecipeDiffCalculator.computeDiff(currentSlotRecipe, targetRecipe)
        }
        RecipeDiffSheet(
            slot = selectedSlot,
            currentRecipe = currentSlotRecipe,
            targetRecipe = targetRecipe,
            diffs = diffs,
            isWriting = isBusy || writeSubmitted,
            onConfirmWrite = {
                writeSubmitted = true
                sawBusyDuringWrite = isBusy
                onRequestWriteRecipeToSlot(selectedSlot, targetRecipe)
            },
            onDismiss = {
                pendingDiffRecipe = null
                writeSubmitted = false
                sawBusyDuringWrite = false
            }
        )
    }

    // Backup Name Input Dialog
    if (showCreateBackupDialog) {
        CreateBackupDialog(
            cameraModel = connectedInfo?.modelName ?: "FUJIFILM X-T5",
            slotCount = cameraSlots.size,
            onConfirm = { label ->
                showCreateBackupDialog = false
                onCreateBackup(label)
            },
            onDismiss = { showCreateBackupDialog = false }
        )
    }

    // Restore Confirmation Dialog
    val restoreTarget = pendingRestoreBackup
    if (restoreTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreBackup = null },
            containerColor = DarkroomColors.Surface,
            titleContentColor = DarkroomColors.TextPrimary,
            textContentColor = DarkroomColors.TextSecondary,
            title = {
                Text(
                    text = "Yedeği Geri Yükle?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "\"${restoreTarget.label}\" yedeğindeki ${restoreTarget.slotCount} slot ayarı bağlı X-T5 kameradaki C1–C7 bankalarına yazılacak. Devam etmek istiyor musunuz?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRestoreBackup = null
                        onRestoreBackup(restoreTarget.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DarkroomColors.FujiGreen,
                        contentColor = Color(0xFF031A10)
                    )
                ) {
                    Text("Geri Yükle", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreBackup = null }) {
                    Text("Vazgeç", color = DarkroomColors.TextSecondary)
                }
            }
        )
    }

    // Live Protocol Console & BLE GATT Inspector Sheet
    if (showConsoleSheet) {
        ProtocolConsoleBottomSheet(
            logs = protocolLogs,
            gattServices = gattServices,
            onClearLogs = onClearLogs,
            onCopyDiagnostics = onCopyDiagnostics,
            onDismiss = { showConsoleSheet = false }
        )
    }
}

@Composable
private fun CameraScreenTopBar(
    connectionState: ConnectionState,
    logCount: Int,
    onOpenConsole: () -> Unit
) {
    val ledColor = when (connectionState) {
        is ConnectionState.Connected -> DarkroomColors.FujiGreen
        is ConnectionState.Connecting, is ConnectionState.Scanning -> DarkroomColors.FilmAmber
        is ConnectionState.Error -> DarkroomColors.ShutterRed
        is ConnectionState.Disconnected -> DarkroomColors.TextMuted
    }
    val statusLabel = when (connectionState) {
        is ConnectionState.Connected -> "BAĞLI • ${connectionState.info.transport.shortLabel}"
        is ConnectionState.Connecting -> "BAĞLANIYOR"
        is ConnectionState.Scanning -> "TARANIYOR"
        is ConnectionState.Error -> "HATA"
        is ConnectionState.Disconnected -> "BEKLEMEDE"
    }

    Surface(
        color = DarkroomColors.Surface,
        border = BorderStroke(0.75.dp, DarkroomColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ledColor)
                    )
                    Text(
                        text = "FUJIFILM X-T5 • $statusLabel",
                        style = MonoReadoutSmallStyle,
                        color = ledColor
                    )
                }
                Text(
                    text = "Kamera ve Analog Kadran",
                    style = MaterialTheme.typography.headlineSmall,
                    color = DarkroomColors.TextPrimary
                )
            }

            Surface(
                onClick = onOpenConsole,
                shape = RoundedCornerShape(10.dp),
                color = DarkroomColors.SurfaceCard,
                border = BorderStroke(1.dp, DarkroomColors.BorderBright)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = "Protokol Konsolu ve BLE GATT",
                        tint = DarkroomColors.FujiGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (logCount > 0) "$logCount" else "GATT",
                        style = MonoReadoutSmallStyle,
                        color = DarkroomColors.TextPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionHeaderCard(
    selectedTransport: TransportType,
    connectionState: ConnectionState,
    isBusy: Boolean,
    hasBlePermissions: Boolean,
    onSelectTransport: (TransportType) -> Unit,
    onRequestBlePermissions: () -> Unit,
    onScanCameras: () -> Unit,
    onConnectDemo: () -> Unit,
    onDisconnect: () -> Unit,
    onTriggerBleWifiHandoff: () -> Unit
) {
    val borderColor = when (connectionState) {
        is ConnectionState.Connected -> DarkroomColors.FujiGreen.copy(alpha = 0.55f)
        is ConnectionState.Error -> DarkroomColors.ShutterRed.copy(alpha = 0.55f)
        else -> DarkroomColors.Border
    }

    DarkroomCard(borderColor = borderColor) {
        when (connectionState) {
            is ConnectionState.Connected -> {
                val info = connectionState.info
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DarkroomColors.FujiGreenContainer)
                                .border(1.dp, DarkroomColors.FujiGreen, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                tint = DarkroomColors.FujiGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = info.modelName,
                                style = MaterialTheme.typography.titleMedium,
                                color = DarkroomColors.TextPrimary
                            )
                            Text(
                                text = "S/N: ${info.serialNumber}",
                                style = MonoReadoutSmallStyle,
                                color = DarkroomColors.TextSecondary
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onDisconnect,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DarkroomColors.ShutterRed.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Bağlantıyı Kes",
                            style = MaterialTheme.typography.labelMedium,
                            color = DarkroomColors.ShutterRed
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPillBadge(
                        icon = transportIcon(info.transport),
                        text = info.transport.labelTr,
                        color = DarkroomColors.FujiGreen
                    )
                    StatusPillBadge(
                        icon = Icons.Rounded.Memory,
                        text = "FW ${info.firmwareVersion}",
                        color = DarkroomColors.InfoCyan
                    )
                    if (info.batteryPercent != null) {
                        StatusPillBadge(
                            icon = Icons.Rounded.Battery5Bar,
                            text = "Pil %${info.batteryPercent}",
                            color = if (info.batteryPercent <= 20) DarkroomColors.ShutterRed else DarkroomColors.FilmAmber
                        )
                    }
                    StatusPillBadge(
                        icon = Icons.Rounded.CheckCircle,
                        text = "${info.supportedSlotCount} Banka (C1–C7)",
                        color = DarkroomColors.TextSecondary
                    )
                }

                if (info.transport == TransportType.BLUETOOTH_LE) {
                    OutlinedButton(
                        onClick = onTriggerBleWifiHandoff,
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DarkroomColors.FilmAmber.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = DarkroomColors.FilmAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "BLE → Wi-Fi PTP/IP Tetikle",
                            style = MaterialTheme.typography.labelLarge,
                            color = DarkroomColors.FilmAmber
                        )
                    }
                }
            }

            is ConnectionState.Connecting -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = DarkroomColors.FilmAmber
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${connectionState.camera.name} Bağlanıyor",
                            style = MaterialTheme.typography.titleSmall,
                            color = DarkroomColors.TextPrimary
                        )
                        Text(
                            text = connectionState.stepMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.FilmAmber
                        )
                    }
                    TextButton(onClick = onDisconnect) {
                        Text("İptal", color = DarkroomColors.ShutterRed)
                    }
                }
            }

            else -> {
                // Disconnected, Scanning, or Error
                DarkroomSectionHeader(
                    title = "Bağlantı Yöntemi",
                    subtitle = "X-T5 ile Bluetooth LE, Wi-Fi PTP/IP, USB-C OTG veya Demo üzerinden iletişim kurun"
                )

                // 4-Pill Transport Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DarkroomColors.DialWell)
                        .border(1.dp, DarkroomColors.Border, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TransportType.entries.forEach { transport ->
                        val selected = transport == selectedTransport
                        Surface(
                            onClick = { onSelectTransport(transport) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) DarkroomColors.SurfaceElevated else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, DarkroomColors.FujiGreen.copy(alpha = 0.7f)) else null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = transportIcon(transport),
                                    contentDescription = transport.labelTr,
                                    tint = if (selected) DarkroomColors.FujiGreen else DarkroomColors.TextMuted,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = transport.shortLabel,
                                    style = MonoReadoutSmallStyle,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) DarkroomColors.TextPrimary else DarkroomColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (connectionState is ConnectionState.Error) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DarkroomColors.ShutterRedContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, DarkroomColors.ShutterRed.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = DarkroomColors.ShutterRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = connectionState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkroomColors.TextPrimary
                            )
                        }
                    }
                }

                // Primary connection action row + instant Demo button
                val needsBlePermission =
                    selectedTransport == TransportType.BLUETOOTH_LE && !hasBlePermissions
                val isScanning = connectionState is ConnectionState.Scanning

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (needsBlePermission) {
                        Button(
                            onClick = onRequestBlePermissions,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DarkroomColors.FilmAmber,
                                contentColor = Color(0xFF1F1403)
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Bluetooth İzinleri",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (selectedTransport == TransportType.DEMO_XT5) {
                        Button(
                            onClick = onConnectDemo,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DarkroomColors.FujiGreen,
                                contentColor = Color(0xFF031A10)
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sensors,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "X-T5 Demo Bağlan",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Button(
                            onClick = onScanCameras,
                            enabled = !isScanning && !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DarkroomColors.FujiGreen,
                                contentColor = Color(0xFF031A10),
                                disabledContainerColor = DarkroomColors.FujiGreenContainer,
                                disabledContentColor = DarkroomColors.FujiGreen
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = DarkroomColors.FujiGreen
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Taranıyor...", style = MaterialTheme.typography.labelLarge)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Kamera Tara",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (selectedTransport != TransportType.DEMO_XT5) {
                        OutlinedButton(
                            onClick = onConnectDemo,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkroomColors.FilmAmber.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(vertical = 12.dp, horizontal = 12.dp)
                        ) {
                            Text(
                                text = "X-T5 Demo Bağlan",
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.FilmAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryAndSetupCard(
    selectedTransport: TransportType,
    isScanning: Boolean,
    discoveredCameras: List<DiscoveredCamera>,
    isBusy: Boolean,
    onConnectCamera: (DiscoveredCamera) -> Unit
) {
    DarkroomCard {
        DarkroomSectionHeader(
            title = "Bulunan Kameralar ve Kurulum",
            subtitle = selectedTransport.labelTr
        )

        if (discoveredCameras.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                discoveredCameras.forEach { cam ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkroomColors.DialWell,
                        border = BorderStroke(
                            1.dp,
                            if (cam.isFujifilmLikely) {
                                DarkroomColors.FujiGreen.copy(alpha = 0.45f)
                            } else {
                                DarkroomColors.Border
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = transportIcon(cam.transport),
                                contentDescription = null,
                                tint = if (cam.isFujifilmLikely) DarkroomColors.FujiGreen else DarkroomColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = cam.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DarkroomColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (cam.isFujifilmLikely) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = DarkroomColors.FujiGreenContainer
                                        ) {
                                            Text(
                                                text = "FUJIFILM",
                                                style = MonoReadoutSmallStyle,
                                                color = DarkroomColors.FujiGreen,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = buildString {
                                        append(cam.address)
                                        if (cam.subtitle.isNotBlank()) {
                                            append(" • ")
                                            append(cam.subtitle)
                                        }
                                    },
                                    style = MonoReadoutSmallStyle,
                                    color = DarkroomColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (cam.rssi != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = DarkroomColors.SurfaceCard,
                                    border = BorderStroke(1.dp, DarkroomColors.Border)
                                ) {
                                    Text(
                                        text = "${cam.rssi} dBm",
                                        style = MonoReadoutSmallStyle,
                                        color = when {
                                            cam.rssi >= -65 -> DarkroomColors.FujiGreen
                                            cam.rssi >= -82 -> DarkroomColors.FilmAmber
                                            else -> DarkroomColors.ShutterRed
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = { onConnectCamera(cam) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DarkroomColors.FujiGreen,
                                    contentColor = Color(0xFF031A10)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "Bağlan",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = if (isScanning) {
                    "Yakındaki Fujifilm X-T5 cihazları aranıyor..."
                } else {
                    "Henüz cihaz bulunamadı. \"Kamera Tara\" ile cihaz arayın veya \"X-T5 Demo Bağlan\" ile anında test edin."
                },
                style = MaterialTheme.typography.bodySmall,
                color = DarkroomColors.TextMuted
            )
        }

        // Transport-specific Turkish setup tip box
        val tipText = when (selectedTransport) {
            TransportType.BLUETOOTH_LE ->
                "X-T5 Kurulum: Menü > Ağ/USB Ayarları > Bluetooth Ayarları > Eşleştirme Kaydı adımlarını açın ve telefon Bluetooth'unu açık tutun."
            TransportType.WIFI_PTP_IP ->
                "X-T5 Kurulum: Kamerada Kablosuz İletişim / Wi-Fi erişim noktasını veya aynı yerel ağı etkinleştirin (PTP/IP TCP 55740)."
            TransportType.USB_OTG_PTP ->
                "X-T5 Kurulum: Menü > Ağ/USB Ayarları > Bağlantı Modu > USB RAW CONV./BACKUP RESTORE seçip USB-C OTG kablosu ile bağlayın."
            TransportType.DEMO_XT5 ->
                "Demo Modu: Gerçek gövde olmadan C1–C7 slot okuma/yazma, yedekleme ve canlı TX/RX hex protokol günlüğünü keşfedin."
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = DarkroomColors.Surface,
            border = BorderStroke(1.dp, DarkroomColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = DarkroomColors.InfoCyan,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = tipText,
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun SlotDialSelectorCard(
    cameraSlots: Map<CameraSlot, SlotAssignment>,
    selectedSlot: CameraSlot,
    isConnected: Boolean,
    isBusy: Boolean,
    onSelectSlot: (CameraSlot) -> Unit,
    onRefreshSlots: () -> Unit,
    onOpenBackupDialog: () -> Unit
) {
    DarkroomCard {
        DarkroomSectionHeader(
            title = "C1–C7 Özel Ayar Kadranı",
            subtitle = if (isConnected) {
                "${cameraSlots.size}/7 slot kameradan senkronize edildi"
            } else {
                "Slotları okumak için önce X-T5 bağlantısı kurun"
            }
        )

        // Tactile C1-C7 Dial Tray
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = DarkroomColors.DialWell,
            border = BorderStroke(1.dp, DarkroomColors.BorderBright.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraSlot.entries.forEach { slot ->
                    SlotDialBadge(
                        slot = slot,
                        isSelected = slot == selectedSlot,
                        isOccupied = cameraSlots.containsKey(slot),
                        onClick = { onSelectSlot(slot) }
                    )
                }
            }
        }

        // Refresh + Backup actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRefreshSlots,
                enabled = isConnected && !isBusy,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (isConnected) DarkroomColors.BorderBright else DarkroomColors.Border
                ),
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 12.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = DarkroomColors.FujiGreen
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = if (isConnected) DarkroomColors.FujiGreen else DarkroomColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Slotları Oku",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isConnected) DarkroomColors.TextPrimary else DarkroomColors.TextMuted
                )
            }

            OutlinedButton(
                onClick = onOpenBackupDialog,
                enabled = isConnected && cameraSlots.isNotEmpty() && !isBusy,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (isConnected && cameraSlots.isNotEmpty()) {
                        DarkroomColors.FilmAmber.copy(alpha = 0.65f)
                    } else {
                        DarkroomColors.Border
                    }
                ),
                contentPadding = PaddingValues(vertical = 10.dp, horizontal = 12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Backup,
                    contentDescription = null,
                    tint = if (isConnected && cameraSlots.isNotEmpty()) {
                        DarkroomColors.FilmAmber
                    } else {
                        DarkroomColors.TextMuted
                    },
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Yedekle",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isConnected && cameraSlots.isNotEmpty()) {
                        DarkroomColors.TextPrimary
                    } else {
                        DarkroomColors.TextMuted
                    }
                )
            }
        }
    }
}

@Composable
private fun ActiveSlotInspectorCard(
    slot: CameraSlot,
    assignment: SlotAssignment?,
    isConnected: Boolean,
    isBusy: Boolean,
    onSaveSlotToMyRecipes: (Recipe) -> Unit,
    onOpenRecipePicker: () -> Unit
) {
    DarkroomCard(
        borderColor = if (assignment != null) DarkroomColors.BorderBright else DarkroomColors.Border
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = DarkroomColors.FujiGreenContainer,
                    border = BorderStroke(1.dp, DarkroomColors.FujiGreen),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = slot.code,
                            style = MonoReadoutStyle,
                            color = DarkroomColors.FujiGreen
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = "${slot.labelTr} İnceleme",
                        style = MaterialTheme.typography.titleMedium,
                        color = DarkroomColors.TextPrimary
                    )
                    if (assignment != null) {
                        val syncedTime = remember(assignment.lastSyncedAt) {
                            timeShortFormatter.format(Instant.ofEpochMilli(assignment.lastSyncedAt))
                        }
                        Text(
                            text = "Son okuma: $syncedTime",
                            style = MonoReadoutSmallStyle,
                            color = DarkroomColors.TextMuted
                        )
                    }
                }
            }

            if (assignment?.isModifiedLocally == true) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = DarkroomColors.FilmAmberContainer,
                    border = BorderStroke(1.dp, DarkroomColors.FilmAmber.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "Yerel Değişiklik",
                        style = MaterialTheme.typography.labelSmall,
                        color = DarkroomColors.FilmAmber,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (assignment != null) {
            val recipe = assignment.recipe
            FilmSwatchBar(
                swatchHexes = recipe.filmSimulation.swatchHexes,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = recipe.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = DarkroomColors.TextPrimary
                )
                FilmSimulationBadge(simulation = recipe.filmSimulation)
            }

            RecipeFullSpecGrid(recipe = recipe)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onSaveSlotToMyRecipes(recipe) },
                    shape = RoundedCornerShape(11.dp),
                    border = BorderStroke(1.dp, DarkroomColors.BorderBright),
                    contentPadding = PaddingValues(vertical = 11.dp, horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        tint = DarkroomColors.FilmAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Tariflerime Kaydet",
                        style = MaterialTheme.typography.labelMedium,
                        color = DarkroomColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = onOpenRecipePicker,
                    enabled = isConnected && !isBusy,
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DarkroomColors.FujiGreen,
                        contentColor = Color(0xFF031A10),
                        disabledContainerColor = DarkroomColors.SurfaceElevated,
                        disabledContentColor = DarkroomColors.TextMuted
                    ),
                    contentPadding = PaddingValues(vertical = 11.dp, horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Bu Slota Tarif Aktar",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkroomColors.DialWell,
                border = BorderStroke(1.dp, DarkroomColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${slot.code} slotu henüz okunmadı veya boş.",
                        style = MaterialTheme.typography.titleSmall,
                        color = DarkroomColors.TextSecondary
                    )
                    Text(
                        text = "Kameradaki mevcut ayarları çekmek için \"Slotları Oku\" düğmesine basın ya da doğrudan tarif aktarın.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextMuted
                    )
                    Button(
                        onClick = onOpenRecipePicker,
                        enabled = isConnected && !isBusy,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DarkroomColors.FujiGreen,
                            contentColor = Color(0xFF031A10),
                            disabledContainerColor = DarkroomColors.SurfaceElevated,
                            disabledContentColor = DarkroomColors.TextMuted
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Bu Slota Tarif Aktar",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupHistoryCard(
    backups: List<CameraBackupUiModel>,
    isConnected: Boolean,
    isBusy: Boolean,
    onRestoreRequest: (CameraBackupUiModel) -> Unit,
    onDeleteBackup: (String) -> Unit
) {
    DarkroomCard {
        DarkroomSectionHeader(
            title = "C1–C7 Yedekleme Geçmişi",
            subtitle = "Kayıtlı kamera profil anlık görüntüleri"
        )

        if (backups.isEmpty()) {
            Text(
                text = "Henüz kaydedilmiş C1–C7 kamera yedeği yok. Mevcut slotlarınızı tek dokunuşla yedekleyebilirsiniz.",
                style = MaterialTheme.typography.bodySmall,
                color = DarkroomColors.TextMuted
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                backups.forEach { backup ->
                    val formattedDate = remember(backup.createdAt) {
                        backupDateFormatter.format(Instant.ofEpochMilli(backup.createdAt))
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkroomColors.DialWell,
                        border = BorderStroke(1.dp, DarkroomColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = backup.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DarkroomColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${backup.cameraModel} • $formattedDate",
                                        style = MonoReadoutSmallStyle,
                                        color = DarkroomColors.TextMuted
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = DarkroomColors.SurfaceCard,
                                    border = BorderStroke(1.dp, DarkroomColors.Border)
                                ) {
                                    Text(
                                        text = "${backup.slotCount} Slot",
                                        style = MonoReadoutSmallStyle,
                                        color = DarkroomColors.FilmAmber,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onRestoreRequest(backup) },
                                    enabled = isConnected && !isBusy,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isConnected) DarkroomColors.FujiGreen.copy(alpha = 0.6f) else DarkroomColors.Border
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Restore,
                                        contentDescription = null,
                                        tint = if (isConnected) DarkroomColors.FujiGreen else DarkroomColors.TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Geri Yükle",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isConnected) DarkroomColors.TextPrimary else DarkroomColors.TextMuted
                                    )
                                }

                                IconButton(
                                    onClick = { onDeleteBackup(backup.id) },
                                    enabled = !isBusy
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Yedeği Sil",
                                        tint = DarkroomColors.ShutterRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlotTargetRecipePickerSheet(
    slot: CameraSlot,
    recipes: List<Recipe>,
    onSelectRecipe: (Recipe) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(recipes, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) recipes
        else recipes.filter {
            it.name.lowercase().contains(q) ||
                it.filmSimulation.displayName.lowercase().contains(q) ||
                it.filmSimulation.shortCode.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DarkroomColors.Surface,
        contentColor = DarkroomColors.TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.72f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "${slot.labelTr} İçin Tarif Seçin",
                style = MaterialTheme.typography.titleLarge,
                color = DarkroomColors.TextPrimary
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Tarif veya film simülasyonu ara...") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = DarkroomColors.TextMuted)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Temizle")
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DarkroomColors.FujiGreen,
                    unfocusedBorderColor = DarkroomColors.Border,
                    focusedContainerColor = DarkroomColors.DialWell,
                    unfocusedContainerColor = DarkroomColors.DialWell,
                    focusedTextColor = DarkroomColors.TextPrimary,
                    unfocusedTextColor = DarkroomColors.TextPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (filtered.isEmpty()) {
                Text(
                    text = if (recipes.isEmpty()) {
                        "Tariflerim listeniz boş. Kütüphaneden tarif ekleyin veya yeni bir tarif oluşturun."
                    } else {
                        "Aramanızla eşleşen tarif bulunamadı."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkroomColors.TextMuted,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { recipe ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectRecipe(recipe) },
                            shape = RoundedCornerShape(12.dp),
                            color = DarkroomColors.SurfaceCard,
                            border = BorderStroke(1.dp, DarkroomColors.Border)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                FilmSwatchBar(
                                    swatchHexes = recipe.filmSimulation.swatchHexes,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = recipe.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = DarkroomColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        FilmSimulationBadge(
                                            simulation = recipe.filmSimulation,
                                            compact = true
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = DarkroomColors.FujiGreen
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateBackupDialog(
    cameraModel: String,
    slotCount: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("X-T5 Yedek (${slotCount} Slot)") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkroomColors.Surface,
        titleContentColor = DarkroomColors.TextPrimary,
        textContentColor = DarkroomColors.TextSecondary,
        title = {
            Text(
                text = "C1–C7 Yedeği Oluştur",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "$cameraModel cihazından okunan $slotCount adet slot ayarı yerel veritabanına kaydedilecek.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextSecondary
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    singleLine = true,
                    label = { Text("Yedek Etiketi") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DarkroomColors.FujiGreen,
                        unfocusedBorderColor = DarkroomColors.Border,
                        focusedLabelColor = DarkroomColors.FujiGreen,
                        focusedTextColor = DarkroomColors.TextPrimary,
                        unfocusedTextColor = DarkroomColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(label.trim().ifEmpty { "X-T5 Yedek" }) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = DarkroomColors.FujiGreen,
                    contentColor = Color(0xFF031A10)
                )
            ) {
                Text("Kaydet", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal", color = DarkroomColors.TextSecondary)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProtocolConsoleBottomSheet(
    logs: List<ProtocolLogEntry>,
    gattServices: List<BleGattProfileSummary>,
    onClearLogs: () -> Unit,
    onCopyDiagnostics: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) }
    val clipboardManager = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DarkroomColors.Surface,
        contentColor = DarkroomColors.TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.72f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Protokol Konsolu & BLE GATT",
                        style = MaterialTheme.typography.titleLarge,
                        color = DarkroomColors.TextPrimary
                    )
                    Text(
                        text = "Canlı TX/RX paket akışı ve servis UUID profili",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextMuted
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val report = buildDiagnosticsText(logs, gattServices)
                            clipboardManager.setText(AnnotatedString(report))
                            onCopyDiagnostics("GATT ve protokol logları panoya kopyalandı.")
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Kopyala",
                            tint = DarkroomColors.FujiGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Kopyala", color = DarkroomColors.FujiGreen)
                    }
                    if (selectedTab == 0 && logs.isNotEmpty()) {
                        TextButton(onClick = onClearLogs) {
                            Text("Temizle", color = DarkroomColors.ShutterRed)
                        }
                    }
                }
            }

            // Segmented tab switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkroomColors.DialWell)
                    .border(1.dp, DarkroomColors.Border, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "TX/RX Günlüğü (${logs.size})",
                    "BLE GATT (${gattServices.size})"
                ).forEachIndexed { idx, title ->
                    val active = selectedTab == idx
                    Surface(
                        onClick = { selectedTab = idx },
                        shape = RoundedCornerShape(7.dp),
                        color = if (active) DarkroomColors.SurfaceElevated else Color.Transparent,
                        border = if (active) BorderStroke(1.dp, DarkroomColors.FujiGreen.copy(alpha = 0.6f)) else null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = title,
                                style = MonoReadoutSmallStyle,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) DarkroomColors.TextPrimary else DarkroomColors.TextSecondary
                            )
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                if (logs.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkroomColors.DialWell,
                        border = BorderStroke(1.dp, DarkroomColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Henüz protokol kaydı yok. Tarama, bağlanma veya slot okuma/yazma yaptığınızda paketler burada listelenir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.TextMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(logs.asReversed()) { entry ->
                            val dirColor = when (entry.direction) {
                                LogDirection.TX -> DarkroomColors.FujiGreen
                                LogDirection.RX -> DarkroomColors.InfoCyan
                                LogDirection.INFO -> DarkroomColors.TextSecondary
                                LogDirection.WARN -> DarkroomColors.FilmAmber
                                LogDirection.ERROR -> DarkroomColors.ShutterRed
                            }
                            val ts = remember(entry.timestampMs) {
                                logTimeFormatter.format(Instant.ofEpochMilli(entry.timestampMs))
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DarkroomColors.DialWell,
                                border = BorderStroke(1.dp, DarkroomColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = dirColor.copy(alpha = 0.16f),
                                                border = BorderStroke(0.75.dp, dirColor)
                                            ) {
                                                Text(
                                                    text = entry.direction.name,
                                                    style = MonoReadoutSmallStyle,
                                                    fontWeight = FontWeight.Bold,
                                                    color = dirColor,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = entry.transport.shortLabel,
                                                style = MonoReadoutSmallStyle,
                                                color = DarkroomColors.TextMuted
                                            )
                                        }
                                        Text(
                                            text = ts,
                                            style = MonoReadoutSmallStyle,
                                            color = DarkroomColors.TextMuted
                                        )
                                    }
                                    Text(
                                        text = entry.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DarkroomColors.TextPrimary
                                    )
                                    if (!entry.hexPayload.isNullOrBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = DarkroomColors.Background,
                                            border = BorderStroke(0.75.dp, DarkroomColors.Border),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = entry.hexPayload,
                                                style = MonoReadoutSmallStyle,
                                                color = dirColor,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (gattServices.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DarkroomColors.DialWell,
                        border = BorderStroke(1.dp, DarkroomColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Keşfedilmiş BLE GATT servisi bulunmuyor. Bluetooth LE ile X-T5'e bağlandığınızda servis ve karakteristik UUID'leri burada listelenir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.TextMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(gattServices) { service ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DarkroomColors.DialWell,
                                border = BorderStroke(1.dp, DarkroomColors.Border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "SERVICE UUID",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DarkroomColors.FujiGreen
                                    )
                                    Text(
                                        text = service.serviceUuid,
                                        style = MonoReadoutSmallStyle,
                                        color = DarkroomColors.TextPrimary
                                    )
                                    if (service.characteristicUuids.isNotEmpty()) {
                                        HorizontalDivider(color = DarkroomColors.Border)
                                        Text(
                                            text = "CHARACTERISTICS",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DarkroomColors.FilmAmber
                                        )
                                        service.characteristicUuids.forEach { charUuid ->
                                            Text(
                                                text = "• $charUuid",
                                                style = MonoReadoutSmallStyle,
                                                color = DarkroomColors.TextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPillBadge(
    icon: ImageVector,
    text: String,
    color: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = DarkroomColors.DialWell,
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MonoReadoutSmallStyle,
                color = DarkroomColors.TextPrimary
            )
        }
    }
}

private fun buildDiagnosticsText(
    logs: List<ProtocolLogEntry>,
    gattServices: List<BleGattProfileSummary>
): String = buildString {
    appendLine("=== XT5 STUDIO DIAGNOSTICS ===")
    appendLine("GATT Services (${gattServices.size}):")
    gattServices.forEach { svc ->
        appendLine("  SVC: ${svc.serviceUuid}")
        svc.characteristicUuids.forEach { ch ->
            appendLine("    CHR: $ch")
        }
    }
    appendLine()
    appendLine("Protocol Logs (${logs.size}):")
    logs.forEach { entry ->
        val ts = logTimeFormatter.format(Instant.ofEpochMilli(entry.timestampMs))
        appendLine("[$ts] [${entry.transport.shortLabel}] [${entry.direction.name}] ${entry.message}")
        if (!entry.hexPayload.isNullOrBlank()) {
            appendLine("  HEX: ${entry.hexPayload}")
        }
    }
}

private fun transportIcon(transport: TransportType): ImageVector = when (transport) {
    TransportType.BLUETOOTH_LE -> Icons.AutoMirrored.Rounded.BluetoothSearching
    TransportType.WIFI_PTP_IP -> Icons.Rounded.Wifi
    TransportType.USB_OTG_PTP -> Icons.Rounded.Usb
    TransportType.DEMO_XT5 -> Icons.Rounded.Sensors
}
