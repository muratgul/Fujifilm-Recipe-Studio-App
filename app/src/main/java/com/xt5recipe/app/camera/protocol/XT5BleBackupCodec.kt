package com.xt5recipe.app.camera.protocol

import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.DRangePriority
import com.xt5recipe.app.domain.model.DynamicRange
import com.xt5recipe.app.domain.model.EffectStrength
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.GrainRoughness
import com.xt5recipe.app.domain.model.GrainSize
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeCategory
import com.xt5recipe.app.domain.model.WhiteBalanceMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Global multi-model binary decoder and patcher for decompressed Fujifilm BLE settings backups
 * (`FUJIFILMX-BACKUP` / `0100`).
 *
 * Supports all modern Fujifilm X-Series and GFX bodies with BLE backup service:
 * X-T5, X100VI, X100V, X-E5, X-E4, X-T50, X-S20, X-S10, X-M5, X-T4, X-T30 III,
 * X-H2, X-H2S, X-Pro3, GFX100RF, GFX100S II, GFX100 II.
 */
object XT5BleBackupCodec {

    private const val HEADER_MIN_SIZE = 168
    private const val MAGIC = "FUJIFILMX-BACKUP"
    private const val VERSION = "0100"

    const val CHECKSUM_OFFSET = 232
    const val SLOT_STRIDE = 1024
    private const val MIN_FIRST_RECORD = 8192
    private const val SLOT_NAME_MAX_BYTES = 26

    data class NativeHeader(
        val model: String
    )

    data class DecodedBackup(
        val model: String,
        val firstRecord: Int,
        val slots: Map<CameraSlot, Recipe>,
        val slotCount: Int = slots.size
    )

    data class ModelLayout(
        val model: String,
        val slotCount: Int,
        val checksumOffset: Int,
        val recordOrigin: Int,
        val kelvinOffset: Int,
        val wbModeOffset: Int,
        val clarityOffset: Int,
        val clarityBias: Int = 6,
        val filmOffset: Int,
        val toneBlock: Int,
        val nameOffset: Int,
        val hasSmoothSkin: Boolean = true,
        val filmMap: Map<FilmSimulation, Int>,
        val nrOffsetOverride: Int? = null
    ) {
        val nrOffset: Int get() = nrOffsetOverride ?: (clarityOffset - 3)
        val monoMgOffset: Int get() = toneBlock
        val monoWcOffset: Int get() = toneBlock + 2
        val dynamicRangeOffset: Int get() = toneBlock + 4
        val dRangePriorityOffset: Int get() = toneBlock + 6
        val colorOffset: Int get() = toneBlock + 7
        val sharpnessOffset: Int get() = toneBlock + 9
        val highlightOffset: Int get() = toneBlock + 11
        val shadowOffset: Int get() = toneBlock + 13
        val colorChromeOffset: Int get() = toneBlock + 15
        val colorChromeBlueOffset: Int get() = toneBlock + 16
        val grainRoughnessOffset: Int get() = toneBlock + 17
        val grainSizeOffset: Int get() = toneBlock + 18
        val smoothSkinOffset: Int get() = toneBlock + 19
        val requiredTailBytes: Int get() = nameOffset + SLOT_NAME_MAX_BYTES

        val codeToFilmSim: Map<Int, FilmSimulation> =
            filmMap.entries.associate { (sim, code) -> code to sim }
    }

    private data class WbEntry(
        val mode: WhiteBalanceMode,
        val code: Int,
        val slotIndex: Int
    )

    // Reala Ace appended at code 25 (X-T5, X100VI, X-S20, X-H2, X-H2S)
    private val realaAppendedFilms: Map<FilmSimulation, Int> = mapOf(
        FilmSimulation.PROVIA to 1,
        FilmSimulation.ASTIA to 2,
        FilmSimulation.VELVIA to 4,
        FilmSimulation.SEPIA to 6,
        FilmSimulation.MONOCHROME to 9,
        FilmSimulation.MONOCHROME_R to 10,
        FilmSimulation.MONOCHROME_YE to 11,
        FilmSimulation.MONOCHROME_G to 12,
        FilmSimulation.PRO_NEG_STD to 13,
        FilmSimulation.PRO_NEG_HI to 14,
        FilmSimulation.CLASSIC_CHROME to 15,
        FilmSimulation.CLASSIC_NEG to 16,
        FilmSimulation.NOSTALGIC_NEG to 17,
        FilmSimulation.ETERNA to 18,
        FilmSimulation.ETERNA_BLEACH_BYPASS to 19,
        FilmSimulation.ACROS to 21,
        FilmSimulation.ACROS_R to 22,
        FilmSimulation.ACROS_YE to 23,
        FilmSimulation.ACROS_G to 24,
        FilmSimulation.REALA_ACE to 25
    )

