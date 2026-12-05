
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Coordinates independent camera subsystems.
 *
 * This is the only layer allowed to orchestrate session,
 * photo capture, and video recording operations.
 *
 * Individual engines must never depend on this coordinator.
 */
interface CameraSystemCoordinator {

    /**
     * Overall operational state.
     */
    val state: StateFlow<CameraSystemState>

    /**
     * Discovers available cameras.
     */
    suspend fun initialize(): List<CameraCapabilityProfile>

    /**
     * Opens the selected camera session.
     */
    suspend fun openCamera(cameraId: String)

    /**
     * Captures a photo through the photo subsystem.
     */
    suspend fun capturePhoto(
        options: PhotoCaptureOptions = PhotoCaptureOptions()
    ): CameraMediaResult

    /**
     * Starts video recording through the recording subsystem.
     */
    suspend fun startVideoRecording(
        options: VideoRecordingOptions = VideoRecordingOptions()
    )

    /**
     * Stops video recording and returns the saved media.
     */
    suspend fun stopVideoRecording(): CameraMediaResult

    /**
     * Closes the active camera session.
     */
    suspend fun closeCamera()

    /**
     * Releases all coordinated subsystems.
     * Releasing an already released coordinator must be safe.
     */
    suspend fun release()
}

/**
 * Aggregate state owned by the coordinator.
 *
 * Detailed subsystem states remain inside their own engines.
 */
sealed interface CameraSystemState {

    data object Idle : CameraSystemState

    data object Initializing : CameraSystemState

    data object Ready : CameraSystemState

    data class CameraOpen(
        val cameraId: String
    ) : CameraSystemState

    data class CapturingPhoto(
        val cameraId: String
    ) : CameraSystemState

    data class RecordingVideo(
        val cameraId: String
    ) : CameraSystemState

    data object Closing : CameraSystemState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : CameraSystemState

    data object Released : CameraSystemState
}
