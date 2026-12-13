package com.xt5recipe.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShutterSpeed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xt5recipe.app.domain.model.CameraExposureSettings
import com.xt5recipe.app.domain.model.ConnectionState
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.RemoteControlState
import com.xt5recipe.app.domain.model.TransportType
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.MonoReadoutStyle

@Composable
fun RemoteControlScreen(
    connectionState: ConnectionState,
    remoteState: RemoteControlState,
    onOpenQuickConnect: () -> Unit,
    onConnectDemo: () -> Unit,
    onTriggerWifiHandoff: () -> Unit,
    onStartLiveView: () -> Unit,
    onStopLiveView: () -> Unit,
    onToggleGrid: () -> Unit,
    onHalfPress: (Boolean) -> Unit,
    onShutterCapture: () -> Unit,
    onToggleBulb: () -> Unit,
    onSelectSelfTimer: (Int) -> Unit,
    onApplyExposure: (CameraExposureSettings) -> Unit,
    onUpdateTimelapseConfig: (Int, Int) -> Unit,
    onStartTimelapse: () -> Unit,
    onStopTimelapse: () -> Unit
) {
    val isConnected = connectionState is ConnectionState.Connected
    val connectedTransport = (connectionState as? ConnectionState.Connected)?.camera?.transport

    // Automatically stop live view polling if user leaves the Remote tab
    DisposableEffect(Unit) {
        onDispose {
            onStopLiveView()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Live Viewfinder Card (3:2 aspect ratio)
        ViewfinderCard(
            isConnected = isConnected,
            connectedTransport = connectedTransport,
            remoteState = remoteState,
            onOpenQuickConnect = onOpenQuickConnect,
            onConnectDemo = onConnectDemo,
            onTriggerWifiHandoff = onTriggerWifiHandoff,
            onStartLiveView = onStartLiveView,
            onStopLiveView = onStopLiveView,
            onToggleGrid = onToggleGrid
        )

        // Status Hint Banner
        if (!remoteState.statusHint.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkroomColors.SurfaceElevated,
                border = BorderStroke(1.dp, DarkroomColors.Border)
            ) {
                Text(
                    text = remoteState.statusHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        // 2. Primary Shutter, Half-Press AF, Bulb & Self-Timer Card
        ShutterControlCard(
            isConnected = isConnected,
            remoteState = remoteState,
            onHalfPress = onHalfPress,
            onShutterCapture = onShutterCapture,
            onToggleBulb = onToggleBulb,
            onSelectSelfTimer = onSelectSelfTimer
        )

        // 3. Manual Exposure Controls (ISO, Aperture, Shutter Speed, EV, Live Film Sim)
        ManualExposureCard(
            isConnected = isConnected,
            supportsManual = remoteState.supportsManualExposure,
            exposure = remoteState.exposure,
            onApplyExposure = onApplyExposure
        )

        // 4. Intervalometer / Timelapse Card (works over BLE, USB-C, Wi-Fi & Demo)
        TimelapseCard(
            isConnected = isConnected,
            remoteState = remoteState,
            onUpdateConfig = onUpdateTimelapseConfig,
            onStart = onStartTimelapse,
            onStop = onStopTimelapse
        )

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun ViewfinderCard(
    isConnected: Boolean,
    connectedTransport: TransportType?,
    remoteState: RemoteControlState,
    onOpenQuickConnect: () -> Unit,
    onConnectDemo: () -> Unit,
    onTriggerWifiHandoff: () -> Unit,
    onStartLiveView: () -> Unit,
    onStopLiveView: () -> Unit,
    onToggleGrid: () -> Unit
) {
    val liveBitmap = remember(remoteState.liveViewFrameBytes) {
        remoteState.liveViewFrameBytes?.let { bytes ->
            runCatching {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0A0C0E),
        border = BorderStroke(1.dp, DarkroomColors.BorderBright)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.5f)
                    .background(Color(0xFF090B0D)),
                contentAlignment = Alignment.Center
            ) {
                if (liveBitmap != null && remoteState.isLiveViewActive) {
                    Image(
                        bitmap = liveBitmap,
                        contentDescription = "Canlı İzleme",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // 3x3 Rule of Thirds Grid Overlay
                    if (remoteState.showGridOverlay) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val gridColor = Color.White.copy(alpha = 0.28f)
                            val thirdW = size.width / 3f
                            val thirdH = size.height / 3f
                            drawLine(gridColor, Offset(thirdW, 0f), Offset(thirdW, size.height), strokeWidth = 1f)
                            drawLine(gridColor, Offset(thirdW * 2f, 0f), Offset(thirdW * 2f, size.height), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, thirdH), Offset(size.width, thirdH), strokeWidth = 1f)
                            drawLine(gridColor, Offset(0f, thirdH * 2f), Offset(size.width, thirdH * 2f), strokeWidth = 1f)
                        }
                    }

                    // Top-right Live FPS & Grid toggle
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = "LIVE %.0f FPS".format(remoteState.liveViewFps),
                                style = MonoReadoutStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFF2EE59D),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            onClick = onToggleGrid,
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.65f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridOn,
                                contentDescription = "Izgara",
                                tint = if (remoteState.showGridOverlay) Color(0xFF2EE59D) else Color.White.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(16.dp)
                            )
                        }
                    }

                    // Bottom Exposure HUD Overlay
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        color = Color.Black.copy(alpha = 0.62f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = remoteState.exposure.shutterLabel,
                                style = MonoReadoutStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = remoteState.exposure.apertureLabel,
                                style = MonoReadoutStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = remoteState.exposure.isoLabel,
                                style = MonoReadoutStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFFFFB74D)
                            )
                            Text(
                                text = remoteState.exposure.evLabel,
                                style = MonoReadoutStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = remoteState.exposure.filmSimulation.shortCode,
                                style = MonoReadoutStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFF2EE59D)
                            )
                        }
                    }
                } else {
                    // Empty / Standby Viewfinder State
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(34.dp)
                        )
                        if (!isConnected) {
                            Text(
                                text = "Kamera Bağlı Değil",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "BLE ile uzaktan deklanşör/timelapse, USB-C veya Wi-Fi ile canlı izleme & manuel kontrol yapabilirsiniz.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f),
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenQuickConnect,
                                    colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                                ) {
                                    Text("Bağlan")
                                }
                                OutlinedButton(
                                    onClick = onConnectDemo,
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                                ) {
                                    Text("Demo Canlı İzleme", color = Color.White)
                                }
                            }
                        } else if (!remoteState.supportsLiveView) {
                            Text(
                                text = "Bluetooth (BLE) Kumanda Aktif",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2EE59D)
                            )
                            Text(
                                text = "Deklanşör, AF, Bulb ve Timelapse şu an hazır. Canlı izleme (Live View) için kamerayı Wi-Fi veya USB-C Tether moduna geçirin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                                textAlign = TextAlign.Center
                            )
                            if (connectedTransport == TransportType.BLUETOOTH_LE) {
                                OutlinedButton(
                                    onClick = onTriggerWifiHandoff,
                                    border = BorderStroke(1.dp, Color(0xFF2EE59D).copy(alpha = 0.6f))
                                ) {
                                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = Color(0xFF2EE59D), modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Kamerada Wi-Fi'ı Uyandır", color = Color.White)
                                }
                            }
                        } else {
                            Text(
                                text = "Canlı İzleme Hazır",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Button(
                                onClick = onStartLiveView,
                                colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Canlı İzlemeyi Başlat")
                            }
                        }
                    }
                }

                // Big Countdown Overlay when Self-Timer is active
                if (remoteState.selfTimerRemainingSec > 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${remoteState.selfTimerRemainingSec}",
                            style = MonoReadoutStyle.copy(fontSize = 68.sp, fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                }
            }

            // Viewfinder Footer Control Bar
            if (isConnected && remoteState.supportsLiveView) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DarkroomColors.SurfaceElevated)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (remoteState.isLiveViewActive) "Canlı yayın aktif" else "Canlı yayın duraklatıldı",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (remoteState.isLiveViewActive) DarkroomColors.FujiGreen else DarkroomColors.TextSecondary
                    )
                    if (remoteState.isLiveViewActive) {
                        OutlinedButton(
                            onClick = onStopLiveView,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Durdur")
                        }
                    } else {
                        Button(
                            onClick = onStartLiveView,
                            colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Başlat")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShutterControlCard(
    isConnected: Boolean,
    remoteState: RemoteControlState,
    onHalfPress: (Boolean) -> Unit,
    onShutterCapture: () -> Unit,
    onToggleBulb: () -> Unit,
    onSelectSelfTimer: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkroomColors.SurfaceCard,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "DEKLANŞÖR & ÇEKİM",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkroomColors.TextSecondary
                )
                Text(
                    text = "Çekilen: ${remoteState.shotsTakenInSession} kare",
                    style = MonoReadoutStyle.copy(fontSize = 12.sp),
                    color = DarkroomColors.FujiGreen
                )
            }

            // Symmetrical 3-button shutter row: AF | BIG SHUTTER | BULB
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Half-Press AF button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        onClick = { if (isConnected) onHalfPress(!remoteState.isHalfPressed) },
                        enabled = isConnected,
                        shape = CircleShape,
                        color = if (remoteState.isHalfPressed) DarkroomColors.FujiGreenContainer else DarkroomColors.SurfaceElevated,
                        border = BorderStroke(
                            1.5.dp,
                            if (remoteState.isHalfPressed) DarkroomColors.FujiGreen else DarkroomColors.BorderBright
                        ),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = "Yarım Bas AF",
                                tint = if (remoteState.isHalfPressed) DarkroomColors.FujiGreen else DarkroomColors.TextPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (remoteState.isHalfPressed) "AF Kilitli" else "AF Netle",
                        style = MaterialTheme.typography.labelSmall,
                        color = DarkroomColors.TextSecondary
                    )
                }

                // Center Big Iconic Fujifilm Shutter Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .clip(CircleShape)
                            .background(DarkroomColors.BorderBright)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(DarkroomColors.Surface)
                            .padding(5.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    !isConnected -> DarkroomColors.TextMuted.copy(alpha = 0.4f)
                                    remoteState.selfTimerRemainingSec > 0 -> DarkroomColors.FilmAmber
                                    else -> DarkroomColors.ShutterRed
                                }
                            )
                            .clickable(enabled = isConnected && !remoteState.isCapturing) {
                                onShutterCapture()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (remoteState.isCapturing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Camera,
                                contentDescription = "Fotoğraf Çek",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = when {
                            remoteState.selfTimerRemainingSec > 0 -> "İptal (${remoteState.selfTimerRemainingSec}s)"
                            remoteState.selfTimerSeconds > 0 -> "Çek (${remoteState.selfTimerSeconds}s)"
                            else -> "Fotoğraf Çek"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = DarkroomColors.TextPrimary
                    )
                }

                // Bulb Long Exposure button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        onClick = { if (isConnected) onToggleBulb() },
                        enabled = isConnected,
                        shape = CircleShape,
                        color = if (remoteState.isBulbOpen) DarkroomColors.ShutterRedContainer else DarkroomColors.SurfaceElevated,
                        border = BorderStroke(
                            1.5.dp,
                            if (remoteState.isBulbOpen) DarkroomColors.ShutterRed else DarkroomColors.BorderBright
                        ),
                        modifier = Modifier.size(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (remoteState.isBulbOpen) {
                                Text(
                                    text = "${remoteState.bulbElapsedSec}s",
                                    style = MonoReadoutStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                    color = DarkroomColors.ShutterRed
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.ShutterSpeed,
                                    contentDescription = "Bulb Pozlama",
                                    tint = DarkroomColors.TextPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (remoteState.isBulbOpen) "Bulb Bitir" else "Bulb (B)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (remoteState.isBulbOpen) DarkroomColors.ShutterRed else DarkroomColors.TextSecondary
                    )
                }
            }

            // Self-Timer Selector Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = DarkroomColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                listOf(0 to "Anında", 2 to "2 sn", 5 to "5 sn", 10 to "10 sn").forEach { (sec, label) ->
                    val selected = remoteState.selfTimerSeconds == sec
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSelfTimer(sec) },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DarkroomColors.FujiGreenContainer,
                            selectedLabelColor = DarkroomColors.FujiGreen
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ManualExposureCard(
    isConnected: Boolean,
    supportsManual: Boolean,
    exposure: CameraExposureSettings,
    onApplyExposure: (CameraExposureSettings) -> Unit
) {
    val enabled = isConnected && supportsManual
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkroomColors.SurfaceCard,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MANUEL POZLAMA KONTROLÜ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkroomColors.TextSecondary
                )
                Text(
                    text = if (supportsManual) "Aktif" else "USB-C / Wi-Fi Gerekli",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (supportsManual) DarkroomColors.FujiGreen else DarkroomColors.FilmAmber
                )
            }

            // 2x2 symmetrical grid of exposure steppers: Shutter & Aperture, ISO & EV
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposureStepperTile(
                    label = "Enstantane",
                    value = exposure.shutterLabel,
                    enabled = enabled,
                    onDec = {
                        val idx = CameraExposureSettings.SHUTTER_US_STEPS.indexOfFirst { it >= exposure.shutterSpeedUs }.coerceAtLeast(0)
                        val next = CameraExposureSettings.SHUTTER_US_STEPS[(idx - 1).coerceAtLeast(0)]
                        onApplyExposure(exposure.copy(shutterSpeedUs = next))
                    },
                    onInc = {
                        val idx = CameraExposureSettings.SHUTTER_US_STEPS.indexOfFirst { it >= exposure.shutterSpeedUs }.coerceAtLeast(0)
                        val next = CameraExposureSettings.SHUTTER_US_STEPS[(idx + 1).coerceAtMost(CameraExposureSettings.SHUTTER_US_STEPS.lastIndex)]
                        onApplyExposure(exposure.copy(shutterSpeedUs = next))
                    },
                    modifier = Modifier.weight(1f)
                )
                ExposureStepperTile(
                    label = "Diyafram",
                    value = exposure.apertureLabel,
                    enabled = enabled,
                    onDec = {
                        val idx = CameraExposureSettings.APERTURE_STEPS.indexOfFirst { it >= exposure.apertureF100 }.coerceAtLeast(0)
                        val next = CameraExposureSettings.APERTURE_STEPS[(idx - 1).coerceAtLeast(0)]
                        onApplyExposure(exposure.copy(apertureF100 = next))
                    },
                    onInc = {
                        val idx = CameraExposureSettings.APERTURE_STEPS.indexOfFirst { it >= exposure.apertureF100 }.coerceAtLeast(0)
                        val next = CameraExposureSettings.APERTURE_STEPS[(idx + 1).coerceAtMost(CameraExposureSettings.APERTURE_STEPS.lastIndex)]
                        onApplyExposure(exposure.copy(apertureF100 = next))
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposureStepperTile(
                    label = "ISO",
                    value = exposure.isoLabel,
                    enabled = enabled,
                    onDec = {
                        val idx = CameraExposureSettings.ISO_STEPS.indexOfFirst { it >= exposure.iso }.coerceAtLeast(0)
                        val next = CameraExposureSettings.ISO_STEPS[(idx - 1).coerceAtLeast(0)]
                        onApplyExposure(exposure.copy(iso = next))
                    },
                    onInc = {
                        val idx = CameraExposureSettings.ISO_STEPS.indexOfFirst { it >= exposure.iso }.coerceAtLeast(0)
                        val next = CameraExposureSettings.ISO_STEPS[(idx + 1).coerceAtMost(CameraExposureSettings.ISO_STEPS.lastIndex)]
                        onApplyExposure(exposure.copy(iso = next))
                    },
                    modifier = Modifier.weight(1f)
                )
                ExposureStepperTile(
                    label = "Pozlama (EV)",
                    value = exposure.evLabel,
                    enabled = enabled,
                    onDec = {
                        val idx = CameraExposureSettings.EV_MILLI_STEPS.indexOfFirst { it >= exposure.exposureBiasMilliEv }.coerceAtLeast(0)
                        val next = CameraExposureSettings.EV_MILLI_STEPS[(idx - 1).coerceAtLeast(0)]
                        onApplyExposure(exposure.copy(exposureBiasMilliEv = next))
                    },
                    onInc = {
                        val idx = CameraExposureSettings.EV_MILLI_STEPS.indexOfFirst { it >= exposure.exposureBiasMilliEv }.coerceAtLeast(0)
                        val next = CameraExposureSettings.EV_MILLI_STEPS[(idx + 1).coerceAtMost(CameraExposureSettings.EV_MILLI_STEPS.lastIndex)]
                        onApplyExposure(exposure.copy(exposureBiasMilliEv = next))
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Film Simulation Strip
            Text(
                text = "Canlı Film Simülasyonu",
                style = MaterialTheme.typography.labelMedium,
                color = DarkroomColors.TextSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickSims = listOf(
                    FilmSimulation.PROVIA,
                    FilmSimulation.CLASSIC_CHROME,
                    FilmSimulation.CLASSIC_NEG,
                    FilmSimulation.NOSTALGIC_NEG,
                    FilmSimulation.REALA_ACE,
                    FilmSimulation.VELVIA,
                    FilmSimulation.ASTIA,
                    FilmSimulation.ETERNA,
                    FilmSimulation.ACROS
                )
                quickSims.forEach { sim ->
                    val selected = exposure.filmSimulation == sim
                    FilterChip(
                        selected = selected,
                        enabled = enabled,
                        onClick = { onApplyExposure(exposure.copy(filmSimulation = sim)) },
                        label = { Text(sim.shortCode, style = MonoReadoutStyle.copy(fontSize = 12.sp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DarkroomColors.FujiGreenContainer,
                            selectedLabelColor = DarkroomColors.FujiGreen
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun ExposureStepperTile(
    label: String,
    value: String,
    enabled: Boolean,
    onDec: () -> Unit,
    onInc: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = DarkroomColors.SurfaceElevated,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = DarkroomColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDec,
                    enabled = enabled,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Rounded.Remove,
                        contentDescription = "Azalt",
                        tint = if (enabled) DarkroomColors.TextPrimary else DarkroomColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = value,
                    style = MonoReadoutStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                    color = if (enabled) DarkroomColors.TextPrimary else DarkroomColors.TextMuted
                )
                IconButton(
                    onClick = onInc,
                    enabled = enabled,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = "Artır",
                        tint = if (enabled) DarkroomColors.TextPrimary else DarkroomColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelapseCard(
    isConnected: Boolean,
    remoteState: RemoteControlState,
    onUpdateConfig: (Int, Int) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val tl = remoteState.timelapse
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkroomColors.SurfaceCard,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TIMELAPSE / INTERVALOMETER",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = DarkroomColors.TextSecondary
                )
                Text(
                    text = if (tl.isRunning) "${tl.completedShots}/${tl.totalShots} kare" else "BLE & USB/Wi-Fi",
                    style = MonoReadoutStyle.copy(fontSize = 12.sp),
                    color = if (tl.isRunning) DarkroomColors.FujiGreen else DarkroomColors.TextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposureStepperTile(
                    label = "Aralık (Saniye)",
                    value = "${tl.intervalSeconds} sn",
                    enabled = !tl.isRunning,
                    onDec = { onUpdateConfig(tl.intervalSeconds - 1, tl.totalShots) },
                    onInc = { onUpdateConfig(tl.intervalSeconds + 1, tl.totalShots) },
                    modifier = Modifier.weight(1f)
                )
                ExposureStepperTile(
                    label = "Kare Sayısı",
                    value = "${tl.totalShots}",
                    enabled = !tl.isRunning,
                    onDec = { onUpdateConfig(tl.intervalSeconds, (tl.totalShots - 5).coerceAtLeast(2)) },
                    onInc = { onUpdateConfig(tl.intervalSeconds, tl.totalShots + 5) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (tl.isRunning) {
                LinearProgressIndicator(
                    progress = { (tl.completedShots.toFloat() / tl.totalShots.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = DarkroomColors.FujiGreen,
                    trackColor = DarkroomColors.SurfaceElevated
                )
                if (tl.nextShotCountdownSec > 0) {
                    Text(
                        text = "Sonraki kareye: ${tl.nextShotCountdownSec} saniye",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary
                    )
                }
            }

            if (tl.isRunning) {
                Button(
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.ShutterRed)
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Timelapse'ı Durdur")
                }
            } else {
                Button(
                    onClick = onStart,
                    enabled = isConnected,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = DarkroomColors.FujiGreen)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Timelapse Başlat (${tl.totalShots} Kare × ${tl.intervalSeconds}sn)")
                }
            }
        }
    }
}
