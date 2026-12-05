
package com.monolith.camera.core

/**
 * Reusable camera configuration profile.
 *
 * Profiles describe user preferences. The camera engine
 * must validate hardware support before applying them.
 */
data class CameraProfile(
    val id: String,
    val name: String,
    val controlSettings: CameraControlSettings = CameraControlSettings(),
    val photoResolution: CameraResolution? = null,
    val videoResolution: CameraResolution? = null,
    val photoFormat: PhotoFormat = PhotoFormat.JPEG,
    val videoCodec: VideoCodec = VideoCodec.H264,
    val videoFrameRate: Int = 30,
    val isBuiltIn: Boolean = false,
    val schemaVersion: Int = 1
) {
    init {
        require(id.isNotBlank()) {
            "Profile ID cannot be empty."
        }
        require(name.isNotBlank()) {
            "Profile name cannot be empty."
        }
        require(videoFrameRate in 1..240) {
            "Video frame rate must be between 1 and 240."
        }
        require(schemaVersion > 0) {
            "Schema version must be positive."
        }
    }
}

/**
 * Requested output dimensions.
 * Actual supported sizes are determined by the camera engine.
 */
data class CameraResolution(
    val width: Int,
    val height: Int
) {
    init {
        require(width > 0 && height > 0) {
            "Resolution dimensions must be positive."
        }
    }
}

enum class PhotoFormat {
    JPEG,
    HEIF,
    RAW
}

enum class VideoCodec {
    H264,
    H265,
    AV1
}
