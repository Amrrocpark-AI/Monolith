
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Acquires preview frames from an already selected camera.
 *
 * This contract does not open or close camera sessions.
 * Session lifecycle remains owned by CameraSessionEngine.
 *
 * Frame acquisition is sequential to provide natural backpressure.
 * The caller must close every acquired frame before requesting
 * another one.
 */
interface CameraFrameSource {

    val state: StateFlow<CameraFrameSourceState>

    /**
     * Starts frame delivery for an active camera session.
     *
     * The camera session must already be open.
     */
    suspend fun start(cameraId: String)

    /**
     * Acquires the next available frame.
     *
     * Returns null when the source has stopped or reached its end.
     * The caller owns the returned frame and must close it.
     *
     * A second acquisition must not begin while the previous
     * acquired frame remains open.
     */
    suspend fun acquireFrame(): CameraFrame?

    /**
     * Stops frame delivery without closing the camera session.
     */
    suspend fun stop()

    /**
     * Releases resources owned by this source.
     */
    suspend fun release()
}

/**
 * Runtime state owned exclusively by the frame source.
 */
sealed interface CameraFrameSourceState {

    data object Idle : CameraFrameSourceState

    data class Running(
        val cameraId: String
    ) : CameraFrameSourceState

    data class FrameAvailable(
        val cameraId: String,
        val timestampNanos: Long
    ) : CameraFrameSourceState

    data object Stopping : CameraFrameSourceState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : CameraFrameSourceState

    data object Released : CameraFrameSourceState
}

/**
 * Validates frame-source start requests.
 */
object CameraFrameSourceValidator {

    fun validate(cameraId: String): CameraFrameSourceValidationResult {
        val errors = mutableListOf<String>()

        if (cameraId.isBlank()) {
            errors += "Camera ID cannot be empty."
        }

        return CameraFrameSourceValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Result of validating frame-source configuration.
 */
data class CameraFrameSourceValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
