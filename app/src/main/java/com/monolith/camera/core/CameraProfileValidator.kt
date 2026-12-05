package com.monolith.camera.core

/**
 * Validates user camera profiles against reported hardware capabilities.
 *
 * This validator never changes user preferences and never assumes
 * that unknown hardware capabilities are supported.
 */
object CameraProfileValidator {

    fun validate(
        profile: CameraProfile,
        hardware: CameraHardwareProfile
    ): CameraProfileValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val settings = profile.controlSettings
        val ranges = hardware.ranges

        // Zoom
        if (settings.zoomRatio > hardware.camera.maxDigitalZoom) {
            errors += "Requested zoom exceeds the camera maximum."
        } else if (ranges.zoomRatio == null) {
            warnings += "Zoom range has not been verified."
        } else if (settings.zoomRatio !in ranges.zoomRatio) {
            errors += "Requested zoom is outside the supported range."
        }

        // Exposure compensation
        if (ranges.exposureCompensation == null) {
            if (settings.exposureCompensation != 0) {
                warnings += "Exposure compensation support is unknown."
            }
        } else if (
            settings.exposureCompensation !in ranges.exposureCompensation
        ) {
            errors += "Exposure compensation is outside the supported range."
        }

        // ISO
        settings.iso?.let { iso ->
            val range = ranges.iso
            if (range == null) {
                warnings += "ISO range has not been verified."
            } else if (iso !in range) {
                errors += "Requested ISO is outside the supported range."
            }
        }

        // Exposure time
        settings.exposureTimeNs?.let { exposure ->
            val range = ranges.exposureTimeNs
            if (range == null) {
                warnings += "Exposure time range has not been verified."
            } else if (exposure !in range) {
                errors += "Exposure time is outside the supported range."
            }
        }

        // Manual focus distance
        settings.focusDistanceDiopters?.let { distance ->
            val range = ranges.focusDistanceDiopters
            if (range == null) {
                warnings += "Manual focus range has not been verified."
            } else if (distance !in range) {
                errors += "Focus distance is outside the supported range."
            }
        }

        // Photo format
        if (!hardware.supportsPhotoFormat(profile.photoFormat)) {
            errors += "Requested photo format is not supported."
        }

        // Video codec
        if (!hardware.supportsVideoCodec(profile.videoCodec)) {
            errors += "Requested video codec is not supported."
        }

        // Video frame rate
        if (!hardware.supportsVideoFrameRate(profile.videoFrameRate)) {
            errors += "Requested video frame rate is not supported."
        }

        // Photo resolution
        profile.photoResolution?.let { resolution ->
            if (
                hardware.supportedPhotoResolutions.isNotEmpty() &&
                resolution !in hardware.supportedPhotoResolutions
            ) {
                errors += "Requested photo resolution is not supported."
            } else if (hardware.supportedPhotoResolutions.isEmpty()) {
                warnings += "Photo resolutions have not been verified."
            }
        }

        // Video resolution
        profile.videoResolution?.let { resolution ->
            if (
                hardware.supportedVideoResolutions.isNotEmpty() &&
                resolution !in hardware.supportedVideoResolutions
            ) {
                errors += "Requested video resolution is not supported."
            } else if (hardware.supportedVideoResolutions.isEmpty()) {
                warnings += "Video resolutions have not been verified."
            }
        }

        return CameraProfileValidationResult(
            isCompatible = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a camera profile.
 */
data class CameraProfileValidationResult(
    val isCompatible: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
