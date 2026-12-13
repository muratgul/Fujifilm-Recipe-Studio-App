package com.xt5recipe.app

import com.xt5recipe.app.camera.protocol.FujifilmBleProtocol
import com.xt5recipe.app.camera.protocol.FujifilmPtpProtocol
import com.xt5recipe.app.camera.transport.DemoXT5Transport
import com.xt5recipe.app.domain.model.CameraExposureSettings
import com.xt5recipe.app.domain.model.FilmSimulation
import com.xt5recipe.app.domain.model.RemoteControlState
import com.xt5recipe.app.domain.model.TimelapseState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteControlTest {

    @Test
    fun exposureSettingsFormatLabelsCorrectly() {
        val autoIso = CameraExposureSettings(
            iso = 0,
            apertureF100 = 140,
            shutterSpeedUs = 125L,
            exposureBiasMilliEv = -1000
        )
        assertEquals("AUTO", autoIso.isoLabel)
        assertEquals("F1.4", autoIso.apertureLabel)
        assertEquals("1/8000", autoIso.shutterLabel)
        assertEquals("-1.0 EV", autoIso.evLabel)

        val longExp = CameraExposureSettings(
            iso = 1600,
            apertureF100 = 800,
            shutterSpeedUs = 2_000_000L,
            exposureBiasMilliEv = 667
        )
        assertEquals("ISO 1600", longExp.isoLabel)
        assertEquals("F8", longExp.apertureLabel)
        assertEquals("2\"", longExp.shutterLabel)
        assertEquals("+0.7 EV", longExp.evLabel)

        val neutral = CameraExposureSettings(
            iso = 400,
            apertureF100 = 280,
            shutterSpeedUs = 8000L,
            exposureBiasMilliEv = 0
        )
        assertEquals("ISO 400", neutral.isoLabel)
        assertEquals("F2.8", neutral.apertureLabel)
        assertEquals("1/125", neutral.shutterLabel)
        assertEquals("0.0 EV", neutral.evLabel)
    }

    @Test
    fun bleShutterCommandPayloadsMatchFujifilmSpec() {
        assertArrayEquals(byteArrayOf(0x00, 0x00), FujifilmBleProtocol.SHUTTER_CMD_RELEASE)
        assertArrayEquals(byteArrayOf(0x01, 0x00), FujifilmBleProtocol.SHUTTER_CMD_FULL_PRESS)
        assertArrayEquals(byteArrayOf(0x02, 0x00), FujifilmBleProtocol.SHUTTER_CMD_HALF_PRESS)
        assertArrayEquals(byteArrayOf(0x03, 0x00), FujifilmBleProtocol.SHUTTER_CMD_FOCUS_AND_CAPTURE)
    }

    @Test
    fun ptpExtractJpegSliceFindsValidJpegInsideLiveViewBuffer() {
        // Simulated Fujifilm PTP Live View payload with 12-byte vendor header + JPEG SOI..EOI + trailing padding
        val payload = byteArrayOf(
            0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07, 0x08, 0x09, 0x0A, 0x0B,
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0x11, 0x22, 0x33,
            0xFF.toByte(), 0xD9.toByte(),
            0x00, 0x00
        )
        val extracted = FujifilmPtpProtocol.extractJpegSlice(payload)
        assertNotNull(extracted)
        assertEquals(9, extracted!!.size)
        assertEquals(0xFF, extracted[0].toInt() and 0xFF)
        assertEquals(0xD8, extracted[1].toInt() and 0xFF)
        assertEquals(0xFF, extracted[extracted.size - 2].toInt() and 0xFF)
        assertEquals(0xD9, extracted[extracted.size - 1].toInt() and 0xFF)
    }

    @Test
    fun ptpExtractJpegSliceReturnsNullWhenNoSoiPresent() {
        val garbage = byteArrayOf(0x10, 0x20, 0x30, 0x40, 0x50)
        assertNull(FujifilmPtpProtocol.extractJpegSlice(garbage))
        assertNull(FujifilmPtpProtocol.extractJpegSlice(byteArrayOf(0xFF.toByte())))
    }

    @Test
    fun demoTransportRemoteControlsRequireConnectionAndPersistExposure() = runBlocking {
        val transport = DemoXT5Transport()
        assertTrue(transport.supportsLiveView)
        assertTrue(transport.supportsManualExposure)

        // Before connect, remote commands must fail cleanly
        assertTrue(transport.triggerShutterCapture().isFailure)
        assertTrue(transport.triggerHalfPress(true).isFailure)
        assertTrue(transport.setBulbExposure(true).isFailure)
        assertTrue(transport.readExposureSettings().isFailure)

        // Connect to demo camera
        val connectRes = transport.connect(DemoXT5Transport.DEMO_CAMERA)
        assertTrue(connectRes.isSuccess)

        // Read default exposure
        val initial = transport.readExposureSettings().getOrThrow()
        assertEquals(400, initial.iso)
        assertEquals(280, initial.apertureF100)

        // Apply manual exposure & live Film Simulation
        val updated = CameraExposureSettings(
            iso = 3200,
            apertureF100 = 200,
            shutterSpeedUs = 4000L,
            exposureBiasMilliEv = -667,
            filmSimulation = FilmSimulation.CLASSIC_NEG
        )
        val applied = transport.applyExposureSettings(updated).getOrThrow()
        assertEquals(updated, applied)
        assertEquals(updated, transport.readExposureSettings().getOrThrow())

        // Trigger Half-Press AF, Shutter Capture, and Bulb open/close
        assertTrue(transport.triggerHalfPress(true).isSuccess)
        assertTrue(transport.triggerHalfPress(false).isSuccess)
        assertTrue(transport.triggerShutterCapture().isSuccess)
        assertTrue(transport.setBulbExposure(true).isSuccess)
        assertTrue(transport.setBulbExposure(false).isSuccess)

        transport.disconnect()
        assertTrue(transport.triggerShutterCapture().isFailure)
    }

    @Test
    fun remoteControlStateEqualityComparesLiveViewFrameContent() {
        val frameA = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0xFF.toByte(), 0xD9.toByte())
        val frameB = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0xFF.toByte(), 0xD9.toByte())
        val frameC = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x02, 0xFF.toByte(), 0xD9.toByte())

        val s1 = RemoteControlState(
            supportsLiveView = true,
            isLiveViewActive = true,
            liveViewFrameBytes = frameA,
            timelapse = TimelapseState(isRunning = true, intervalSeconds = 3, totalShots = 10, completedShots = 2)
        )
        val s2 = s1.copy(liveViewFrameBytes = frameB)
        val s3 = s1.copy(liveViewFrameBytes = frameC)

        assertEquals(s1, s2)
        assertFalse(s1 == s3)
    }
}
