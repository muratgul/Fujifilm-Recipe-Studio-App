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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Pure-Kotlin Fujifilm JPEG & RAF EXIF MakerNote parser.
 * Reads Fujifilm MakerNote tags directly from JPEG APP1 EXIF or RAF embedded JPEG preview
 * so users can import recipes from any X-T5 / Fujifilm photo in their phone gallery.
 */
object FujiPhotoExifParser {

    data class PhotoRecipeResult(
        val recipe: Recipe,
        val cameraModel: String?,
        val detectedTagsCount: Int
    )

    fun parseBytes(fileBytes: ByteArray, fileName: String = "Fotoğraf Tarifi"): Result<PhotoRecipeResult> {
        if (fileBytes.size < 32) {
            return Result.failure(IllegalArgumentException("Dosya çok kısa veya okunamadı."))
        }

        // 1. If RAF ("FUJIFILMCCD-RAW "), extract embedded JPEG slice from header offsets 84..91
        val jpegBytes = if (isRafFile(fileBytes)) {
            extractEmbeddedJpegFromRaf(fileBytes)
                ?: return Result.failure(IllegalArgumentException("RAF dosyasında gömülü JPEG önizlemesi bulunamadı."))
        } else {
            fileBytes
        }

        // 2. Locate EXIF APP1 segment ("Exif\0\0") inside JPEG
        val tiffBytes = extractExifTiffBytes(jpegBytes)
            ?: return Result.failure(IllegalArgumentException("Fotoğrafta EXIF verisi bulunamadı."))

        // 3. Parse TIFF IFD0 -> Camera Model (0x0110) & ExifIFD pointer (0x8769)
        val tiffEndian = parseTiffByteOrder(tiffBytes)
            ?: return Result.failure(IllegalArgumentException("Geçersiz TIFF/EXIF başlığı."))
        val ifd0Offset = readU32(tiffBytes, 4, tiffEndian)
        val ifd0 = parseIfd(tiffBytes, ifd0Offset, tiffEndian)
        val model = ifd0[0x0110]?.let { readAscii(tiffBytes, it) }
        val exifIfdOffset = ifd0[0x8769]?.valueOrOffset
            ?: return Result.failure(IllegalArgumentException("EXIF IFD bulunamadı."))

        val exifIfd = parseIfd(tiffBytes, exifIfdOffset, tiffEndian)
        val makerEntry = exifIfd[0x927C]
            ?: return Result.failure(IllegalArgumentException("Fotoğrafta Fujifilm MakerNote bilgisi yok."))

        val makerStart = makerEntry.valueOrOffset
        val makerLen = makerEntry.count
        if (makerStart < 0 || makerStart + 12 > tiffBytes.size || makerLen < 12) {
            return Result.failure(IllegalArgumentException("Fujifilm MakerNote bloğu okunamadı."))
        }
        val makerMagic = String(tiffBytes, makerStart, 8, Charsets.US_ASCII)
        if (makerMagic != "FUJIFILM") {
            return Result.failure(IllegalArgumentException("Bu fotoğraf bir Fujifilm kameradan gelmiyor ($makerMagic)."))
        }

        // Fujifilm MakerNote is always little-endian, offsets relative to makerStart!
        val makerBytes = tiffBytes.copyOfRange(makerStart, minOf(tiffBytes.size, makerStart + makerLen))
        val makerIfdOffset = readU32(makerBytes, 8, ByteOrder.LITTLE_ENDIAN)
        val tags = parseIfd(makerBytes, makerIfdOffset, ByteOrder.LITTLE_ENDIAN)

        if (tags.isEmpty()) {
            return Result.failure(IllegalArgumentException("Fujifilm MakerNote içinde ayar etiketi bulunamadı."))
        }

        val recipe = buildRecipeFromMakerTags(tags, makerBytes, fileName, model)
        return Result.success(
            PhotoRecipeResult(
                recipe = recipe,
                cameraModel = model,
                detectedTagsCount = tags.size
            )
        )
    }

