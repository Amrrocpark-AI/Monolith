
package com.monolith.camera.core

import java.nio.ByteBuffer
import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Separates a portrait subject from the background.
 *
 * This engine produces a foreground alpha mask.
 * It does not own the camera session or supplied frames.
 *
 * Processing must remain local and must not require
 * an internet connection or a mandatory external AI service.
 */
interface PortraitSegmentationEngine {

        val state: StateFlow<PortraitSegmentationState>

    /**
     * Initializes resources owned by this engine.
     *
     * Calling initialize while Ready must be idempotent.
     *
     * Concurrent initialization attempts must not initialize
     * resources more than once. Additional attempts must fail
     * with INITIALIZATION_IN_PROGRESS.
     *
     * Initialization during Processing must fail with
     * PROCESSING_IN_PROGRESS.
     *
     * Initialization after release begins or completes must
     * fail with ENGINE_RELEASED.
     *
     * If initialization fails, all resources acquired by that
     * attempt must be released before the failure is propagated.
     *
     * If initialization is cancelled, the same cleanup must occur.
     * CancellationException must propagate after cleanup.
     *
     * The engine must never enter Ready after partial initialization.
     */
    suspend fun initialize()
    /**
     * Generates a foreground mask from one camera frame.
     *
     * Processing is accepted only while the engine is Ready.
     *
     * Concurrent processing must fail with PROCESSING_IN_PROGRESS.
     * Processing before initialization must fail with SESSION_NOT_ACTIVE.
     * Processing after release begins or completes must fail with ENGINE_RELEASED.
     *
     * A terminal Error caused by RESOURCE_RELEASE_FAILED must
     * reject all new operations with ENGINE_RELEASED.
     *
     * The input frame must pass CameraFrameIntegrityValidator
     * before processing. Invalid metadata, plane layout, or
     * insufficient buffer data must be rejected with INVALID_CONFIGURATION.
     *
     * The caller retains ownership of the input frame.
     * Implementations must finish reading all required frame buffers
     * before returning and must never retain their references.
     *
     * The result timestamp must exactly match frame.timestampNanos.
     * A returned mask must carry the same frame timestamp.
     *
     * SUBJECT_FOUND is valid only when confidence is at least
     * options.minimumConfidence and a valid mask is present.
     *
     * If confidence is below the configured threshold, the result
     * must be NO_SUBJECT with no mask.
     *
     * The complete result and its mask must pass
     * PortraitSegmentationResultValidator before being returned.
     *
     * The caller owns a successfully returned mask and must close
     * it exactly once.
     *
     * Implementations must close every internally created mask
     * if processing fails, validation fails, or cancellation occurs
     * before ownership is transferred to the caller.
     *
     * CancellationException must propagate and must never be
     * converted into an ordinary processing error.
     */
    suspend fun segment(
        frame: CameraFrame,
        options: PortraitSegmentationOptions =
            PortraitSegmentationOptions()
    ): PortraitSegmentationResult

    /**
     * Releases all resources owned by this engine.
     *
     * Once release begins, new initialization and segmentation
     * requests must be rejected with ENGINE_RELEASED.
     *
     * If segmentation is active, release must wait until that
     * operation has completed and no longer accesses engine resources.
     *
     * Every resource acquired by this engine must be released,
     * even if releasing another resource fails.
     *
     * If multiple cleanup operations fail, preserve the first
     * failure as the primary cause and attach subsequent failures
     * as suppressed exceptions.
     *
     * If any resource release fails, the engine must enter
     * Error with RESOURCE_RELEASE_FAILED and recoverable = false.
     * It must never report Released when cleanup is incomplete.
     *
     * Release cleanup must finish safely despite coroutine
     * cancellation. CancellationException must propagate after
     * cleanup has completed.
     *
     * Concurrent release calls must await the same release operation.
     *
     * Repeated release calls must not retry partial cleanup.
     * They must observe the same terminal result or failure.
     *
     * After successful release, the engine is terminal and
     * cannot be initialized or used again.
     */
    suspend fun release()
}

/**
 * Runtime state owned exclusively by portrait segmentation.
 */
sealed interface PortraitSegmentationState {

    data object Uninitialized : PortraitSegmentationState

    data object Initializing : PortraitSegmentationState

    data object Ready : PortraitSegmentationState

    data class Processing(
        val frameTimestampNanos: Long
    ) : PortraitSegmentationState

    data object Releasing : PortraitSegmentationState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : PortraitSegmentationState

    data object Released : PortraitSegmentationState
}

/**
 * Configuration for portrait segmentation.
 */
data class PortraitSegmentationOptions(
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
 * Outcome of processing one frame.
 */
enum class PortraitSegmentationStatus {
    SUBJECT_FOUND,
    NO_SUBJECT
}

/**
 * Result produced from one camera frame.
 *
 * The mask, when present, is owned by the caller
 * and must be closed by that caller.
 */
data class PortraitSegmentationResult(
    val frameTimestampNanos: Long,
    val status: PortraitSegmentationStatus,
    val mask: PortraitSegmentationMask?,
    val confidence: Float
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }

        require(
            confidence.isFinite() &&
                confidence in 0f..1f
        ) {
            "Segmentation confidence must be between 0 and 1."
        }

        require(
            (status == PortraitSegmentationStatus.SUBJECT_FOUND) ==
                (mask != null)
        ) {
            "A mask must exist exactly when a subject is found."
        }
    }
}

/**
 * Foreground alpha mask produced by segmentation.
 *
 * Each pixel is represented by one unsigned alpha byte:
 * 0 means background and 255 means foreground.
 *
 * frameTimestampNanos identifies the exact camera frame
 * from which this mask was generated. Consumers must reject
 * masks whose timestamp does not match the frame being processed.
 *
 * Buffer contents are valid only until close() is called.
 * The caller owns this resource and must close it exactly once.
 */
interface PortraitSegmentationMask : AutoCloseable {

    val frameTimestampNanos: Long

    val width: Int

    val height: Int

    val rowStride: Int

    /**
     * Returns a read-only view of the alpha mask.
     *
     * The buffer must not be modified or retained after close().
     */
    val alphaBuffer: ByteBuffer

    override fun close()
}
