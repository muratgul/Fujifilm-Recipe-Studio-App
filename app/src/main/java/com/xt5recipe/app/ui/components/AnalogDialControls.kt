package com.xt5recipe.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeDiffItem
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.MonoReadoutLargeStyle
import com.xt5recipe.app.ui.theme.MonoReadoutSmallStyle
import com.xt5recipe.app.ui.theme.MonoReadoutStyle
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Renders a crisp 4-stripe film-stock color strip with subtle rounded ends.
 */
@Composable
fun FilmSwatchBar(
    swatchHexes: List<Long>,
    modifier: Modifier = Modifier
) {
    val stripes = if (swatchHexes.isNotEmpty()) {
        swatchHexes
    } else {
        listOf(0xFF1E242D, 0xFF3E4A59, 0xFF7D8A99, 0xFFD0D7DE)
    }

    Row(
        modifier = modifier
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .border(0.75.dp, DarkroomColors.Border.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
    ) {
        stripes.forEach { hex ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .background(Color(hex))
            )
        }
    }
}

/**
 * Authentic Fujifilm viewfinder-style film simulation badge, e.g. [CC] Classic Chrome.
 */
@Composable
fun FilmSimulationBadge(
    simulation: FilmSimulation,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = Color(simulation.accentHex)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = DarkroomColors.DialWell,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent.copy(alpha = 0.2f))
                    .border(1.dp, accent, RoundedCornerShape(4.dp))
                    .padding(horizontal = if (compact) 4.dp else 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = simulation.shortCode,
                    style = if (compact) MonoReadoutSmallStyle else MonoReadoutStyle,
                    fontSize = if (compact) 12.sp else 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Text(
                text = simulation.displayName,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                color = DarkroomColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Circular machined-dial styled C1..C7 button with glowing Fuji green indicator ring
 * when selected and amber LED dot when occupied.
 */
@Composable
fun SlotDialBadge(
    slot: CameraSlot,
    isSelected: Boolean,
    isOccupied: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ringColor by animateColorAsState(
        targetValue = if (isSelected) DarkroomColors.FujiGreen else DarkroomColors.BorderBright,
        animationSpec = tween(durationMillis = 180),
        label = "slotRingColor"
    )
    val ringWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 1.dp,
        animationSpec = tween(durationMillis = 180),
        label = "slotRingWidth"
    )
    val innerFill by animateColorAsState(
        targetValue = if (isSelected) DarkroomColors.SurfaceElevated else DarkroomColors.DialWell,
        animationSpec = tween(durationMillis = 180),
        label = "slotInnerFill"
    )

    Column(
        modifier = modifier
            .semantics {
                contentDescription = "${slot.labelTr}, ${if (isSelected) "seçili" else "seçili değil"}, ${if (isOccupied) "dolu" else "boş"}"
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = if (isSelected) {
                            listOf(
                                DarkroomColors.FujiGreen.copy(alpha = 0.24f),
                                DarkroomColors.FujiGreenContainer.copy(alpha = 0.55f)
                            )
                        } else {
                            listOf(
                                Color(0xFF28303B),
                                Color(0xFF151920)
                            )
                        }
                    )
                )
                .border(ringWidth, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Recessed machined dial cap
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(innerFill)
                    .border(
                        width = 0.75.dp,
                        color = if (isSelected) {
                            DarkroomColors.FujiGreen.copy(alpha = 0.45f)
                        } else {
                            DarkroomColors.Border
                        },
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = slot.code,
                    style = MonoReadoutStyle,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) DarkroomColors.TextPrimary else DarkroomColors.TextSecondary
                )
            }
        }

        // LED occupancy indicator below dial
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isSelected && isOccupied -> DarkroomColors.FujiGreen
                        isOccupied -> DarkroomColors.FilmAmber
                        isSelected -> DarkroomColors.FujiGreen.copy(alpha = 0.35f)
                        else -> DarkroomColors.Border
                    }
                )
        )
    }
}

