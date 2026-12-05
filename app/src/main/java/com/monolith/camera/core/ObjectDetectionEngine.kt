
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Detects objects in camera frames without identifying people.
 *
 * This engine does not own camera sessions, frame acquisition,
 * or frame memory. The caller retains frame ownership.
 *
 * Processing must be local and must not require internet access.
 */
interface ObjectDetectionEngine {

    val state: StateFlow<ObjectDetectionState>

    suspend fun initialize()

    /**
     * Processes one frame.
     *
     * The implementation must finish reading frame buffers
     * before returning and must not retain their references.
     */
    suspend fun detect(
        frame: CameraFrame,
        options: ObjectDetectionOptions = ObjectDetectionOptions()
    ): ObjectDetectionResult

    suspend fun release()
}

/**
 * Runtime state owned by object detection.
 */
sealed interface ObjectDetectionState {

    data object Uninitialized : ObjectDetectionState

    data object Initializing : ObjectDetectionState

    data object Ready : ObjectDetectionState

    data class Processing(
        val frameTimestampNanos: Long
    ) : ObjectDetectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : ObjectDetectionState

    data object Released : ObjectDetectionState
}

/**
 * Object detection configuration.
 */
data class ObjectDetectionOptions(
    val minimumConfidence: Float = 0.5f,
    val maximumDetections: Int = 20
) {
    init {
        require(
            minimumConfidence.isFinite() &&
                minimumConfidence in 0f..1f
        ) {
            "Minimum confidence must be between 0 and 1."
        }

        require(maximumDetections > 0) {
            "Maximum detections must be positive."
        }
    }
}

/**
 * Results produced from one frame.
 */
data class ObjectDetectionResult(
    val frameTimestampNanos: Long,
    val detections: List<DetectedObject>
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }
    }
}

/**
 * One detected object category and its location.
 *
 * The category is descriptive, not a unique object identity.
 */
data class DetectedObject(
    val category: String,
    val bounds: NormalizedDetectionBounds,
    val confidence: Float
) {
    init {
        require(category.isNotBlank()) {
            "Object category cannot be empty."
        }

        require(
            confidence.isFinite() &&
                confidence in 0f..1f
        ) {
            "Detection confidence must be between 0 and 1."
        }
    }
}