    // Reala Ace inserted at code 18 (X-T50, X-M5, X-T30 III, X-E5, GFX100RF, GFX100S II, GFX100 II)
    private val realaInsertedFilms: Map<FilmSimulation, Int> = mapOf(
        FilmSimulation.PROVIA to 1,
        FilmSimulation.ASTIA to 2,
        FilmSimulation.VELVIA to 4,
        FilmSimulation.SEPIA to 6,
        FilmSimulation.MONOCHROME to 9,
        FilmSimulation.MONOCHROME_R to 10,
        FilmSimulation.MONOCHROME_YE to 11,
        FilmSimulation.MONOCHROME_G to 12,
        FilmSimulation.PRO_NEG_STD to 13,
        FilmSimulation.PRO_NEG_HI to 14,
        FilmSimulation.CLASSIC_CHROME to 15,
        FilmSimulation.CLASSIC_NEG to 16,
        FilmSimulation.NOSTALGIC_NEG to 17,
        FilmSimulation.REALA_ACE to 18,
        FilmSimulation.ETERNA to 19,
        FilmSimulation.ETERNA_BLEACH_BYPASS to 20,
        FilmSimulation.ACROS to 22,
        FilmSimulation.ACROS_R to 23,
        FilmSimulation.ACROS_YE to 24,
        FilmSimulation.ACROS_G to 25
    )

    // X-Trans IV bodies without Nostalgic Neg / Reala Ace (X-E4, X-S10, X-T4, X100V, X-Pro3)
    private val xTrans4Films: Map<FilmSimulation, Int> = mapOf(
        FilmSimulation.PROVIA to 1,
        FilmSimulation.ASTIA to 2,
        FilmSimulation.VELVIA to 4,
        FilmSimulation.SEPIA to 6,
        FilmSimulation.MONOCHROME to 9,
        FilmSimulation.MONOCHROME_R to 10,
        FilmSimulation.MONOCHROME_YE to 11,
        FilmSimulation.MONOCHROME_G to 12,
        FilmSimulation.PRO_NEG_STD to 13,
        FilmSimulation.PRO_NEG_HI to 14,
        FilmSimulation.CLASSIC_CHROME to 15,
        FilmSimulation.CLASSIC_NEG to 16,
        FilmSimulation.ETERNA to 17,
        FilmSimulation.ETERNA_BLEACH_BYPASS to 18,
        FilmSimulation.ACROS to 20,
        FilmSimulation.ACROS_R to 21,
        FilmSimulation.ACROS_YE to 22,
        FilmSimulation.ACROS_G to 23
    )

    private val defaultXT5Layout = ModelLayout(
        model = "X-T5",
        slotCount = 7,
        checksumOffset = 232,
        recordOrigin = 132,
        kelvinOffset = -116,
        wbModeOffset = -24,
        clarityOffset = 37,
        clarityBias = 6,
        filmOffset = 76,
        toneBlock = 88,
        nameOffset = 463,
        hasSmoothSkin = true,
        filmMap = realaAppendedFilms
    )

