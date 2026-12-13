package com.xt5recipe.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.MonoReadoutSmallStyle
import com.xt5recipe.app.ui.theme.MonoReadoutStyle

@Composable
fun DarkroomCard(
    modifier: Modifier = Modifier,
    borderColor: Color = DarkroomColors.Border,
    containerColor: Color = DarkroomColors.SurfaceCard,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun DarkroomSectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = DarkroomColors.TextPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextMuted
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun MonospaceReadoutChip(
    label: String,
    value: String,
    accentColor: Color = DarkroomColors.TextPrimary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = DarkroomColors.DialWell,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = DarkroomColors.TextSecondary
            )
            Text(
                text = value,
                style = MonoReadoutSmallStyle,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeQuickSummaryRow(
    recipe: Recipe,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MonospaceReadoutChip(
            label = "WB",
            value = recipe.formattedWhiteBalance(),
            accentColor = DarkroomColors.FilmAmber
        )
        MonospaceReadoutChip(
            label = "DR",
            value = recipe.dynamicRange.label,
            accentColor = DarkroomColors.FujiGreen
        )
        MonospaceReadoutChip(
            label = "H/S",
            value = "${recipe.formattedTone(recipe.highlightTone)} / ${recipe.formattedTone(recipe.shadowTone)}"
        )
        MonospaceReadoutChip(
            label = "Gren",
            value = recipe.formattedGrain()
        )
        MonospaceReadoutChip(
            label = "Renk/Ksk",
            value = "${recipe.formattedSignedInt(recipe.color)} / ${recipe.formattedSignedInt(recipe.sharpness)}"
        )
        if (recipe.clarity != 0) {
            MonospaceReadoutChip(
                label = "Clarity",
                value = recipe.formattedSignedInt(recipe.clarity),
                accentColor = DarkroomColors.InfoCyan
            )
        }
        if (recipe.filmSimulation.isMonochrome &&
            (recipe.monochromaticColorWC != 0 || recipe.monochromaticColorMG != 0)
        ) {
            MonospaceReadoutChip(
                label = "WC/MG",
                value = "${recipe.formattedSignedInt(recipe.monochromaticColorWC)}/${recipe.formattedSignedInt(recipe.monochromaticColorMG)}",
                accentColor = DarkroomColors.FilmAmber
            )
        }
    }
}

private data class SpecItem(
    val label: String,
    val value: String,
    val accent: Color = DarkroomColors.TextPrimary
)

/**
 * Full 2-column authentic Fujifilm X-T5 IQ menu parameter grid.
 */
@Composable
fun RecipeFullSpecGrid(
    recipe: Recipe,
    modifier: Modifier = Modifier
) {
    val specs = buildList {
        add(SpecItem("Film Simülasyonu", recipe.filmSimulation.displayName, Color(recipe.filmSimulation.accentHex)))
        if (recipe.filmSimulation.isMonochrome) {
            add(
                SpecItem(
                    "Monokrom WC / MG",
                    "WC:${recipe.formattedSignedInt(recipe.monochromaticColorWC)}  MG:${recipe.formattedSignedInt(recipe.monochromaticColorMG)}",
                    DarkroomColors.FilmAmber
                )
            )
        }
        add(SpecItem("Beyaz Dengesi", recipe.formattedWhiteBalance(), DarkroomColors.FilmAmber))
        add(SpecItem("Dinamik Aralık", recipe.dynamicRange.label, DarkroomColors.FujiGreen))
        add(SpecItem("D-Range Önceliği", recipe.dRangePriority.labelTr))
        add(SpecItem("Parlak Alan (H)", recipe.formattedTone(recipe.highlightTone)))
        add(SpecItem("Gölge (S)", recipe.formattedTone(recipe.shadowTone)))
        add(SpecItem("Renk (Color)", recipe.formattedSignedInt(recipe.color)))
        add(SpecItem("Keskinlik", recipe.formattedSignedInt(recipe.sharpness)))
        add(SpecItem("Yüksek ISO NR", recipe.formattedSignedInt(recipe.highIsoNr)))
        add(SpecItem("Berraklık (Clarity)", recipe.formattedSignedInt(recipe.clarity)))
        add(SpecItem("Gren Efekti", recipe.formattedGrain()))
        add(SpecItem("Color Chrome", recipe.colorChromeEffect.labelTr))
        add(SpecItem("Color Chrome Blue", recipe.colorChromeFxBlue.labelTr))
        add(SpecItem("Pürüzsüz Cilt", recipe.smoothSkinEffect.labelTr))
        add(SpecItem("X-T5 Slot Adı", recipe.cameraSlotSafeName(), DarkroomColors.InfoCyan))
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        specs.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { item ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = DarkroomColors.DialWell,
                        border = BorderStroke(1.dp, DarkroomColors.Border)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.value,
                                style = MonoReadoutStyle,
                                fontWeight = FontWeight.Bold,
                                color = item.accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Reusable ModalBottomSheet letting the user pick one of C1..C7 slots for a recipe.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlotPickerBottomSheet(
    recipe: Recipe,
    isCameraConnected: Boolean,
    cameraSlots: Map<CameraSlot, SlotAssignment> = emptyMap(),
    onSelectSlot: (CameraSlot) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Hedef X-T5 Slotunu Seçin",
                    style = MaterialTheme.typography.titleLarge,
                    color = DarkroomColors.TextPrimary
                )
                Text(
                    text = "${recipe.name} • ${recipe.filmSimulation.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isCameraConnected) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = DarkroomColors.FilmAmberContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, DarkroomColors.FilmAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = DarkroomColors.FilmAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Kamera bağlı değil. Kamera sekmesinden X-T5 veya Demo'ya bağlandığınızda yazma işlemi tamamlanır.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.TextPrimary
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(CameraSlot.entries) { slot ->
                    val existing = cameraSlots[slot]
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectSlot(slot) },
                        shape = RoundedCornerShape(12.dp),
                        color = DarkroomColors.SurfaceCard,
                        border = BorderStroke(1.dp, DarkroomColors.Border)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(DarkroomColors.DialWell),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = slot.code,
                                    style = MonoReadoutStyle,
                                    color = if (existing != null) DarkroomColors.FilmAmber else DarkroomColors.FujiGreen
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = existing?.recipe?.name ?: "Boş / Okunmamış Slot",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (existing != null) DarkroomColors.TextPrimary else DarkroomColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = existing?.recipe?.filmSimulation?.displayName
                                        ?: "${slot.labelTr} üzerine yazmaya hazır",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DarkroomColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = DarkroomColors.TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Rich Recipe Detail ModalBottomSheet for inspecting all X-T5 settings, shooting notes,
 * and performing Save / Edit Copy / Send to Camera actions.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecipeDetailBottomSheet(
    recipe: Recipe,
    isCameraConnected: Boolean,
    showSaveToLibraryAction: Boolean = true,
    onSaveToMyRecipes: (() -> Unit)? = null,
    onEditCopy: (() -> Unit)? = null,
    onSendToCamera: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            FilmSwatchBar(
                swatchHexes = recipe.filmSimulation.swatchHexes,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = recipe.name,
                        style = MaterialTheme.typography.headlineSmall,
                        color = DarkroomColors.TextPrimary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = DarkroomColors.DialWell,
                        border = BorderStroke(1.dp, DarkroomColors.Border)
                    ) {
                        Text(
                            text = recipe.category.labelTr,
                            style = MaterialTheme.typography.labelMedium,
                            color = DarkroomColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = "Yazar: ${recipe.author}",
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextMuted
                )
            }

            FilmSimulationBadge(simulation = recipe.filmSimulation)

            if (recipe.description.isNotBlank()) {
                Text(
                    text = recipe.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkroomColors.TextSecondary
                )
            }

            if (recipe.tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    recipe.tags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = DarkroomColors.SurfaceCard,
                            border = BorderStroke(1.dp, DarkroomColors.Border)
                        ) {
                            Text(
                                text = "#$tag",
                                style = MonoReadoutSmallStyle,
                                color = DarkroomColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = DarkroomColors.Border)

            Text(
                text = "Fujifilm X-T5 IQ Menü Parametreleri",
                style = MaterialTheme.typography.titleSmall,
                color = DarkroomColors.TextPrimary
            )

            RecipeFullSpecGrid(recipe = recipe)

            // Shooting notes
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = DarkroomColors.SurfaceCard,
                border = BorderStroke(1.dp, DarkroomColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Çekim Notları",
                        style = MaterialTheme.typography.titleSmall,
                        color = DarkroomColors.FilmAmber
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Önerilen ISO",
                                style = MaterialTheme.typography.labelSmall,
                                color = DarkroomColors.TextMuted
                            )
                            Text(
                                text = recipe.isoNote.ifBlank { "-" },
                                style = MonoReadoutSmallStyle,
                                color = DarkroomColors.TextPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pozlama Telafisi",
                                style = MaterialTheme.typography.labelSmall,
                                color = DarkroomColors.TextMuted
                            )
                            Text(
                                text = recipe.exposureCompNote.ifBlank { "-" },
                                style = MonoReadoutSmallStyle,
                                color = DarkroomColors.TextPrimary
                            )
                        }
                    }
                }
            }

            // Action buttons
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSendToCamera,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isCameraConnected) DarkroomColors.FujiGreen else DarkroomColors.SurfaceElevated,
                        contentColor = if (isCameraConnected) Color(0xFF031A10) else DarkroomColors.TextPrimary
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isCameraConnected) "X-T5 Slota Aktar" else "X-T5 Slota Aktar (Bağlantı Gerekli)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showSaveToLibraryAction && onSaveToMyRecipes != null) {
                        OutlinedButton(
                            onClick = onSaveToMyRecipes,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkroomColors.BorderBright),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                tint = DarkroomColors.FujiGreen,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Tariflerime Ekle",
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.TextPrimary
                            )
                        }
                    }

                    if (onEditCopy != null) {
                        OutlinedButton(
                            onClick = onEditCopy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, DarkroomColors.BorderBright),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                tint = DarkroomColors.FilmAmber,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Kopyalayıp Düzenle",
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkroomColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}