    private fun buildRecipeFromMakerTags(
        tags: Map<Int, IfdEntry>,
        buf: ByteArray,
        fileName: String,
        model: String?
    ): Recipe {
        fun u16(tag: Int): Int? = tags[tag]?.let { it.valueOrOffset and 0xFFFF }
        fun s32(tag: Int): Int? = tags[tag]?.valueOrOffset

        val filmMode = u16(0x1401)
        val satTag = u16(0x1003)

        val filmSim = when (satTag) {
            0x0300 -> FilmSimulation.MONOCHROME
            0x0301 -> FilmSimulation.MONOCHROME_R
            0x0302 -> FilmSimulation.MONOCHROME_YE
            0x0303 -> FilmSimulation.MONOCHROME_G
            0x0310 -> FilmSimulation.SEPIA
            0x0500 -> FilmSimulation.ACROS
            0x0501 -> FilmSimulation.ACROS_R
            0x0502 -> FilmSimulation.ACROS_YE
            0x0503 -> FilmSimulation.ACROS_G
            else -> when (filmMode) {
                0x0000 -> FilmSimulation.PROVIA
                0x0100, 0x0110, 0x0120, 0x0130 -> FilmSimulation.ASTIA
                0x0200, 0x0400 -> FilmSimulation.VELVIA
                0x0500 -> FilmSimulation.PRO_NEG_STD
                0x0501 -> FilmSimulation.PRO_NEG_HI
                0x0600 -> FilmSimulation.CLASSIC_CHROME
                0x0700 -> FilmSimulation.ETERNA
                0x0800 -> FilmSimulation.CLASSIC_NEG
                0x0900 -> FilmSimulation.ETERNA_BLEACH_BYPASS
                0x0A00 -> FilmSimulation.NOSTALGIC_NEG
                0x0B00 -> FilmSimulation.REALA_ACE
                else -> FilmSimulation.PROVIA
            }
        }

        val color = when (satTag) {
            0x0000 -> 0
            0x0080 -> 1
            0x0100 -> 2
            0x00C0 -> 3
            0x00E0 -> 4
            0x0180 -> -1
            0x0200 -> -2
            0x04C0 -> -3
            0x04E0 -> -4
            else -> 0
        }

        val sharpness = when (u16(0x1001)) {
            0x0001 -> -4
            0x0002 -> -3
            0x0003 -> 0
            0x0004 -> 2
            0x0005 -> 4
            0x0082 -> -1
            0x0084 -> 1
            0x8000 -> -2
            0xFFFF -> 3
            else -> 0
        }

        val highIsoNr = when (u16(0x100E)) {
            0x0000 -> 0
            0x0100 -> 2
            0x0180 -> 1
            0x01C0 -> 3
            0x01E0 -> 4
            0x0200 -> -2
            0x0280 -> -1
            0x02C0 -> -3
            0x02E0 -> -4
            else -> 0
        }

        val highlight = s32(0x1041)?.let { (-it / 16.0f).coerceIn(-2.0f, 4.0f) } ?: 0.0f
        val shadow = s32(0x1040)?.let { (-it / 16.0f).coerceIn(-2.0f, 4.0f) } ?: 0.0f
        val clarity = s32(0x100F)?.let { (it / 1000.0f).roundToInt().coerceIn(-5, 5) } ?: 0

        val devDr = u16(0x1403)
        val drSetting = u16(0x1402)
        val dynamicRange = when {
            drSetting == 0x0000 -> DynamicRange.AUTO
            devDr == 400 -> DynamicRange.DR400
            devDr == 200 -> DynamicRange.DR200
            devDr == 100 -> DynamicRange.DR100
            else -> DynamicRange.AUTO
        }

        val dRangePriority = when (u16(0x1443)) {
            0 -> DRangePriority.AUTO
            1 -> when (u16(0x1445)) {
                1 -> DRangePriority.WEAK
                2 -> DRangePriority.STRONG
                else -> DRangePriority.OFF
            }
            else -> DRangePriority.OFF
        }

        val wbMode = when (u16(0x1002)) {
            0x0000 -> WhiteBalanceMode.AUTO
            0x0001 -> WhiteBalanceMode.AUTO_WHITE
            0x0002 -> WhiteBalanceMode.AUTO_AMBIENCE
            0x0100 -> WhiteBalanceMode.DAYLIGHT
            0x0200 -> WhiteBalanceMode.SHADE
            0x0300 -> WhiteBalanceMode.FLUORESCENT_1
            0x0301 -> WhiteBalanceMode.FLUORESCENT_2
            0x0302 -> WhiteBalanceMode.FLUORESCENT_3
            0x0400 -> WhiteBalanceMode.INCANDESCENT
            0x0600 -> WhiteBalanceMode.UNDERWATER
            0x1000 -> WhiteBalanceMode.KELVIN
            else -> WhiteBalanceMode.AUTO
        }
        val wbKelvin = u16(0x1005)?.takeIf { it in 2500..10000 } ?: 5500

        var wbRed = 0
        var wbBlue = 0
        tags[0x100A]?.let { entry ->
            if (entry.count >= 2 && entry.valueOrOffset + 8 <= buf.size) {
                val rRaw = readS32(buf, entry.valueOrOffset, ByteOrder.LITTLE_ENDIAN)
                val bRaw = readS32(buf, entry.valueOrOffset + 4, ByteOrder.LITTLE_ENDIAN)
                wbRed = (rRaw / 20).coerceIn(-9, 9)
                wbBlue = (bRaw / 20).coerceIn(-9, 9)
            }
        }

        val grainRoughness = when (u16(0x1047)) {
            32 -> GrainRoughness.WEAK
            64 -> GrainRoughness.STRONG
            else -> GrainRoughness.OFF
        }
        val grainSize = when (u16(0x104C)) {
            32 -> GrainSize.LARGE
            else -> GrainSize.SMALL
        }
        val colorChrome = when (u16(0x1048)) {
            32 -> EffectStrength.WEAK
            64 -> EffectStrength.STRONG
            else -> EffectStrength.OFF
        }
        val colorChromeBlue = when (u16(0x104E)) {
            32 -> EffectStrength.WEAK
            64 -> EffectStrength.STRONG
            else -> EffectStrength.OFF
        }
        val monoWc = s32(0x1049)?.coerceIn(-18, 18) ?: 0
        val monoMg = s32(0x104B)?.coerceIn(-18, 18) ?: 0

        val baseTitle = fileName.substringBeforeLast('.').take(24).ifBlank { filmSim.displayName }

        return Recipe(
            name = baseTitle,
            author = model ?: "Fujifilm Fotoğraf",
            description = "${model ?: "Fujifilm"} fotoğraf EXIF/MakerNote verisinden okundu.",
            category = if (filmSim.isMonochrome) RecipeCategory.MONOCHROME else RecipeCategory.DAILY,
            filmSimulation = filmSim,
            monochromaticColorWC = monoWc,
            monochromaticColorMG = monoMg,
            grainRoughness = grainRoughness,
            grainSize = grainSize,
            colorChromeEffect = colorChrome,
            colorChromeFxBlue = colorChromeBlue,
            whiteBalanceMode = wbMode,
            whiteBalanceKelvin = wbKelvin,
            wbShiftRed = wbRed,
            wbShiftBlue = wbBlue,
            dynamicRange = dynamicRange,
            dRangePriority = dRangePriority,
            highlightTone = (highlight * 2f).roundToInt() / 2f,
            shadowTone = (shadow * 2f).roundToInt() / 2f,
            color = color,
            sharpness = sharpness,
            highIsoNr = highIsoNr,
            clarity = clarity
        )
    }

