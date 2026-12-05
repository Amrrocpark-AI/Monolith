
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent focus subsystem contract.
 *
 * Owns focus mode, manual focus distance,
 * validation, and runtime state.
 *
 * Must not depend on other camera feature engines.
 */
interface FocusControlEngine {

    val state: StateFlow<FocusControlState>

    /**
     * Configures focus for the active camera.
     */
    suspend fun configure(hardware: CameraHardwareProfile)

    /**
     * Applies a focus mode and optional manual distance
     * as one validated operation.
     */
    suspend fun setFocus(
        mode: FocusMode,
        manualDistanceDiopters: Float? = null
    )

    /**
     * Restores continuous autofocus.
     */
    suspend fun resetFocus()

    /**
     * Releases resources safely and idempotently.
     */
    suspend fun release()
}

/**
 * Runtime state owned exclusively by focus control.
 */
sealed interface FocusControlState {

    data object Uninitialized : FocusControlState

    data class Ready(
        val cameraId: String,
        val mode: FocusMode,
        val manualDistanceDiopters: Float?,
        val manualRangeVerified: Boolean
    ) : FocusControlState

    data class Applying(
        val mode: FocusMode,
        val manualDistanceDiopters: Float?
    ) : FocusControlState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : FocusControlState

    data object Released : FocusControlState
}

/**
 * Pure focus validation rules.
 *
 * Does not access Android APIs or camera hardware.
 */
object FocusControlValidator {

    fun validate(
        mode: FocusMode,
        manualDistanceDiopters: Float?,
        hardware: CameraHardwareProfile
    ): FocusValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val supportsFocus =
            hardware.camera.supports(CameraFeature.FOCUS_CONTROL)

        if (!supportsFocus) {
            errors += "Focus control is not supported by this camera."
            return FocusValidationResult(false, errors, warnings)
        }

        if (mode != FocusMode.MANUAL &&
            manualDistanceDiopters != null
        ) {
            errors += "Manual focus distance requires manual focus mode."
        }

        if (mode == FocusMode.MANUAL) {

            if (!hardware.camera.supports(CameraFeature.MANUAL_FOCUS)) {
                errors += "Manual focus is not supported by this camera."
            }

            if (manualDistanceDiopters == null) {
                errors += "Manual focus distance is required."
            } else if (!manualDistanceDiopters.isFinite() ||
                manualDistanceDiopters < 0f
            ) {
                errors += "Manual focus distance must be finite and non-negative."
            } else {
                val range = hardware.ranges.focusDistanceDiopters

                when {
                    range != null &&
                        manualDistanceDiopters !in range -> {
                        errors += "Manual focus distance is outside the reported range."
                    }

                    range == null &&
                        hardware.ranges.focusDistanceDiscovered -> {
                        errors += "No usable manual focus range was reported."
                    }

                    range == null -> {
                        warnings += "Manual focus range has not been verified."
                    }
                }
            }
        }

        return FocusValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a focus request.
 */
data class FocusValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
