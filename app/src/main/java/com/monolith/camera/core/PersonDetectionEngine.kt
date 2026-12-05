
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Detects people in camera frames without identifying individuals.
 *
 * This feature does not own camera sessions or frame acquisition.
 * The caller retains ownership of every supplied frame.
 *
 * Implementations must not retain frame buffers after detect()
 * returns, and must define safe behavior for concurrent requests.
 *
 * Detection must work locally without mandatory internet access.
 */
interface PersonDetectionEngine {

    val state: StateFlow<PersonDetectionState>

    /**
     * Initializes locally available detection resources.
     */
    suspend fun initialize()

    /**
     * Detects visible people in one frame.
     *
     * The caller remains responsible for closing the frame.
     * The implementation must finish reading its buffers before
     * returning and must not retain references to those buffers.
     */
    suspend fun detect(
        frame: CameraFrame,
        options: PersonDetectionOptions = PersonDetectionOptions()
    ): PersonDetectionResult

    /**
     * Releases resources owned by this detection engine.
     */
    suspend fun release()
}

/**
 * Runtime state owned exclusively by person detection.
 */
sealed interface PersonDetectionState {

    data object Uninitialized : PersonDetectionState

    data object Initializing : PersonDetectionState

    data object Ready : PersonDetectionState

    data class Processing(
        val frameTimestampNanos: Long
    ) : PersonDetectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : PersonDetectionState

    data object Released : PersonDetectionState
}

/**
 * Controls detection confidence without changing frame ownership.
 */
data class PersonDetectionOptions(
    val minimumConfidence: Float = 0.5f
) {
    init {
        require(
            minimumConfidence.isFinite() &&
                minimumConfidence in 0f..1f
        ) {
            "Minimum confidence must be between 0 and 1."
        }
    }
}

/**
 * Result of processing one camera frame.
 */
data class PersonDetectionResult(
    val frameTimestampNanos: Long,
    val detections: List<DetectedPerson>
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }
    }
}

/**
 * One detected person.
 *
 * This is a temporary visual detection, not a persistent identity.
 */
data class DetectedPerson(
    val bounds: NormalizedDetectionBounds,
    val confidence: Float
) {
    init {
        require(
            confidence.isFinite() &&
                confidence in 0f..1f
        ) {
            "Detection confidence must be between 0 and 1."
        }
    }
}

/**
 * Bounding rectangle normalized to the range 0..1.
 *
 * Coordinates are relative to the original frame dimensions.
 * Right and bottom are exclusive boundaries.
 */
data class NormalizedDetectionBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    init {
        require(
            left.isFinite() &&
                top.isFinite() &&
                right.isFinite() &&
                bottom.isFinite() &&
                left >= 0f &&
                top >= 0f &&
                right <= 1f &&
                bottom <= 1f &&
                right > left &&
                bottom > top
        ) {
            "Detection bounds must form a valid normalized rectangle."
        }
    }
}