/**
 * Interactive 2D White Balance Shift grid (-9..+9 Red vs -9..+9 Blue),
 * matching the Fujifilm X-T5's LCD WB Shift screen.
 * Top = Red (+R), Bottom = Cyan (-R), Left = Blue (+B), Right = Amber/Yellow (-B).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhiteBalanceShiftPad(
    redShift: Int,
    blueShift: Int,
    onShiftChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val currentRed by rememberUpdatedState(redShift)
    val currentBlue by rememberUpdatedState(blueShift)
    val currentOnShiftChange by rememberUpdatedState(onShiftChange)
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    fun updateFromPointer(position: Offset) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return
        val xNorm = (position.x / canvasSize.width.toFloat()).coerceIn(0f, 1f)
        val yNorm = (position.y / canvasSize.height.toFloat()).coerceIn(0f, 1f)
        // Left (0f) = +9 Blue, Right (1f) = -9 Blue (Amber/Yellow)
        val newBlue = (9 - (xNorm * 18f).roundToInt()).coerceIn(-9, 9)
        // Top (0f) = +9 Red, Bottom (1f) = -9 Red (Cyan)
        val newRed = (9 - (yNorm * 18f).roundToInt()).coerceIn(-9, 9)
        if (newRed != currentRed || newBlue != currentBlue) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentOnShiftChange(newRed, newBlue)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DarkroomColors.SurfaceCard)
            .border(1.dp, DarkroomColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + live coordinate readout + reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Beyaz Dengesi Kaydırma (WB Shift)",
                    style = MaterialTheme.typography.titleSmall,
                    color = DarkroomColors.TextPrimary
                )
                Text(
                    text = "Dokunarak veya sürükleyerek eksenleri ayarlayın",
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextMuted
                )
            }

            val rText = if (redShift > 0) "+$redShift" else "$redShift"
            val bText = if (blueShift > 0) "+$blueShift" else "$blueShift"
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = DarkroomColors.DialWell,
                border = BorderStroke(1.dp, DarkroomColors.BorderBright)
            ) {
                Text(
                    text = "R:$rText  B:$bText",
                    style = MonoReadoutStyle,
                    color = if (redShift != 0 || blueShift != 0) DarkroomColors.FilmAmber else DarkroomColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // 2D Grid with directional axis tags
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "R +9 (Kırmızı / Sıcak)",
                style = MonoReadoutSmallStyle,
                color = Color(0xFFE57368)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "B\n+9",
                    style = MonoReadoutSmallStyle,
                    color = Color(0xFF6BA6FF),
                    modifier = Modifier.width(22.dp)
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(max = 220.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, DarkroomColors.BorderBright, RoundedCornerShape(12.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(Unit) {
                            detectTapGestures { offset -> updateFromPointer(offset) }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset -> updateFromPointer(offset) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    updateFromPointer(change.position)
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        // Base matte well
                        drawRect(color = DarkroomColors.DialWell)

                        // Subtle 4-quadrant tint gradients:
                        // Top = Red/Warm, Bottom = Cyan/Cool, Left = Blue, Right = Amber/Yellow
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x40E04332),
                                    Color.Transparent,
                                    Color(0x3B2BA6C8)
                                )
                            )
                        )
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0x403D7EFF),
                                    Color.Transparent,
                                    Color(0x40E59A38)
                                )
                            )
                        )

                        // Grid lines for -9..+9 (every 3 units + minor 1-unit ticks)
                        for (step in -9..9) {
                            val t = (9 - step) / 18f
                            val isMajor = step % 3 == 0
                            val isCenter = step == 0
                            val lineColor = when {
                                isCenter -> DarkroomColors.TextSecondary.copy(alpha = 0.6f)
                                isMajor -> DarkroomColors.BorderBright.copy(alpha = 0.65f)
                                else -> DarkroomColors.Border.copy(alpha = 0.35f)
                            }
                            val strokeW = when {
                                isCenter -> 1.5.dp.toPx()
                                isMajor -> 0.85.dp.toPx()
                                else -> 0.5.dp.toPx()
                            }
                            val xPos = w * t
                            val yPos = h * t
                            drawLine(
                                color = lineColor,
                                start = Offset(xPos, 0f),
                                end = Offset(xPos, h),
                                strokeWidth = strokeW
                            )
                            drawLine(
                                color = lineColor,
                                start = Offset(0f, yPos),
                                end = Offset(w, yPos),
                                strokeWidth = strokeW
                            )
                        }

                        // Reticle position
                        val rx = w * ((9 - blueShift) / 18f).coerceIn(0f, 1f)
                        val ry = h * ((9 - redShift) / 18f).coerceIn(0f, 1f)

                        // Guide crosshair lines to active coordinate
                        drawLine(
                            color = DarkroomColors.FujiGreen.copy(alpha = 0.55f),
                            start = Offset(rx, 0f),
                            end = Offset(rx, h),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        drawLine(
                            color = DarkroomColors.FujiGreen.copy(alpha = 0.55f),
                            start = Offset(0f, ry),
                            end = Offset(w, ry),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )

                        // Glowing outer reticle halo
                        drawCircle(
                            color = DarkroomColors.FujiGreen.copy(alpha = 0.25f),
                            radius = 16.dp.toPx(),
                            center = Offset(rx, ry)
                        )
                        // Outer white/green reticle ring
                        drawCircle(
                            color = DarkroomColors.FujiGreen,
                            radius = 9.dp.toPx(),
                            center = Offset(rx, ry),
                            style = Stroke(width = 2.dp.toPx())
                        )
                        // Crisp center dot
                        drawCircle(
                            color = DarkroomColors.TextPrimary,
                            radius = 3.5.dp.toPx(),
                            center = Offset(rx, ry)
                        )
                    }
                }

                Text(
                    text = "Ye\n-9",
                    style = MonoReadoutSmallStyle,
                    color = DarkroomColors.FilmAmber,
                    modifier = Modifier.width(22.dp)
                )
            }

            Text(
                text = "Cy -9 (Camgöbeği / Soğuk)",
                style = MonoReadoutSmallStyle,
                color = DarkroomColors.InfoCyan
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Symmetrical 2-column R & B steppers + full-width Reset button below
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FineNudgeChipGroup(
                    axisLabel = "R",
                    value = redShift,
                    accentColor = Color(0xFFE57368),
                    canDecrement = redShift > -9,
                    canIncrement = redShift < 9,
                    onDecrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onShiftChange((redShift - 1).coerceIn(-9, 9), blueShift)
                    },
                    onIncrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onShiftChange((redShift + 1).coerceIn(-9, 9), blueShift)
                    },
                    modifier = Modifier.weight(1f)
                )

                FineNudgeChipGroup(
                    axisLabel = "B",
                    value = blueShift,
                    accentColor = Color(0xFF6BA6FF),
                    canDecrement = blueShift > -9,
                    canIncrement = blueShift < 9,
                    onDecrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onShiftChange(redShift, (blueShift - 1).coerceIn(-9, 9))
                    },
                    onIncrement = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onShiftChange(redShift, (blueShift + 1).coerceIn(-9, 9))
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShiftChange(0, 0)
                },
                enabled = redShift != 0 || blueShift != 0,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = if (redShift != 0 || blueShift != 0) {
                    DarkroomColors.SurfaceElevated
                } else {
                    DarkroomColors.DialWell
                },
                border = BorderStroke(
                    1.dp,
                    if (redShift != 0 || blueShift != 0) DarkroomColors.BorderBright else DarkroomColors.Border
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Sıfırla",
                        tint = if (redShift != 0 || blueShift != 0) DarkroomColors.TextPrimary else DarkroomColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Sıfırla (R:0 / B:0)",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (redShift != 0 || blueShift != 0) DarkroomColors.TextPrimary else DarkroomColors.TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun FineNudgeChipGroup(
    axisLabel: String,
    value: Int,
    accentColor: Color,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val valueStr = if (value > 0) "+$value" else "$value"
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = DarkroomColors.DialWell,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            NudgeMiniButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "$axisLabel azalt",
                enabled = canDecrement,
                onClick = onDecrement
            )
            Text(
                text = "$axisLabel: $valueStr",
                style = MonoReadoutStyle,
                color = if (value == 0) DarkroomColors.TextSecondary else accentColor,
                fontWeight = FontWeight.Bold
            )
            NudgeMiniButton(
                icon = Icons.Rounded.Add,
                contentDescription = "$axisLabel artır",
                enabled = canIncrement,
                onClick = onIncrement
            )
        }
    }
}

@Composable
private fun NudgeMiniButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = if (enabled) DarkroomColors.SurfaceElevated else DarkroomColors.DialWell,
        border = BorderStroke(0.75.dp, if (enabled) DarkroomColors.BorderBright else DarkroomColors.Border),
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) DarkroomColors.TextPrimary else DarkroomColors.TextMuted,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

/**
 * Live Canvas S-Curve Graph visualizing Fujifilm Highlight (-2..+4) and Shadow (-2..+4)
 * tonal response over a darkroom histogram grid.
 */
