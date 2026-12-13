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
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

fun ByteArray.toHexString(separator: String = " "): String =
    joinToString(separator) { "%02X".format(it.toInt() and 0xFF) }

/**
 * Low-level Fujifilm X-T5 PTP/USB (ISO 15740) and PTP/IP (TCP port 55740) protocol codec.
 */
object FujifilmPtpProtocol {

    // PTP/USB Container Types (12-byte LE header: length u32, type u16, code u16, txId u32)
    const val CONTAINER_TYPE_COMMAND = 0x0001
    const val CONTAINER_TYPE_DATA = 0x0002
    const val CONTAINER_TYPE_RESPONSE = 0x0003
    const val CONTAINER_TYPE_EVENT = 0x0004

    const val USB_HEADER_SIZE = 12
    const val MAX_PTP_PARAMS = 5

    // PTP/IP Constants (TCP port 55740)
    const val PTPIP_PORT = 55740
    const val PTPIP_PROTOCOL_VERSION = 0x00010000

    const val PTPIP_INIT_COMMAND_REQUEST = 0x00000001
    const val PTPIP_INIT_COMMAND_ACK = 0x00000002
    const val PTPIP_INIT_EVENT_REQUEST = 0x00000003
    const val PTPIP_INIT_EVENT_ACK = 0x00000004
    const val PTPIP_INIT_FAIL = 0x00000005
    const val PTPIP_CMD_REQUEST = 0x00000006
    const val PTPIP_CMD_RESPONSE = 0x00000007
    const val PTPIP_EVENT = 0x00000008
    const val PTPIP_START_DATA = 0x00000009
    const val PTPIP_DATA = 0x0000000A
    const val PTPIP_CANCEL_TRANSACTION = 0x0000000B
    const val PTPIP_END_DATA = 0x0000000C
    const val PTPIP_PING = 0x0000000D
    const val PTPIP_PONG = 0x0000000E

    // Standard & Fujifilm Vendor PTP Operation Codes
    const val OP_GET_DEVICE_INFO = 0x1001
    const val OP_OPEN_SESSION = 0x1002
    const val OP_CLOSE_SESSION = 0x1003
    const val OP_GET_OBJECT = 0x1009
    const val OP_INITIATE_CAPTURE = 0x100E
    const val OP_GET_DEVICE_PROP_DESC = 0x1014
    const val OP_GET_DEVICE_PROP_VALUE = 0x1015
    const val OP_SET_DEVICE_PROP_VALUE = 0x1016
    const val OP_FUJI_RAW_CONV_INIT = 0x900C
    const val OP_FUJI_RAW_CONV_EXEC = 0x900D
    const val OP_FUJI_BACKUP_RESTORE = 0x9014
    const val OP_FUJI_GET_LIVE_VIEW = 0x902C

    // Standard PTP Exposure & Fujifilm Live View Properties (ISO 15740)
    const val PROP_F_NUMBER = 0x5007
    const val PROP_EXPOSURE_TIME = 0x500D
    const val PROP_EXPOSURE_INDEX = 0x500F
    const val PROP_EXPOSURE_BIAS = 0x5010
    const val PROP_FUJI_LIVE_VIEW_ENABLE = 0xD221

    fun extractJpegSlice(payload: ByteArray): ByteArray? {
        if (payload.size < 4) return null
        var start = -1
        for (i in 0 until payload.size - 1) {
            if ((payload[i].toInt() and 0xFF) == 0xFF && (payload[i + 1].toInt() and 0xFF) == 0xD8) {
                start = i
                break
            }
        }
        if (start < 0) return null
        var end = -1
        for (i in payload.size - 2 downTo start + 2) {
            if ((payload[i].toInt() and 0xFF) == 0xFF && (payload[i + 1].toInt() and 0xFF) == 0xD9) {
                end = i + 2
                break
            }
        }
        return if (end > start) payload.copyOfRange(start, end) else payload.copyOfRange(start, payload.size)
    }

    // Standard PTP Response Codes
    const val RESP_OK = 0x2001
    const val RESP_GENERAL_ERROR = 0x2002
    const val RESP_SESSION_NOT_OPEN = 0x2003
    const val RESP_INVALID_TRANSACTION_ID = 0x2004
    const val RESP_OPERATION_NOT_SUPPORTED = 0x2005
    const val RESP_PARAMETER_NOT_SUPPORTED = 0x2006
    const val RESP_INCOMPLETE_TRANSFER = 0x2007
    const val RESP_DEVICE_PROP_NOT_SUPPORTED = 0x200A
    const val RESP_DEVICE_BUSY = 0x2019
    const val RESP_INVALID_DEVICE_PROP_FORMAT = 0x201B
    const val RESP_INVALID_DEVICE_PROP_VALUE = 0x201C
    const val RESP_INVALID_PARAMETER = 0x201D
    const val RESP_SESSION_ALREADY_OPEN = 0x201E

