package com.xt5recipe.app.data.importer

import com.xt5recipe.app.domain.model.DRangePriority
import com.xt5recipe.app.domain.model.DynamicRange
import com.xt5recipe.app.domain.model.EffectStrength
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.GrainRoughness
import com.xt5recipe.app.domain.model.GrainSize
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.RecipeCategory
import com.xt5recipe.app.domain.model.WhiteBalanceMode
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Parses Fujifilm X-T5 recipes pasted from FujiXWeekly, Instagram, Reddit, or plain notes.
 */
object RecipeTextParser {

    data class ParseResult(
        val recipe: Recipe,
        val matchedFields: List<String>
    )

    fun parse(rawText: String, fallbackName: String = "İçe Aktarılan Tarif"): Result<ParseResult> {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Tarif metni boş olamaz."))
        }

        val lines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val matched = mutableListOf<String>()

        var name = fallbackName
        var filmSim = FilmSimulation.CLASSIC_CHROME
        var dynamicRange = DynamicRange.AUTO
        var dRangePriority = DRangePriority.OFF
        var grainRoughness = GrainRoughness.OFF
        var grainSize = GrainSize.SMALL
        var colorChrome = EffectStrength.OFF
        var colorChromeBlue = EffectStrength.OFF
        var smoothSkin = EffectStrength.OFF
        var wbMode = WhiteBalanceMode.AUTO
        var wbKelvin = 5500
        var wbRed = 0
        var wbBlue = 0
        var highlight = 0.0f
        var shadow = 0.0f
        var color = 0
        var sharpness = 0
        var highIsoNr = 0
        var clarity = 0
        var monoWc = 0
        var monoMg = 0
        var isoNote = "Auto (Max 6400)"
        var expCompNote = "0 ile +2/3"

        // First line without ':' or known parameter prefix is likely the title
        val firstLine = lines.firstOrNull()
        if (firstLine != null && !firstLine.contains(":") && firstLine.length in 2..40 &&
            !looksLikeParameterLine(firstLine)
        ) {
            name = firstLine
        }

