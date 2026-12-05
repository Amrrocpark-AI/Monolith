package com.monolith.camera.core

/**
 * Validates user camera profiles against detected hardware capabilities.
 *
 * Unknown capabilities produce warnings.
 * Explicitly unsupported settings produce errors.
 * User preferences are never modified.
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
        recordCapability(
            hardware.photoFormatSupport(profile.photoFormat),
            "Requested photo format is not supported.",
            "Photo format support has not been verified.",
            errors,
            warnings
        )

        // Video codec
        recordCapability(
            hardware.videoCodecSupport(profile.videoCodec),
            "Requested video codec is not supported.",
            "Video codec support has not been verified.",
            errors,
            warnings
        )

        // Video frame rate
        recordCapability(
            hardware.videoFrameRateSupport(profile.videoFrameRate),
            "Requested video frame rate is not supported.",
            "Video frame rate support has not been verified.",
            errors,
            warnings
        )

        // Photo resolution
        profile.photoResolution?.let { resolution ->
            recordCapability(
                hardware.photoResolutionSupport(resolution),
                "Requested photo resolution is not supported.",
                "Photo resolution support has not been verified.",
                errors,
                warnings
            )
        }

        // Video resolution
        profile.videoResolution?.let { resolution ->
            recordCapability(
                hardware.videoResolutionSupport(resolution),
                "Requested video resolution is not supported.",
                "Video resolution support has not been verified.",
                errors,
                warnings
            )
        }

        return CameraProfileValidationResult(
            isCompatible = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }

    private fun recordCapability(
        supported: Boolean?,
        unsupportedMessage: String,
        unknownMessage: String,
        errors: MutableList<String>,
        warnings: MutableList<String>
    ) {
        when (supported) {
            true -> Unit
            false -> errors += unsupportedMessage
            null -> warnings += unknownMessage
        }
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