    // Fujifilm X-T5 / X100VI Custom Slot PTP Device Property Codes (aligned with FilmKit / smirnov.im)
    const val PROP_FILM_SIMULATION = 0xD001
    const val PROP_CUSTOM_SLOT_CURSOR = 0xD18C
    const val PROP_CUSTOM_SLOT_NAME = 0xD18D
    const val PROP_SLOT_FILM_SIM = 0xD18E
    const val PROP_SLOT_GRAIN_ROUGHNESS = 0xD18F
    const val PROP_SLOT_COLOR_CHROME = 0xD190
    const val PROP_SLOT_WB_MODE = 0xD191
    const val PROP_SLOT_WB_KELVIN = 0xD192
    const val PROP_SLOT_DYNAMIC_RANGE = 0xD193
    const val PROP_SLOT_HIGHLIGHT_TONE = 0xD194
    const val PROP_SLOT_SHADOW_TONE = 0xD195
    const val PROP_SLOT_COLOR = 0xD196
    const val PROP_SLOT_SHARPNESS = 0xD197
    const val PROP_SLOT_HIGH_ISO_NR = 0xD198
    const val PROP_SLOT_CLARITY = 0xD199
    const val PROP_SLOT_GRAIN_SIZE = 0xD19A
    const val PROP_SLOT_COLOR_CHROME_BLUE = 0xD19B
    const val PROP_SLOT_SMOOTH_SKIN = 0xD19C
    const val PROP_SLOT_WB_SHIFT_RED = 0xD19D
    const val PROP_SLOT_WB_SHIFT_BLUE = 0xD19E
    const val PROP_SLOT_DRANGE_PRIORITY = 0xD19F
    const val PROP_SLOT_MONOCHROME_WC = 0xD1A0
    const val PROP_SLOT_MONOCHROME_MG = 0xD1A1

    /**
     * Ordered list of all per-slot recipe properties for C1..C7.
     */
    val ALL_SLOT_RECIPE_PROPERTIES: List<Int> = listOf(
        PROP_CUSTOM_SLOT_NAME,
        PROP_SLOT_FILM_SIM,
        PROP_SLOT_GRAIN_ROUGHNESS,
        PROP_SLOT_COLOR_CHROME,
        PROP_SLOT_WB_MODE,
        PROP_SLOT_WB_KELVIN,
        PROP_SLOT_DYNAMIC_RANGE,
        PROP_SLOT_HIGHLIGHT_TONE,
        PROP_SLOT_SHADOW_TONE,
        PROP_SLOT_COLOR,
        PROP_SLOT_SHARPNESS,
        PROP_SLOT_HIGH_ISO_NR,
        PROP_SLOT_CLARITY,
        PROP_SLOT_GRAIN_SIZE,
        PROP_SLOT_COLOR_CHROME_BLUE,
        PROP_SLOT_SMOOTH_SKIN,
        PROP_SLOT_WB_SHIFT_RED,
        PROP_SLOT_WB_SHIFT_BLUE,
        PROP_SLOT_DRANGE_PRIORITY,
        PROP_SLOT_MONOCHROME_WC,
        PROP_SLOT_MONOCHROME_MG
    )