@Composable
fun ToneCurveVisualizer(
    highlightTone: Float,
    shadowTone: Float,
    modifier: Modifier = Modifier
) {
    fun formatTone(v: Float): String {
        val prefix = if (v > 0f) "+" else ""
        return if (v % 1f == 0f) "$prefix${v.toInt()}" else "$prefix$v"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(DarkroomColors.SurfaceCard)
            .border(1.dp, DarkroomColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Ton Eğrisi (Tone Curve)",
                style = MaterialTheme.typography.titleSmall,
                color = DarkroomColors.TextPrimary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ToneBadgePill(
                    text = "H: ${formatTone(highlightTone)}",
                    color = DarkroomColors.FilmAmber
                )
                ToneBadgePill(
                    text = "S: ${formatTone(shadowTone)}",
                    color = DarkroomColors.FujiGreen
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DarkroomColors.DialWell)
                .border(1.dp, DarkroomColors.Border, RoundedCornerShape(10.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val w = size.width
                val h = size.height

                // 4x4 Darkroom histogram grid
                for (i in 1..3) {
                    val f = i / 4f
                    drawLine(
                        color = DarkroomColors.Border.copy(alpha = 0.65f),
                        start = Offset(w * f, 0f),
                        end = Offset(w * f, h),
                        strokeWidth = 0.75.dp.toPx()
                    )
                    drawLine(
                        color = DarkroomColors.Border.copy(alpha = 0.65f),
                        start = Offset(0f, h * f),
                        end = Offset(w, h * f),
                        strokeWidth = 0.75.dp.toPx()
                    )
                }

                // Linear baseline diagonal
                drawLine(
                    color = DarkroomColors.TextMuted.copy(alpha = 0.45f),
                    start = Offset(0f, h),
                    end = Offset(w, 0f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )

                // Compute smooth C1-continuous S-curve points:
                // +Shadow pulls shadow lobe DOWN (deeper blacks), -Shadow lifts it UP.
                // +Highlight pushes highlight lobe UP (harder whites), -Highlight rolls it DOWN.
                val shadowDelta = -(shadowTone / 4f) * 0.21f
                val highlightDelta = (highlightTone / 4f) * 0.21f
                val samples = 60

                val curvePath = Path()
                val fillPath = Path()

                for (i in 0..samples) {
                    val x = i / samples.toFloat()
                    val lobe = sin(2.0 * PI * x).pow(2).toFloat()
                    val yNorm = if (x < 0.5f) {
                        (x + shadowDelta * lobe).coerceIn(0.01f, 0.99f)
                    } else {
                        (x + highlightDelta * lobe).coerceIn(0.01f, 0.99f)
                    }
                    val px = x * w
                    val py = (1f - yNorm) * h

                    if (i == 0) {
                        curvePath.moveTo(px, py)
                        fillPath.moveTo(px, h)
                        fillPath.lineTo(px, py)
                    } else {
                        curvePath.lineTo(px, py)
                        fillPath.lineTo(px, py)
                    }
                    if (i == samples) {
                        fillPath.lineTo(px, h)
                        fillPath.close()
                    }
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            DarkroomColors.FujiGreen.copy(alpha = 0.22f),
                            DarkroomColors.FujiGreen.copy(alpha = 0.02f)
                        )
                    )
                )

                drawPath(
                    path = curvePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            DarkroomColors.FujiGreen,
                            DarkroomColors.TextPrimary,
                            DarkroomColors.FilmAmber
                        )
                    ),
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                // Draw shadow & highlight control anchor dots
                val shadowY = (1f - (0.25f + shadowDelta).coerceIn(0.02f, 0.98f)) * h
                val highlightY = (1f - (0.75f + highlightDelta).coerceIn(0.02f, 0.98f)) * h

                drawCircle(
                    color = DarkroomColors.FujiGreen,
                    radius = 4.dp.toPx(),
                    center = Offset(w * 0.25f, shadowY)
                )
                drawCircle(
                    color = DarkroomColors.FilmAmber,
                    radius = 4.dp.toPx(),
                    center = Offset(w * 0.75f, highlightY)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Gölge (Shadow)",
                style = MaterialTheme.typography.labelSmall,
                color = DarkroomColors.TextMuted
            )
            Text(
                text = "Orta Ton",
                style = MaterialTheme.typography.labelSmall,
                color = DarkroomColors.TextMuted
            )
            Text(
                text = "Parlak Alan (Highlight)",
                style = MaterialTheme.typography.labelSmall,
                color = DarkroomColors.TextMuted
            )
        }
    }
}

