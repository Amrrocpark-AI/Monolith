
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tracks a user-selected visual target across camera frames.
 *
 * This engine does not own the camera session or frame source.
 * The caller retains ownership of every supplied frame.
 *
 * Tracking does not identify a person or establish identity.
 * Targets are temporary visual references within a tracking session.
 */
interface TargetTrackingEngine {

    val state: StateFlow<TargetTrackingState>

    suspend fun initialize()

    /**
     * Selects a target using normalized frame coordinates.
     */
    suspend fun selectTarget(
        selection: TargetSelection
    ): TargetTrackingResult

    /**
     * Updates the selected target using the next camera frame.
     *
     * The implementation must finish reading frame buffers
     * before returning and must not retain their references.
     */
    suspend fun track(
        frame: CameraFrame
    ): TargetTrackingResult

    /**
     * Stops tracking and clears the selected target.
     */
    suspend fun clearTarget()

    suspend fun release()
}

/**
 * Runtime state owned exclusively by target tracking.
 */
sealed interface TargetTrackingState {

    data object Uninitialized : TargetTrackingState

    data object Initializing : TargetTrackingState

    data object Ready : TargetTrackingState

    data class TargetSelected(
        val targetId: String
    ) : TargetTrackingState

    data class Tracking(
        val targetId: String,
        val frameTimestampNanos: Long
    ) : TargetTrackingState

    data class TargetLost(
        val targetId: String,
        val lastKnownBounds: NormalizedDetectionBounds?
    ) : TargetTrackingState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : TargetTrackingState

    data object Released : TargetTrackingState
}

/**
 * User selection on the camera preview.
 */
data class TargetSelection(
    val bounds: NormalizedDetectionBounds
)

/**
 * Result of one tracking operation.
 */
data class TargetTrackingResult(
    val targetId: String?,
    val frameTimestampNanos: Long,
    val bounds: NormalizedDetectionBounds?,
    val confidence: Float,
    val isTracking: Boolean
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }

        require(
            confidence.isFinite() &&
                confidence in 0f..1f
        ) {
            "Tracking confidence must be between 0 and 1."
        }

        require(
            isTracking == (targetId != null && bounds != null)
        ) {
            "Tracking status must match target identity and bounds."
        }
    }
}
