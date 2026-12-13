package com.xt5recipe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xt5recipe.app.camera.RememberedCamera
import com.xt5recipe.app.data.importer.RecipeTextParser
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.ConnectionState
import com.xt5recipe.app.domain.model.DiscoveredCamera
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeFolder
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.domain.model.TransportType
import com.xt5recipe.app.ui.theme.AppThemeMode
import com.xt5recipe.app.ui.theme.DarkroomColors

/**
 * Persistent top bar with a live ConnectionStatusChip and quick guide button across all tabs.
 */
@Composable
fun GlobalAppTopBar(
    title: String,
    connectionState: ConnectionState,
    slotCount: Int,
    onOpenQuickConnect: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = DarkroomColors.Surface,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkroomColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ConnectionStatusChip(
                        connectionState = connectionState,
                        slotCount = slotCount,
                        onClick = onOpenQuickConnect
                    )
                    IconButton(
                        onClick = onOpenGuide,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = "Bağlantı Rehberi",
                            tint = DarkroomColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ayarlar",
                            tint = DarkroomColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = DarkroomColors.Border, thickness = 1.dp)
        }
    }
}

@Composable
fun ConnectionStatusChip(
    connectionState: ConnectionState,
    slotCount: Int,
    onClick: () -> Unit
) {
    val (dotColor, bgColor, borderColor, label, isLoading) = when (connectionState) {
        is ConnectionState.Connected -> {
            val shortModel = connectionState.info.modelName
                .removePrefix("FUJIFILM ")
                .removePrefix("Fujifilm ")
                .trim()
                .ifBlank { "Kamera" }
            val slotSuffix = if (slotCount > 0) " • ${slotCount}" else ""
            ChipStyle(
                dot = DarkroomColors.FujiGreen,
                bg = DarkroomColors.FujiGreenContainer,
                border = DarkroomColors.FujiGreen.copy(alpha = 0.5f),
                text = "$shortModel$slotSuffix",
                loading = false
            )
        }
        is ConnectionState.Connecting -> ChipStyle(
            dot = DarkroomColors.FilmAmber,
            bg = DarkroomColors.SurfaceElevated,
            border = DarkroomColors.FilmAmber.copy(alpha = 0.5f),
            text = "Bağlanıyor...",
            loading = true
        )
        is ConnectionState.Scanning -> ChipStyle(
            dot = DarkroomColors.FilmAmber,
            bg = DarkroomColors.SurfaceElevated,
            border = DarkroomColors.FilmAmber.copy(alpha = 0.5f),
            text = "Taranıyor...",
            loading = true
        )
        is ConnectionState.Error -> ChipStyle(
            dot = Color(0xFFE57373),
            bg = DarkroomColors.SurfaceElevated,
            border = Color(0xFFE57373).copy(alpha = 0.5f),
            text = "Tekrar Bağlan",
            loading = false
        )
        ConnectionState.Disconnected -> ChipStyle(
            dot = DarkroomColors.TextMuted,
            bg = DarkroomColors.SurfaceElevated,
            border = DarkroomColors.Border,
            text = "Kameraya Bağlan",
            loading = false
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.8.dp,
                    color = dotColor
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = DarkroomColors.TextPrimary,
                maxLines = 1
            )
        }
    }
}

private data class ChipStyle(
    val dot: Color,
    val bg: Color,
    val border: Color,
    val text: String,
    val loading: Boolean
)