@Composable
private fun ToneBadgePill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = DarkroomColors.DialWell,
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = text,
            style = MonoReadoutSmallStyle,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

/**
 * Tactile horizontal knurled dial bar with tick marks (center zero tick highlighted in amber),
 * left/right precision detent buttons, and draggable/clickable step strip.
 */
@Composable
fun AnalogSteppedDial(
    label: String,
    valueText: String,
    valueIndex: Int,
    stepCount: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    onSelectIndex: (Int) -> Unit,
    accentColor: Color = DarkroomColors.FujiGreen,
    zeroIndex: Int? = if (stepCount % 2 == 1) stepCount / 2 else null,
    modifier: Modifier = Modifier
) {
    val safeSteps = stepCount.coerceAtLeast(2)
    val clampedIndex = valueIndex.coerceIn(0, safeSteps - 1)
    val haptic = LocalHapticFeedback.current

    val currentIndex by rememberUpdatedState(clampedIndex)
    val currentOnSelect by rememberUpdatedState(onSelectIndex)
    var trackSize by remember { mutableStateOf(IntSize.Zero) }

    fun updateFromX(xPx: Float) {
        if (trackSize.width <= 0) return
        val horizontalPad = 14f
        val usableWidth = (trackSize.width - horizontalPad * 2f).coerceAtLeast(1f)
        val norm = ((xPx - horizontalPad) / usableWidth).coerceIn(0f, 1f)
        val newIdx = (norm * (safeSteps - 1)).roundToInt().coerceIn(0, safeSteps - 1)
        if (newIdx != currentIndex) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            currentOnSelect(newIdx)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DarkroomColors.SurfaceCard)
            .border(1.dp, DarkroomColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = DarkroomColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = DarkroomColors.DialWell,
                border = BorderStroke(
                    1.dp,
                    if (zeroIndex != null && clampedIndex == zeroIndex) {
                        DarkroomColors.Border
                    } else {
                        accentColor.copy(alpha = 0.65f)
                    }
                )
            ) {
                Text(
                    text = valueText,
                    style = MonoReadoutStyle,
                    color = if (zeroIndex != null && clampedIndex == zeroIndex) {
                        DarkroomColors.TextSecondary
                    } else {
                        accentColor
                    },
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DetentKeyButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "$label azalt",
                enabled = clampedIndex > 0,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDecrement()
                }
            )

            // Knurled horizontal dial track
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DarkroomColors.DialWell)
                    .border(1.dp, DarkroomColors.BorderBright.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                    .onSizeChanged { trackSize = it }
                    .pointerInput(safeSteps) {
                        detectTapGestures { offset -> updateFromX(offset.x) }
                    }
                    .pointerInput(safeSteps) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset -> updateFromX(offset.x) },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                updateFromX(change.position.x)
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val padX = 12.dp.toPx()
                    val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                    val centerY = size.height / 2f

                    fun xForIndex(idx: Int): Float =
                        padX + (idx.toFloat() / (safeSteps - 1).toFloat()) * usableW

                    val selectedX = xForIndex(clampedIndex)
                    val anchorX = xForIndex(zeroIndex ?: 0)

                    // Highlight span between zero (or start) and selected index
                    if (selectedX != anchorX) {
                        val left = minOf(anchorX, selectedX)
                        val right = maxOf(anchorX, selectedX)
                        drawLine(
                            color = accentColor.copy(alpha = 0.32f),
                            start = Offset(left, centerY),
                            end = Offset(right, centerY),
                            strokeWidth = 6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Tick marks: downsample visual ticks if stepCount is huge (e.g. 76 Kelvin steps)
                    val tickStride = when {
                        safeSteps > 45 -> 5
                        safeSteps > 24 -> 2
                        else -> 1
                    }
                    for (i in 0 until safeSteps) {
                        val isZero = zeroIndex == i
                        val isSelected = i == clampedIndex
                        if (!isZero && !isSelected && i % tickStride != 0 && i != safeSteps - 1) {
                            continue
                        }
                        val tx = xForIndex(i)
                        val halfTickH = when {
                            isZero -> 11.dp.toPx()
                            i % (tickStride * 2) == 0 -> 8.dp.toPx()
                            else -> 5.dp.toPx()
                        }
                        val tickColor = when {
                            isZero -> DarkroomColors.FilmAmber
                            isSelected -> accentColor
                            else -> DarkroomColors.TextMuted.copy(alpha = 0.65f)
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(tx, centerY - halfTickH),
                            end = Offset(tx, centerY + halfTickH),
                            strokeWidth = if (isZero) 1.8.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Machined indicator reticle thumb
                    drawLine(
                        color = accentColor,
                        start = Offset(selectedX, 4.dp.toPx()),
                        end = Offset(selectedX, size.height - 4.dp.toPx()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.28f),
                        radius = 8.dp.toPx(),
                        center = Offset(selectedX, centerY)
                    )
                    drawCircle(
                        color = DarkroomColors.TextPrimary,
                        radius = 3.dp.toPx(),
                        center = Offset(selectedX, centerY)
                    )
                }
            }

            DetentKeyButton(
                icon = Icons.Rounded.Add,
                contentDescription = "$label artır",
                enabled = clampedIndex < safeSteps - 1,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onIncrement()
                }
            )
        }
    }
}

