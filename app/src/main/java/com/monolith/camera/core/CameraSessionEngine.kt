
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Owns camera discovery and camera-session lifecycle only.
 *
 * ARCHITECTURE RULE:
 * This contract must not depend on photo capture, video recording,
 * image processing, gallery, UI, or Android framework classes.
 *
 * Removing an optional camera feature must not require changing this contract.
 */
interface CameraSessionEngine {

    /**
     * Lifecycle state of the camera session subsystem only.
     */
    val state: StateFlow<CameraSessionState>

    /**
     * Hardware capabilities discovered from available cameras.
     */
    val capabilities: StateFlow<List<CameraCapabilityProfile>>

    /**
     * Discovers cameras without opening a camera session.
     */
    suspend fun initialize(): List<CameraCapabilityProfile>

    /**
     * Opens only the requested camera.
     * Unknown camera IDs must produce a structured error.
     */
    suspend fun openSession(config: CameraSessionRequest)

    /**
     * Closes the active session but keeps the engine reusable.
     */
    suspend fun closeSession()

    /**
     * Releases resources owned by this subsystem.
     * Releasing an already released instance must be safe.
     */
    suspend fun release()
}

/**
 * Session-only request.
 * Audio and recording options deliberately do not belong here.
 */
data class CameraSessionRequest(
    val cameraId: String
) {
    init {
        require(cameraId.isNotBlank()) {
            "Camera ID cannot be empty."
        }
    }
}

/**
 * Session lifecycle state, independent from photo and video states.
 */
sealed interface CameraSessionState {

    data object Idle : CameraSessionState

    data object Initializing : CameraSessionState

    data object Initialized : CameraSessionState

    data class SessionOpen(
        val activeCameraId: String
    ) : CameraSessionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : CameraSessionState

    data object Released : CameraSessionState
}