    val modelLayouts: Map<String, ModelLayout> = listOf(
        defaultXT5Layout,
        ModelLayout(
            model = "X100VI",
            slotCount = 7,
            checksumOffset = 264,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -15,
            clarityOffset = 46,
            clarityBias = 6,
            filmOffset = 100,
            toneBlock = 112,
            nameOffset = 485,
            hasSmoothSkin = true,
            filmMap = realaAppendedFilms
        ),
        ModelLayout(
            model = "X-E5",
            slotCount = 7,
            checksumOffset = 288,
            recordOrigin = 132,
            kelvinOffset = -124,
            wbModeOffset = -42,
            clarityOffset = 21,
            clarityBias = 6,
            filmOffset = 75,
            toneBlock = 88,
            nameOffset = 429,
            hasSmoothSkin = true,
            filmMap = realaInsertedFilms
        ),
        ModelLayout(
            model = "X-T50",
            slotCount = 7,
            checksumOffset = 264,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -18,
            clarityOffset = 43,
            clarityBias = 6,
            filmOffset = 97,
            toneBlock = 109,
            nameOffset = 490,
            hasSmoothSkin = true,
            filmMap = realaInsertedFilms
        ),
        ModelLayout(
            model = "X-M5",
            slotCount = 4,
            checksumOffset = 264,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -14,
            clarityOffset = 49,
            clarityBias = 6,
            filmOffset = 103,
            toneBlock = 116,
            nameOffset = 497,
            hasSmoothSkin = true,
            filmMap = realaInsertedFilms
        ),
        ModelLayout(
            model = "X-S20",
            slotCount = 4,
            checksumOffset = 232,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -24,
            clarityOffset = 37,
            clarityBias = 6,
            filmOffset = 76,
            toneBlock = 88,
            nameOffset = 463,
            hasSmoothSkin = true,
            filmMap = realaAppendedFilms
        ),
        ModelLayout(
            model = "X-T30 III",
            slotCount = 7,
            checksumOffset = 288,
            recordOrigin = 132,
            kelvinOffset = -124,
            wbModeOffset = -41,
            clarityOffset = 22,
            clarityBias = 6,
            filmOffset = 85,
            toneBlock = 98,
            nameOffset = 440,
            hasSmoothSkin = true,
            filmMap = realaInsertedFilms
        ),
        ModelLayout(
            model = "X-E4",
            slotCount = 7,
            checksumOffset = 184,
            recordOrigin = 0,
            kelvinOffset = 0,
            wbModeOffset = 33,
            clarityOffset = 93,
            clarityBias = 6,
            filmOffset = 97,
            toneBlock = 109,
            nameOffset = 421,
            hasSmoothSkin = false,
            filmMap = xTrans4Films
        ),
        ModelLayout(
            model = "X-S10",
            slotCount = 4,
            checksumOffset = 184,
            recordOrigin = 0,
            kelvinOffset = 0,
            wbModeOffset = 41,
            clarityOffset = 101,
            clarityBias = 6,
            filmOffset = 105,
            toneBlock = 117,
            nameOffset = 447,
            hasSmoothSkin = false,
            filmMap = xTrans4Films
        ),
        ModelLayout(
            model = "X-T4",
            slotCount = 7,
            checksumOffset = 184,
            recordOrigin = 0,
            kelvinOffset = 0,
            wbModeOffset = 4,
            clarityOffset = 64,
            clarityBias = 5,
            filmOffset = 68,
            toneBlock = 74,
            nameOffset = 93,
            hasSmoothSkin = false,
            filmMap = xTrans4Films
        ),
        ModelLayout(
            model = "X-H2",
            slotCount = 7,
            checksumOffset = 232,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -29,
            clarityOffset = 32,
            clarityBias = 6,
            filmOffset = 67,
            toneBlock = 79,
            nameOffset = 445,
            hasSmoothSkin = true,
            filmMap = realaAppendedFilms
        ),
        ModelLayout(
            model = "X-H2S",
            slotCount = 7,
            checksumOffset = 232,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -29,
            clarityOffset = 32,
            clarityBias = 6,
            filmOffset = 67,
            toneBlock = 79,
            nameOffset = 445,
            hasSmoothSkin = true,
            filmMap = realaAppendedFilms
        ),
        ModelLayout(
            model = "GFX100S II",
            slotCount = 6,
            checksumOffset = 232,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -18,
            clarityOffset = 43,
            clarityBias = 6,
            filmOffset = 96,
            toneBlock = 108,
            nameOffset = 481,
            hasSmoothSkin = true,
            filmMap = realaInsertedFilms
        ),
        ModelLayout(
            model = "GFX100 II",
            slotCount = 6,
            checksumOffset = 232,
            recordOrigin = 132,
            kelvinOffset = -116,
            wbModeOffset = -18,
            clarityOffset = 43,
            clarityBias = 6,
            filmOffset = 96,
            toneBlock = 108,
            nameOffset = 481,
            hasSmoothSkin = true,
            filmMap = realaInsertedFilms
        ),
        ModelLayout(
            model = "GFX100RF",
            slotCount = 7,
            checksumOffset = 288,
            recordOrigin = 132,
            kelvinOffset = -124,
            wbModeOffset = -54,
            clarityOffset = 7,
            clarityBias = 6,
            filmOffset = 53,
            toneBlock = 66,
            nameOffset = 187,
            hasSmoothSkin = true,
            filmMap = realaInsertedFilms
        ),
        ModelLayout(
            model = "X100V",
            slotCount = 7,
            checksumOffset = 184,
            recordOrigin = 0,
            kelvinOffset = 0,
            wbModeOffset = 80,
            clarityOffset = 107,
            clarityBias = 6,
            filmOffset = 119,
            toneBlock = 125,
            nameOffset = 525,
            hasSmoothSkin = false,
            filmMap = xTrans4Films,
            nrOffsetOverride = 105
        ),
        ModelLayout(
            model = "X-Pro3",
            slotCount = 7,
            checksumOffset = 176,
            recordOrigin = 0,
            kelvinOffset = 0,
            wbModeOffset = 73,
            clarityOffset = 100,
            clarityBias = 6,
            filmOffset = 111,
            toneBlock = 117,
            nameOffset = 511,
            hasSmoothSkin = false,
            filmMap = xTrans4Films,
            nrOffsetOverride = 98
        )
    ).associateBy { it.model.uppercase(Locale.US) }

