package com.xt5recipe.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.xt5recipe.app.domain.model.DRangePriority
import com.xt5recipe.app.domain.model.DynamicRange
import com.xt5recipe.app.domain.model.EffectStrength
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.GrainRoughness
import com.xt5recipe.app.domain.model.GrainSize
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeCategory
import com.xt5recipe.app.domain.model.WhiteBalanceMode

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val author: String,
    val description: String,
    val category: String,
    val tags: String,
    val isFavorite: Boolean,
    val isBuiltIn: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val filmSimulation: String,
    val monochromaticColorWC: Int,
    val monochromaticColorMG: Int,
    val grainRoughness: String,
    val grainSize: String,
    val colorChromeEffect: String,
    val colorChromeFxBlue: String,
    val smoothSkinEffect: String,
    val whiteBalanceMode: String,
    val whiteBalanceKelvin: Int,
    val wbShiftRed: Int,
    val wbShiftBlue: Int,
    val dynamicRange: String,
    val dRangePriority: String,
    val highlightTone: Float,
    val shadowTone: Float,
    val color: Int,
    val sharpness: Int,
    val highIsoNr: Int,
    val clarity: Int,
    val isoNote: String,
    val exposureCompNote: String
)

@Entity(tableName = "camera_backups")
data class CameraBackupEntity(
    @PrimaryKey
    val id: String,
    val label: String,
    val cameraModel: String,
    val createdAt: Long,
    val slotsJson: String
)

private inline fun <reified T : Enum<T>> safeEnumValueOf(raw: String, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: fallback

fun RecipeEntity.toDomain(): Recipe = Recipe(
    id = id,
    name = name,
    author = author,
    description = description,
    category = safeEnumValueOf(category, RecipeCategory.DAILY),
    tags = if (tags.isBlank()) {
        emptyList()
    } else {
        tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    },
    isFavorite = isFavorite,
    isBuiltIn = isBuiltIn,
    createdAt = createdAt,
    updatedAt = updatedAt,
    filmSimulation = safeEnumValueOf(filmSimulation, FilmSimulation.CLASSIC_CHROME),
    monochromaticColorWC = monochromaticColorWC,
    monochromaticColorMG = monochromaticColorMG,
    grainRoughness = safeEnumValueOf(grainRoughness, GrainRoughness.OFF),
    grainSize = safeEnumValueOf(grainSize, GrainSize.SMALL),
    colorChromeEffect = safeEnumValueOf(colorChromeEffect, EffectStrength.OFF),
    colorChromeFxBlue = safeEnumValueOf(colorChromeFxBlue, EffectStrength.OFF),
    smoothSkinEffect = safeEnumValueOf(smoothSkinEffect, EffectStrength.OFF),
    whiteBalanceMode = safeEnumValueOf(whiteBalanceMode, WhiteBalanceMode.AUTO),
    whiteBalanceKelvin = whiteBalanceKelvin,
    wbShiftRed = wbShiftRed,
    wbShiftBlue = wbShiftBlue,
    dynamicRange = safeEnumValueOf(dynamicRange, DynamicRange.AUTO),
    dRangePriority = safeEnumValueOf(dRangePriority, DRangePriority.OFF),
    highlightTone = highlightTone,
    shadowTone = shadowTone,
    color = color,
    sharpness = sharpness,
    highIsoNr = highIsoNr,
    clarity = clarity,
    isoNote = isoNote,
    exposureCompNote = exposureCompNote
)

fun Recipe.toEntity(): RecipeEntity = RecipeEntity(
    id = id,
    name = name,
    author = author,
    description = description,
    category = category.name,
    tags = tags.joinToString(","),
    isFavorite = isFavorite,
    isBuiltIn = isBuiltIn,
    createdAt = createdAt,
    updatedAt = updatedAt,
    filmSimulation = filmSimulation.name,
    monochromaticColorWC = monochromaticColorWC,
    monochromaticColorMG = monochromaticColorMG,
    grainRoughness = grainRoughness.name,
    grainSize = grainSize.name,
    colorChromeEffect = colorChromeEffect.name,
    colorChromeFxBlue = colorChromeFxBlue.name,
    smoothSkinEffect = smoothSkinEffect.name,
    whiteBalanceMode = whiteBalanceMode.name,
    whiteBalanceKelvin = whiteBalanceKelvin,
    wbShiftRed = wbShiftRed,
    wbShiftBlue = wbShiftBlue,
    dynamicRange = dynamicRange.name,
    dRangePriority = dRangePriority.name,
    highlightTone = highlightTone,
    shadowTone = shadowTone,
    color = color,
    sharpness = sharpness,
    highIsoNr = highIsoNr,
    clarity = clarity,
    isoNote = isoNote,
    exposureCompNote = exposureCompNote
)
