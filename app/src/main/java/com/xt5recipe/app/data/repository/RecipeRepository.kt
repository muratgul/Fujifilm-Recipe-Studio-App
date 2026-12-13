package com.xt5recipe.app.data.repository

import android.content.Context
import com.xt5recipe.app.data.library.CuratedXT5Recipes
import com.xt5recipe.app.data.local.CameraBackupDao
import com.xt5recipe.app.data.local.CameraBackupEntity
import com.xt5recipe.app.data.local.RecipeDao
import com.xt5recipe.app.data.local.toDomain
import com.xt5recipe.app.data.local.toEntity
import com.xt5recipe.app.data.serialization.RecipeJsonCodec
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeFolder
import com.xt5recipe.app.domain.model.SlotAssignment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

data class CameraBackupSummary(
    val id: String,
    val label: String,
    val cameraModel: String,
    val createdAt: Long,
    val slots: Map<CameraSlot, SlotAssignment>
)

/**
 * Single source of truth for user recipes, the curated X-T5 library, and camera slot backups.
 */
class RecipeRepository(
    private val recipeDao: RecipeDao,
    private val backupDao: CameraBackupDao,
    context: Context? = null
) {

    private val folderPrefs = context?.applicationContext
        ?.getSharedPreferences("xt5_recipe_folders", Context.MODE_PRIVATE)
    private val folderJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _recipeFolders = MutableStateFlow(loadFoldersFromPrefs())
    val recipeFolders: StateFlow<List<RecipeFolder>> = _recipeFolders.asStateFlow()

    val userRecipes: Flow<List<Recipe>> = recipeDao.observeUserRecipes()
        .map { entities -> entities.map { it.toDomain() } }

    val curatedLibrary: List<Recipe> = CuratedXT5Recipes.all

    val cameraBackups: Flow<List<CameraBackupSummary>> = backupDao.observeBackups()
        .map { entities -> entities.map { it.toSummary() } }

    suspend fun seedStarterRecipesIfEmpty() {
        if (recipeDao.count() == 0) {
            recipeDao.upsertAll(CuratedXT5Recipes.starterUserRecipes.map { it.toEntity() })
        }
    }

    suspend fun saveRecipe(recipe: Recipe) {
        val now = System.currentTimeMillis()
        val normalized = recipe.copy(
            isBuiltIn = false,
            updatedAt = now
        )
        recipeDao.upsert(normalized.toEntity())
    }

    suspend fun deleteRecipe(id: String) {
        recipeDao.deleteById(id)
    }

    suspend fun toggleFavorite(id: String, current: Boolean) {
        recipeDao.setFavorite(id = id, isFavorite = !current)
    }

    suspend fun duplicateRecipe(recipe: Recipe): Recipe {
        val now = System.currentTimeMillis()
        val copy = recipe.copy(
            id = UUID.randomUUID().toString(),
            name = "${recipe.name} (Kopya)",
            isFavorite = false,
            isBuiltIn = false,
            createdAt = now,
            updatedAt = now
        )
        recipeDao.upsert(copy.toEntity())
        return copy
    }

    suspend fun copyFromLibraryToUser(libraryRecipe: Recipe): Recipe {
        val now = System.currentTimeMillis()
        val userCopy = libraryRecipe.copy(
            id = UUID.randomUUID().toString(),
            isFavorite = false,
            isBuiltIn = false,
            createdAt = now,
            updatedAt = now
        )
        recipeDao.upsert(userCopy.toEntity())
        return userCopy
    }

    suspend fun saveCameraBackup(
        label: String,
        cameraModel: String,
        slots: Map<CameraSlot, SlotAssignment>
    ) {
        val now = System.currentTimeMillis()
        val orderedSlots = slots.values.sortedBy { it.slot.index }
        val encodedSlots = RecipeJsonCodec.encodeSlotAssignments(orderedSlots).getOrThrow()
        val entity = CameraBackupEntity(
            id = UUID.randomUUID().toString(),
            label = label.trim().ifEmpty { "X-T5 Slot Yedeği" },
            cameraModel = cameraModel.trim().ifEmpty { "FUJIFILM X-T5" },
            createdAt = now,
            slotsJson = encodedSlots
        )
        backupDao.insert(entity)
    }

    suspend fun deleteBackup(id: String) {
        backupDao.deleteById(id)
    }

    fun saveFolder(folder: RecipeFolder) {
        val now = System.currentTimeMillis()
        val normalized = folder.copy(
            name = folder.name.trim().ifEmpty { "Yeni Slot Seti" },
            updatedAt = now
        )
        val current = _recipeFolders.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == normalized.id }
        if (existingIdx >= 0) {
            current[existingIdx] = normalized
        } else {
            current.add(0, normalized)
        }
        _recipeFolders.value = current
        persistFoldersToPrefs(current)
    }

    fun deleteFolder(folderId: String) {
        val updated = _recipeFolders.value.filterNot { it.id == folderId }
        _recipeFolders.value = updated
        persistFoldersToPrefs(updated)
    }

    private fun loadFoldersFromPrefs(): List<RecipeFolder> {
        val raw = folderPrefs?.getString("folders_json", null) ?: return emptyList()
        return runCatching { folderJson.decodeFromString<List<RecipeFolder>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun persistFoldersToPrefs(folders: List<RecipeFolder>) {
        val encoded = runCatching { folderJson.encodeToString(folders) }.getOrNull() ?: return
        folderPrefs?.edit()?.putString("folders_json", encoded)?.apply()
    }

    fun exportRecipeJson(recipe: Recipe): String {
        return RecipeJsonCodec.encodeRecipe(recipe).getOrThrow()
    }

    fun importRecipesFromJson(json: String): Result<List<Recipe>> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("JSON içeriği boş olamaz."))
        }

        val decodedResult: Result<List<Recipe>> = when {
            trimmed.startsWith("[") -> RecipeJsonCodec.decodeRecipeList(trimmed)
            trimmed.startsWith("{") -> {
                RecipeJsonCodec.decodeRecipe(trimmed)
                    .map { listOf(it) }
                    .recoverCatching {
                        RecipeJsonCodec.decodeBackupBundle(trimmed)
                            .getOrThrow()
                            .slots
                            .map { it.recipe }
                    }
            }
            else -> Result.failure(
                IllegalArgumentException("Geçersiz JSON formatı. Tarif nesnesi veya listesi bekleniyor.")
            )
        }

        return decodedResult.map { recipes ->
            val now = System.currentTimeMillis()
            recipes.map { recipe ->
                recipe.copy(
                    id = recipe.id.ifBlank { UUID.randomUUID().toString() },
                    isBuiltIn = false,
                    createdAt = if (recipe.createdAt > 0L) recipe.createdAt else now,
                    updatedAt = now
                )
            }
        }
    }

    private fun CameraBackupEntity.toSummary(): CameraBackupSummary {
        val slotList = RecipeJsonCodec.decodeSlotAssignments(slotsJson).getOrDefault(emptyList())
        return CameraBackupSummary(
            id = id,
            label = label,
            cameraModel = cameraModel,
            createdAt = createdAt,
            slots = slotList.associateBy { it.slot }
        )
    }
}