    fun layoutForModel(model: String): ModelLayout {
        val normalized = model
            .removePrefix("FUJIFILM ")
            .removePrefix("Fujifilm ")
            .trim()
            .uppercase(Locale.US)
        return modelLayouts[normalized]
            ?: modelLayouts.entries.firstOrNull { (key, _) -> normalized.contains(key) }?.value
            ?: defaultXT5Layout
    }

    private val wbEntries: List<WbEntry> = listOf(
        WbEntry(WhiteBalanceMode.AUTO, code = 0, slotIndex = 0),
        WbEntry(WhiteBalanceMode.AUTO_WHITE, code = 1, slotIndex = 1),
        WbEntry(WhiteBalanceMode.AUTO_AMBIENCE, code = 2, slotIndex = 2),
        WbEntry(WhiteBalanceMode.KELVIN, code = 10, slotIndex = 6),
        WbEntry(WhiteBalanceMode.DAYLIGHT, code = 3, slotIndex = 7),
        WbEntry(WhiteBalanceMode.SHADE, code = 4, slotIndex = 8),
        WbEntry(WhiteBalanceMode.FLUORESCENT_1, code = 5, slotIndex = 9),
        WbEntry(WhiteBalanceMode.FLUORESCENT_2, code = 6, slotIndex = 10),
        WbEntry(WhiteBalanceMode.FLUORESCENT_3, code = 7, slotIndex = 11),
        WbEntry(WhiteBalanceMode.INCANDESCENT, code = 8, slotIndex = 12),
        WbEntry(WhiteBalanceMode.UNDERWATER, code = 9, slotIndex = 13)
    )

    private val colorRawToValue: Map<Int, Int> = mapOf(
        0 to 0,
        3 to 4,
        4 to 3,
        5 to 2,
        6 to 1,
        7 to -2,
        8 to -1,
        9 to -3,
        10 to -4
    )

    private val colorValueToRaw: Map<Int, Int> =
        colorRawToValue.entries.associate { (raw, value) -> value to raw }

    private val drPriorityRawToEnum: Map<Int, DRangePriority> = mapOf(
        4 to DRangePriority.OFF,
        3 to DRangePriority.WEAK,
        2 to DRangePriority.STRONG,
        0 to DRangePriority.AUTO
    )

    private val drPriorityEnumToRaw: Map<DRangePriority, Int> =
        drPriorityRawToEnum.entries.associate { (raw, enumVal) -> enumVal to raw }