        for (line in lines) {
            val lower = line.lowercase(Locale.US)
            val afterColon = line.substringAfter(":", line).trim()
            val afterLower = afterColon.lowercase(Locale.US)

            when {
                lower.startsWith("name") || lower.startsWith("recipe") || lower.startsWith("tarif adı") || lower.startsWith("isim") -> {
                    if (afterColon.isNotEmpty()) name = afterColon.take(36)
                }

                lower.contains("film simulation") || lower.contains("film sim") || lower.contains("film simülasyonu") -> {
                    parseFilmSimulation(afterLower)?.let {
                        filmSim = it
                        matched += "Film Simülasyonu: ${it.displayName}"
                    }
                }

                lower.contains("d range priority") || lower.contains("d-range priority") || lower.contains("drange priority") || lower.contains("d-range öncel") -> {
                    dRangePriority = when {
                        "strong" in afterLower || "güçlü" in afterLower -> DRangePriority.STRONG
                        "weak" in afterLower || "zayıf" in afterLower -> DRangePriority.WEAK
                        "auto" in afterLower || "oto" in afterLower -> DRangePriority.AUTO
                        else -> DRangePriority.OFF
                    }
                    matched += "D-Range Önceliği: ${dRangePriority.labelTr}"
                }

                lower.contains("dynamic range") || lower.contains("dinamik aralık") || lower.startsWith("dr:") || lower.startsWith("dr ") -> {
                    dynamicRange = when {
                        "400" in afterLower -> DynamicRange.DR400
                        "200" in afterLower -> DynamicRange.DR200
                        "100" in afterLower -> DynamicRange.DR100
                        else -> DynamicRange.AUTO
                    }
                    matched += "Dinamik Aralık: ${dynamicRange.label}"
                }

                lower.contains("grain") || lower.contains("gren") -> {
                    grainRoughness = when {
                        "strong" in afterLower || "güçlü" in afterLower -> GrainRoughness.STRONG
                        "weak" in afterLower || "zayıf" in afterLower -> GrainRoughness.WEAK
                        else -> GrainRoughness.OFF
                    }
                    if ("large" in afterLower || "büyük" in afterLower) {
                        grainSize = GrainSize.LARGE
                    } else if ("small" in afterLower || "küçük" in afterLower) {
                        grainSize = GrainSize.SMALL
                    }
                    matched += "Gren: ${grainRoughness.labelTr}/${grainSize.labelTr}"
                }

                lower.contains("color chrome fx blue") || lower.contains("chrome blue") || lower.contains("fx blue") -> {
                    colorChromeBlue = parseEffectStrength(afterLower)
                    matched += "Color Chrome Blue: ${colorChromeBlue.labelTr}"
                }

                lower.contains("color chrome") -> {
                    colorChrome = parseEffectStrength(afterLower)
                    matched += "Color Chrome: ${colorChrome.labelTr}"
                }

                lower.contains("smooth skin") || lower.contains("pürüzsüz cilt") -> {
                    smoothSkin = parseEffectStrength(afterLower)
                    matched += "Smooth Skin: ${smoothSkin.labelTr}"
                }

                lower.contains("white balance") || lower.contains("beyaz dengesi") || lower.startsWith("wb:") || lower.startsWith("wb ") -> {
                    val (parsedMode, parsedKelvin) = parseWhiteBalance(afterLower)
                    wbMode = parsedMode
                    if (parsedKelvin != null) wbKelvin = parsedKelvin
                    val (r, b) = parseWbShift(afterColon)
                    if (r != null) wbRed = r.coerceIn(-9, 9)
                    if (b != null) wbBlue = b.coerceIn(-9, 9)
                    matched += "WB: ${wbMode.shortLabel} (R:$wbRed B:$wbBlue)"
                }

                lower.contains("wb shift") || lower.contains("shift:") -> {
                    val (r, b) = parseWbShift(afterColon)
                    if (r != null) wbRed = r.coerceIn(-9, 9)
                    if (b != null) wbBlue = b.coerceIn(-9, 9)
                    matched += "WB Shift: R:$wbRed B:$wbBlue"
                }

                lower.contains("highlight") || lower.contains("parlak") -> {
                    parseSignedFloat(afterColon)?.let {
                        highlight = snapHalfStep(it).coerceIn(-2.0f, 4.0f)
                        matched += "Highlight: $highlight"
                    }
                }

                lower.contains("shadow") || lower.contains("gölge") -> {
                    parseSignedFloat(afterColon)?.let {
                        shadow = snapHalfStep(it).coerceIn(-2.0f, 4.0f)
                        matched += "Shadow: $shadow"
                    }
                }

                lower.startsWith("color") || lower.startsWith("renk") -> {
                    parseSignedInt(afterColon)?.let {
                        color = it.coerceIn(-4, 4)
                        matched += "Color: $color"
                    }
                }

                lower.contains("sharpness") || lower.contains("keskinlik") -> {
                    parseSignedInt(afterColon)?.let {
                        sharpness = it.coerceIn(-4, 4)
                        matched += "Sharpness: $sharpness"
                    }
                }

                lower.contains("noise reduction") || lower.contains("high iso nr") || lower.startsWith("nr:") || lower.startsWith("nr ") -> {
                    parseSignedInt(afterColon)?.let {
                        highIsoNr = it.coerceIn(-4, 4)
                        matched += "NR: $highIsoNr"
                    }
                }

                lower.contains("clarity") || lower.contains("berraklık") -> {
                    parseSignedInt(afterColon)?.let {
                        clarity = it.coerceIn(-5, 5)
                        matched += "Clarity: $clarity"
                    }
                }

                lower.contains("monochromatic") || lower.contains("mono tint") || lower.contains("wc:") -> {
                    Regex("""wc\s*[:=]?\s*([+-]?\d+)""", RegexOption.IGNORE_CASE).find(afterColon)
                        ?.groupValues?.get(1)?.toIntOrNull()?.let { monoWc = it.coerceIn(-18, 18) }
                    Regex("""mg\s*[:=]?\s*([+-]?\d+)""", RegexOption.IGNORE_CASE).find(afterColon)
                        ?.groupValues?.get(1)?.toIntOrNull()?.let { monoMg = it.coerceIn(-18, 18) }
                }

                lower.startsWith("iso") -> {
                    if (afterColon.isNotEmpty()) isoNote = afterColon.take(36)
                }

                lower.contains("exposure comp") || lower.contains("pozlama") -> {
                    if (afterColon.isNotEmpty()) expCompNote = afterColon.take(36)
                }
            }
        }

