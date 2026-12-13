package com.xt5recipe.app.data.serialization

import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.SlotAssignment
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Portable JSON bundle representing a full X-T5 C1–C7 camera slot backup.
 */
@Serializable
data class CameraSlotBackupBundle(
    val modelName: String,
    val createdAt: Long,
    val label: String,
    val slots: List<SlotAssignment>
)

/**
 * JSON serialization/deserialization helper for recipes and camera slot backups.
 */
object RecipeJsonCodec {

    val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeRecipe(recipe: Recipe): Result<String> = runCatching {
        json.encodeToString(recipe)
    }

    fun decodeRecipe(rawJson: String): Result<Recipe> = runCatching {
        json.decodeFromString<Recipe>(rawJson)
    }

    fun encodeRecipeList(recipes: List<Recipe>): Result<String> = runCatching {
        json.encodeToString(recipes)
    }

    fun decodeRecipeList(rawJson: String): Result<List<Recipe>> = runCatching {
        json.decodeFromString<List<Recipe>>(rawJson)
    }

    fun encodeBackupBundle(bundle: CameraSlotBackupBundle): Result<String> = runCatching {
        json.encodeToString(bundle)
    }

    fun decodeBackupBundle(rawJson: String): Result<CameraSlotBackupBundle> = runCatching {
        json.decodeFromString<CameraSlotBackupBundle>(rawJson)
    }

    fun encodeSlotAssignments(slots: List<SlotAssignment>): Result<String> = runCatching {
        json.encodeToString(slots)
    }

    fun decodeSlotAssignments(rawJson: String): Result<List<SlotAssignment>> = runCatching {
        json.decodeFromString<List<SlotAssignment>>(rawJson)
    }
}
