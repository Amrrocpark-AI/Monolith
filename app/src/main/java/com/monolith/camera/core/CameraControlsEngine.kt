
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Owns manual camera controls only.
 *
 * Includes zoom, focus, exposure, ISO, shutter speed,
 * and white balance.
 *
 * ARCHITECTURE RULE:
 * This subsystem must not own camera sessions,
 * photo capture, video recording, gallery, or UI.
 *
 * Hardware support must be verified before applying settings.
 */
interface CameraControlsEngine {

    /**
     * Independent state of manual camera controls.
     */
    val state: StateFlow<CameraControlsState>

    /**
     * Applies settings to the currently active camera.
     *
     * Unsupported settings must fail with a structured
     * CameraEngineException instead of being silently ignored.
     */
    suspend fun applySettings(settings: CameraControlSettings)

    /**
     * Restores the default control settings.
     */
    suspend fun resetSettings()

    /**
     * Releases resources owned by this subsystem.
     * Releasing an already released instance must be safe.
     */
    suspend fun release()
}

/**
 * State owned exclusively by the controls subsystem.
 */
sealed interface CameraControlsState {

    data object Idle : CameraControlsState

    data object Applying : CameraControlsState

    data class Applied(
        val settings: CameraControlSettings
    ) : CameraControlsState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : CameraControlsState

    data object Released : CameraControlsState
}
