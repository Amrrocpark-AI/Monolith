
package com.monolith.camera.core

/**
 * Immutable camera controls configuration.
 *
 * Hardware-specific support and value ranges must be
 * validated by the active camera engine.
 */
data class CameraControlSettings(
    val zoomRatio: Float = 1f,
    val exposureCompensation: Int = 0,
    val focusMode: FocusMode = FocusMode.CONTINUOUS,
    val whiteBalance: WhiteBalanceMode = WhiteBalanceMode.AUTO,
    val flashMode: FlashMode = FlashMode.OFF,
    val iso: Int? = null,
    val exposureTimeNs: Long? = null,
    val focusDistanceDiopters: Float? = null
) {
    init {
        require(zoomRatio.isFinite() && zoomRatio >= 1f) {
            "Zoom ratio must be finite and at least 1."
        }

        require(iso == null || iso > 0) {
            "ISO must be positive."
        }

        require(exposureTimeNs == null || exposureTimeNs > 0L) {
            "Exposure time must be positive."
        }

        require(
            focusDistanceDiopters == null ||
                (focusDistanceDiopters.isFinite() &&
                    focusDistanceDiopters >= 0f)
        ) {
            "Focus distance must be finite and non-negative."
        }
    }
}

enum class FocusMode {
    AUTO,
    CONTINUOUS,
    MANUAL
}

enum class WhiteBalanceMode {
    AUTO,
    DAYLIGHT,
    CLOUDY,
    SHADE,
    INCANDESCENT,
    FLUORESCENT
}

enum class FlashMode {
    OFF,
    AUTO,
    ON,
    TORCH
}
