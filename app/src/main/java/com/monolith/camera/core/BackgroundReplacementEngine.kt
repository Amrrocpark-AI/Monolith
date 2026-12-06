
package com.monolith.camera.core

import java.nio.ByteBuffer
import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Composites a local background behind a segmented subject.
 *
 * This engine does not own the camera, segmentation engine,
 * input frame, segmentation mask, or background image.
 *
 * All input buffers must be fully read before returning.
 * No input buffer references may be retained.
 */
interface BackgroundReplacementEngine {

    val state: StateFlow<BackgroundReplacementState>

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
     * Replaces the background of a frame using its segmentation mask.
     *
     * The mask timestamp must exactly match the frame timestamp.
     * Mismatched timestamps must be rejected with INVALID_CONFIGURATION.
     *
     * The caller retains ownership of the frame, mask, and background.
     * Implementations must not close or retain any input resource.
     *
     * All input buffers must be fully read before returning.
     *
     * The returned output is caller-owned and must be closed by the caller.
     */
    suspend fun replace(
        frame: CameraFrame,
        mask: PortraitSegmentationMask,
        background: BackgroundReplacementImage,
        options: BackgroundReplacementOptions =
            BackgroundReplacementOptions()
    ): BackgroundReplacementResult

     /**
     * Releases all resources owned by this engine.
     *
     * Once release begins, new initialization and replacement
     * requests must be rejected with ENGINE_RELEASED.
     *
     * If replacement is active, release must wait until that
     * operation has completed and no longer accesses engine resources.
     *
     * Concurrent or repeated release calls must safely await
     * the same terminal release operation.
     *
     * After release completes, the engine is terminal and
     * cannot be initialized or used again.
     */
    suspend fun release()
}

/**
 * Runtime state owned by background replacement.
 */
sealed interface BackgroundReplacementState {

    data object Uninitialized : BackgroundReplacementState

    data object Initializing : BackgroundReplacementState

    data object Ready : BackgroundReplacementState

    data class Processing(
        val frameTimestampNanos: Long
    ) : BackgroundReplacementState

    data object Releasing : BackgroundReplacementState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : BackgroundReplacementState

    data object Released : BackgroundReplacementState
}

/**
 * Locally available background image.
 *
 * The caller retains ownership of the image and its buffer.
 * The buffer must be read-only and contain RGBA pixels.
 */
interface BackgroundReplacementImage {

    val width: Int

    val height: Int

    val rowStride: Int

    val rgbaBuffer: ByteBuffer
}

/**
 * Controls how the replacement background fits the camera frame.
 */
enum class BackgroundFitMode {
    FILL,
    FIT,
    STRETCH
}

/**
 * Configuration for background composition.
 */
data class BackgroundReplacementOptions(
    val fitMode: BackgroundFitMode = BackgroundFitMode.FILL,
    val edgeSmoothing: Boolean = true
)

/**
 * Result of one background replacement operation.
 *
 * The returned output is owned by the caller
 * and must be closed after use.
 */
data class BackgroundReplacementResult(
    val frameTimestampNanos: Long,
    val output: BackgroundReplacementOutput
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }
    }
}

/**
 * Composited RGBA image produced by background replacement.
 *
 * Retains the feature-specific output type while
 * sharing the common RGBA resource contract.
 */
interface BackgroundReplacementOutput : RgbaFrameOutput