@Composable
private fun DetentKeyButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (enabled) DarkroomColors.SurfaceElevated else DarkroomColors.DialWell,
        border = BorderStroke(
            1.dp,
            if (enabled) DarkroomColors.BorderBright else DarkroomColors.Border
        ),
        modifier = Modifier.size(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) DarkroomColors.TextPrimary else DarkroomColors.TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Confirmation ModalBottomSheet comparing existing slot settings vs target recipe
 * before writing into a Fujifilm X-T5 C1-C7 bank.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDiffSheet(
    slot: CameraSlot,
    currentRecipe: Recipe?,
    targetRecipe: Recipe,
    diffs: List<RecipeDiffItem>,
    isWriting: Boolean,
    onConfirmWrite: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!isWriting) onDismiss() },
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = DarkroomColors.FujiGreenContainer,
                    border = BorderStroke(1.5.dp, DarkroomColors.FujiGreen),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = slot.code,
                            style = MonoReadoutLargeStyle,
                            color = DarkroomColors.FujiGreen
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "${slot.labelTr} Üzerine Yazma Onayı",
                        style = MaterialTheme.typography.titleLarge,
                        color = DarkroomColors.TextPrimary
                    )
                    Text(
                        text = "Hedef: ${targetRecipe.name}  •  X-T5 Adı: ${targetRecipe.cameraSlotSafeName()}",
                        style = MonoReadoutSmallStyle,
                        color = DarkroomColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            FilmSimulationBadge(simulation = targetRecipe.filmSimulation)

            // Diff table
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkroomColors.SurfaceCard,
                border = BorderStroke(1.dp, DarkroomColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (diffs.isEmpty()) {
                    Text(
                        text = "${slot.code} içindeki mevcut ayarlar seçili tarifle birebir aynı görünüyor. Yine de slota yazabilirsiniz.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DarkroomColors.TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Table Header
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(DarkroomColors.DialWell)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Parametre",
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.TextMuted,
                                modifier = Modifier.weight(1.1f)
                            )
                            Text(
                                text = if (currentRecipe == null) "Mevcut" else slot.code,
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.TextMuted,
                                modifier = Modifier.weight(0.95f)
                            )
                            Text(
                                text = "Yeni",
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.FujiGreen,
                                modifier = Modifier.weight(0.95f)
                            )
                        }
                        HorizontalDivider(color = DarkroomColors.Border)

                        diffs.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (index % 2 == 1) {
                                            DarkroomColors.Surface.copy(alpha = 0.45f)
                                        } else {
                                            Color.Transparent
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.labelTr,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DarkroomColors.TextSecondary,
                                    modifier = Modifier.weight(1.1f)
                                )
                                Text(
                                    text = item.currentValue,
                                    style = MonoReadoutSmallStyle,
                                    color = DarkroomColors.TextMuted,
                                    textDecoration = if (item.currentValue != "-" && item.currentValue != "(Boş)") {
                                        TextDecoration.LineThrough
                                    } else {
                                        TextDecoration.None
                                    },
                                    modifier = Modifier.weight(0.95f)
                                )
                                Text(
                                    text = item.newValue,
                                    style = MonoReadoutSmallStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkroomColors.FujiGreen,
                                    modifier = Modifier.weight(0.95f)
                                )
                            }
                            if (index < diffs.lastIndex) {
                                HorizontalDivider(color = DarkroomColors.Border.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            // Safety notice
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = DarkroomColors.FilmAmberContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, DarkroomColors.FilmAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = DarkroomColors.FilmAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Bu işlem yalnızca X-T5 üzerindeki ${slot.code} özel ayar bankasını günceller; fotoğraflarınızı veya diğer C1–C7 slotlarını değiştirmez.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextPrimary
                    )
                }
            }

            // Confirm & Cancel buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isWriting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, DarkroomColors.BorderBright),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Vazgeç",
                        style = MaterialTheme.typography.labelLarge,
                        color = DarkroomColors.TextPrimary
                    )
                }

                Button(
                    onClick = onConfirmWrite,
                    enabled = !isWriting,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DarkroomColors.FujiGreen,
                        contentColor = Color(0xFF031A10),
                        disabledContainerColor = DarkroomColors.FujiGreenContainer,
                        disabledContentColor = DarkroomColors.FujiGreen
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.weight(1.45f)
                ) {
                    if (isWriting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = DarkroomColors.FujiGreen
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Yazılıyor...",
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "X-T5 Slota Yaz",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
