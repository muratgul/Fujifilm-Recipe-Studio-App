package com.xt5recipe.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xt5recipe.app.domain.model.DRangePriority
import com.xt5recipe.app.domain.model.DynamicRange
import com.xt5recipe.app.domain.model.EffectStrength
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.GrainRoughness
import com.xt5recipe.app.domain.model.GrainSize
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeCategory
import com.xt5recipe.app.domain.model.WhiteBalanceMode
import com.xt5recipe.app.ui.components.AnalogSteppedDial
import com.xt5recipe.app.ui.components.DarkroomCard
import com.xt5recipe.app.ui.components.DarkroomSectionHeader
import com.xt5recipe.app.ui.components.FilmSimulationBadge
import com.xt5recipe.app.ui.components.FilmSwatchBar
import com.xt5recipe.app.ui.components.ToneCurveVisualizer
import com.xt5recipe.app.ui.components.WhiteBalanceShiftPad
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.MonoReadoutSmallStyle
import kotlin.math.roundToInt

private const val KELVIN_MIN = 2500
private const val KELVIN_MAX = 10000
private const val KELVIN_STEP = 100
private const val KELVIN_STEPS = (KELVIN_MAX - KELVIN_MIN) / KELVIN_STEP + 1 // 76

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    initialRecipe: Recipe?,
    isCameraConnected: Boolean,
    onSaveRecipe: (Recipe) -> Unit,
    onSaveAndSendToCamera: (Recipe) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val resetKey = initialRecipe?.let { "${it.id}_${it.updatedAt}" } ?: "new_recipe"

    var name by remember(resetKey) { mutableStateOf(initialRecipe?.name ?: "") }
    var author by remember(resetKey) { mutableStateOf(initialRecipe?.author ?: "Kullanıcı") }
    var category by remember(resetKey) {
        val initCat = initialRecipe?.category
        mutableStateOf(
            if (initCat == null || initCat == RecipeCategory.ALL) RecipeCategory.DAILY else initCat
        )
    }
    var description by remember(resetKey) { mutableStateOf(initialRecipe?.description ?: "") }
    var isoNote by remember(resetKey) { mutableStateOf(initialRecipe?.isoNote ?: "Auto (Max 6400)") }
    var exposureCompNote by remember(resetKey) { mutableStateOf(initialRecipe?.exposureCompNote ?: "0 ile +2/3") }

    var filmSimulation by remember(resetKey) {
        mutableStateOf(initialRecipe?.filmSimulation ?: FilmSimulation.CLASSIC_CHROME)
    }
    var monochromaticColorWC by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.monochromaticColorWC ?: 0).coerceIn(-18, 18))
    }
    var monochromaticColorMG by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.monochromaticColorMG ?: 0).coerceIn(-18, 18))
    }

    var whiteBalanceMode by remember(resetKey) {
        mutableStateOf(initialRecipe?.whiteBalanceMode ?: WhiteBalanceMode.AUTO)
    }
    var whiteBalanceKelvin by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.whiteBalanceKelvin ?: 5500).coerceIn(KELVIN_MIN, KELVIN_MAX))
    }
    var wbShiftRed by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.wbShiftRed ?: 0).coerceIn(-9, 9))
    }
    var wbShiftBlue by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.wbShiftBlue ?: 0).coerceIn(-9, 9))
    }

    var dynamicRange by remember(resetKey) {
        mutableStateOf(initialRecipe?.dynamicRange ?: DynamicRange.AUTO)
    }
    var dRangePriority by remember(resetKey) {
        mutableStateOf(initialRecipe?.dRangePriority ?: DRangePriority.OFF)
    }

    var highlightTone by remember(resetKey) {
        mutableFloatStateOf((initialRecipe?.highlightTone ?: 0.0f).coerceIn(-2.0f, 4.0f))
    }
    var shadowTone by remember(resetKey) {
        mutableFloatStateOf((initialRecipe?.shadowTone ?: 0.0f).coerceIn(-2.0f, 4.0f))
    }
    var color by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.color ?: 0).coerceIn(-4, 4))
    }
    var sharpness by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.sharpness ?: 0).coerceIn(-4, 4))
    }
    var highIsoNr by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.highIsoNr ?: 0).coerceIn(-4, 4))
    }
    var clarity by remember(resetKey) {
        mutableIntStateOf((initialRecipe?.clarity ?: 0).coerceIn(-5, 5))
    }

    var grainRoughness by remember(resetKey) {
        mutableStateOf(initialRecipe?.grainRoughness ?: GrainRoughness.OFF)
    }
    var grainSize by remember(resetKey) {
        mutableStateOf(initialRecipe?.grainSize ?: GrainSize.SMALL)
    }
    var colorChromeEffect by remember(resetKey) {
        mutableStateOf(initialRecipe?.colorChromeEffect ?: EffectStrength.OFF)
    }
    var colorChromeFxBlue by remember(resetKey) {
        mutableStateOf(initialRecipe?.colorChromeFxBlue ?: EffectStrength.OFF)
    }
    var smoothSkinEffect by remember(resetKey) {
        mutableStateOf(initialRecipe?.smoothSkinEffect ?: EffectStrength.OFF)
    }

    fun buildRecipe(): Recipe {
        val now = System.currentTimeMillis()
        val trimmedName = name.trim().ifEmpty { "${filmSimulation.shortCode} Tarifi" }
        return if (initialRecipe != null) {
            initialRecipe.copy(
                name = trimmedName,
                author = author.trim().ifEmpty { "Kullanıcı" },
                description = description.trim(),
                category = category,
                isBuiltIn = false,
                updatedAt = now,
                filmSimulation = filmSimulation,
                monochromaticColorWC = monochromaticColorWC,
                monochromaticColorMG = monochromaticColorMG,
                grainRoughness = grainRoughness,
                grainSize = grainSize,
                colorChromeEffect = colorChromeEffect,
                colorChromeFxBlue = colorChromeFxBlue,
                smoothSkinEffect = smoothSkinEffect,
                whiteBalanceMode = whiteBalanceMode,
                whiteBalanceKelvin = whiteBalanceKelvin,
                wbShiftRed = wbShiftRed,
                wbShiftBlue = wbShiftBlue,
                dynamicRange = dynamicRange,
                dRangePriority = dRangePriority,
                highlightTone = highlightTone,
                shadowTone = shadowTone,
                color = color,
                sharpness = sharpness,
                highIsoNr = highIsoNr,
                clarity = clarity,
                isoNote = isoNote.trim().ifEmpty { "Auto (Max 6400)" },
                exposureCompNote = exposureCompNote.trim().ifEmpty { "0" }
            )
        } else {
            Recipe(
                name = trimmedName,
                author = author.trim().ifEmpty { "Kullanıcı" },
                description = description.trim(),
                category = category,
                createdAt = now,
                updatedAt = now,
                filmSimulation = filmSimulation,
                monochromaticColorWC = monochromaticColorWC,
                monochromaticColorMG = monochromaticColorMG,
                grainRoughness = grainRoughness,
                grainSize = grainSize,
                colorChromeEffect = colorChromeEffect,
                colorChromeFxBlue = colorChromeFxBlue,
                smoothSkinEffect = smoothSkinEffect,
                whiteBalanceMode = whiteBalanceMode,
                whiteBalanceKelvin = whiteBalanceKelvin,
                wbShiftRed = wbShiftRed,
                wbShiftBlue = wbShiftBlue,
                dynamicRange = dynamicRange,
                dRangePriority = dRangePriority,
                highlightTone = highlightTone,
                shadowTone = shadowTone,
                color = color,
                sharpness = sharpness,
                highIsoNr = highIsoNr,
                clarity = clarity,
                isoNote = isoNote.trim().ifEmpty { "Auto (Max 6400)" },
                exposureCompNote = exposureCompNote.trim().ifEmpty { "0" }
            )
        }
    }

    val previewSafeSlotName = remember(name, filmSimulation) {
        Recipe(name = name, filmSimulation = filmSimulation).cameraSlotSafeName()
    }
    val isNameValid = name.isNotBlank()

    val filmListState = rememberLazyListState(
        initialFirstVisibleItemIndex = FilmSimulation.entries.indexOf(filmSimulation).coerceAtLeast(0)
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = DarkroomColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = DarkroomColors.Surface,
                border = BorderStroke(0.75.dp, DarkroomColors.Border)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Geri",
                                tint = DarkroomColors.TextPrimary
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "X-T5 TARİF STÜDYOSU",
                                style = MonoReadoutSmallStyle,
                                color = DarkroomColors.FujiGreen
                            )
                            Text(
                                text = if (initialRecipe == null) "Yeni Tarif Oluştur" else "Tarifi Düzenle",
                                style = MaterialTheme.typography.titleLarge,
                                color = DarkroomColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    FilmSimulationBadge(
                        simulation = filmSimulation,
                        compact = true,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
        },
        bottomBar = {
            // Sticky darkroom action bar
            Surface(
                color = DarkroomColors.Surface,
                border = BorderStroke(1.dp, DarkroomColors.Border)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isNameValid) {
                        Text(
                            text = "Kaydetmek için bir tarif adı girin.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DarkroomColors.ShutterRed
                        )
                    } else if (!isCameraConnected) {
                        Text(
                            text = "Kamera bağlı değil — önce \"Kaydet\" ile saklayabilir veya bağlandıktan sonra C1–C7'ye yazabilirsiniz.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DarkroomColors.TextMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSaveRecipe(buildRecipe()) },
                            enabled = isNameValid,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isNameValid) DarkroomColors.BorderBright else DarkroomColors.Border
                            ),
                            contentPadding = PaddingValues(vertical = 13.dp, horizontal = 12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                tint = if (isNameValid) DarkroomColors.TextPrimary else DarkroomColors.TextMuted,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Kaydet",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isNameValid) DarkroomColors.TextPrimary else DarkroomColors.TextMuted
                            )
                        }

                        Button(
                            onClick = { onSaveAndSendToCamera(buildRecipe()) },
                            enabled = isNameValid,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isCameraConnected) DarkroomColors.FujiGreen else DarkroomColors.SurfaceElevated,
                                contentColor = if (isCameraConnected) Color(0xFF031A10) else DarkroomColors.FilmAmber,
                                disabledContainerColor = DarkroomColors.DialWell,
                                disabledContentColor = DarkroomColors.TextMuted
                            ),
                            contentPadding = PaddingValues(vertical = 13.dp, horizontal = 12.dp),
                            modifier = Modifier.weight(1.45f)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Kaydet & C1–C7'ye Aktar",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Metadata Section
            DarkroomCard {
                DarkroomSectionHeader(
                    title = "Tarif Kimliği ve Notlar",
                    subtitle = "X-T5 özel ayar adı en fazla 16 ASCII karakter destekler"
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Tarif Adı") },
                    placeholder = { Text("Örn: İstanbul Classic Chrome") },
                    colors = darkroomTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // Live X-T5 16-char ASCII slot name preview
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = DarkroomColors.DialWell,
                    border = BorderStroke(1.dp, DarkroomColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "X-T5 Slot Adı: $previewSafeSlotName",
                            style = MonoReadoutSmallStyle,
                            color = DarkroomColors.FujiGreen,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text(
                            text = "(${previewSafeSlotName.length}/16 karakter)",
                            style = MonoReadoutSmallStyle,
                            color = DarkroomColors.TextMuted
                        )
                    }
                }

                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    singleLine = true,
                    label = { Text("Yazar") },
                    colors = darkroomTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Kategori",
                        style = MaterialTheme.typography.labelLarge,
                        color = DarkroomColors.TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecipeCategory.entries
                            .filter { it != RecipeCategory.ALL }
                            .forEach { cat ->
                                val selected = category == cat
                                FilterChip(
                                    selected = selected,
                                    onClick = { category = cat },
                                    label = { Text(cat.labelTr) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DarkroomColors.FujiGreenContainer,
                                        selectedLabelColor = DarkroomColors.FujiGreen,
                                        containerColor = DarkroomColors.DialWell,
                                        labelColor = DarkroomColors.TextSecondary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = DarkroomColors.Border,
                                        selectedBorderColor = DarkroomColors.FujiGreen
                                    )
                                )
                            }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    minLines = 2,
                    maxLines = 4,
                    label = { Text("Açıklama & Işık Karakteri") },
                    placeholder = { Text("Gün batımı, sokak kontrastı veya cilt tonu notları...") },
                    colors = darkroomTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = isoNote,
                        onValueChange = { isoNote = it },
                        singleLine = true,
                        label = { Text("ISO Notu") },
                        colors = darkroomTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = exposureCompNote,
                        onValueChange = { exposureCompNote = it },
                        singleLine = true,
                        label = { Text("Pozlama Telafisi") },
                        colors = darkroomTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. Film Simulation Picker (All 20 X-T5 Film Simulations)
            DarkroomCard {
                DarkroomSectionHeader(
                    title = "Film Simülasyonu (20 Profil)",
                    subtitle = "X-Trans V sensör ve X-Processor 5 renk bilimi"
                )

                LazyRow(
                    state = filmListState,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(FilmSimulation.entries, key = { it.name }) { sim ->
                        val isSelected = sim == filmSimulation
                        val accent = Color(sim.accentHex)
                        Surface(
                            modifier = Modifier
                                .width(154.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .clickable { filmSimulation = sim },
                            shape = RoundedCornerShape(13.dp),
                            color = if (isSelected) DarkroomColors.SurfaceElevated else DarkroomColors.DialWell,
                            border = BorderStroke(
                                width = if (isSelected) 1.75.dp else 1.dp,
                                color = if (isSelected) accent else DarkroomColors.Border
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                FilmSwatchBar(
                                    swatchHexes = sim.swatchHexes,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(5.dp),
                                        color = accent.copy(alpha = 0.2f),
                                        border = BorderStroke(1.dp, accent)
                                    ) {
                                        Text(
                                            text = sim.shortCode,
                                            style = MonoReadoutSmallStyle,
                                            fontWeight = FontWeight.Bold,
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                    if (sim.isMonochrome) {
                                        Text(
                                            text = "B&W",
                                            style = MonoReadoutSmallStyle,
                                            color = DarkroomColors.TextMuted
                                        )
                                    }
                                }
                                Text(
                                    text = sim.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DarkroomColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Selected film simulation Turkish character card
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = DarkroomColors.DialWell,
                    border = BorderStroke(1.dp, Color(filmSimulation.accentHex).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = filmSimulation.descriptionTr,
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary,
                        modifier = Modifier.padding(11.dp)
                    )
                }
            }

            // 3. Conditional Monochromatic Color Section (WC & MG)
            AnimatedVisibility(visible = filmSimulation.isMonochrome) {
                DarkroomCard(borderColor = DarkroomColors.FilmAmber.copy(alpha = 0.5f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Contrast,
                            contentDescription = null,
                            tint = DarkroomColors.FilmAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        DarkroomSectionHeader(
                            title = "Monokrom Renk Tonlama (WC / MG)",
                            subtitle = "Siyah-beyaz filmlere özgü sıcak/soğuk ve macenta/yeşil kaydırma"
                        )
                    }

                    AnalogSteppedDial(
                        label = "Sıcak / Soğuk (WC)",
                        valueText = formatSigned(monochromaticColorWC),
                        valueIndex = monochromaticColorWC + 18,
                        stepCount = 37,
                        zeroIndex = 18,
                        accentColor = DarkroomColors.FilmAmber,
                        onDecrement = {
                            monochromaticColorWC = (monochromaticColorWC - 1).coerceIn(-18, 18)
                        },
                        onIncrement = {
                            monochromaticColorWC = (monochromaticColorWC + 1).coerceIn(-18, 18)
                        },
                        onSelectIndex = { idx ->
                            monochromaticColorWC = (idx - 18).coerceIn(-18, 18)
                        }
                    )

                    AnalogSteppedDial(
                        label = "Macenta / Yeşil (MG)",
                        valueText = formatSigned(monochromaticColorMG),
                        valueIndex = monochromaticColorMG + 18,
                        stepCount = 37,
                        zeroIndex = 18,
                        accentColor = DarkroomColors.FujiGreen,
                        onDecrement = {
                            monochromaticColorMG = (monochromaticColorMG - 1).coerceIn(-18, 18)
                        },
                        onIncrement = {
                            monochromaticColorMG = (monochromaticColorMG + 1).coerceIn(-18, 18)
                        },
                        onSelectIndex = { idx ->
                            monochromaticColorMG = (idx - 18).coerceIn(-18, 18)
                        }
                    )
                }
            }

            // 4. White Balance Mode + Kelvin Dial + 2D Shift Pad
            DarkroomCard {
                DarkroomSectionHeader(
                    title = "Beyaz Dengesi (White Balance)",
                    subtitle = "Mod seçimi, Kelvin sıcaklığı ve 2 eksenli WB Shift"
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    WhiteBalanceMode.entries.forEach { mode ->
                        val selected = whiteBalanceMode == mode
                        Surface(
                            onClick = { whiteBalanceMode = mode },
                            shape = RoundedCornerShape(9.dp),
                            color = if (selected) DarkroomColors.FilmAmberContainer else DarkroomColors.DialWell,
                            border = BorderStroke(
                                1.dp,
                                if (selected) DarkroomColors.FilmAmber else DarkroomColors.Border
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = mode.shortLabel,
                                    style = MonoReadoutSmallStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) DarkroomColors.FilmAmber else DarkroomColors.TextPrimary
                                )
                                Text(
                                    text = mode.labelTr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) DarkroomColors.TextPrimary else DarkroomColors.TextMuted
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = whiteBalanceMode == WhiteBalanceMode.KELVIN) {
                    val kelvinIndex = ((whiteBalanceKelvin - KELVIN_MIN) / KELVIN_STEP)
                        .coerceIn(0, KELVIN_STEPS - 1)
                    AnalogSteppedDial(
                        label = "Renk Sıcaklığı (Kelvin)",
                        valueText = "${whiteBalanceKelvin}K",
                        valueIndex = kelvinIndex,
                        stepCount = KELVIN_STEPS,
                        zeroIndex = (5500 - KELVIN_MIN) / KELVIN_STEP, // 5500K daylight center
                        accentColor = DarkroomColors.FilmAmber,
                        onDecrement = {
                            whiteBalanceKelvin = (whiteBalanceKelvin - KELVIN_STEP)
                                .coerceIn(KELVIN_MIN, KELVIN_MAX)
                        },
                        onIncrement = {
                            whiteBalanceKelvin = (whiteBalanceKelvin + KELVIN_STEP)
                                .coerceIn(KELVIN_MIN, KELVIN_MAX)
                        },
                        onSelectIndex = { idx ->
                            whiteBalanceKelvin = (KELVIN_MIN + idx * KELVIN_STEP)
                                .coerceIn(KELVIN_MIN, KELVIN_MAX)
                        }
                    )
                }

                WhiteBalanceShiftPad(
                    redShift = wbShiftRed,
                    blueShift = wbShiftBlue,
                    onShiftChange = { r, b ->
                        wbShiftRed = r
                        wbShiftBlue = b
                    }
                )
            }

            // 5. Tone Curve + Highlight & Shadow Stepped Dials
            DarkroomCard {
                DarkroomSectionHeader(
                    title = "Tonlama ve Dinamik Aralık",
                    subtitle = "Parlak alan ve gölge tepkisini canlı S-eğrisi üzerinde görün"
                )

                ToneCurveVisualizer(
                    highlightTone = highlightTone,
                    shadowTone = shadowTone
                )

                val highlightIndex = toneToIndex(highlightTone)
                AnalogSteppedDial(
                    label = "Parlak Alan (Highlight Tone)",
                    valueText = formatToneValue(highlightTone),
                    valueIndex = highlightIndex,
                    stepCount = 13,
                    zeroIndex = 4, // 0.0
                    accentColor = DarkroomColors.FilmAmber,
                    onDecrement = {
                        highlightTone = indexToTone((highlightIndex - 1).coerceIn(0, 12))
                    },
                    onIncrement = {
                        highlightTone = indexToTone((highlightIndex + 1).coerceIn(0, 12))
                    },
                    onSelectIndex = { idx ->
                        highlightTone = indexToTone(idx)
                    }
                )

                val shadowIndex = toneToIndex(shadowTone)
                AnalogSteppedDial(
                    label = "Gölge (Shadow Tone)",
                    valueText = formatToneValue(shadowTone),
                    valueIndex = shadowIndex,
                    stepCount = 13,
                    zeroIndex = 4, // 0.0
                    accentColor = DarkroomColors.FujiGreen,
                    onDecrement = {
                        shadowTone = indexToTone((shadowIndex - 1).coerceIn(0, 12))
                    },
                    onIncrement = {
                        shadowTone = indexToTone((shadowIndex + 1).coerceIn(0, 12))
                    },
                    onSelectIndex = { idx ->
                        shadowTone = indexToTone(idx)
                    }
                )

                HorizontalDivider(color = DarkroomColors.Border)

                // Dynamic Range Segmented Selector
                SegmentedPillRow(
                    title = "Dinamik Aralık (Dynamic Range)",
                    options = DynamicRange.entries,
                    selected = dynamicRange,
                    labelFor = { it.label },
                    onSelect = { dynamicRange = it }
                )

                // D-Range Priority Segmented Selector
                SegmentedPillRow(
                    title = "D-Range Önceliği",
                    options = DRangePriority.entries,
                    selected = dRangePriority,
                    labelFor = { it.labelTr },
                    onSelect = { dRangePriority = it }
                )

                AnimatedVisibility(visible = dRangePriority != DRangePriority.OFF) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = DarkroomColors.Surface,
                        border = BorderStroke(1.dp, DarkroomColors.Border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = DarkroomColors.InfoCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Not: D-Range Önceliği etkinleştirildiğinde X-T5 gövdesi Highlight/Shadow ve DR değerlerini otomatik yönetebilir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkroomColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // 6. Color, Sharpness, High ISO NR, Clarity
            DarkroomCard {
                DarkroomSectionHeader(
                    title = "Renk, Keskinlik ve Berraklık",
                    subtitle = "Hassas kadran ayarları"
                )

                AnalogSteppedDial(
                    label = "Renk (Color)",
                    valueText = formatSigned(color),
                    valueIndex = color + 4,
                    stepCount = 9,
                    zeroIndex = 4,
                    onDecrement = { color = (color - 1).coerceIn(-4, 4) },
                    onIncrement = { color = (color + 1).coerceIn(-4, 4) },
                    onSelectIndex = { idx -> color = (idx - 4).coerceIn(-4, 4) }
                )

                AnalogSteppedDial(
                    label = "Keskinlik (Sharpness)",
                    valueText = formatSigned(sharpness),
                    valueIndex = sharpness + 4,
                    stepCount = 9,
                    zeroIndex = 4,
                    onDecrement = { sharpness = (sharpness - 1).coerceIn(-4, 4) },
                    onIncrement = { sharpness = (sharpness + 1).coerceIn(-4, 4) },
                    onSelectIndex = { idx -> sharpness = (idx - 4).coerceIn(-4, 4) }
                )

                AnalogSteppedDial(
                    label = "Yüksek ISO NR",
                    valueText = formatSigned(highIsoNr),
                    valueIndex = highIsoNr + 4,
                    stepCount = 9,
                    zeroIndex = 4,
                    onDecrement = { highIsoNr = (highIsoNr - 1).coerceIn(-4, 4) },
                    onIncrement = { highIsoNr = (highIsoNr + 1).coerceIn(-4, 4) },
                    onSelectIndex = { idx -> highIsoNr = (idx - 4).coerceIn(-4, 4) }
                )

                AnalogSteppedDial(
                    label = "Berraklık (Clarity)",
                    valueText = formatSigned(clarity),
                    valueIndex = clarity + 5,
                    stepCount = 11,
                    zeroIndex = 5,
                    accentColor = DarkroomColors.InfoCyan,
                    onDecrement = { clarity = (clarity - 1).coerceIn(-5, 5) },
                    onIncrement = { clarity = (clarity + 1).coerceIn(-5, 5) },
                    onSelectIndex = { idx -> clarity = (idx - 5).coerceIn(-5, 5) }
                )
            }

            // 7. Grain Effect & Color Chrome & Smooth Skin
            DarkroomCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Grain,
                        contentDescription = null,
                        tint = DarkroomColors.FilmAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    DarkroomSectionHeader(
                        title = "Film Dokusu ve Özel Efektler",
                        subtitle = "Gren, Color Chrome ve portre dokusu"
                    )
                }

                SegmentedPillRow(
                    title = "Gren Yoğunluğu (Grain Roughness)",
                    options = GrainRoughness.entries,
                    selected = grainRoughness,
                    labelFor = { it.labelTr },
                    onSelect = { grainRoughness = it }
                )

                AnimatedVisibility(visible = grainRoughness != GrainRoughness.OFF) {
                    SegmentedPillRow(
                        title = "Gren Boyutu (Grain Size)",
                        options = GrainSize.entries,
                        selected = grainSize,
                        labelFor = { it.labelTr },
                        onSelect = { grainSize = it }
                    )
                }

                HorizontalDivider(color = DarkroomColors.Border)

                SegmentedPillRow(
                    title = "Color Chrome Effect",
                    options = EffectStrength.entries,
                    selected = colorChromeEffect,
                    labelFor = { it.labelTr },
                    onSelect = { colorChromeEffect = it }
                )

                SegmentedPillRow(
                    title = "Color Chrome FX Blue",
                    options = EffectStrength.entries,
                    selected = colorChromeFxBlue,
                    labelFor = { it.labelTr },
                    onSelect = { colorChromeFxBlue = it }
                )

                SegmentedPillRow(
                    title = "Pürüzsüz Cilt Efekti (Smooth Skin)",
                    options = EffectStrength.entries,
                    selected = smoothSkinEffect,
                    labelFor = { it.labelTr },
                    onSelect = { smoothSkinEffect = it }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun <T> SegmentedPillRow(
    title: String,
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = DarkroomColors.TextPrimary
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(DarkroomColors.DialWell)
                .border(1.dp, DarkroomColors.Border, RoundedCornerShape(11.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { option ->
                val active = option == selected
                Surface(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) DarkroomColors.SurfaceElevated else Color.Transparent,
                    border = if (active) {
                        BorderStroke(1.dp, DarkroomColors.FujiGreen.copy(alpha = 0.75f))
                    } else {
                        null
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labelFor(option),
                            style = MonoReadoutSmallStyle,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) DarkroomColors.FujiGreen else DarkroomColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun darkroomTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DarkroomColors.FujiGreen,
    unfocusedBorderColor = DarkroomColors.Border,
    focusedLabelColor = DarkroomColors.FujiGreen,
    unfocusedLabelColor = DarkroomColors.TextMuted,
    focusedContainerColor = DarkroomColors.DialWell,
    unfocusedContainerColor = DarkroomColors.DialWell,
    focusedTextColor = DarkroomColors.TextPrimary,
    unfocusedTextColor = DarkroomColors.TextPrimary,
    cursorColor = DarkroomColors.FujiGreen
)

private fun formatSigned(value: Int): String = if (value > 0) "+$value" else "$value"

private fun formatToneValue(value: Float): String {
    val prefix = if (value > 0f) "+" else ""
    return if (value % 1.0f == 0f) "$prefix${value.toInt()}" else "$prefix$value"
}

private fun toneToIndex(tone: Float): Int =
    ((tone + 2.0f) * 2.0f).roundToInt().coerceIn(0, 12)

private fun indexToTone(index: Int): Float =
    -2.0f + (index.coerceIn(0, 12) * 0.5f)
