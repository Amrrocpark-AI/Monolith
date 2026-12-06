
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Coordinates portrait segmentation and background replacement.
 *
 * This pipeline is the integration boundary between two
 * independent engines. Neither engine may depend on this pipeline.
 *
 * The pipeline does not own the camera frame or background image.
 * It owns the lifecycle of masks created during its processing.
 */
interface PortraitBackgroundPipeline 
{
    val state: StateFlow<PortraitBackgroundPipelineState>

    /**
     * Initializes the required processing engines.
     *
     * Lifecycle operations must be serialized.
     *
     * Calling initialize while Ready must be idempotent.
     *
     * Calling initialize while another initialization
     * is in progress must fail with INITIALIZATION_IN_PROGRESS.
     *
     * Calling initialize after release begins or completes
     * must fail with ENGINE_RELEASED.
     *
     * A Released pipeline is terminal and cannot be initialized again.
     *
     * If initialization fails, every engine whose initialization
     * started must be released in reverse initialization order
     * before the original failure is propagated.
     *
     * If initialization is cancelled, the same rollback must occur.
     * CancellationException must be propagated after cleanup and
     * must never be converted into an ordinary processing error.
     *
     * Cleanup must complete safely even when the caller's coroutine
     * is cancelled, without losing the original failure or cancellation.
     *
     * The pipeline must not enter Ready unless every required
     * engine has initialized successfully.
     */
    suspend fun initialize()

    /**
     * Segments one frame and replaces its background.
     *
     * Processing is accepted only while the pipeline is Ready.
     *
     * Requests made while Processing must be rejected with
     * PROCESSING_IN_PROGRESS.
     *
     * Requests made while Releasing or Released must be rejected
     * with ENGINE_RELEASED.
     *
     * Requests made while Uninitialized, Initializing, or Error
     * must be rejected with SESSION_NOT_ACTIVE.
     *
     * On successful processing, the pipeline returns to Ready
     * unless release has already started.
     *
     * A recoverable CameraEngineException must be propagated
     * and the pipeline must return to Ready unless release
     * has already started.
     *
     * A non-recoverable CameraEngineException must be propagated
     * and the pipeline must enter Error with the original error code.
     *
     * Coroutine cancellation must propagate as CancellationException
     * and must never be converted into an ordinary processing error.
     *
     * Cancellation must restore Ready unless release has started.
     *
     * No processing completion, failure, or cancellation may overwrite
     * the Releasing state after release has started.
     *
     * The input frame and background remain caller-owned.
     *
     * A generated segmentation mask is pipeline-owned and
     * must be closed after replacement, including on failure
     * or coroutine cancellation.
     *
     * A returned replacement output is caller-owned.
     * The caller must close it after use.
     */
    suspend fun process(
        frame: CameraFrame,
        background: BackgroundReplacementImage,
        segmentationOptions: PortraitSegmentationOptions =
            PortraitSegmentationOptions(),
        replacementOptions: BackgroundReplacementOptions =
            BackgroundReplacementOptions()
    ): PortraitBackgroundPipelineResult

    /**
     * Releases the engines in reverse initialization order.
     *
     * Release must atomically prevent new initialization and
     * processing requests from being accepted.
     *
     * Once release begins, new processing and initialization
     * requests must be rejected with ENGINE_RELEASED.
     *
     * If initialization is active, release must wait for that
     * initialization attempt and its rollback, if required,
     * to finish before releasing any remaining initialized engines.
     *
     * If processing is active, release must wait for it to finish
     * before releasing any engine used by that operation.
     *
     * Engines already released during initialization rollback
     * must not be released a second time.
     *
     * All remaining initialized engines must be released
     * in reverse initialization order.
     *
     * A failure while releasing one engine must not prevent
     * attempts to release the remaining engines.
     *
     * All cleanup failures must be retained. The first failure
     * is the primary cause and subsequent failures must be
     * attached as suppressed exceptions.
     *
     * If any resource release fails, the pipeline must enter
     * Error with RESOURCE_RELEASE_FAILED and recoverable = false.
     * It must never report Released when cleanup is incomplete.
     *
     * Release cleanup must finish safely despite coroutine
     * cancellation. Cancellation must propagate after cleanup.
     *
     * Release must be serialized with initialization and other
     * release calls. Concurrent release calls must await the
     * same release operation.
     *
     * Repeated release calls must not retry partial cleanup.
     * They must observe the same terminal result or failure.
     *
     * After successful release, the pipeline must be Released
     * and cannot be initialized or used for processing again.
     *
     * A terminal resource-release failure must remain terminal
     * and must not be represented as a successful Released state.
     */
     */
    suspend fun release()
}

/**
 * Runtime state owned by the pipeline.
 */
sealed interface PortraitBackgroundPipelineState {

    data object Uninitialized : PortraitBackgroundPipelineState

    data object Initializing : PortraitBackgroundPipelineState

    data object Ready : PortraitBackgroundPipelineState

    data class Processing(
        val frameTimestampNanos: Long
    ) : PortraitBackgroundPipelineState

    data object Releasing : PortraitBackgroundPipelineState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : PortraitBackgroundPipelineState

    data object Released : PortraitBackgroundPipelineState
}

/**
 * Result of one complete portrait background operation.
 *
 * NoSubject means segmentation completed successfully
 * but did not find a subject to isolate.
 */
sealed interface PortraitBackgroundPipelineResult {

    val frameTimestampNanos: Long

    data class Replaced(
        override val frameTimestampNanos: Long,
        val confidence: Float,
        val output: BackgroundReplacementOutput
    ) : PortraitBackgroundPipelineResult {

        init {
            require(frameTimestampNanos >= 0L) {
                "Frame timestamp cannot be negative."
            }

            require(
                confidence.isFinite() &&
                    confidence in 0f..1f
            ) {
                "Confidence must be between 0 and 1."
            }
        }
    }

    data class NoSubject(
        override val frameTimestampNanos: Long,
        val confidence: Float
    ) : PortraitBackgroundPipelineResult {

        init {
            require(frameTimestampNanos >= 0L) {
                "Frame timestamp cannot be negative."
            }

            require(
                confidence.isFinite() &&
                    confidence in 0f..1f
            ) {
                "Confidence must be between 0 and 1."
            }
        }
    }
}