    private fun isRafFile(bytes: ByteArray): Boolean =
        bytes.size > 92 && String(bytes, 0, 16, Charsets.US_ASCII) == "FUJIFILMCCD-RAW "

    private fun extractEmbeddedJpegFromRaf(bytes: ByteArray): ByteArray? {
        val offset = ByteBuffer.wrap(bytes, 84, 4).order(ByteOrder.BIG_ENDIAN).int
        val length = ByteBuffer.wrap(bytes, 88, 4).order(ByteOrder.BIG_ENDIAN).int
        if (offset <= 0 || length <= 0 || offset + length > bytes.size) return null
        return bytes.copyOfRange(offset, offset + length)
    }

    private fun extractExifTiffBytes(jpeg: ByteArray): ByteArray? {
        if (jpeg.size < 4 || (jpeg[0].toInt() and 0xFF) != 0xFF || (jpeg[1].toInt() and 0xFF) != 0xD8) {
            return null
        }
        var pos = 2
        while (pos + 4 <= jpeg.size) {
            if ((jpeg[pos].toInt() and 0xFF) != 0xFF) break
            val marker = jpeg[pos + 1].toInt() and 0xFF
            if (marker == 0xDA || marker == 0xD9) break // SOS / EOI
            val segLen = ((jpeg[pos + 2].toInt() and 0xFF) shl 8) or (jpeg[pos + 3].toInt() and 0xFF)
            if (segLen < 2 || pos + 2 + segLen > jpeg.size) break
            if (marker == 0xE1 && segLen >= 10) {
                val hdr = String(jpeg, pos + 4, 6, Charsets.US_ASCII)
                if (hdr == "Exif\u0000\u0000") {
                    return jpeg.copyOfRange(pos + 10, pos + 2 + segLen)
                }
            }
            pos += 2 + segLen
        }
        return null
    }

