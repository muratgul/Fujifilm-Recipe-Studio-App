package com.xt5recipe.app.domain.model

import java.util.Locale

/**
 * Manual exposure & live shooting parameters controlled via USB-C PTP, Wi-Fi PTP/IP, or Demo mode.
 */
data class CameraExposureSettings(
    val iso: Int = 400, // 0 = AUTO
    val apertureF100: Int = 280, // F2.8 (f-number * 100)
    val shutterSpeedUs: Long = 8000L, // 1/125s in microseconds
    val exposureBiasMilliEv: Int = 0, // -3000..+3000 (milli-EV)
    val filmSimulation: FilmSimulation = FilmSimulation.CLASSIC_CHROME
) {
    val isoLabel: String
        get() = if (iso <= 0) "AUTO" else "ISO $iso"

    val apertureLabel: String
        get() {
            val f = apertureF100 / 100.0
            return if (apertureF100 % 100 == 0) "F${f.toInt()}" else String.format(Locale.US, "F%.1f", f)
        }

    val shutterLabel: String
        get() = when {
            shutterSpeedUs >= 1_000_000L -> "${shutterSpeedUs / 1_000_000L}\""
            shutterSpeedUs >= 500_000L -> "1/2"
            shutterSpeedUs >= 250_000L -> "1/4"
            shutterSpeedUs >= 125_000L -> "1/8"
            shutterSpeedUs >= 66_000L -> "1/15"
            shutterSpeedUs >= 33_000L -> "1/30"
            shutterSpeedUs >= 16_000L -> "1/60"
            shutterSpeedUs >= 8_000L -> "1/125"
            shutterSpeedUs >= 4_000L -> "1/250"
            shutterSpeedUs >= 2_000L -> "1/500"
            shutterSpeedUs >= 1_000L -> "1/1000"
            shutterSpeedUs >= 500L -> "1/2000"
            shutterSpeedUs >= 250L -> "1/4000"
            else -> "1/8000"
        }

    val evLabel: String
        get() {
            val ev = exposureBiasMilliEv / 1000.0
            return when {
                exposureBiasMilliEv == 0 -> "0.0 EV"
                exposureBiasMilliEv > 0 -> String.format(Locale.US, "+%.1f EV", ev)
                else -> String.format(Locale.US, "%.1f EV", ev)
            }
        }

    companion object {
        val ISO_STEPS: List<Int> = listOf(0, 125, 160, 200, 400, 800, 1600, 3200, 6400, 12800)
        val APERTURE_STEPS: List<Int> = listOf(140, 200, 280, 400, 560, 800, 1100, 1600)
        val SHUTTER_US_STEPS: List<Long> = listOf(
            125L, 250L, 500L, 1000L, 2000L, 4000L, 8000L,
            16667L, 33333L, 66667L, 125000L, 250000L, 500000L,
            1_000_000L, 2_000_000L, 4_000_000L
        )
        val EV_MILLI_STEPS: List<Int> = listOf(
            -3000, -2667, -2333, -2000, -1667, -1333, -1000, -667, -333,
            0,
            333, 667, 1000, 1333, 1667, 2000, 2333, 2667, 3000
        )
    }
}

data class TimelapseState(
    val isRunning: Boolean = false,
    val intervalSeconds: Int = 5,
    val totalShots: Int = 20,
    val completedShots: Int = 0,
    val nextShotCountdownSec: Int = 0
)

data class RemoteControlState(
    val supportsLiveView: Boolean = false,
    val supportsManualExposure: Boolean = false,
    val isLiveViewActive: Boolean = false,
    val liveViewFrameBytes: ByteArray? = null,
    val liveViewFps: Float = 0f,
    val exposure: CameraExposureSettings = CameraExposureSettings(),
    val isCapturing: Boolean = false,
    val isHalfPressed: Boolean = false,
    val isBulbOpen: Boolean = false,
    val bulbElapsedSec: Int = 0,
    val selfTimerSeconds: Int = 0, // 0, 2, 5, 10
    val selfTimerRemainingSec: Int = 0,
    val shotsTakenInSession: Int = 0,
    val showGridOverlay: Boolean = true,
    val timelapse: TimelapseState = TimelapseState(),
    val statusHint: String? = null
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RemoteControlState) return false
        return supportsLiveView == other.supportsLiveView &&
            supportsManualExposure == other.supportsManualExposure &&
            isLiveViewActive == other.isLiveViewActive &&
            (liveViewFrameBytes === other.liveViewFrameBytes ||
                (liveViewFrameBytes != null && other.liveViewFrameBytes != null &&
                    liveViewFrameBytes.contentEquals(other.liveViewFrameBytes))) &&
            liveViewFps == other.liveViewFps &&
            exposure == other.exposure &&
            isCapturing == other.isCapturing &&
            isHalfPressed == other.isHalfPressed &&
            isBulbOpen == other.isBulbOpen &&
            bulbElapsedSec == other.bulbElapsedSec &&
            selfTimerSeconds == other.selfTimerSeconds &&
            selfTimerRemainingSec == other.selfTimerRemainingSec &&
            shotsTakenInSession == other.shotsTakenInSession &&
            showGridOverlay == other.showGridOverlay &&
            timelapse == other.timelapse &&
            statusHint == other.statusHint
    }

    override fun hashCode(): Int {
        var result = supportsLiveView.hashCode()
        result = 31 * result + isLiveViewActive.hashCode()
        result = 31 * result + (liveViewFrameBytes?.size ?: 0)
        result = 31 * result + exposure.hashCode()
        result = 31 * result + shotsTakenInSession
        result = 31 * result + timelapse.hashCode()
        return result
    }
}