/**
 * Global quick-connect bottom sheet accessible from any tab via the top ConnectionStatusChip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickConnectBottomSheet(
    selectedTransport: TransportType,
    connectionState: ConnectionState,
    discoveredCameras: List<DiscoveredCamera>,
    rememberedCamera: RememberedCamera?,
    autoConnectEnabled: Boolean,
    isBusy: Boolean,
    hasBlePermissions: Boolean,
    onSelectTransport: (TransportType) -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onConnectRemembered: () -> Unit,
    onForgetRemembered: () -> Unit,
    onRequestBlePermissions: () -> Unit,
    onScan: () -> Unit,
    onConnect: (DiscoveredCamera) -> Unit,
    onConnectDemo: () -> Unit,
    onDisconnect: () -> Unit,
    onRefreshSlots: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DarkroomColors.Surface,
        contentColor = DarkroomColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Hızlı Kamera Bağlantısı",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Bluetooth LE, USB-C OTG veya Wi-Fi PTP/IP",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary
                    )
                }
                TextButton(onClick = onOpenGuide) {
                    Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Rehber")
                }
            }

            // Connected Banner
            if (connectionState is ConnectionState.Connected) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkroomColors.FujiGreenContainer,
                    border = BorderStroke(1.dp, DarkroomColors.FujiGreen.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = DarkroomColors.FujiGreen)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = connectionState.info.modelName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${connectionState.info.transport.labelTr} • FW ${connectionState.info.firmwareVersion}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DarkroomColors.TextSecondary
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onRefreshSlots()
                                    onDismiss()
                                },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Slotları Yenile")
                            }
                            OutlinedButton(
                                onClick = onDisconnect,
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Kes")
                            }
                        }
                    }
                }
            }

            // Remembered Camera & Auto-Connect Toggle
            if (rememberedCamera != null && connectionState !is ConnectionState.Connected) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkroomColors.SurfaceElevated,
                    border = BorderStroke(1.dp, DarkroomColors.Border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hatırlanan Kamera",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DarkroomColors.FujiGreen
                                )
                                Text(
                                    text = rememberedCamera.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${rememberedCamera.transport.shortLabel} • ${rememberedCamera.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DarkroomColors.TextSecondary
                                )
                            }
                            IconButton(onClick = onForgetRemembered) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Unut",
                                    tint = DarkroomColors.TextMuted
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Açılışta otomatik bağlan",
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkroomColors.TextSecondary
                            )
                            Switch(
                                checked = autoConnectEnabled,
                                onCheckedChange = onToggleAutoConnect,
                                colors = SwitchDefaults.colors(checkedTrackColor = DarkroomColors.FujiGreen)
                            )
                        }
                        Button(
                            onClick = onConnectRemembered,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                        ) {
                            Text("Tek Dokunuşla Bağlan")
                        }
                    }
                }
            }

            // Transport selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    TransportType.BLUETOOTH_LE to "BLE",
                    TransportType.USB_OTG_PTP to "USB-C",
                    TransportType.WIFI_PTP_IP to "Wi-Fi"
                ).forEach { (tr, label) ->
                    FilterChip(
                        selected = selectedTransport == tr,
                        onClick = { onSelectTransport(tr) },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DarkroomColors.FujiGreenContainer,
                            selectedLabelColor = DarkroomColors.FujiGreen
                        )
                    )
                }
            }

            if (selectedTransport == TransportType.BLUETOOTH_LE && !hasBlePermissions) {
                Button(
                    onClick = onRequestBlePermissions,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Bluetooth İzinlerini Ver")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onScan,
                        enabled = !isBusy,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kamera Tara")
                    }
                    OutlinedButton(
                        onClick = {
                            onConnectDemo()
                            onDismiss()
                        },
                        enabled = !isBusy
                    ) {
                        Text("Demo X-T5")
                    }
                }
            }

            if (discoveredCameras.isNotEmpty()) {
                Text(
                    text = "Bulunan Cihazlar (${discoveredCameras.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = DarkroomColors.TextSecondary
                )
                discoveredCameras.take(5).forEach { cam ->
                    Surface(
                        onClick = { onConnect(cam) },
                        shape = RoundedCornerShape(12.dp),
                        color = DarkroomColors.SurfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (cam.isFujifilmLikely) DarkroomColors.FujiGreen.copy(alpha = 0.5f) else DarkroomColors.Border
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cam.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = cam.subtitle.ifBlank { cam.address },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DarkroomColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "Bağlan",
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.FujiGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Step-by-step visual connection guide for Bluetooth LE and USB-C OTG on Fujifilm X-T5.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionGuideSheet(
    onDismiss: () -> Unit
) {
    var selectedGuideTab by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DarkroomColors.Surface,
        contentColor = DarkroomColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "X-T5 Bağlantı Rehberi",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Kapat")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedGuideTab == 0,
                    onClick = { selectedGuideTab = 0 },
                    label = { Text("Bluetooth LE (Önerilen)") },
                    leadingIcon = { Icon(Icons.Rounded.Bluetooth, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = selectedGuideTab == 1,
                    onClick = { selectedGuideTab = 1 },
                    label = { Text("USB-C Kablo") },
                    leadingIcon = { Icon(Icons.Rounded.Usb, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }

            if (selectedGuideTab == 0) {
                GuideStepCard(
                    number = "1",
                    title = "Kamerada Bluetooth Eşleştirmeyi Açın",
                    body = "X-T5 menüsünden Ağ/USB Ayarı → Bluetooth/Akıllı Telefon Ayarı → Eşleştirme Kaydı (Pairing Registration) yolunu açın."
                )
                GuideStepCard(
                    number = "2",
                    title = "Uygulamadan Tarayıp Bağlanın",
                    body = "Üstteki bağlantı çipinden 'Kamera Tara'ya dokunun ve FUJIFILM X-T5'i seçin. Telefon ve kamera ekranındaki 6 haneli kodu onaylayın."
                )
                GuideStepCard(
                    number = "3",
                    title = "Çekim Ekranında Bekleyin",
                    body = "Eşleşme tamamlandıktan sonra kamerada menüden çıkıp normal çekim ekranına dönün. C1–C7 slotları otomatik okunur ve tek dokunuşla yazabilirsiniz."
                )
            } else {
                GuideStepCard(
                    number = "1",
                    title = "USB Modunu Ayarlayın",
                    body = "X-T5 menüsünden Ağ/USB Ayarı → Bağlantı Modu → 'USB RAW CONV./BACKUP RESTORE' seçeneğini aktif edin."
                )
                GuideStepCard(
                    number = "2",
                    title = "USB-C Kablosunu Takın",
                    body = "Veri destekli bir USB-C kablosu ile telefonu ve X-T5'i bağlayın. Ekranda çıkan USB OTG iznine 'Tamam' deyin."
                )
                GuideStepCard(
                    number = "3",
                    title = "Anında Slot Aktarımı",
                    body = "Kablo bağlantısında uygulama otomatik USB-C sekmesine geçer ve C1–C7 özel ayarlarını doğrudan okur."
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GuideStepCard(number: String, title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = DarkroomColors.SurfaceElevated,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(DarkroomColors.FujiGreenContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = DarkroomColors.FujiGreen
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = DarkroomColors.TextPrimary
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextSecondary
                )
            }
        }
    }
}

/**
 * Paste any FujiXWeekly / Instagram / Reddit recipe text and preview parsed fields before saving.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeTextImportSheet(
    onImportText: (rawText: String, openInEditor: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var rawText by remember { mutableStateOf("") }
    val preview = remember(rawText) {
        if (rawText.isBlank()) null else RecipeTextParser.parse(rawText).getOrNull()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DarkroomColors.Surface,
        contentColor = DarkroomColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Metinden Tarif İçe Aktar",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = {
                        clipboard.getText()?.text?.let { rawText = it }
                    }
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Yapıştır")
                }
            }

            Text(
                text = "FujiXWeekly, Instagram veya notlarınızdan kopyaladığınız tarif metnini yapıştırın; X-T5 ayarları otomatik algılanır.",
                style = MaterialTheme.typography.bodySmall,
                color = DarkroomColors.TextSecondary
            )

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                placeholder = {
                    Text("Örn:\nReggie's Portra\nFilm Simulation: Classic Chrome\nDynamic Range: DR-Auto\nGrain Effect: Weak, Small\nWhite Balance: Auto, +2 Red & -4 Blue\nHighlight: -1\nShadow: -1...")
                }
            )

            if (preview != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = DarkroomColors.FujiGreenContainer,
                    border = BorderStroke(1.dp, DarkroomColors.FujiGreen.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Algılandı: ${preview.recipe.name} (${preview.matchedFields.size} ayar)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DarkroomColors.FujiGreen
                        )
                        Text(
                            text = "${preview.recipe.filmSimulation.displayName} • ${preview.recipe.formattedWhiteBalance()} • ${preview.recipe.dynamicRange.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.TextPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onImportText(rawText, true)
                        onDismiss()
                    },
                    enabled = preview != null,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Düzenleyerek Aç")
                }
                Button(
                    onClick = {
                        onImportText(rawText, false)
                        onDismiss()
                    },
                    enabled = preview != null,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                ) {
                    Text("Tariflerime Kaydet")
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * 7-Slot (C1–C7) Recipe Folders / Loadout manager sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeFoldersSheet(
    folders: List<RecipeFolder>,
    cameraSlots: Map<CameraSlot, SlotAssignment>,
    isCameraConnected: Boolean,
    isBusy: Boolean,
    onCreateFromCameraSlots: (name: String, description: String) -> Unit,
    onApplyFolder: (RecipeFolder) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DarkroomColors.Surface,
        contentColor = DarkroomColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "C1–C7 Slot Klasörleri (Setler)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Kameranızdaki 7 özel slotu tek bir tema klasörü olarak kaydedin (örn. Sokak, Gezi, Portre) ve istediğiniz zaman tek dokunuşla geri yükleyin.",
                style = MaterialTheme.typography.bodySmall,
                color = DarkroomColors.TextSecondary
            )

            // Save current camera slots as a folder
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkroomColors.SurfaceElevated,
                border = BorderStroke(1.dp, DarkroomColors.Border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Mevcut X-T5 Slotlarından Klasör Oluştur (${cameraSlots.size}/7 dolu)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Klasör adı (örn. Sokak & Gece)") }
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Kısa not (isteğe bağlı)") }
                    )
                    Button(
                        onClick = {
                            onCreateFromCameraSlots(newName, newDesc)
                            newName = ""
                            newDesc = ""
                        },
                        enabled = cameraSlots.isNotEmpty() && newName.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kameradan Klasör Kaydet")
                    }
                }
            }

            if (folders.isEmpty()) {
                Text(
                    text = "Henüz kayıtlı bir C1–C7 klasörünüz yok.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextMuted
                )
            } else {
                folders.forEach { folder ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = DarkroomColors.SurfaceElevated,
                        border = BorderStroke(1.dp, DarkroomColors.Border)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (folder.description.isNotBlank()) {
                                        Text(
                                            text = folder.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = DarkroomColors.TextSecondary
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteFolder(folder.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Sil",
                                        tint = DarkroomColors.TextMuted
                                    )
                                }
                            }
                            Text(
                                text = folder.slots.entries.sortedBy { it.key.index }
                                    .joinToString(" • ") { "${it.key.code}: ${it.value.name}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkroomColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Button(
                                onClick = {
                                    onApplyFolder(folder)
                                    onDismiss()
                                },
                                enabled = isCameraConnected && !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Tüm Seti Kameraya Yükle (${folder.filledSlotCount} Slot)")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Global App Settings bottom sheet: Light / Dark / System theme toggle, auto-reconnect settings,
 * remembered camera management, and supported Fujifilm camera models overview.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsSheet(
    themeMode: AppThemeMode,
    autoConnectEnabled: Boolean,
    rememberedCamera: RememberedCamera?,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onForgetRemembered: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DarkroomColors.Surface,
        contentColor = DarkroomColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = DarkroomColors.FujiGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Ayarlar",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = DarkroomColors.TextPrimary
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Kapat",
                        tint = DarkroomColors.TextSecondary
                    )
                }
            }

            // 1. Theme section
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkroomColors.SurfaceElevated,
                border = BorderStroke(1.dp, DarkroomColors.Border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Görünüm / Tema",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = DarkroomColors.TextPrimary
                    )
                    Text(
                        text = "Uygulama arayüzünü karanlık oda, aydınlık mod veya telefon temasina göre ayarlayın.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val options = listOf(
                            Triple(AppThemeMode.DARK, "Karanlık", Icons.Rounded.DarkMode),
                            Triple(AppThemeMode.LIGHT, "Açık", Icons.Rounded.LightMode),
                            Triple(AppThemeMode.SYSTEM, "Sistem", Icons.Rounded.SettingsBrightness)
                        )
                        options.forEach { (mode, label, icon) ->
                            val selected = themeMode == mode
                            Surface(
                                onClick = { onSelectThemeMode(mode) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) DarkroomColors.FujiGreenContainer else DarkroomColors.Surface,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) DarkroomColors.FujiGreen else DarkroomColors.Border
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        tint = if (selected) DarkroomColors.FujiGreen else DarkroomColors.TextSecondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) DarkroomColors.FujiGreen else DarkroomColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Connection Preferences
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkroomColors.SurfaceElevated,
                border = BorderStroke(1.dp, DarkroomColors.Border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Bağlantı Tercihleri",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = DarkroomColors.TextPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Otomatik Bluetooth Bağlantısı",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkroomColors.TextPrimary
                            )
                            Text(
                                text = "Uygulama açıldığında hatırlanan kameraya otomatik bağlan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkroomColors.TextSecondary
                            )
                        }
                        Switch(
                            checked = autoConnectEnabled,
                            onCheckedChange = onToggleAutoConnect,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = DarkroomColors.FujiGreen
                            )
                        )
                    }

                    if (rememberedCamera != null) {
                        HorizontalDivider(color = DarkroomColors.Border)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hatırlanan Kamera",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DarkroomColors.TextSecondary
                                )
                                Text(
                                    text = "${rememberedCamera.name} (${rememberedCamera.transport.shortLabel})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DarkroomColors.TextPrimary
                                )
                            }
                            TextButton(onClick = onForgetRemembered) {
                                Text("Unut", color = DarkroomColors.ShutterRed)
                            }
                        }
                    }
                }
            }

            // 3. Supported Fujifilm Cameras
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = DarkroomColors.SurfaceElevated,
                border = BorderStroke(1.dp, DarkroomColors.Border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = null,
                            tint = DarkroomColors.FujiGreen,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Desteklenen Fujifilm Modelleri",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DarkroomColors.TextPrimary
                        )
                    }
                    Text(
                        text = "Bluetooth (BLE) Yedekleme & Tarif Yazma:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkroomColors.FujiGreen
                    )
                    Text(
                        text = "X-T5, X100VI, X100V, X-H2, X-H2S, X-T50, X-S20, X-S10, X-E5, X-E4, X-M5, X-T4, X-T3, X-T30, X-T30 II, X-T30 III, X-Pro3, GFX100RF, GFX100 II, GFX100S II, GFX 100",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary
                    )
                    Text(
                        text = "USB-C Kablo / Wi-Fi PTP:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkroomColors.FilmAmber
                    )
                    Text(
                        text = "Yukarıdaki tüm modellere ek olarak X-E3, X-H1, X-T100, X-T200, X-A7 ve diğer PTP uyumlu Fujifilm gövdeleri.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenGuide()
                },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, DarkroomColors.BorderBright)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = DarkroomColors.TextPrimary
                )
                Spacer(Modifier.width(8.dp))
                Text("Adım Adım Bağlantı Rehberini Aç", color = DarkroomColors.TextPrimary)
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
