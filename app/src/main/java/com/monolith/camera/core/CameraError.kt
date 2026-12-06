
package com.monolith.camera.core

/**
 * Standardized failure categories for MONOLITH Camera System.
 */
enum class CameraErrorCode {
    PERMISSION_DENIED,
    CAMERA_UNAVAILABLE,
    CAMERA_IN_USE,
    PROCESSING_IN_PROGRESS,
    INITIALIZATION_IN_PROGRESS,
    CAMERA_DISCONNECTED,
    FEATURE_UNSUPPORTED,
    INVALID_CONFIGURATION,
    SESSION_NOT_ACTIVE,
    ENGINE_RELEASED,
    RESOURCE_RELEASE_FAILED,
    STORAGE_UNAVAILABLE,
    INSUFFICIENT_STORAGE,
    PHOTO_CAPTURE_FAILED,
    VIDEO_RECORDING_FAILED,
    MEDIA_FINALIZATION_FAILED,
    INITIALIZATION_FAILED,
    UNKNOWN
}

/**
 * Structured exception shared by camera components.
 *
 * recoverable indicates whether retrying may succeed
 * after the underlying problem is resolved.
 */
class CameraEngineException(
    val code: CameraErrorCode,
    override val message: String,
    val recoverable: Boolean,
    cause: Throwable? = null
) : Exception(message, cause)
