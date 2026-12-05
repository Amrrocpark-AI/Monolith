
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

/**
 * MONOLITH Camera System
 *
 * Platform-independent contract for camera engines.
 * Android camera APIs must be implemented behind this contract.
 */
interface CameraEngine {

    val state: StateFlow<CameraRuntimeState>

    val capabilities: StateFlow<List<CameraCapabilityProfile>>

    suspend fun initialize(): List<CameraCapabilityProfile>

    suspend fun openSession(config: CameraSessionConfig)

    suspend fun capturePhoto(
        options: PhotoCaptureOptions = PhotoCaptureOptions()
    ): CameraMediaResult

    suspend fun startVideoRecording(
        options: VideoRecordingOptions = VideoRecordingOptions()
    )

    suspend fun stopVideoRecording(): CameraMediaResult

    suspend fun closeSession()

    suspend fun release()
}

/**
 * Configuration for one camera session.
 */
data class CameraSessionConfig(
    val cameraId: String,
    val enableAudio: Boolean = false
)

/**
 * Photo capture configuration.
 */
data class PhotoCaptureOptions(
    val jpegQuality: Int = 95
) {
    init {
        require(jpegQuality in 1..100) {
            "JPEG quality must be between 1 and 100."
        }
    }
}

/**
 * Video recording configuration.
 */
data class VideoRecordingOptions(
    val enableAudio: Boolean = false,
    val targetBitrate: Int? = null
) {
    init {
        require(targetBitrate == null || targetBitrate > 0) {
            "Target bitrate must be positive."
        }
    }
}

/**
 * Result returned after local media capture.
 */
data class CameraMediaResult(
    val localUri: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L
) {
    init {
        require(localUri.isNotBlank()) {
            "Media URI cannot be empty."
        }
        require(width > 0 && height > 0) {
            "Media dimensions must be positive."
        }
        require(durationMs >= 0) {
            "Media duration cannot be negative."
        }
    }
}