    data class UsbPtpPacket(
        val length: Int,
        val type: Int,
        val code: Int,
        val transactionId: Int,
        val params: List<Int>,
        val payload: ByteArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is UsbPtpPacket) return false
            return length == other.length &&
                type == other.type &&
                code == other.code &&
                transactionId == other.transactionId &&
                params == other.params &&
                payload.contentEquals(other.payload)
        }

        override fun hashCode(): Int {
            var result = length
            result = 31 * result + type
            result = 31 * result + code
            result = 31 * result + transactionId
            result = 31 * result + params.hashCode()
            result = 31 * result + payload.contentHashCode()
            return result
        }
    }

    data class PtpIpPacket(
        val length: Int,
        val packetType: Int,
        val body: ByteArray
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PtpIpPacket) return false
            return length == other.length &&
                packetType == other.packetType &&
                body.contentEquals(other.body)
        }

        override fun hashCode(): Int {
            var result = length
            result = 31 * result + packetType
            result = 31 * result + body.contentHashCode()
            return result
        }
    }

    data class PtpIpInitAck(
        val connectionNumber: Int,
        val cameraGuid: ByteArray,
        val cameraName: String,
        val protocolVersion: Int
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PtpIpInitAck) return false
            return connectionNumber == other.connectionNumber &&
                cameraGuid.contentEquals(other.cameraGuid) &&
                cameraName == other.cameraName &&
                protocolVersion == other.protocolVersion
        }

        override fun hashCode(): Int {
            var result = connectionNumber
            result = 31 * result + cameraGuid.contentHashCode()
            result = 31 * result + cameraName.hashCode()
            result = 31 * result + protocolVersion
            return result
        }
    }

    data class PtpIpCmdResponse(
        val responseCode: Int,
        val transactionId: Int,
        val params: List<Int>
    )

    data class PtpDeviceInfo(
        val standardVersion: Int,
        val vendorExtensionId: Int,
        val vendorExtensionVersion: Int,
        val vendorExtensionDesc: String,
        val operationsSupported: Set<Int>,
        val devicePropertiesSupported: Set<Int>,
        val manufacturer: String,
        val model: String,
        val deviceVersion: String,
        val serialNumber: String
    )

    fun operationName(opCode: Int): String = when (opCode) {
        OP_GET_DEVICE_INFO -> "GetDeviceInfo"
        OP_OPEN_SESSION -> "OpenSession"
        OP_CLOSE_SESSION -> "CloseSession"
        OP_GET_DEVICE_PROP_DESC -> "GetDevicePropDesc"
        OP_GET_DEVICE_PROP_VALUE -> "GetDevicePropValue"
        OP_SET_DEVICE_PROP_VALUE -> "SetDevicePropValue"
        OP_FUJI_RAW_CONV_INIT -> "FujiRawConvInit"
        OP_FUJI_RAW_CONV_EXEC -> "FujiRawConvExec"
        OP_FUJI_BACKUP_RESTORE -> "FujiBackupRestore"
        else -> "Op(0x%04X)".format(opCode)
    }

    fun propertyName(propCode: Int): String = when (propCode) {
        PROP_FILM_SIMULATION -> "FilmSimulation"
        PROP_CUSTOM_SLOT_CURSOR -> "CustomSlotCursor"
        PROP_CUSTOM_SLOT_NAME -> "CustomSlotName"
        PROP_SLOT_FILM_SIM -> "SlotFilmSim"
        PROP_SLOT_MONOCHROME_WC -> "SlotMonoWC"
        PROP_SLOT_MONOCHROME_MG -> "SlotMonoMG"
        PROP_SLOT_GRAIN_ROUGHNESS -> "SlotGrainRoughness"
        PROP_SLOT_GRAIN_SIZE -> "SlotGrainSize"
        PROP_SLOT_COLOR_CHROME -> "SlotColorChrome"
        PROP_SLOT_COLOR_CHROME_BLUE -> "SlotColorChromeBlue"
        PROP_SLOT_SMOOTH_SKIN -> "SlotSmoothSkin"
        PROP_SLOT_WB_MODE -> "SlotWBMode"
        PROP_SLOT_WB_KELVIN -> "SlotWBKelvin"
        PROP_SLOT_WB_SHIFT_RED -> "SlotWBShiftRed"
        PROP_SLOT_WB_SHIFT_BLUE -> "SlotWBShiftBlue"
        PROP_SLOT_DYNAMIC_RANGE -> "SlotDynamicRange"
        PROP_SLOT_DRANGE_PRIORITY -> "SlotDRangePriority"
        PROP_SLOT_HIGHLIGHT_TONE -> "SlotHighlightTone"
        PROP_SLOT_SHADOW_TONE -> "SlotShadowTone"
        PROP_SLOT_COLOR -> "SlotColor"
        PROP_SLOT_SHARPNESS -> "SlotSharpness"
        PROP_SLOT_HIGH_ISO_NR -> "SlotHighIsoNR"
        PROP_SLOT_CLARITY -> "SlotClarity"
        else -> "Prop(0x%04X)".format(propCode)
    }

    fun responseCodeName(code: Int): String = when (code) {
        RESP_OK -> "OK"
        RESP_GENERAL_ERROR -> "GeneralError"
        RESP_SESSION_NOT_OPEN -> "SessionNotOpen"
        RESP_INVALID_TRANSACTION_ID -> "InvalidTransactionID"
        RESP_OPERATION_NOT_SUPPORTED -> "OperationNotSupported"
        RESP_PARAMETER_NOT_SUPPORTED -> "ParameterNotSupported"
        RESP_INCOMPLETE_TRANSFER -> "IncompleteTransfer"
        RESP_DEVICE_PROP_NOT_SUPPORTED -> "DevicePropNotSupported"
        RESP_DEVICE_BUSY -> "DeviceBusy"
        RESP_INVALID_DEVICE_PROP_FORMAT -> "InvalidDevicePropFormat"
        RESP_INVALID_DEVICE_PROP_VALUE -> "InvalidDevicePropValue"
        RESP_INVALID_PARAMETER -> "InvalidParameter"
        RESP_SESSION_ALREADY_OPEN -> "SessionAlreadyOpen"
        else -> "Resp(0x%04X)".format(code)
    }

    // -------------------------------------------------------------------------
    // PTP String & Scalar Binary Codecs
    // -------------------------------------------------------------------------

    /**
     * Encodes a standard ISO 15740 PTP string:
     * 1-byte unsigned character count (including UTF-16LE null terminator) followed by UTF-16LE chars.
     */
    fun encodePtpString(text: String): ByteArray {
        if (text.isEmpty()) return byteArrayOf(0x00)
        val clipped = text.take(254)
        val charCountWithNull = clipped.length + 1
        val out = ByteArray(1 + charCountWithNull * 2)
        out[0] = (charCountWithNull and 0xFF).toByte()
        var offset = 1
        for (ch in clipped) {
            val code = ch.code
            out[offset++] = (code and 0xFF).toByte()
            out[offset++] = ((code ushr 8) and 0xFF).toByte()
        }
        out[offset++] = 0x00
        out[offset] = 0x00
        return out
    }

    /**
     * Decodes a standard ISO 15740 PTP string (length-prefixed UTF-16LE with null terminator).
     */
    fun decodePtpString(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val numChars = bytes[0].toInt() and 0xFF
        if (numChars == 0) return ""
        val availablePairs = (bytes.size - 1) / 2
        val count = minOf(numChars, availablePairs)
        val sb = StringBuilder(count)
        var offset = 1
        for (i in 0 until count) {
            val lo = bytes[offset++].toInt() and 0xFF
            val hi = bytes[offset++].toInt() and 0xFF
            val code = lo or (hi shl 8)
            if (code == 0) break
            sb.append(code.toChar())
        }
        return sb.toString()
    }

    /**
     * X-T5 stores Highlight/Shadow tone (-2.0..+4.0 in 0.5 steps) as signed int16 (value * 10 => -20..+40).
     */
    fun encodeToneHalfStep(value: Float): Int {
        val snappedHalfSteps = (value.coerceIn(-2.0f, 4.0f) * 2f).roundToInt()
        return (snappedHalfSteps * 5).coerceIn(-20, 40)
    }

    /**
     * Decodes X-T5 Highlight/Shadow tone raw value (-20..+40 or unsigned 16-bit two's complement) into Float.
     */
    fun decodeToneHalfStep(raw: Int): Float {
        val signed = raw.toShort().toInt()
        return signed / 10f
    }

    fun encodeUInt16Le(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte()
    )

    fun encodeInt16Le(value: Int): ByteArray = encodeUInt16Le(value)

    fun encodeUInt32Le(value: Int): ByteArray = byteArrayOf(
        (value and 0xFF).toByte(),
        ((value ushr 8) and 0xFF).toByte(),
        ((value ushr 16) and 0xFF).toByte(),
        ((value ushr 24) and 0xFF).toByte()
    )

    fun decodeUInt16Le(bytes: ByteArray, offset: Int = 0): Int {
        if (offset + 1 >= bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    fun decodeInt16Le(bytes: ByteArray, offset: Int = 0): Int =
        decodeUInt16Le(bytes, offset).toShort().toInt()

    fun decodeUInt32Le(bytes: ByteArray, offset: Int = 0): Int {
        if (offset + 3 >= bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun decodeUnsignedProp(bytes: ByteArray): Int = when {
        bytes.isEmpty() -> 0
        bytes.size == 1 -> bytes[0].toInt() and 0xFF
        bytes.size < 4 -> decodeUInt16Le(bytes)
        else -> decodeUInt32Le(bytes)
    }

    private fun decodeSignedProp(bytes: ByteArray): Int = when {
        bytes.isEmpty() -> 0
        bytes.size == 1 -> bytes[0].toInt()
        bytes.size < 4 -> decodeInt16Le(bytes)
        else -> decodeUInt32Le(bytes)
    }

    // -------------------------------------------------------------------------
    // Recipe <-> PTP Device Property Map Encoding/Decoding
    // -------------------------------------------------------------------------

    fun encodeRecipeToPropertyMap(recipe: Recipe): LinkedHashMap<Int, ByteArray> {
        val map = LinkedHashMap<Int, ByteArray>(22)
        map[PROP_CUSTOM_SLOT_NAME] = encodePtpString(recipe.cameraSlotSafeName())
        map[PROP_SLOT_FILM_SIM] = encodeUInt16Le(recipe.filmSimulation.ptpCode)
        map[PROP_SLOT_MONOCHROME_WC] = encodeInt16Le(recipe.monochromaticColorWC.coerceIn(-18, 18))
        map[PROP_SLOT_MONOCHROME_MG] = encodeInt16Le(recipe.monochromaticColorMG.coerceIn(-18, 18))
        map[PROP_SLOT_GRAIN_ROUGHNESS] = encodeUInt16Le(recipe.grainRoughness.ptpCode)
        map[PROP_SLOT_GRAIN_SIZE] = encodeUInt16Le(recipe.grainSize.ptpCode)
        map[PROP_SLOT_COLOR_CHROME] = encodeUInt16Le(recipe.colorChromeEffect.ptpCode)
        map[PROP_SLOT_COLOR_CHROME_BLUE] = encodeUInt16Le(recipe.colorChromeFxBlue.ptpCode)
        map[PROP_SLOT_SMOOTH_SKIN] = encodeUInt16Le(recipe.smoothSkinEffect.ptpCode)
        map[PROP_SLOT_WB_MODE] = encodeUInt16Le(recipe.whiteBalanceMode.ptpCode)
        map[PROP_SLOT_WB_KELVIN] = encodeUInt16Le(recipe.whiteBalanceKelvin.coerceIn(2500, 10000))
        map[PROP_SLOT_WB_SHIFT_RED] = encodeInt16Le(recipe.wbShiftRed.coerceIn(-9, 9))
        map[PROP_SLOT_WB_SHIFT_BLUE] = encodeInt16Le(recipe.wbShiftBlue.coerceIn(-9, 9))
        map[PROP_SLOT_DYNAMIC_RANGE] = encodeUInt16Le(recipe.dynamicRange.ptpCode)
        map[PROP_SLOT_DRANGE_PRIORITY] = encodeUInt16Le(recipe.dRangePriority.ptpCode)
        map[PROP_SLOT_HIGHLIGHT_TONE] = encodeInt16Le(encodeToneHalfStep(recipe.highlightTone))
        map[PROP_SLOT_SHADOW_TONE] = encodeInt16Le(encodeToneHalfStep(recipe.shadowTone))
        map[PROP_SLOT_COLOR] = encodeInt16Le(recipe.color.coerceIn(-4, 4))
        map[PROP_SLOT_SHARPNESS] = encodeInt16Le(recipe.sharpness.coerceIn(-4, 4))
        map[PROP_SLOT_HIGH_ISO_NR] = encodeInt16Le(recipe.highIsoNr.coerceIn(-4, 4))
        map[PROP_SLOT_CLARITY] = encodeInt16Le(recipe.clarity.coerceIn(-5, 5))
        return map
    }

    fun decodeRecipeFromPropertyMap(slot: CameraSlot, props: Map<Int, ByteArray>): Recipe {
        val rawName = props[PROP_CUSTOM_SLOT_NAME]?.let(::decodePtpString)?.trim().orEmpty()
        val filmSimCode = props[PROP_SLOT_FILM_SIM]?.let(::decodeUnsignedProp)
            ?: props[PROP_FILM_SIMULATION]?.let(::decodeUnsignedProp)
            ?: FilmSimulation.PROVIA.ptpCode
        val filmSim = FilmSimulation.fromPtpCode(filmSimCode)

        val monoWc = props[PROP_SLOT_MONOCHROME_WC]?.let(::decodeSignedProp)?.coerceIn(-18, 18) ?: 0
        val monoMg = props[PROP_SLOT_MONOCHROME_MG]?.let(::decodeSignedProp)?.coerceIn(-18, 18) ?: 0
        val grainRoughness = props[PROP_SLOT_GRAIN_ROUGHNESS]?.let {
            GrainRoughness.fromPtpCode(decodeUnsignedProp(it))
        } ?: GrainRoughness.OFF
        val grainSize = props[PROP_SLOT_GRAIN_SIZE]?.let {
            GrainSize.fromPtpCode(decodeUnsignedProp(it))
        } ?: GrainSize.SMALL
        val colorChrome = props[PROP_SLOT_COLOR_CHROME]?.let {
            EffectStrength.fromPtpCode(decodeUnsignedProp(it))
        } ?: EffectStrength.OFF
        val colorChromeBlue = props[PROP_SLOT_COLOR_CHROME_BLUE]?.let {
            EffectStrength.fromPtpCode(decodeUnsignedProp(it))
        } ?: EffectStrength.OFF
        val smoothSkin = props[PROP_SLOT_SMOOTH_SKIN]?.let {
            EffectStrength.fromPtpCode(decodeUnsignedProp(it))
        } ?: EffectStrength.OFF

        val wbMode = props[PROP_SLOT_WB_MODE]?.let {
            WhiteBalanceMode.fromPtpCode(decodeUnsignedProp(it))
        } ?: WhiteBalanceMode.AUTO
        val wbKelvin = props[PROP_SLOT_WB_KELVIN]?.let(::decodeUnsignedProp)
            ?.takeIf { it in 2500..10000 } ?: 5500
        val wbShiftRed = props[PROP_SLOT_WB_SHIFT_RED]?.let(::decodeSignedProp)?.coerceIn(-9, 9) ?: 0
        val wbShiftBlue = props[PROP_SLOT_WB_SHIFT_BLUE]?.let(::decodeSignedProp)?.coerceIn(-9, 9) ?: 0

        val dynamicRange = props[PROP_SLOT_DYNAMIC_RANGE]?.let {
            DynamicRange.fromPtpCode(decodeUnsignedProp(it))
        } ?: DynamicRange.AUTO
        val dRangePriority = props[PROP_SLOT_DRANGE_PRIORITY]?.let {
            DRangePriority.fromPtpCode(decodeUnsignedProp(it))
        } ?: DRangePriority.OFF

        val highlightTone = props[PROP_SLOT_HIGHLIGHT_TONE]?.let {
            decodeToneHalfStep(decodeSignedProp(it)).coerceIn(-2.0f, 4.0f)
        } ?: 0.0f
        val shadowTone = props[PROP_SLOT_SHADOW_TONE]?.let {
            decodeToneHalfStep(decodeSignedProp(it)).coerceIn(-2.0f, 4.0f)
        } ?: 0.0f
        val color = props[PROP_SLOT_COLOR]?.let(::decodeSignedProp)?.coerceIn(-4, 4) ?: 0
        val sharpness = props[PROP_SLOT_SHARPNESS]?.let(::decodeSignedProp)?.coerceIn(-4, 4) ?: 0
        val highIsoNr = props[PROP_SLOT_HIGH_ISO_NR]?.let(::decodeSignedProp)?.coerceIn(-4, 4) ?: 0
        val clarity = props[PROP_SLOT_CLARITY]?.let(::decodeSignedProp)?.coerceIn(-5, 5) ?: 0

        return Recipe(
            id = "xt5-slot-${slot.code.lowercase()}",
            name = rawName.ifEmpty { "Custom ${slot.code}" },
            author = "X-T5 Kamera",
            description = "${slot.labelTr} üzerinden senkronize edildi",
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
            wbShiftRed = wbShiftRed,
            wbShiftBlue = wbShiftBlue,
            dynamicRange = dynamicRange,
            dRangePriority = dRangePriority,
            highlightTone = highlightTone,
            shadowTone = shadowTone,
            color = color,
            sharpness = sharpness,
            highIsoNr = highIsoNr,
            clarity = clarity
        )
    }

    // -------------------------------------------------------------------------
    // PTP/USB Container Framing
    // -------------------------------------------------------------------------

    fun buildUsbCommandPacket(
        opCode: Int,
        transactionId: Int,
        vararg params: Int
    ): ByteArray {
        require(params.size <= MAX_PTP_PARAMS) { "PTP command supports at most $MAX_PTP_PARAMS parameters" }
        val totalLen = USB_HEADER_SIZE + params.size * 4
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putShort(CONTAINER_TYPE_COMMAND.toShort())
        buf.putShort(opCode.toShort())
        buf.putInt(transactionId)
        for (p in params) {
            buf.putInt(p)
        }
        return buf.array()
    }

    fun buildUsbDataPacket(
        opCode: Int,
        transactionId: Int,
        payload: ByteArray
    ): ByteArray {
        val totalLen = USB_HEADER_SIZE + payload.size
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putShort(CONTAINER_TYPE_DATA.toShort())
        buf.putShort(opCode.toShort())
        buf.putInt(transactionId)
        buf.put(payload)
        return buf.array()
    }

    fun buildUsbResponsePacket(
        responseCode: Int,
        transactionId: Int,
        vararg params: Int
    ): ByteArray {
        require(params.size <= MAX_PTP_PARAMS) { "PTP response supports at most $MAX_PTP_PARAMS parameters" }
        val totalLen = USB_HEADER_SIZE + params.size * 4
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putShort(CONTAINER_TYPE_RESPONSE.toShort())
        buf.putShort(responseCode.toShort())
        buf.putInt(transactionId)
        for (p in params) {
            buf.putInt(p)
        }
        return buf.array()
    }

    fun parseUsbPacket(bytes: ByteArray): UsbPtpPacket? {
        if (bytes.size < USB_HEADER_SIZE) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val length = buf.int
        if (length < USB_HEADER_SIZE) return null
        val type = buf.short.toInt() and 0xFFFF
        val code = buf.short.toInt() and 0xFFFF
        val transactionId = buf.int

        val availableEnd = minOf(length, bytes.size)
        return if (type == CONTAINER_TYPE_DATA) {
            val payload = if (availableEnd > USB_HEADER_SIZE) {
                bytes.copyOfRange(USB_HEADER_SIZE, availableEnd)
            } else {
                ByteArray(0)
            }
            UsbPtpPacket(
                length = length,
                type = type,
                code = code,
                transactionId = transactionId,
                params = emptyList(),
                payload = payload
            )
        } else {
            val paramBytes = availableEnd - USB_HEADER_SIZE
            val paramCount = minOf(paramBytes / 4, MAX_PTP_PARAMS)
            val params = ArrayList<Int>(paramCount)
            repeat(paramCount) {
                params += buf.int
            }
            val remainingStart = USB_HEADER_SIZE + paramCount * 4
            val payload = if (availableEnd > remainingStart) {
                bytes.copyOfRange(remainingStart, availableEnd)
            } else {
                ByteArray(0)
            }
            UsbPtpPacket(
                length = length,
                type = type,
                code = code,
                transactionId = transactionId,
                params = params,
                payload = payload
            )
        }
    }

    // -------------------------------------------------------------------------
    // PTP/IP (TCP Port 55740) Framing
    // -------------------------------------------------------------------------

    fun buildPtpIpInitCommandRequest(
        clientGuid: ByteArray,
        friendlyName: String = "XT5 Recipe Studio",
        protocolVersion: Int = PTPIP_PROTOCOL_VERSION
    ): ByteArray {
        val guid16 = ByteArray(16)
        clientGuid.copyInto(guid16, endIndex = minOf(clientGuid.size, 16))

        val nameChars = friendlyName.take(64)
        val nameUtf16 = ByteArray((nameChars.length + 1) * 2)
        var off = 0
        for (ch in nameChars) {
            val code = ch.code
            nameUtf16[off++] = (code and 0xFF).toByte()
            nameUtf16[off++] = ((code ushr 8) and 0xFF).toByte()
        }
        nameUtf16[off++] = 0x00
        nameUtf16[off] = 0x00

        val totalLen = 8 + 16 + nameUtf16.size + 4
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putInt(PTPIP_INIT_COMMAND_REQUEST)
        buf.put(guid16)
        buf.put(nameUtf16)
        buf.putInt(protocolVersion)
        return buf.array()
    }

    fun buildPtpIpInitEventRequest(connectionNumber: Int): ByteArray {
        val totalLen = 12
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putInt(PTPIP_INIT_EVENT_REQUEST)
        buf.putInt(connectionNumber)
        return buf.array()
    }

    fun buildPtpIpCmdRequest(
        opCode: Int,
        transactionId: Int,
        hasDataToSend: Boolean = false,
        vararg params: Int
    ): ByteArray {
        require(params.size <= MAX_PTP_PARAMS) { "PTP/IP CmdRequest supports at most $MAX_PTP_PARAMS parameters" }
        val totalLen = 8 + 4 + 2 + 4 + params.size * 4
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putInt(PTPIP_CMD_REQUEST)
        buf.putInt(if (hasDataToSend) 2 else 1) // dataPhaseInfo: 1 = none/in, 2 = out
        buf.putShort(opCode.toShort())
        buf.putInt(transactionId)
        for (p in params) {
            buf.putInt(p)
        }
        return buf.array()
    }

    fun buildPtpIpStartData(transactionId: Int, totalDataLength: Long): ByteArray {
        val totalLen = 20
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putInt(PTPIP_START_DATA)
        buf.putInt(transactionId)
        buf.putLong(totalDataLength)
        return buf.array()
    }

    fun buildPtpIpData(transactionId: Int, dataChunk: ByteArray): ByteArray {
        val totalLen = 12 + dataChunk.size
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putInt(PTPIP_DATA)
        buf.putInt(transactionId)
        buf.put(dataChunk)
        return buf.array()
    }

    fun buildPtpIpEndData(transactionId: Int, dataChunk: ByteArray = ByteArray(0)): ByteArray {
        val totalLen = 12 + dataChunk.size
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putInt(PTPIP_END_DATA)
        buf.putInt(transactionId)
        if (dataChunk.isNotEmpty()) {
            buf.put(dataChunk)
        }
        return buf.array()
    }

    fun buildPtpIpCmdResponse(
        responseCode: Int,
        transactionId: Int,
        vararg params: Int
    ): ByteArray {
        require(params.size <= MAX_PTP_PARAMS)
        val totalLen = 8 + 2 + 4 + params.size * 4
        val buf = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(totalLen)
        buf.putInt(PTPIP_CMD_RESPONSE)
        buf.putShort(responseCode.toShort())
        buf.putInt(transactionId)
        for (p in params) {
            buf.putInt(p)
        }
        return buf.array()
    }

    fun parsePtpIpPacket(bytes: ByteArray): PtpIpPacket? {
        if (bytes.size < 8) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val length = buf.int
        val packetType = buf.int
        if (length < 8) return null
        val availableEnd = minOf(length, bytes.size)
        val body = if (availableEnd > 8) bytes.copyOfRange(8, availableEnd) else ByteArray(0)
        return PtpIpPacket(length = length, packetType = packetType, body = body)
    }

    fun readPtpIpPacket(input: InputStream, maxPacketBytes: Int = 4 * 1024 * 1024): PtpIpPacket {
        val lenBytes = readExact(input, 4)
        val length = decodeUInt32Le(lenBytes, 0)
        if (length < 8 || length > maxPacketBytes) {
            throw IllegalStateException("Geçersiz PTP/IP paket uzunluğu: $length")
        }
        val rest = readExact(input, length - 4)
        val packetType = decodeUInt32Le(rest, 0)
        val body = if (rest.size > 4) rest.copyOfRange(4, rest.size) else ByteArray(0)
        return PtpIpPacket(length = length, packetType = packetType, body = body)
    }

    fun parsePtpIpInitAck(packet: PtpIpPacket): PtpIpInitAck? {
        if (packet.packetType != PTPIP_INIT_COMMAND_ACK || packet.body.size < 22) return null
        val body = packet.body
        val connNum = decodeUInt32Le(body, 0)
        val guid = body.copyOfRange(4, 20)
        var offset = 20
        val nameSb = StringBuilder()
        while (offset + 1 < body.size) {
            val ch = decodeUInt16Le(body, offset)
            offset += 2
            if (ch == 0) break
            nameSb.append(ch.toChar())
        }
        val version = if (offset + 4 <= body.size) decodeUInt32Le(body, offset) else PTPIP_PROTOCOL_VERSION
        return PtpIpInitAck(
            connectionNumber = connNum,
            cameraGuid = guid,
            cameraName = nameSb.toString(),
            protocolVersion = version
        )
    }

    fun parsePtpIpCmdResponse(packet: PtpIpPacket): PtpIpCmdResponse? {
        if (packet.packetType != PTPIP_CMD_RESPONSE || packet.body.size < 6) return null
        val buf = ByteBuffer.wrap(packet.body).order(ByteOrder.LITTLE_ENDIAN)
        val respCode = buf.short.toInt() and 0xFFFF
        val txId = buf.int
        val paramCount = minOf((packet.body.size - 6) / 4, MAX_PTP_PARAMS)
        val params = ArrayList<Int>(paramCount)
        repeat(paramCount) {
            params += buf.int
        }
        return PtpIpCmdResponse(responseCode = respCode, transactionId = txId, params = params)
    }

    // -------------------------------------------------------------------------
    // Standard PTP DeviceInfo Dataset Parser
    // -------------------------------------------------------------------------

    fun parseDeviceInfo(bytes: ByteArray): PtpDeviceInfo? {
        if (bytes.size < 16) return null
        return try {
            var offset = 0
            fun readU16(): Int {
                if (offset + 2 > bytes.size) throw EOFException()
                val v = decodeUInt16Le(bytes, offset)
                offset += 2
                return v
            }

            fun readU32(): Int {
                if (offset + 4 > bytes.size) throw EOFException()
                val v = decodeUInt32Le(bytes, offset)
                offset += 4
                return v
            }

            fun readString(): String {
                if (offset >= bytes.size) return ""
                val count = bytes[offset].toInt() and 0xFF
                val byteLen = 1 + count * 2
                if (offset + byteLen > bytes.size) {
                    val str = decodePtpString(bytes.copyOfRange(offset, bytes.size))
                    offset = bytes.size
                    return str
                }
                val str = decodePtpString(bytes.copyOfRange(offset, offset + byteLen))
                offset += byteLen
                return str
            }

            fun readU16Array(): Set<Int> {
                val count = readU32().coerceIn(0, 4096)
                val set = LinkedHashSet<Int>(count)
                repeat(count) {
                    if (offset + 2 <= bytes.size) {
                        set += readU16()
                    }
                }
                return set
            }

            val standardVersion = readU16()
            val vendorExtensionId = readU32()
            val vendorExtensionVersion = readU16()
            val vendorExtensionDesc = readString()
            readU16() // functionalMode
            val operations = readU16Array()
            readU16Array() // eventsSupported
            val properties = readU16Array()
            readU16Array() // captureFormats
            readU16Array() // imageFormats
            val manufacturer = readString()
            val model = readString()
            val deviceVersion = readString()
            val serialNumber = readString()

            PtpDeviceInfo(
                standardVersion = standardVersion,
                vendorExtensionId = vendorExtensionId,
                vendorExtensionVersion = vendorExtensionVersion,
                vendorExtensionDesc = vendorExtensionDesc,
                operationsSupported = operations,
                devicePropertiesSupported = properties,
                manufacturer = manufacturer,
                model = model,
                deviceVersion = deviceVersion,
                serialNumber = serialNumber
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Builds a synthetic standard PTP DeviceInfo binary dataset (useful for simulator and unit tests).
     */
    fun buildDeviceInfoDataset(
        manufacturer: String = "FUJIFILM",
        model: String = "X-T5",
        deviceVersion: String = "4.10",
        serialNumber: String = "3A004912",
        operations: List<Int> = listOf(
            OP_GET_DEVICE_INFO,
            OP_OPEN_SESSION,
            OP_CLOSE_SESSION,
            OP_GET_DEVICE_PROP_DESC,
            OP_GET_DEVICE_PROP_VALUE,
            OP_SET_DEVICE_PROP_VALUE,
            OP_FUJI_RAW_CONV_INIT,
            OP_FUJI_RAW_CONV_EXEC,
            OP_FUJI_BACKUP_RESTORE
        ),
        properties: List<Int> = listOf(PROP_FILM_SIMULATION, PROP_CUSTOM_SLOT_CURSOR) + ALL_SLOT_RECIPE_PROPERTIES
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeU16(v: Int) = out.write(encodeUInt16Le(v))
        fun writeU32(v: Int) = out.write(encodeUInt32Le(v))
        fun writeU16Array(items: List<Int>) {
            writeU32(items.size)
            items.forEach(::writeU16)
        }

        writeU16(100) // PTP 1.00
        writeU32(0x00000006) // Microsoft/Fuji PTP extension
        writeU16(100)
        out.write(encodePtpString("FUJIFILM PTP Extension"))
        writeU16(0) // standard functional mode
        writeU16Array(operations)
        writeU16Array(emptyList())
        writeU16Array(properties)
        writeU16Array(emptyList())
        writeU16Array(listOf(0x3801, 0xB103)) // JPEG + RAF
        out.write(encodePtpString(manufacturer))
        out.write(encodePtpString(model))
        out.write(encodePtpString(deviceVersion))
        out.write(encodePtpString(serialNumber))
        return out.toByteArray()
    }

    private fun readExact(input: InputStream, count: Int): ByteArray {
        val buffer = ByteArray(count)
        var readTotal = 0
        while (readTotal < count) {
            val read = input.read(buffer, readTotal, count - readTotal)
            if (read < 0) throw EOFException("PTP/IP akışı beklenmedik şekilde kapandı")
            readTotal += read
        }
        return buffer
    }
}