    fun parseNativeHeader(data: ByteArray): NativeHeader? {
        if (data.size < HEADER_MIN_SIZE) return null
        val magic = String(data, 0, 16, Charsets.US_ASCII)
        val version = String(data, 16, 4, Charsets.US_ASCII)
        if (magic != MAGIC || version != VERSION) return null
        val end = (20 until 52).firstOrNull { data[it] == 0.toByte() } ?: 52
        val model = String(data, 20, end - 20, Charsets.US_ASCII).trim()
        if (model.isEmpty()) return null
        return NativeHeader(model = model)
    }

    fun computeFirstRecordOffset(dataSize: Int, layout: ModelLayout = defaultXT5Layout): Int? {
        if (dataSize < HEADER_MIN_SIZE) return null
        val firstRecord = if (layout.recordOrigin > 0) {
            val alignedEnd = ((dataSize - 1) / SLOT_STRIDE) * SLOT_STRIDE
            alignedEnd - (layout.slotCount - 1) * SLOT_STRIDE
        } else {
            dataSize - layout.slotCount * SLOT_STRIDE
        }
        if (firstRecord < MIN_FIRST_RECORD) return null
        val lastBase = firstRecord + (layout.slotCount - 1) * SLOT_STRIDE
        if (lastBase + layout.requiredTailBytes > dataSize) return null
        return firstRecord
    }

    /**
     * Decodes all custom recipe slots (`C1..C<slotCount>`) from any supported Fujifilm native backup.
     */
    fun decodeAllSlots(nativeData: ByteArray): Result<DecodedBackup> {
        val header = parseNativeHeader(nativeData)
            ?: return Result.failure(IllegalArgumentException("Geçersiz Fujifilm yedek başlığı (FUJIFILMX-BACKUP bulunamadı)."))

        val layout = layoutForModel(header.model)
        val firstRecord = computeFirstRecordOffset(nativeData.size, layout)
            ?: return Result.failure(
                IllegalArgumentException("Yedek boyutu (${nativeData.size} B) ${header.model} slot düzeniyle uyuşmuyor.")
            )

        // Structural sanity check on all camera slots
        for (i in 0 until layout.slotCount) {
            val base = firstRecord + i * SLOT_STRIDE
            val drRaw = u8(nativeData, base + layout.dynamicRangeOffset)
            val sharpRaw = u8(nativeData, base + layout.sharpnessOffset)
            if (drRaw > 3 || sharpRaw > 8) {
                return Result.failure(
                    IllegalArgumentException("C${i + 1} kayıt yapısı ${header.model} düzeniyle uyuşmuyor (DR=$drRaw, Sharp=$sharpRaw).")
                )
            }
        }

        val slots = linkedMapOf<CameraSlot, Recipe>()
        CameraSlot.entries.take(layout.slotCount).forEach { slot ->
            val base = firstRecord + (slot.index - 1) * SLOT_STRIDE
            slots[slot] = decodeSlot(nativeData, base, slot, header.model, layout)
        }

        return Result.success(
            DecodedBackup(
                model = header.model,
                firstRecord = firstRecord,
                slots = slots,
                slotCount = layout.slotCount
            )
        )
    }

