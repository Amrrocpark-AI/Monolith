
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

    suspend fun initialize()

    suspend fun replace(
        frame: CameraFrame,
        mask: PortraitSegmentationMask,
        background: BackgroundReplacementImage,
        options: BackgroundReplacementOptions =
            BackgroundReplacementOptions()
    ): BackgroundReplacementResult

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
 * Composited RGBA image.
 *
 * The caller owns this resource and must close it.
 * Its buffer must remain valid until close().
 */
interface BackgroundReplacementOutput : AutoCloseable {

    val width: Int

    val height: Int

    val rowStride: Int

    val rgbaBuffer: ByteBuffer

    override fun close()
}
