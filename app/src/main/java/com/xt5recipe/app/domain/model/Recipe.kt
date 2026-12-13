package com.xt5recipe.app.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Complete Fujifilm X-T5 (X-Trans V) Film Simulation Recipe.
 */
@Serializable
data class Recipe(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val author: String = "Kullanıcı",
    val description: String = "",
    val category: RecipeCategory = RecipeCategory.DAILY,
    val tags: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val isBuiltIn: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),

    // Core X-T5 Image Quality Parameters
    val filmSimulation: FilmSimulation = FilmSimulation.CLASSIC_CHROME,
    val monochromaticColorWC: Int = 0, // -18..+18 (Warm/Cool)
    val monochromaticColorMG: Int = 0, // -18..+18 (Magenta/Green)
    val grainRoughness: GrainRoughness = GrainRoughness.OFF,
    val grainSize: GrainSize = GrainSize.SMALL,
    val colorChromeEffect: EffectStrength = EffectStrength.OFF,
    val colorChromeFxBlue: EffectStrength = EffectStrength.OFF,
    val smoothSkinEffect: EffectStrength = EffectStrength.OFF,

    val whiteBalanceMode: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val whiteBalanceKelvin: Int = 5500, // 2500..10000 step 100
    val wbShiftRed: Int = 0,            // -9..+9
    val wbShiftBlue: Int = 0,           // -9..+9

    val dynamicRange: DynamicRange = DynamicRange.AUTO,
    val dRangePriority: DRangePriority = DRangePriority.OFF,

    val highlightTone: Float = 0.0f,    // -2.0..+4.0 step 0.5
    val shadowTone: Float = 0.0f,       // -2.0..+4.0 step 0.5
    val color: Int = 0,                 // -4..+4
    val sharpness: Int = 0,             // -4..+4
    val highIsoNr: Int = 0,             // -4..+4
    val clarity: Int = 0,               // -5..+5

    // Shooting recommendations (informational, not written into C1-C7 IQ registers)
    val isoNote: String = "Auto (Max 6400)",
    val exposureCompNote: String = "0 ile +2/3"
) {
    fun formattedWhiteBalance(): String {
        val base = if (whiteBalanceMode == WhiteBalanceMode.KELVIN) {
            "${whiteBalanceKelvin}K"
        } else {
            whiteBalanceMode.shortLabel
        }
        val rStr = if (wbShiftRed >= 0) "+$wbShiftRed" else "$wbShiftRed"
        val bStr = if (wbShiftBlue >= 0) "+$wbShiftBlue" else "$wbShiftBlue"
        return "$base (R:$rStr B:$bStr)"
    }

    fun formattedTone(value: Float): String {
        val prefix = if (value > 0f) "+" else ""
        return if (value % 1.0f == 0f) "$prefix${value.toInt()}" else "$prefix$value"
    }

    fun formattedSignedInt(value: Int): String = if (value > 0) "+$value" else "$value"

    fun formattedGrain(): String = when (grainRoughness) {
        GrainRoughness.OFF -> "Kapalı"
        else -> "${grainRoughness.labelTr} / ${grainSize.labelTr}"
    }

    /**
     * Fujifilm X-T5 slot names support max 16 ASCII characters.
     */
    fun cameraSlotSafeName(): String = name
        .replace('ç', 'c').replace('Ç', 'C')
        .replace('ğ', 'g').replace('Ğ', 'G')
        .replace('ı', 'i').replace('İ', 'I')
        .replace('ö', 'o').replace('Ö', 'O')
        .replace('ş', 's').replace('Ş', 'S')
        .replace('ü', 'u').replace('Ü', 'U')
        .filter { it.code in 32..126 }
        .trim()
        .take(16)
        .ifEmpty { filmSimulation.shortCode }
}

/**
 * Field-level difference between a current camera slot recipe and a target recipe to write.
 */
data class RecipeDiffItem(
    val labelTr: String,
    val currentValue: String,
    val newValue: String
)

object RecipeDiffCalculator {
    fun computeDiff(current: Recipe?, target: Recipe): List<RecipeDiffItem> {
        if (current == null) {
            return listOf(
                RecipeDiffItem("Slot Adı", "(Boş)", target.cameraSlotSafeName()),
                RecipeDiffItem("Film Simülasyonu", "-", target.filmSimulation.displayName),
                RecipeDiffItem("Beyaz Dengesi", "-", target.formattedWhiteBalance()),
                RecipeDiffItem("Dinamik Aralık", "-", target.dynamicRange.label)
            )
        }
        val diffs = mutableListOf<RecipeDiffItem>()
        fun check(label: String, oldVal: String, newVal: String) {
            if (oldVal != newVal) diffs += RecipeDiffItem(label, oldVal, newVal)
        }

        check("Slot Adı", current.cameraSlotSafeName(), target.cameraSlotSafeName())
        check("Film Simülasyonu", current.filmSimulation.displayName, target.filmSimulation.displayName)
        if (current.filmSimulation.isMonochrome || target.filmSimulation.isMonochrome) {
            check(
                "Monokrom Ton (WC/MG)",
                "WC:${current.monochromaticColorWC} MG:${current.monochromaticColorMG}",
                "WC:${target.monochromaticColorWC} MG:${target.monochromaticColorMG}"
            )
        }
        check("Gren Efekti", current.formattedGrain(), target.formattedGrain())
        check("Color Chrome", current.colorChromeEffect.labelTr, target.colorChromeEffect.labelTr)
        check("Color Chrome Blue", current.colorChromeFxBlue.labelTr, target.colorChromeFxBlue.labelTr)
        check("Beyaz Dengesi", current.formattedWhiteBalance(), target.formattedWhiteBalance())
        check("Dinamik Aralık", current.dynamicRange.label, target.dynamicRange.label)
        check("D-Range Önceliği", current.dRangePriority.labelTr, target.dRangePriority.labelTr)
        check("Parlak Alan (Highlight)", current.formattedTone(current.highlightTone), target.formattedTone(target.highlightTone))
        check("Gölge (Shadow)", current.formattedTone(current.shadowTone), target.formattedTone(target.shadowTone))
        check("Renk (Color)", current.formattedSignedInt(current.color), target.formattedSignedInt(target.color))
        check("Keskinlik (Sharpness)", current.formattedSignedInt(current.sharpness), target.formattedSignedInt(target.sharpness))
        check("Yüksek ISO NR", current.formattedSignedInt(current.highIsoNr), target.formattedSignedInt(target.highIsoNr))
        check("Berraklık (Clarity)", current.formattedSignedInt(current.clarity), target.formattedSignedInt(target.clarity))
        return diffs
    }
}