    private data class IfdEntry(
        val tag: Int,
        val type: Int,
        val count: Int,
        val valueOrOffset: Int
    )

    private fun parseTiffByteOrder(tiff: ByteArray): ByteOrder? {
        if (tiff.size < 8) return null
        return when {
            tiff[0] == 'I'.code.toByte() && tiff[1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
            tiff[0] == 'M'.code.toByte() && tiff[1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
            else -> null
        }
    }

    private fun parseIfd(buf: ByteArray, offset: Int, order: ByteOrder): Map<Int, IfdEntry> {
        if (offset < 0 || offset + 2 > buf.size) return emptyMap()
        val count = readU16(buf, offset, order)
        val result = LinkedHashMap<Int, IfdEntry>(count)
        var pos = offset + 2
        for (i in 0 until count) {
            if (pos + 12 > buf.size) break
            val tag = readU16(buf, pos, order)
            val type = readU16(buf, pos + 2, order)
            val cnt = readU32(buf, pos + 4, order)
            val rawVal = if (type == 3 && cnt == 1) {
                readU16(buf, pos + 8, order)
            } else {
                readS32(buf, pos + 8, order)
            }
            result[tag] = IfdEntry(tag, type, cnt, rawVal)
            pos += 12
        }
        return result
    }

    private fun readAscii(buf: ByteArray, entry: IfdEntry): String? {
        if (entry.count <= 0) return null
        val start = entry.valueOrOffset
        if (start < 0 || start + entry.count > buf.size) return null
        val end = (start until start + entry.count).firstOrNull { buf[it] == 0.toByte() }
            ?: (start + entry.count)
        return String(buf, start, end - start, Charsets.US_ASCII).trim().takeIf { it.isNotEmpty() }
    }

    private fun readU16(buf: ByteArray, offset: Int, order: ByteOrder): Int =
        ByteBuffer.wrap(buf, offset, 2).order(order).short.toInt() and 0xFFFF

    private fun readU32(buf: ByteArray, offset: Int, order: ByteOrder): Int =
        ByteBuffer.wrap(buf, offset, 4).order(order).int

    private fun readS32(buf: ByteArray, offset: Int, order: ByteOrder): Int =
        ByteBuffer.wrap(buf, offset, 4).order(order).int
}