    private fun decodeSlot(
        data: ByteArray,
        base: Int,
        slot: CameraSlot,
        modelName: String,
        layout: ModelLayout
    ): Recipe {
        val filmSim = layout.codeToFilmSim[u8(data, base + layout.filmOffset)] ?: FilmSimulation.PROVIA

        val dr = when (u8(data, base + layout.dynamicRangeOffset)) {
            0 -> DynamicRange.AUTO
            1 -> DynamicRange.DR100
            2 -> DynamicRange.DR200
            3 -> DynamicRange.DR400
            else -> DynamicRange.AUTO
        }
        val dRangePriority = drPriorityRawToEnum[u8(data, base + layout.dRangePriorityOffset)] ?: DRangePriority.OFF
        val color = colorRawToValue[u8(data, base + layout.colorOffset)] ?: 0

        val sharpRaw = u8(data, base + layout.sharpnessOffset)
        val sharpness = if (sharpRaw in 0..8) 4 - sharpRaw else 0

        val hiRaw = u8(data, base + layout.highlightOffset)
        val highlightTone = if (hiRaw in 0..12) (hiRaw * 5 - 20) / 10.0f else 0.0f

        val shRaw = u8(data, base + layout.shadowOffset)
        val shadowTone = if (shRaw in 0..12) (shRaw * 5 - 20) / 10.0f else 0.0f

        val nrRaw = u8(data, base + layout.nrOffset)
        val highIsoNr = if (nrRaw in 0..8) nrRaw - 4 else 0

        val clarityRaw = u8(data, base + layout.clarityOffset)
        val clarityMin = layout.clarityBias - 5
        val clarityMax = layout.clarityBias + 5
        val clarity = if (clarityRaw in clarityMin..clarityMax) clarityRaw - layout.clarityBias else 0

        val colorChrome = decodeEffectStrength(u8(data, base + layout.colorChromeOffset))
        val colorChromeBlue = decodeEffectStrength(u8(data, base + layout.colorChromeBlueOffset))
        val smoothSkin = if (layout.hasSmoothSkin) {
            decodeEffectStrength(u8(data, base + layout.smoothSkinOffset))
        } else {
            EffectStrength.OFF
        }

        val grainRoughRaw = u8(data, base + layout.grainRoughnessOffset)
        val grainSizeRaw = u8(data, base + layout.grainSizeOffset)
        val grainRoughness = when (grainRoughRaw) {
            0 -> GrainRoughness.STRONG
            1 -> GrainRoughness.WEAK
            else -> GrainRoughness.OFF
        }
        val grainSize = if (grainSizeRaw == 1) GrainSize.LARGE else GrainSize.SMALL

        val wbCode = u8(data, base + layout.wbModeOffset)
        val wbEntry = wbEntries.firstOrNull { it.code == wbCode }
        val wbMode = wbEntry?.mode ?: WhiteBalanceMode.AUTO
        val wbShiftRed = wbEntry?.let { entry ->
            val idx = base + layout.wbModeOffset + 2 + entry.slotIndex * 4
            if (idx in data.indices) {
                val raw = u8(data, idx)
                if (raw in 0..18) 9 - raw else 0
            } else 0
        } ?: 0
        val wbShiftBlue = wbEntry?.let { entry ->
            val idx = base + layout.wbModeOffset + 4 + entry.slotIndex * 4
            if (idx in data.indices) {
                val raw = u8(data, idx)
                if (raw in 0..18) 9 - raw else 0
            } else 0
        } ?: 0

        val kelvin = if (wbMode == WhiteBalanceMode.KELVIN && layout.kelvinOffset != 0) {
            val loIdx = base + layout.kelvinOffset
            val hiIdx = loIdx + 1
            if (loIdx in data.indices && hiIdx in data.indices) {
                val k = u8(data, loIdx) or (u8(data, hiIdx) shl 8)
                if (k in 2500..10000) k else 5500
            } else 5500
        } else {
            5500
        }

        val monoWc = if (filmSim.isMonochrome) {
            val raw = u8(data, base + layout.monoWcOffset)
            if (raw in 9..27) raw - 18 else 0
        } else 0
        val monoMg = if (filmSim.isMonochrome) {
            val raw = u8(data, base + layout.monoMgOffset)
            if (raw in 9..27) raw - 18 else 0
        } else 0

        val nameStart = base + layout.nameOffset
        val nameEnd = (0 until SLOT_NAME_MAX_BYTES).firstOrNull {
            nameStart + it >= data.size || data[nameStart + it] == 0.toByte()
        } ?: SLOT_NAME_MAX_BYTES
        val rawName = if (nameStart in data.indices) {
            String(data, nameStart, nameEnd.coerceAtMost(data.size - nameStart), Charsets.UTF_8).trim()
        } else ""
        val cleanModel = modelName.removePrefix("FUJIFILM ").trim().ifBlank { "Fujifilm" }
        val displayName = rawName.ifEmpty { "$cleanModel ${slot.code}" }

        return Recipe(
            id = "ble-${cleanModel.lowercase(Locale.US).replace(" ", "")}-${slot.code.lowercase(Locale.US)}",
            name = displayName,
            author = "FUJIFILM $cleanModel (BLE)",
            description = "Bluetooth LE üzerinden $cleanModel ${slot.code} slotundan okundu.",
            category = RecipeCategory.DAILY,
            filmSimulation = filmSim,
            monochromaticColorWC = monoWc,
            monochromaticColorMG = monoMg,
            grainRoughness = grainRoughness,
            grainSize = grainSize,
            colorChromeEffect = colorChrome,
            colorChromeFxBlue = colorChromeBlue,
            smoothSkinEffect = smoothSkin,
            whiteBalanceMode = wbMode,
            whiteBalanceKelvin = kelvin,
            wbShiftRed = wbShiftRed,
            wbShiftBlue = wbShiftBlue,
            dynamicRange = dr,
            dRangePriority = dRangePriority,
            highlightTone = highlightTone,
            shadowTone = shadowTone,
            color = color,
            sharpness = sharpness,
            highIsoNr = highIsoNr,
            clarity = clarity
        )
    }

