
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Owns video recording operations only.
 *
 * ARCHITECTURE RULE:
 * This contract must not depend on photo capture,
 * session lifecycle, gallery, UI, or image processing.
 *
 * Session coordination belongs to a higher-level coordinator.
 */
interface VideoRecordingEngine {

    /**
     * State of video recording operations only.
     */
    val state: StateFlow<VideoRecordingState>

    /**
     * Starts recording using the requested options.
     */
    suspend fun startRecording(
        options: VideoRecordingOptions = VideoRecordingOptions()
    )

    /**
     * Stops the active recording and returns its local media result.
     */
    suspend fun stopRecording(): CameraMediaResult

    /**
     * Releases resources owned by video recording only.
     * Releasing an already released instance must be safe.
     */
    suspend fun release()
}

/**
 * Independent video recording state.
 */
sealed interface VideoRecordingState {

    data object Idle : VideoRecordingState

    data object Recording : VideoRecordingState

    data object Stopping : VideoRecordingState

    data object Released : VideoRecordingState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : VideoRecordingState
}
