
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Selects an available camera without opening its session.
 *
 * Session lifecycle remains owned by CameraSessionEngine.
 */
interface CameraSelectionEngine {

    val state: StateFlow<CameraSelectionState>

    suspend fun configure(
        availableCameras: List<CameraCapabilityProfile>,
        activeCameraId: String? = null
    )

    suspend fun selectCamera(cameraId: String)

    suspend fun clearSelection()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by camera selection.
 */
sealed interface CameraSelectionState {

    data object Uninitialized : CameraSelectionState

    data class Ready(
        val availableCameras: List<CameraCapabilityProfile>,
        val selectedCameraId: String?
    ) : CameraSelectionState

    data class Selecting(
        val requestedCameraId: String
    ) : CameraSelectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : CameraSelectionState

    data object Released : CameraSelectionState
}

/**
 * Pure validation for camera selection requests.
 */
object CameraSelectionValidator {

    fun validate(
        cameraId: String,
        availableCameras: List<CameraCapabilityProfile>
    ): CameraSelectionValidationResult {

        val errors = mutableListOf<String>()

        if (cameraId.isBlank()) {
            errors += "Camera ID cannot be empty."
        }

        if (availableCameras.none { it.cameraId == cameraId }) {
            errors += "Requested camera is not available."
        }

        return CameraSelectionValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Result of validating a camera selection request.
 */
data class CameraSelectionValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