    /**
     * Patches a single custom slot (`C1..C<slotCount>`) in a copy of `originalNative`, updates the
     * model's 32-bit LE additive checksum, and verifies the patched bytes round-trip cleanly.
     */
    fun patchSlot(
        originalNative: ByteArray,
        slot: CameraSlot,
        recipe: Recipe
    ): Result<ByteArray> {
        val decoded = decodeAllSlots(originalNative).getOrElse { return Result.failure(it) }
        val layout = layoutForModel(decoded.model)
        if (slot.index > layout.slotCount) {
            return Result.failure(
                IllegalArgumentException("${decoded.model} modeli en fazla ${layout.slotCount} özel slot (C1–C${layout.slotCount}) destekler.")
            )
        }

        val base = decoded.firstRecord + (slot.index - 1) * SLOT_STRIDE
        val patched = originalNative.copyOf()
        val modified = LinkedHashSet<Int>()

        fun putByte(relOffset: Int, value: Int) {
            val idx = base + relOffset
            require(idx in patched.indices) { "${decoded.model} slot ofseti sınır dışında: $idx" }
            patched[idx] = (value and 0xFF).toByte()
            modified += idx
        }

        // 1. Film Simulation (fallback to PROVIA if an older body doesn't have Reala Ace / Nostalgic Neg)
        val effectiveFilmSim = if (layout.filmMap.containsKey(recipe.filmSimulation)) {
            recipe.filmSimulation
        } else {
            FilmSimulation.PROVIA
        }
        val filmCode = layout.filmMap[effectiveFilmSim] ?: 1
        putByte(layout.filmOffset, filmCode)

        // 2. Dynamic Range & D-Range Priority
        val drCode = when (recipe.dynamicRange) {
            DynamicRange.AUTO -> 0
            DynamicRange.DR100 -> 1
            DynamicRange.DR200 -> 2
            DynamicRange.DR400 -> 3
        }
        putByte(layout.dynamicRangeOffset, drCode)
        val drPrioCode = drPriorityEnumToRaw[recipe.dRangePriority] ?: 4
        putByte(layout.dRangePriorityOffset, drPrioCode)

        // 3. Color, Sharpness, Highlight, Shadow, High ISO NR, Clarity
        val colorRaw = colorValueToRaw[recipe.color.coerceIn(-4, 4)] ?: 0
        putByte(layout.colorOffset, colorRaw)
        putByte(layout.sharpnessOffset, (4 - recipe.sharpness.coerceIn(-4, 4)).coerceIn(0, 8))
        putByte(layout.highlightOffset, ((recipe.highlightTone.coerceIn(-2.0f, 4.0f) + 2.0f) * 2.0f).roundToInt().coerceIn(0, 12))
        putByte(layout.shadowOffset, ((recipe.shadowTone.coerceIn(-2.0f, 4.0f) + 2.0f) * 2.0f).roundToInt().coerceIn(0, 12))
        putByte(layout.nrOffset, (recipe.highIsoNr.coerceIn(-4, 4) + 4).coerceIn(0, 8))
        putByte(
            layout.clarityOffset,
            (recipe.clarity.coerceIn(-5, 5) + layout.clarityBias).coerceIn(layout.clarityBias - 5, layout.clarityBias + 5)
        )

        // 4. Effects & Grain
        putByte(layout.colorChromeOffset, encodeEffectStrength(recipe.colorChromeEffect))
        putByte(layout.colorChromeBlueOffset, encodeEffectStrength(recipe.colorChromeFxBlue))
        if (layout.hasSmoothSkin) {
            putByte(layout.smoothSkinOffset, encodeEffectStrength(recipe.smoothSkinEffect))
        }
        val roughCode = when (recipe.grainRoughness) {
            GrainRoughness.STRONG -> 0
            GrainRoughness.WEAK -> 1
            GrainRoughness.OFF -> 2
        }
        putByte(layout.grainRoughnessOffset, roughCode)
        putByte(layout.grainSizeOffset, if (recipe.grainSize == GrainSize.LARGE) 1 else 0)

        // 5. White Balance Mode, per-mode Red/Blue shift, and Kelvin
        val wbEntry = wbEntries.firstOrNull { it.mode == recipe.whiteBalanceMode }
            ?: wbEntries.first()
        putByte(layout.wbModeOffset, wbEntry.code)
        putByte(layout.wbModeOffset + 2 + wbEntry.slotIndex * 4, (9 - recipe.wbShiftRed.coerceIn(-9, 9)).coerceIn(0, 18))
        putByte(layout.wbModeOffset + 4 + wbEntry.slotIndex * 4, (9 - recipe.wbShiftBlue.coerceIn(-9, 9)).coerceIn(0, 18))
        if (wbEntry.mode == WhiteBalanceMode.KELVIN && layout.kelvinOffset != 0) {
            val k = recipe.whiteBalanceKelvin.coerceIn(2500, 10000)
            putByte(layout.kelvinOffset, k and 0xFF)
            putByte(layout.kelvinOffset + 1, (k ushr 8) and 0xFF)
        }

        // 6. Monochrome WC / MG (only when monochrome)
        if (effectiveFilmSim.isMonochrome) {
            putByte(layout.monoWcOffset, (recipe.monochromaticColorWC.coerceIn(-9, 9) + 18))
            putByte(layout.monoMgOffset, (recipe.monochromaticColorMG.coerceIn(-9, 9) + 18))
        }

        // 7. Slot Name (26 bytes zero-padded UTF-8)
        val safeNameBytes = recipe.cameraSlotSafeName().toByteArray(Charsets.UTF_8)
        for (i in 0 until SLOT_NAME_MAX_BYTES) {
            val b = if (i < safeNameBytes.size) safeNameBytes[i].toInt() and 0xFF else 0
            putByte(layout.nameOffset + i, b)
        }

        // 8. Rebase 32-bit LE additive checksum at model's checksumOffset
        var delta = 0L
        for (idx in modified) {
            delta += (patched[idx].toInt() and 0xFF) - (originalNative[idx].toInt() and 0xFF)
        }
        val checksumOffset = layout.checksumOffset
        val oldChecksum = readU32Le(originalNative, checksumOffset)
        val newChecksum = oldChecksum + delta
        if (newChecksum < 0L || newChecksum > 0xFFFFFFFFL) {
            return Result.failure(IllegalStateException("${decoded.model} yedek sağlama toplamı (checksum) taşma hatası."))
        }
        ByteBuffer.wrap(patched, checksumOffset, 4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(newChecksum.toInt())

        // 9. Round-trip verification
        val verify = decodeAllSlots(patched).getOrElse { return Result.failure(it) }
        val verifiedSlot = verify.slots[slot]
            ?: return Result.failure(IllegalStateException("${decoded.model} slot doğrulaması başarısız."))
        if (verifiedSlot.filmSimulation != effectiveFilmSim ||
            verifiedSlot.whiteBalanceMode != wbEntry.mode
        ) {
            return Result.failure(IllegalStateException("${decoded.model} binary doğrulama uyuşmazlığı."))
        }

        return Result.success(patched)
    }

    private fun decodeEffectStrength(raw: Int): EffectStrength = when (raw) {
        1 -> EffectStrength.WEAK
        2 -> EffectStrength.STRONG
        else -> EffectStrength.OFF
    }

    private fun encodeEffectStrength(value: EffectStrength): Int = when (value) {
        EffectStrength.OFF -> 0
        EffectStrength.WEAK -> 1
        EffectStrength.STRONG -> 2
    }

    private fun u8(data: ByteArray, index: Int): Int = data[index].toInt() and 0xFF

    private fun readU32Le(data: ByteArray, offset: Int): Long {
        var acc = 0L
        for (i in 0 until 4) {
            acc = acc or ((data[offset + i].toInt().toLong() and 0xFFL) shl (i * 8))
        }
        return acc
    }
}
