
package com.monolith.camera.core

/**
 * MONOLITH Camera System
 *
 * Central capability contract.
 * Android-independent: no camera hardware or UI dependencies.
 */
enum class CameraFeature {
    PHOTO_CAPTURE,
    VIDEO_RECORDING,
    FRONT_CAMERA,
    REAR_CAMERA,
    FLASH_CONTROL,
    ZOOM_CONTROL,
    FOCUS_CONTROL,
    EXPOSURE_CONTROL,
    WHITE_BALANCE,
    ISO_CONTROL,
    SHUTTER_SPEED,
    MANUAL_FOCUS,
    RAW_CAPTURE,
    HDR_CAPTURE,
    PORTRAIT_MODE,
    LIVE_BACKGROUND_BLUR,
    PERSON_DETECTION,
    OBJECT_DETECTION,
    TARGET_TRACKING,
    BACKGROUND_REPLACEMENT,
    LIVE_COLOR_GRADING,
    LUT_FILTERS,
    PRIVACY_PROTECTION_ZONES,
    CUSTOM_CONTROLS,
    CAMERA_PROFILES,
    LOCAL_GALLERY
}

/**
 * Describes the capabilities actually detected on a device.
 * Unsupported features must never be presented as available.
 */
data class CameraCapabilityProfile(
    val cameraId: String,
    val lensFacing: LensFacing,
    val supportedFeatures: Set<CameraFeature>,
    val maxDigitalZoom: Float = 1f,
    val supportsFlash: Boolean = false
) {
    fun supports(feature: CameraFeature): Boolean {
        return feature in supportedFeatures
    }
}

enum class LensFacing {
    FRONT,
    BACK,
    EXTERNAL,
    UNKNOWN
}

/**
 * Runtime states shared by the camera engines.
 */
sealed interface CameraRuntimeState {

    data object Idle : CameraRuntimeState

    data object Initializing : CameraRuntimeState

    data class Ready(
        val activeCameraId: String
    ) : CameraRuntimeState

    data object CapturingPhoto : CameraRuntimeState

    data class RecordingVideo(
        val startedAtElapsedRealtimeMs: Long
    ) : CameraRuntimeState

    data class Error(
        val code: String,
        val recoverable: Boolean
    ) : CameraRuntimeState
}
