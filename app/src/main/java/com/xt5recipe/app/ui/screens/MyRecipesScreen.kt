package com.xt5recipe.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.SlotAssignment
import com.xt5recipe.app.ui.components.DarkroomCard
import com.xt5recipe.app.ui.components.FilmSimulationBadge
import com.xt5recipe.app.ui.components.FilmSwatchBar
import com.xt5recipe.app.ui.components.RecipeDetailBottomSheet
import com.xt5recipe.app.ui.components.RecipeQuickSummaryRow
import com.xt5recipe.app.ui.components.SlotPickerBottomSheet
import com.xt5recipe.app.ui.theme.DarkroomColors
import com.xt5recipe.app.ui.theme.MonoReadoutSmallStyle

@Composable
fun MyRecipesScreen(
    recipes: List<Recipe>,
    isCameraConnected: Boolean,
    cameraSlots: Map<CameraSlot, SlotAssignment> = emptyMap(),
    onCreateNew: () -> Unit,
    onEditRecipe: (Recipe) -> Unit,
    onDuplicateRecipe: (Recipe) -> Unit,
    onDeleteRecipe: (Recipe) -> Unit,
    onToggleFavorite: (Recipe) -> Unit,
    onSendToCamera: (Recipe) -> Unit,
    onSendToSlot: ((CameraSlot, Recipe) -> Unit)? = null,
    onExportJson: (Recipe) -> String,
    onImportJson: (String) -> Unit,
    folderCount: Int = 0,
    onOpenFolders: () -> Unit = {},
    onOpenTextImport: () -> Unit = {},
    onOpenPhotoImport: () -> Unit = {},
    onShareCard: (Recipe) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selectedSim by remember { mutableStateOf<FilmSimulation?>(null) }

    var detailRecipe by remember { mutableStateOf<Recipe?>(null) }
    var slotPickerRecipe by remember { mutableStateOf<Recipe?>(null) }
    var pendingDeleteRecipe by remember { mutableStateOf<Recipe?>(null) }

    var showJsonDialog by remember { mutableStateOf(false) }
    var jsonDialogInitialTab by remember { mutableIntStateOf(0) }
    var jsonExportContent by remember { mutableStateOf("") }
    var jsonExportTitle by remember { mutableStateOf("") }

    val availableSims = remember(recipes, selectedSim) {
        FilmSimulation.entries.filter { sim ->
            recipes.any { it.filmSimulation == sim } || sim == selectedSim
        }
    }

    val filteredRecipes = remember(recipes, searchQuery, favoritesOnly, selectedSim) {
        val q = searchQuery.trim().lowercase()
        recipes.filter { recipe ->
            val matchesFav = !favoritesOnly || recipe.isFavorite
            val matchesSim = selectedSim == null || recipe.filmSimulation == selectedSim
            val matchesQuery = q.isEmpty() ||
                recipe.name.lowercase().contains(q) ||
                recipe.author.lowercase().contains(q) ||
                recipe.description.lowercase().contains(q) ||
                recipe.filmSimulation.displayName.lowercase().contains(q) ||
                recipe.filmSimulation.shortCode.lowercase().contains(q) ||
                recipe.tags.any { it.lowercase().contains(q) }
            matchesFav && matchesSim && matchesQuery
        }
    }

    fun triggerSendFlow(recipe: Recipe) {
        if (onSendToSlot != null) {
            slotPickerRecipe = recipe
        } else {
            onSendToCamera(recipe)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = DarkroomColors.Background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreateNew,
                containerColor = DarkroomColors.FujiGreen,
                contentColor = Color(0xFF031A10),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Yeni Tarif",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Top Header Bar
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
                        Text(
                            text = "KARANLIK ODA KOLEKSİYONU",
                            style = MonoReadoutSmallStyle,
                            color = DarkroomColors.FujiGreen
                        )
                        Text(
                            text = "Tariflerim (${recipes.size})",
                            style = MaterialTheme.typography.headlineSmall,
                            color = DarkroomColors.TextPrimary
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            jsonExportTitle = ""
                            jsonExportContent = ""
                            jsonDialogInitialTab = 1
                            showJsonDialog = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, DarkroomColors.BorderBright),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = null,
                            tint = DarkroomColors.FilmAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "JSON İçe Aktar",
                            style = MaterialTheme.typography.labelMedium,
                            color = DarkroomColors.TextPrimary
                        )
                    }
                }
            }

            // Quick Utility Strip (Text Import, Photo EXIF Import, C1-C7 Folders)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .background(DarkroomColors.Surface.copy(alpha = 0.75f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickUtilityChip(
                    icon = Icons.AutoMirrored.Rounded.TextSnippet,
                    label = "Metinden İçe Aktar",
                    tint = DarkroomColors.FujiGreen,
                    onClick = onOpenTextImport
                )
                QuickUtilityChip(
                    icon = Icons.Rounded.PhotoLibrary,
                    label = "Fotoğraftan Oku (JPEG/RAF)",
                    tint = DarkroomColors.InfoCyan,
                    onClick = onOpenPhotoImport
                )
                QuickUtilityChip(
                    icon = Icons.Rounded.Folder,
                    label = if (folderCount > 0) "Slot Setleri ($folderCount)" else "Slot Setleri (C1–C7)",
                    tint = DarkroomColors.FilmAmber,
                    onClick = onOpenFolders
                )
            }

            // Search + Filter Row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkroomColors.Surface.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = "Tarif adı, film simülasyonu veya etiket ara...",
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
                                    contentDescription = "Aramayı temizle",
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text("Favoriler") },
                        leadingIcon = {
                            Icon(
                                imageVector = if (favoritesOnly) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DarkroomColors.FilmAmberContainer,
                            selectedLabelColor = DarkroomColors.FilmAmber,
                            selectedLeadingIconColor = DarkroomColors.FilmAmber,
                            containerColor = DarkroomColors.DialWell,
                            labelColor = DarkroomColors.TextSecondary,
                            iconColor = DarkroomColors.TextMuted
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = favoritesOnly,
                            borderColor = DarkroomColors.Border,
                            selectedBorderColor = DarkroomColors.FilmAmber
                        )
                    )

                    FilterChip(
                        selected = selectedSim == null,
                        onClick = { selectedSim = null },
                        label = { Text("Tümü") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DarkroomColors.FujiGreenContainer,
                            selectedLabelColor = DarkroomColors.FujiGreen,
                            containerColor = DarkroomColors.DialWell,
                            labelColor = DarkroomColors.TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selectedSim == null,
                            borderColor = DarkroomColors.Border,
                            selectedBorderColor = DarkroomColors.FujiGreen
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
                                selectedContainerColor = accent.copy(alpha = 0.2f),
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
            }

            if (filteredRecipes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    DarkroomCard {
                        Text(
                            text = if (recipes.isEmpty()) {
                                "Henüz kayıtlı tarifiniz yok"
                            } else {
                                "Filtrelere uyan tarif bulunamadı"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = DarkroomColors.TextPrimary
                        )
                        Text(
                            text = if (recipes.isEmpty()) {
                                "Sağ alttaki \"Yeni Tarif\" düğmesiyle kendi X-T5 reçetenizi oluşturabilir, Kütüphane'den ekleyebilir veya JSON içe aktarabilirsiniz."
                            } else {
                                "Arama metnini veya film simülasyonu / favori filtrelerini temizleyerek tüm tariflerinizi görebilirsiniz."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkroomColors.TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 10.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredRecipes, key = { it.id }) { recipe ->
                        ContactSheetRecipeCard(
                            recipe = recipe,
                            isCameraConnected = isCameraConnected,
                            onInspect = { detailRecipe = recipe },
                            onToggleFavorite = { onToggleFavorite(recipe) },
                            onSendToCamera = { triggerSendFlow(recipe) },
                            onEdit = { onEditRecipe(recipe) },
                            onDuplicate = { onDuplicateRecipe(recipe) },
                            onOpenJson = {
                                jsonExportTitle = recipe.name
                                jsonExportContent = onExportJson(recipe)
                                jsonDialogInitialTab = 0
                                showJsonDialog = true
                            },
                            onShareCard = { onShareCard(recipe) },
                            onDelete = { pendingDeleteRecipe = recipe }
                        )
                    }
                }
            }
        }
    }

    // Recipe Detail Modal Sheet
    val inspected = detailRecipe
    if (inspected != null) {
        RecipeDetailBottomSheet(
            recipe = inspected,
            isCameraConnected = isCameraConnected,
            showSaveToLibraryAction = false,
            onEditCopy = {
                detailRecipe = null
                onEditRecipe(inspected)
            },
            onSendToCamera = {
                detailRecipe = null
                triggerSendFlow(inspected)
            },
            onDismiss = { detailRecipe = null }
        )
    }

    // Slot Picker Modal Sheet (used when onSendToSlot is provided, or inspect slots)
    val transferTarget = slotPickerRecipe
    if (transferTarget != null) {
        SlotPickerBottomSheet(
            recipe = transferTarget,
            isCameraConnected = isCameraConnected,
            cameraSlots = cameraSlots,
            onSelectSlot = { slot ->
                slotPickerRecipe = null
                onSendToSlot?.invoke(slot, transferTarget) ?: onSendToCamera(transferTarget)
            },
            onDismiss = { slotPickerRecipe = null }
        )
    }

    // Delete Confirmation Dialog
    val deleteTarget = pendingDeleteRecipe
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteRecipe = null },
            containerColor = DarkroomColors.Surface,
            titleContentColor = DarkroomColors.TextPrimary,
            textContentColor = DarkroomColors.TextSecondary,
            title = {
                Text(
                    text = "Tarifi Sil?",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "\"${deleteTarget.name}\" kalıcı olarak silinecek. Kameradaki C1–C7 slotları etkilenmez.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteRecipe = null
                        onDeleteRecipe(deleteTarget)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DarkroomColors.ShutterRed,
                        contentColor = Color.White
                    )
                ) {
                    Text("Sil", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRecipe = null }) {
                    Text("Vazgeç", color = DarkroomColors.TextSecondary)
                }
            }
        )
    }

    // JSON Export / Import Dialog
    if (showJsonDialog) {
        JsonImportExportDialog(
            initialTab = jsonDialogInitialTab,
            exportedTitle = jsonExportTitle,
            exportedJson = jsonExportContent,
            onImportJson = { rawJson ->
                onImportJson(rawJson)
                showJsonDialog = false
            },
            onDismiss = { showJsonDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactSheetRecipeCard(
    recipe: Recipe,
    isCameraConnected: Boolean,
    onInspect: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSendToCamera: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onOpenJson: () -> Unit,
    onShareCard: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onInspect),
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
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = recipe.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = DarkroomColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = DarkroomColors.DialWell,
                            border = BorderStroke(0.75.dp, DarkroomColors.Border)
                        ) {
                            Text(
                                text = recipe.category.labelTr,
                                style = MaterialTheme.typography.labelSmall,
                                color = DarkroomColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = "Yazar: ${recipe.author}  •  Slot Adı: ${recipe.cameraSlotSafeName()}",
                        style = MonoReadoutSmallStyle,
                        color = DarkroomColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (recipe.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = if (recipe.isFavorite) "Favorilerden çıkar" else "Favorilere ekle",
                        tint = if (recipe.isFavorite) DarkroomColors.FilmAmber else DarkroomColors.TextMuted
                    )
                }
            }

            FilmSimulationBadge(simulation = recipe.filmSimulation)

            if (recipe.description.isNotBlank()) {
                Text(
                    text = recipe.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = DarkroomColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            RecipeQuickSummaryRow(recipe = recipe)

            HorizontalDivider(color = DarkroomColors.Border.copy(alpha = 0.7f))

            // Action Buttons Row
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    onClick = onSendToCamera,
                    shape = RoundedCornerShape(9.dp),
                    color = if (isCameraConnected) DarkroomColors.FujiGreen else DarkroomColors.SurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        if (isCameraConnected) DarkroomColors.FujiGreen else DarkroomColors.BorderBright
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = null,
                            tint = if (isCameraConnected) Color(0xFF031A10) else DarkroomColors.TextPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Slota Aktar",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isCameraConnected) Color(0xFF031A10) else DarkroomColors.TextPrimary
                        )
                    }
                }

                CompactCardActionButton(
                    icon = Icons.Rounded.Edit,
                    label = "Düzenle",
                    tint = DarkroomColors.TextPrimary,
                    onClick = onEdit
                )
                CompactCardActionButton(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Kopyala",
                    tint = DarkroomColors.TextPrimary,
                    onClick = onDuplicate
                )
                CompactCardActionButton(
                    icon = Icons.Rounded.Share,
                    label = "Kart",
                    tint = DarkroomColors.InfoCyan,
                    onClick = onShareCard
                )
                CompactCardActionButton(
                    icon = Icons.Rounded.DataObject,
                    label = "JSON",
                    tint = DarkroomColors.FilmAmber,
                    onClick = onOpenJson
                )
                CompactCardActionButton(
                    icon = Icons.Rounded.DeleteOutline,
                    label = "Sil",
                    tint = DarkroomColors.ShutterRed,
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun QuickUtilityChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = DarkroomColors.SurfaceElevated,
        border = BorderStroke(1.dp, DarkroomColors.BorderBright)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = DarkroomColors.TextPrimary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CompactCardActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(9.dp),
        color = DarkroomColors.DialWell,
        border = BorderStroke(1.dp, DarkroomColors.Border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}

@Composable
private fun JsonImportExportDialog(
    initialTab: Int,
    exportedTitle: String,
    exportedJson: String,
    onImportJson: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(if (exportedJson.isBlank()) 1 else initialTab) }
    var importText by remember { mutableStateOf("") }
    var copiedFeedback by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkroomColors.Surface,
        titleContentColor = DarkroomColors.TextPrimary,
        textContentColor = DarkroomColors.TextSecondary,
        title = {
            Text(
                text = "JSON İçe / Dışa Aktar",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (exportedJson.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(DarkroomColors.DialWell)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Dışa Aktar", "İçe Aktar").forEachIndexed { idx, label ->
                            val active = selectedTab == idx
                            Surface(
                                onClick = { selectedTab = idx },
                                shape = RoundedCornerShape(7.dp),
                                color = if (active) DarkroomColors.SurfaceElevated else Color.Transparent,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) DarkroomColors.FujiGreen else DarkroomColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                if (selectedTab == 0 && exportedJson.isNotBlank()) {
                    Text(
                        text = "$exportedTitle — paylaşılabilir JSON kodu:",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DarkroomColors.Background,
                        border = BorderStroke(1.dp, DarkroomColors.Border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 230.dp)
                    ) {
                        Text(
                            text = exportedJson,
                            style = MonoReadoutSmallStyle,
                            color = DarkroomColors.FujiGreen,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp)
                        )
                    }
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(exportedJson))
                            copiedFeedback = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DarkroomColors.FujiGreen,
                            contentColor = Color(0xFF031A10)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (copiedFeedback) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (copiedFeedback) "Panoya Kopyalandı" else "Panoya Kopyala",
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Text(
                        text = "Başka bir cihazdan veya yedekten aldığınız tarif JSON metnini aşağıya yapıştırın:",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkroomColors.TextSecondary
                    )
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        placeholder = { Text("{ \"name\": \"...\", ... }") },
                        minLines = 5,
                        maxLines = 9,
                        textStyle = MonoReadoutSmallStyle.copy(color = DarkroomColors.TextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = DarkroomColors.FujiGreen,
                            unfocusedBorderColor = DarkroomColors.Border,
                            focusedContainerColor = DarkroomColors.Background,
                            unfocusedContainerColor = DarkroomColors.Background
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (selectedTab == 1 || exportedJson.isBlank()) {
                Button(
                    onClick = { onImportJson(importText) },
                    enabled = importText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DarkroomColors.FujiGreen,
                        contentColor = Color(0xFF031A10)
                    )
                ) {
                    Text("İçe Aktar", fontWeight = FontWeight.Bold)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Tamam", color = DarkroomColors.FujiGreen)
                }
            }
        },
        dismissButton = {
            if (selectedTab == 1 || exportedJson.isBlank()) {
                TextButton(onClick = onDismiss) {
                    Text("İptal", color = DarkroomColors.TextSecondary)
                }
            }
        }
    )
}