        if (matched.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Metinde tanınan bir Fujifilm tarif parametresi bulunamadı.")
            )
        }

        val recipe = Recipe(
            name = name,
            author = "Metinden İçe Aktarıldı",
            description = "Metin ayrıştırıcı ile ${matched.size} parametre okundu.",
            category = if (filmSim.isMonochrome) RecipeCategory.MONOCHROME else RecipeCategory.DAILY,
            filmSimulation = filmSim,
            monochromaticColorWC = monoWc,
            monochromaticColorMG = monoMg,
            grainRoughness = grainRoughness,
            grainSize = grainSize,
            colorChromeEffect = colorChrome,
            colorChromeFxBlue = colorChromeBlue,
            smoothSkinEffect = smoothSkin,
            whiteBalanceMode = wbMode,
            whiteBalanceKelvin = wbKelvin,
            wbShiftRed = wbRed,
            wbShiftBlue = wbBlue,
            dynamicRange = dynamicRange,
            dRangePriority = dRangePriority,
            highlightTone = highlight,
            shadowTone = shadow,
            color = color,
            sharpness = sharpness,
            highIsoNr = highIsoNr,
            clarity = clarity,
            isoNote = isoNote,
            exposureCompNote = expCompNote
        )
        return Result.success(ParseResult(recipe = recipe, matchedFields = matched))
    }

    private fun looksLikeParameterLine(line: String): Boolean {
        val l = line.lowercase(Locale.US)
        return l.startsWith("film") || l.startsWith("dynamic") || l.startsWith("grain") ||
            l.startsWith("white") || l.startsWith("wb") || l.startsWith("highlight") ||
            l.startsWith("shadow") || l.startsWith("color") || l.startsWith("sharp") ||
            l.startsWith("clarity") || l.startsWith("iso")
    }

    private fun parseFilmSimulation(text: String): FilmSimulation? = when {
        "reala" in text -> FilmSimulation.REALA_ACE
        "nostalgic" in text -> FilmSimulation.NOSTALGIC_NEG
        "classic neg" in text || "classic negative" in text -> FilmSimulation.CLASSIC_NEG
        "classic chrome" in text -> FilmSimulation.CLASSIC_CHROME
        "bleach" in text -> FilmSimulation.ETERNA_BLEACH_BYPASS
        "eterna" in text -> FilmSimulation.ETERNA
        "pro neg. hi" in text || "pro neg hi" in text || "pro negative hi" in text -> FilmSimulation.PRO_NEG_HI
        "pro neg. std" in text || "pro neg std" in text || "pro negative std" in text -> FilmSimulation.PRO_NEG_STD
        "acros" in text && ("+r" in text || "red" in text || " r " in text) -> FilmSimulation.ACROS_R
        "acros" in text && ("+ye" in text || "yellow" in text || " ye" in text) -> FilmSimulation.ACROS_YE
        "acros" in text && ("+g" in text || "green" in text || " g " in text) -> FilmSimulation.ACROS_G
        "acros" in text -> FilmSimulation.ACROS
        "mono" in text && ("+r" in text || "red" in text) -> FilmSimulation.MONOCHROME_R
        "mono" in text && ("+ye" in text || "yellow" in text) -> FilmSimulation.MONOCHROME_YE
        "mono" in text && ("+g" in text || "green" in text) -> FilmSimulation.MONOCHROME_G
        "mono" in text -> FilmSimulation.MONOCHROME
        "sepia" in text -> FilmSimulation.SEPIA
        "velvia" in text -> FilmSimulation.VELVIA
        "astia" in text -> FilmSimulation.ASTIA
        "provia" in text || "standard" in text -> FilmSimulation.PROVIA
        else -> null
    }

    private fun parseEffectStrength(text: String): EffectStrength = when {
        "strong" in text || "güçlü" in text -> EffectStrength.STRONG
        "weak" in text || "zayıf" in text -> EffectStrength.WEAK
        else -> EffectStrength.OFF
    }

    private fun parseWhiteBalance(text: String): Pair<WhiteBalanceMode, Int?> {
        val kelvinMatch = Regex("""(\d{4,5})\s*k\b""", RegexOption.IGNORE_CASE).find(text)
        if (kelvinMatch != null) {
            val k = kelvinMatch.groupValues[1].toIntOrNull()?.coerceIn(2500, 10000)
            if (k != null) return WhiteBalanceMode.KELVIN to ((k / 100) * 100)
        }
        val mode = when {
            "white priority" in text || "awb-w" in text || "beyaz öncel" in text -> WhiteBalanceMode.AUTO_WHITE
            "ambience" in text || "awb-a" in text || "ortam öncel" in text -> WhiteBalanceMode.AUTO_AMBIENCE
            "daylight" in text || "gün ışığı" in text -> WhiteBalanceMode.DAYLIGHT
            "shade" in text || "gölge" in text -> WhiteBalanceMode.SHADE
            "fluorescent 1" in text || "fl1" in text || "floresan 1" in text -> WhiteBalanceMode.FLUORESCENT_1
            "fluorescent 2" in text || "fl2" in text || "floresan 2" in text -> WhiteBalanceMode.FLUORESCENT_2
            "fluorescent 3" in text || "fl3" in text || "floresan 3" in text -> WhiteBalanceMode.FLUORESCENT_3
            "fluorescent" in text || "floresan" in text -> WhiteBalanceMode.FLUORESCENT_1
            "incandescent" in text || "akkor" in text || "tungsten" in text -> WhiteBalanceMode.INCANDESCENT
            "underwater" in text || "su altı" in text -> WhiteBalanceMode.UNDERWATER
            else -> WhiteBalanceMode.AUTO
        }
        return mode to null
    }

    private fun parseWbShift(text: String): Pair<Int?, Int?> {
        // Matches: "+2 Red & -4 Blue", "R:+2 B:-4", "+3R, -5B", "R +2 / B -4"
        val rFirst = Regex("""([+-]?\d+)\s*(?:red|r)\b""", RegexOption.IGNORE_CASE).find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
        val rSecond = Regex("""\b(?:red|r)\s*[:=]?\s*([+-]?\d+)""", RegexOption.IGNORE_CASE).find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
        val bFirst = Regex("""([+-]?\d+)\s*(?:blue|b)\b""", RegexOption.IGNORE_CASE).find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
        val bSecond = Regex("""\b(?:blue|b)\s*[:=]?\s*([+-]?\d+)""", RegexOption.IGNORE_CASE).find(text)
            ?.groupValues?.get(1)?.toIntOrNull()
        return (rFirst ?: rSecond) to (bFirst ?: bSecond)
    }

    private fun parseSignedFloat(text: String): Float? =
        Regex("""([+-]?\d+(?:[.,]\d+)?)""").find(text)
            ?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()

    private fun parseSignedInt(text: String): Int? =
        Regex("""([+-]?\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull()

    private fun snapHalfStep(value: Float): Float = (value * 2f).roundToInt() / 2f
}
