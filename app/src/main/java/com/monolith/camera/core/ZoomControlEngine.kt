
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent zoom subsystem contract.
 *
 * Owns zoom configuration, validation, and runtime state.
 * Must not depend on other camera feature engines.
 *
 * Implementations must receive the active hardware profile
 * and refresh it whenever the active camera changes.
 */
interface ZoomControlEngine {

    val state: StateFlow<ZoomControlState>

    /**
     * Configures this subsystem for the active camera.
     */
    suspend fun configure(hardware: CameraHardwareProfile)

    /**
     * Applies a validated zoom ratio.
     *
     * Unsupported or unverified values must never be
     * silently accepted.
     */
    suspend fun setZoomRatio(zoomRatio: Float)

    /**
     * Restores the optical baseline (1x).
     */
    suspend fun resetZoom()

    /**
     * Releases resources safely and idempotently.
     */
    suspend fun release()
}

/**
 * Runtime state owned exclusively by the zoom subsystem.
 */
sealed interface ZoomControlState {

    data object Uninitialized : ZoomControlState

    data class Ready(
        val cameraId: String,
        val currentZoomRatio: Float,
        val maximumZoomRatio: Float,
        val rangeVerified: Boolean
    ) : ZoomControlState

    data class Applying(
        val requestedZoomRatio: Float
    ) : ZoomControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : ZoomControlState

    data object Released : ZoomControlState
}

/**
 * Pure validation rules for zoom requests.
 *
 * Does not access Android APIs or camera hardware.
 */
object ZoomControlValidator {

    fun validate(
        requestedZoomRatio: Float,
        hardware: CameraHardwareProfile
    ): ZoomValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!requestedZoomRatio.isFinite() ||
            requestedZoomRatio < 1f
        ) {
            errors += "Zoom ratio must be finite and at least 1."
            return ZoomValidationResult(false, errors, warnings)
        }

        if (requestedZoomRatio == 1f) {
            return ZoomValidationResult(true, errors, warnings)
        }

        if (!hardware.camera.supports(CameraFeature.ZOOM_CONTROL)) {
            errors += "Zoom control is not supported by this camera."
            return ZoomValidationResult(false, errors, warnings)
        }

        if (hardware.camera.maxDigitalZoom <= 1f) {
            errors += "This camera does not provide zoom above 1x."
            return ZoomValidationResult(false, errors, warnings)
        }

        if (requestedZoomRatio > hardware.camera.maxDigitalZoom) {
            errors += "Requested zoom exceeds the camera maximum."
            return ZoomValidationResult(false, errors, warnings)
        }

        val range = hardware.ranges.zoomRatio

        when {
            range != null && requestedZoomRatio !in range -> {
                errors += "Requested zoom is outside the reported range."
            }

            range == null && hardware.ranges.zoomRatioDiscovered -> {
                errors += "No usable zoom range was reported."
            }

            range == null -> {
                warnings += "Zoom range has not been fully verified."
            }
        }

        return ZoomValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating one zoom request.
 */
data class ZoomValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
