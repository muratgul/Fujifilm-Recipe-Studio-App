package com.xt5recipe.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeCategory
import com.xt5recipe.app.ui.components.DarkroomCard
import com.xt5recipe.app.ui.components.FilmSimulationBadge
import com.xt5recipe.app.ui.components.FilmSwatchBar
import com.xt5recipe.app.ui.components.RecipeDetailBottomSheet
import com.xt5recipe.app.ui.components.RecipeQuickSummaryRow
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.MonoReadoutSmallStyle

@Composable
fun LibraryScreen(
    libraryRecipes: List<Recipe>,
    isCameraConnected: Boolean,
    onSaveToMyRecipes: (Recipe) -> Unit,
    onSendToCamera: (Recipe) -> Unit,
    onEditCopy: (Recipe) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(RecipeCategory.ALL) }
    var selectedSim by remember { mutableStateOf<FilmSimulation?>(null) }
    var inspectedRecipe by remember { mutableStateOf<Recipe?>(null) }

    val availableSims = remember(libraryRecipes, selectedSim) {
        FilmSimulation.entries.filter { sim ->
            libraryRecipes.any { it.filmSimulation == sim } || sim == selectedSim
        }
    }

    val filteredRecipes = remember(libraryRecipes, searchQuery, selectedCategory, selectedSim) {
        val q = searchQuery.trim().lowercase()
        libraryRecipes.filter { recipe ->
            val matchesCat = selectedCategory == RecipeCategory.ALL || recipe.category == selectedCategory
            val matchesSim = selectedSim == null || recipe.filmSimulation == selectedSim
            val matchesQuery = q.isEmpty() ||
                recipe.name.lowercase().contains(q) ||
                recipe.description.lowercase().contains(q) ||
                recipe.author.lowercase().contains(q) ||
                recipe.filmSimulation.displayName.lowercase().contains(q) ||
                recipe.filmSimulation.shortCode.lowercase().contains(q) ||
                recipe.tags.any { it.lowercase().contains(q) }
            matchesCat && matchesSim && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(DarkroomColors.Background),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Hero Banner + Search + Category & Film Simulation Filters
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                DarkroomColors.Surface,
                                DarkroomColors.Background
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DarkroomColors.SurfaceCard,
                    border = BorderStroke(1.dp, DarkroomColors.FujiGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .background(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        DarkroomColors.FujiGreenContainer.copy(alpha = 0.45f),
                                        DarkroomColors.SurfaceCard
                                    )
                                )
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = DarkroomColors.FujiGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "40 MP X-TRANS V CMOS HR • REÇETE ARŞİVİ",
                                style = MonoReadoutSmallStyle,
                                color = DarkroomColors.FujiGreen
                            )
                        }
                        Text(
                            text = "X-Trans V Tarif Kütüphanesi (28+ X-T5 Reçetesi)",
                            style = MaterialTheme.typography.headlineSmall,
                            color = DarkroomColors.TextPrimary
                        )
                        Text(
                            text = "Kodak, Cinestill, Ilford ve Fujifilm renk profillerinden esinlenen ${libraryRecipes.size} seçkin tarif. Dokunarak tüm X-T5 menü değerlerini inceleyin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.TextSecondary
                        )
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Kodak, Portra, REALA, sokak, gece...",
                            color = DarkroomColors.TextMuted
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = DarkroomColors.TextMuted
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Temizle",
                                    tint = DarkroomColors.TextSecondary
                                )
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

                // RecipeCategory filter chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecipeCategory.entries.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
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

                // Film Simulation filter row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedSim == null,
                        onClick = { selectedSim = null },
                        label = { Text("Tüm Filmler") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DarkroomColors.FilmAmberContainer,
                            selectedLabelColor = DarkroomColors.FilmAmber,
                            containerColor = DarkroomColors.DialWell,
                            labelColor = DarkroomColors.TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedSim == null,
                            borderColor = DarkroomColors.Border,
                            selectedBorderColor = DarkroomColors.FilmAmber
                        )
                    )

                    availableSims.forEach { sim ->
                        val active = selectedSim == sim
                        val accent = Color(sim.accentHex)
                        FilterChip(
                            selected = active,
                            onClick = { selectedSim = if (active) null else sim },
                            label = {
                                Text(
                                    text = "[${sim.shortCode}] ${sim.displayName}",
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.22f),
                                selectedLabelColor = DarkroomColors.TextPrimary,
                                containerColor = DarkroomColors.DialWell,
                                labelColor = DarkroomColors.TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = active,
                                borderColor = DarkroomColors.Border,
                                selectedBorderColor = accent
                            )
                        )
                    }
                }

                Text(
                    text = "${filteredRecipes.size} tarif gösteriliyor",
                    style = MonoReadoutSmallStyle,
                    color = DarkroomColors.TextMuted
                )
            }
        }

        if (filteredRecipes.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    DarkroomCard {
                        Text(
                            text = "Eşleşen kütüphane tarifi bulunamadı",
                            style = MaterialTheme.typography.titleMedium,
                            color = DarkroomColors.TextPrimary
                        )
                        Text(
                            text = "Kategori veya film simülasyonu filtresini \"Tümü\" olarak değiştirip tekrar deneyin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filteredRecipes, key = { it.id }) { recipe ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    LibraryRecipeCard(
                        recipe = recipe,
                        isCameraConnected = isCameraConnected,
                        onOpenDetail = { inspectedRecipe = recipe },
                        onSaveToMyRecipes = { onSaveToMyRecipes(recipe) },
                        onSendToCamera = { onSendToCamera(recipe) }
                    )
                }
            }
        }
    }

    // Rich Recipe Detail Bottom Sheet
    val detailTarget = inspectedRecipe
    if (detailTarget != null) {
        RecipeDetailBottomSheet(
            recipe = detailTarget,
            isCameraConnected = isCameraConnected,
            showSaveToLibraryAction = true,
            onSaveToMyRecipes = {
                onSaveToMyRecipes(detailTarget)
                inspectedRecipe = null
            },
            onEditCopy = {
                inspectedRecipe = null
                onEditCopy(detailTarget)
            },
            onSendToCamera = {
                inspectedRecipe = null
                onSendToCamera(detailTarget)
            },
            onDismiss = { inspectedRecipe = null }
        )
    }
}

