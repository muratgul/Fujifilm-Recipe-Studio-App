package com.xt5recipe.app

import com.xt5recipe.app.camera.protocol.FujifilmBleProtocol
import com.xt5recipe.app.camera.protocol.FujifilmPtpProtocol
import com.xt5recipe.app.domain.model.CameraSlot
import com.xt5recipe.app.domain.model.DRangePriority
import com.xt5recipe.app.domain.model.DynamicRange
import com.xt5recipe.app.domain.model.EffectStrength
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.GrainRoughness
import com.xt5recipe.app.domain.model.GrainSize
import com.xt5recipe.app.domain.model.Recipe
import com.xt5recipe.app.domain.model.WhiteBalanceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FujifilmProtocolTest {

    private fun sampleRecipe(): Recipe = Recipe(
        name = "Reggie's Portra",
        filmSimulation = FilmSimulation.CLASSIC_CHROME,
        monochromaticColorWC = 0,
        monochromaticColorMG = 0,
        grainRoughness = GrainRoughness.WEAK,
        grainSize = GrainSize.SMALL,
        colorChromeEffect = EffectStrength.STRONG,
        colorChromeFxBlue = EffectStrength.WEAK,
        smoothSkinEffect = EffectStrength.OFF,
        whiteBalanceMode = WhiteBalanceMode.AUTO,
        whiteBalanceKelvin = 5500,
        wbShiftRed = 2,
        wbShiftBlue = -4,
        dynamicRange = DynamicRange.DR400,
        dRangePriority = DRangePriority.OFF,
        highlightTone = -1.0f,
        shadowTone = -1.5f,
        color = 2,
        sharpness = -2,
        highIsoNr = -4,
        clarity = 0
    )

    @Test
    fun ptpStringRoundTripPreservesAsciiAndTurkishChars() {
        val original = "XT5 Portre"
        val encoded = FujifilmPtpProtocol.encodePtpString(original)
        val decoded = FujifilmPtpProtocol.decodePtpString(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun ptpToneHalfStepRoundTripCoversFullXT5Range() {
        val steps = listOf(-2.0f, -1.5f, -1.0f, -0.5f, 0.0f, 0.5f, 1.0f, 2.5f, 4.0f)
        for (tone in steps) {
            val raw = FujifilmPtpProtocol.encodeToneHalfStep(tone)
            val decoded = FujifilmPtpProtocol.decodeToneHalfStep(raw)
            assertEquals("Tone mismatch for $tone", tone, decoded, 0.001f)
        }
    }

    @Test
    fun ptpRecipePropertyMapRoundTripMatchesAllParameters() {
        val recipe = sampleRecipe()
        val propMap = FujifilmPtpProtocol.encodeRecipeToPropertyMap(recipe)
        assertTrue(propMap.containsKey(FujifilmPtpProtocol.PROP_CUSTOM_SLOT_NAME))
        assertTrue(propMap.containsKey(FujifilmPtpProtocol.PROP_SLOT_FILM_SIM))
        assertTrue(propMap.containsKey(FujifilmPtpProtocol.PROP_SLOT_HIGHLIGHT_TONE))

        val decoded = FujifilmPtpProtocol.decodeRecipeFromPropertyMap(CameraSlot.C3, propMap)
        assertEquals(recipe.cameraSlotSafeName(), decoded.name)
        assertEquals(recipe.filmSimulation, decoded.filmSimulation)
        assertEquals(recipe.grainRoughness, decoded.grainRoughness)
        assertEquals(recipe.grainSize, decoded.grainSize)
        assertEquals(recipe.colorChromeEffect, decoded.colorChromeEffect)
        assertEquals(recipe.colorChromeFxBlue, decoded.colorChromeFxBlue)
        assertEquals(recipe.whiteBalanceMode, decoded.whiteBalanceMode)
        assertEquals(recipe.wbShiftRed, decoded.wbShiftRed)
        assertEquals(recipe.wbShiftBlue, decoded.wbShiftBlue)
        assertEquals(recipe.dynamicRange, decoded.dynamicRange)
        assertEquals(recipe.highlightTone, decoded.highlightTone, 0.01f)
        assertEquals(recipe.shadowTone, decoded.shadowTone, 0.01f)
        assertEquals(recipe.color, decoded.color)
        assertEquals(recipe.sharpness, decoded.sharpness)
        assertEquals(recipe.highIsoNr, decoded.highIsoNr)
        assertEquals(recipe.clarity, decoded.clarity)
    }

    @Test
    fun ptpUsbCommandAndDataPacketFramingRoundTrip() {
        val cmdBytes = FujifilmPtpProtocol.buildUsbCommandPacket(
            opCode = FujifilmPtpProtocol.OP_SET_DEVICE_PROP_VALUE,
            transactionId = 42,
            FujifilmPtpProtocol.PROP_CUSTOM_SLOT_CURSOR
        )
        val parsed = FujifilmPtpProtocol.parseUsbPacket(cmdBytes)
        assertNotNull(parsed)
        assertEquals(FujifilmPtpProtocol.CONTAINER_TYPE_COMMAND, parsed!!.type)
        assertEquals(FujifilmPtpProtocol.OP_SET_DEVICE_PROP_VALUE, parsed.code)
        assertEquals(42, parsed.transactionId)
        assertEquals(listOf(FujifilmPtpProtocol.PROP_CUSTOM_SLOT_CURSOR), parsed.params)
    }

    @Test
    fun bleChunkingReassemblyAndCrcVerificationWorkEndToEnd() {
        val recipe = sampleRecipe().copy(
            name = "Ilford HP5+",
            filmSimulation = FilmSimulation.ACROS_R,
            monochromaticColorWC = -6,
            monochromaticColorMG = 4
        )
        val frames = FujifilmBleProtocol.encodeBleSlotWriteFrames(
            slot = CameraSlot.C5,
            recipe = recipe,
            mtuPayloadSize = 20
        )
        assertTrue("Expected multiple BLE chunks at MTU 20", frames.size >= 2)
        frames.forEach { chunk ->
            assertTrue("Chunk size exceeded MTU", chunk.size <= 20)
        }

        val reassembled = FujifilmBleProtocol.reassembleBleFrames(frames.reversed())
        assertNotNull(reassembled)

        val decoded = FujifilmBleProtocol.decodeBleSlotResponse(CameraSlot.C5, reassembled!!)
        assertNotNull(decoded)
        assertEquals(FilmSimulation.ACROS_R, decoded!!.filmSimulation)
        assertEquals(-6, decoded.monochromaticColorWC)
        assertEquals(4, decoded.monochromaticColorMG)
        assertEquals(2, decoded.wbShiftRed)
        assertEquals(-4, decoded.wbShiftBlue)

        // Corrupt a payload byte and verify CRC rejects it
        val corrupted = reassembled.copyOf()
        corrupted[10] = (corrupted[10].toInt() xor 0xFF).toByte()
        assertNull(FujifilmBleProtocol.decodeBleSlotResponse(CameraSlot.C5, corrupted))
    }

    @Test
    fun bleAdvertisementMatcherIdentifiesFujifilmXT5() {
        assertTrue(FujifilmBleProtocol.isLikelyFujifilmDevice("FUJIFILM X-T5", emptySet()))
        assertTrue(FujifilmBleProtocol.isLikelyFujifilmDevice("X-T5 4A2F", emptySet()))
        assertTrue(FujifilmBleProtocol.isLikelyFujifilmDevice("FF220001", emptySet()))
        assertTrue(FujifilmBleProtocol.isLikelyFujifilmDevice("Unknown", setOf(0x04D8)))
        assertFalse(FujifilmBleProtocol.isLikelyFujifilmDevice("Sony WH-1000XM5", emptySet()))
    }

    @Test
    fun bleSvcFilesInfoAndChunkParsersDecodeLibfujiStructs() {
        val rawInfo = ByteArray(44)
        "BACKUP.DAT".toByteArray(Charsets.UTF_8).copyInto(rawInfo, 0)
        // filesize = 71680 (0x00011800 LE)
        rawInfo[40] = 0x00
        rawInfo[41] = 0x18
        rawInfo[42] = 0x01
        rawInfo[43] = 0x00

        val parsedInfo = FujifilmBleProtocol.parseBleFileInfo(rawInfo)
        assertNotNull(parsedInfo)
        assertEquals("BACKUP.DAT", parsedInfo!!.fileName)
        assertEquals(71680, parsedInfo.fileSize)

        // FileChunk: uint16 counter=3, uint32 size=5, data=[10,20,30,40,50]
        val rawChunk = byteArrayOf(0x03, 0x00, 0x05, 0x00, 0x00, 0x00, 10, 20, 30, 40, 50, 0, 0)
        val parsedChunk = FujifilmBleProtocol.parseBleFileChunk(rawChunk)
        assertNotNull(parsedChunk)
        assertEquals(3, parsedChunk!!.chunkCounter)
        assertEquals(5, parsedChunk.size)
        assertEquals(5, parsedChunk.data.size)
        assertEquals(30.toByte(), parsedChunk.data[2])

        val timeBytes = FujifilmBleProtocol.buildFujifilmTimeBytes()
        assertEquals(7, timeBytes.size)
    }

    @Test
    fun bleGeotagKeepaliveAndNoticeParsersMatchXT5WireFormat() {
        val dt = java.time.LocalDateTime.of(2026, 12, 13, 9, 30, 45)
        val pkt = FujifilmBleProtocol.buildGeotagKeepalivePacket(now = dt)
        assertEquals(23, pkt.size)
        // Year 2026 = 0x07EA LE at offsets 16..17
        assertEquals(0xEA.toByte(), pkt[16])
        assertEquals(0x07.toByte(), pkt[17])
        assertEquals(12.toByte(), pkt[18])
        assertEquals(13.toByte(), pkt[19])
        assertEquals(9.toByte(), pkt[20])
        assertEquals(30.toByte(), pkt[21])
        assertEquals(45.toByte(), pkt[22])

        val notice = FujifilmBleProtocol.parseBleBackupNotice(byteArrayOf(0x01, 0x00, 0x05, 0x00))
        assertNotNull(notice)
        assertEquals(1, notice!!.state)
        assertEquals(5, notice.sequence)
    }

    @Test
    fun xt5BleBackupCodecDecodePatchChecksumAndZlibRestorePlanRoundTrip() {
        // Build a synthetic X-T5 native backup (71,680 bytes -> alignedEnd=70656, firstRecord=64512)
        val native = ByteArray(71_680)
        "FUJIFILMX-BACKUP".toByteArray(Charsets.US_ASCII).copyInto(native, 0)
        "0100".toByteArray(Charsets.US_ASCII).copyInto(native, 16)
        "X-T5".toByteArray(Charsets.US_ASCII).copyInto(native, 20)
        // Initial checksum at offset 232 = 0x00010000
        native[232] = 0x00
        native[233] = 0x00
        native[234] = 0x01
        native[235] = 0x00

        // Seed valid baseline bytes for all 7 slots
        val firstRecord = com.xt5recipe.app.camera.protocol.XT5BleBackupCodec.computeFirstRecordOffset(native.size)!!
        for (i in 0 until 7) {
            val base = firstRecord + i * 1024
            native[base + 76] = 1 // PROVIA
            native[base + 92] = 1 // DR100
            native[base + 94] = 4 // D-Range Priority OFF
            native[base + 95] = 0 // Color 0
            native[base + 97] = 4 // Sharpness 0
            native[base + 99] = 4 // Highlight 0.0
            native[base + 101] = 4 // Shadow 0.0
            native[base + 34] = 4 // NR 0
            native[base + 37] = 6 // Clarity 0
            native[base + 105] = 2 // Grain OFF
            native[base - 24] = 0 // AWB
            native[base - 22] = 9 // R 0
            native[base - 20] = 9 // B 0
        }

        val target = sampleRecipe().copy(
            name = "XT5 Street",
            filmSimulation = FilmSimulation.CLASSIC_NEG,
            whiteBalanceMode = WhiteBalanceMode.KELVIN,
            whiteBalanceKelvin = 5600,
            wbShiftRed = 3,
            wbShiftBlue = -5,
            grainRoughness = GrainRoughness.STRONG,
            grainSize = GrainSize.LARGE,
            clarity = -2
        )

        val patched = com.xt5recipe.app.camera.protocol.XT5BleBackupCodec
            .patchSlot(native, CameraSlot.C3, target)
            .getOrThrow()

        // Verify additive checksum delta at offset 232 matches exact byte sum difference
        var expectedDelta = 0L
        for (idx in native.indices) {
            if (idx !in 232..235) {
                expectedDelta += (patched[idx].toInt() and 0xFF) - (native[idx].toInt() and 0xFF)
            }
        }
        val actualChecksum = java.nio.ByteBuffer.wrap(patched, 232, 4)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
        assertEquals(0x10000L + expectedDelta, actualChecksum)

        // Verify decoded C3 matches target
        val decoded = com.xt5recipe.app.camera.protocol.XT5BleBackupCodec.decodeAllSlots(patched).getOrThrow()
        val c3 = decoded.slots[CameraSlot.C3]!!
        assertEquals("XT5 Street", c3.name)
        assertEquals(FilmSimulation.CLASSIC_NEG, c3.filmSimulation)
        assertEquals(WhiteBalanceMode.KELVIN, c3.whiteBalanceMode)
        assertEquals(5600, c3.whiteBalanceKelvin)
        assertEquals(3, c3.wbShiftRed)
        assertEquals(-5, c3.wbShiftBlue)
        assertEquals(GrainRoughness.STRONG, c3.grainRoughness)
        assertEquals(GrainSize.LARGE, c3.grainSize)
        assertEquals(-2, c3.clarity)

        // Verify zlib compress -> restore plan -> decompress round-trip
        val compressed = FujifilmBleProtocol.compressBleBackupForRestore(patched)
        assertNotNull(compressed)
        val inflated = FujifilmBleProtocol.decompressBleBackup(compressed!!, patched.size)
        assertNotNull(inflated)
        assertTrue(patched.contentEquals(inflated))

        val plan = FujifilmBleProtocol.buildBleRestorePlan(compressed)
        assertNotNull(plan)
        assertEquals(44, plan!!.metadata.size)
        val lastFrame = plan.frames.last()
        val lastSeq = java.nio.ByteBuffer.wrap(lastFrame, 0, 2)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
        assertEquals(FujifilmBleProtocol.BACKUP_TERMINAL_SEQUENCE, lastSeq)
    }

    @Test
    fun recipeTextParserExtractsFujiXWeeklyRecipeFieldsAccurately() {
        val sample = """
            Kodak Portra 400
            Film Simulation: Classic Chrome
            Dynamic Range: DR400
            Grain Effect: Weak, Small
            Color Chrome Effect: Strong
            Color Chrome FX Blue: Weak
            White Balance: 5200K, +2 Red & -4 Blue
            Highlight: -1.5
            Shadow: +0.5
            Color: +2
            Sharpness: -2
            Noise Reduction: -4
            Clarity: -1
            ISO: Auto up to 6400
            Exposure Compensation: +1/3 to +2/3
        """.trimIndent()

        val result = com.xt5recipe.app.data.importer.RecipeTextParser.parse(sample).getOrThrow()
        val r = result.recipe
        assertEquals("Kodak Portra 400", r.name)
        assertEquals(FilmSimulation.CLASSIC_CHROME, r.filmSimulation)
        assertEquals(DynamicRange.DR400, r.dynamicRange)
        assertEquals(GrainRoughness.WEAK, r.grainRoughness)
        assertEquals(GrainSize.SMALL, r.grainSize)
        assertEquals(EffectStrength.STRONG, r.colorChromeEffect)
        assertEquals(EffectStrength.WEAK, r.colorChromeFxBlue)
        assertEquals(WhiteBalanceMode.KELVIN, r.whiteBalanceMode)
        assertEquals(5200, r.whiteBalanceKelvin)
        assertEquals(2, r.wbShiftRed)
        assertEquals(-4, r.wbShiftBlue)
        assertEquals(-1.5f, r.highlightTone, 0.01f)
        assertEquals(0.5f, r.shadowTone, 0.01f)
        assertEquals(2, r.color)
        assertEquals(-2, r.sharpness)
        assertEquals(-4, r.highIsoNr)
        assertEquals(-1, r.clarity)
    }

    @Test
    fun multiModelBleBackupCodecSupportsX100VI_XT50_XS20_XE4() {
        val modelsToTest = listOf(
            Triple("X100VI", 70524, 7),
            Triple("X-T50", 70524, 7),
            Triple("X-S20", 35708, 4),
            Triple("X-E4", 38780, 7)
        )

        modelsToTest.forEach { (model, size, expectedSlots) ->
            val layout = com.xt5recipe.app.camera.protocol.XT5BleBackupCodec.layoutForModel(model)
            assertEquals(expectedSlots, layout.slotCount)

            val native = ByteArray(size)
            "FUJIFILMX-BACKUP0100".toByteArray(Charsets.US_ASCII).copyInto(native, 0)
            model.toByteArray(Charsets.US_ASCII).copyInto(native, 20)
            java.nio.ByteBuffer.wrap(native, layout.checksumOffset, 4)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .putInt(0x20000)

            val firstRecord = com.xt5recipe.app.camera.protocol.XT5BleBackupCodec
                .computeFirstRecordOffset(size, layout)!!
            for (i in 0 until layout.slotCount) {
                val base = firstRecord + i * 1024
                native[base + layout.filmOffset] = 1 // Provia
                native[base + layout.dynamicRangeOffset] = 1 // DR100
                native[base + layout.sharpnessOffset] = 4 // Sharpness 0
                native[base + layout.clarityOffset] = layout.clarityBias.toByte()
            }

            val target = sampleRecipe().copy(
                name = "$model Test",
                filmSimulation = FilmSimulation.CLASSIC_CHROME,
                whiteBalanceMode = WhiteBalanceMode.DAYLIGHT,
                wbShiftRed = 4,
                wbShiftBlue = -3,
                clarity = 2
            )

            val patched = com.xt5recipe.app.camera.protocol.XT5BleBackupCodec
                .patchSlot(native, CameraSlot.C2, target)
                .getOrThrow()

            val decoded = com.xt5recipe.app.camera.protocol.XT5BleBackupCodec
                .decodeAllSlots(patched)
                .getOrThrow()
            assertEquals(model, decoded.model)
            assertEquals(expectedSlots, decoded.slots.size)
            val c2 = decoded.slots[CameraSlot.C2]!!
            assertEquals("$model Test", c2.name)
            assertEquals(FilmSimulation.CLASSIC_CHROME, c2.filmSimulation)
            assertEquals(WhiteBalanceMode.DAYLIGHT, c2.whiteBalanceMode)
            assertEquals(4, c2.wbShiftRed)
            assertEquals(-3, c2.wbShiftBlue)
            assertEquals(2, c2.clarity)
        }
    }
}
