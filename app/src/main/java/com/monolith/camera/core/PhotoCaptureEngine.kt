
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Owns photo capture operations only.
 *
 * ARCHITECTURE RULE:
 * This contract must not depend on session lifecycle,
 * video recording, gallery, UI, or image processing.
 *
 * Session coordination belongs to a higher-level coordinator.
 */
interface PhotoCaptureEngine {

    /**
     * State of photo capture operations only.
     */
    val state: StateFlow<PhotoCaptureState>

    /**
     * Captures one photo using the requested options.
     *
     * A capture must not silently overlap another capture.
     */
    suspend fun capture(
        options: PhotoCaptureOptions = PhotoCaptureOptions()
    ): CameraMediaResult

    /**
     * Releases resources owned by photo capture only.
     * Releasing an already released instance must be safe.
     */
    suspend fun release()
}

/**
 * Independent photo capture state.
 */
sealed interface PhotoCaptureState {

    data object Idle : PhotoCaptureState

    data object Capturing : PhotoCaptureState

    data object Released : PhotoCaptureState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : PhotoCaptureState
}