@Composable
private fun LibraryRecipeCard(
    recipe: Recipe,
    isCameraConnected: Boolean,
    onOpenDetail: () -> Unit,
    onSaveToMyRecipes: () -> Unit,
    onSendToCamera: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenDetail),
        shape = RoundedCornerShape(16.dp),
        color = DarkroomColors.SurfaceCard,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = recipe.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = DarkroomColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${recipe.author} • ${recipe.category.labelTr}",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextMuted
                    )
                }

                FilmSimulationBadge(
                    simulation = recipe.filmSimulation,
                    compact = true
                )
            }

            if (recipe.description.isNotBlank()) {
                Text(
                    text = recipe.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Lighting & ISO shooting hint strip
            if (recipe.isoNote.isNotBlank() || recipe.exposureCompNote.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = DarkroomColors.DialWell,
                    border = BorderStroke(1.dp, DarkroomColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = DarkroomColors.FilmAmber,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "ISO: ${recipe.isoNote}  •  Pozlama: ${recipe.exposureCompNote}",
                            style = MonoReadoutSmallStyle,
                            color = DarkroomColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            RecipeQuickSummaryRow(recipe = recipe)

            HorizontalDivider(color = DarkroomColors.Border.copy(alpha = 0.7f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onSaveToMyRecipes,
                    shape = RoundedCornerShape(10.dp),
                    color = DarkroomColors.DialWell,
                    border = BorderStroke(1.dp, DarkroomColors.BorderBright),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            tint = DarkroomColors.FilmAmber,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Tariflerime Ekle",
                            style = MaterialTheme.typography.labelMedium,
                            color = DarkroomColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    onClick = onSendToCamera,
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCameraConnected) DarkroomColors.FujiGreen else DarkroomColors.SurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isCameraConnected) DarkroomColors.FujiGreen else DarkroomColors.BorderBright
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = if (isCameraConnected) Color(0xFF031A10) else DarkroomColors.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "X-T5 Slota Aktar",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isCameraConnected) Color(0xFF031A10) else DarkroomColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
