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
        } else if (settings.zoomRatio > 1f) {
            recordCapability(
                rangeSupport(
                    ranges.zoomRatio,
                    ranges.zoomRatioDiscovered,
                    settings.zoomRatio
                ),
                "Requested zoom is outside the supported range.",
                "Zoom range has not been verified.",
                errors,
                warnings
            )
        }

        // Exposure compensation
        if (settings.exposureCompensation != 0) {
            recordCapability(
                rangeSupport(
                    ranges.exposureCompensation,
                    ranges.exposureCompensationDiscovered,
                    settings.exposureCompensation
                ),
                "Exposure compensation is outside the supported range.",
                "Exposure compensation support has not been verified.",
                errors,
                warnings
            )
        }

        // ISO
        settings.iso?.let { iso ->
            recordCapability(
                rangeSupport(
                    ranges.iso,
                    ranges.isoDiscovered,
                    iso
                ),
                "Requested ISO is outside the supported range.",
                "ISO range has not been verified.",
                errors,
                warnings
            )
        }

        // Exposure time
        settings.exposureTimeNs?.let { exposure ->
            recordCapability(
                rangeSupport(
                    ranges.exposureTimeNs,
                    ranges.exposureTimeDiscovered,
                    exposure
                ),
                "Exposure time is outside the supported range.",
                "Exposure time range has not been verified.",
                errors,
                warnings
            )
        }

        // Manual focus distance
        settings.focusDistanceDiopters?.let { distance ->
            recordCapability(
                rangeSupport(
                    ranges.focusDistanceDiopters,
                    ranges.focusDistanceDiscovered,
                    distance
                ),
                "Focus distance is outside the supported range.",
                "Manual focus range has not been verified.",
                errors,
                warnings
            )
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
        val frameRateListSupport =
            hardware.videoFrameRateSupport(profile.videoFrameRate)

        val frameRateRangeSupport = rangeSupport(
            ranges.videoFrameRate,
            ranges.videoFrameRateDiscovered,
            profile.videoFrameRate
        )

        val frameRateSupport = when {
            frameRateListSupport == false ||
                frameRateRangeSupport == false -> false

            frameRateListSupport == true -> true

            else -> null
        }

        recordCapability(
            frameRateSupport,
            "Requested video frame rate is not supported.",
            "Video frame rate support has not been fully verified.",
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

    private fun rangeSupport(
        range: CameraIntRange?,
        discovered: Boolean,
        value: Int
    ): Boolean? {
        return when {
            range != null -> value in range
            discovered -> false
            else -> null
        }
    }

    private fun rangeSupport(
        range: CameraLongRange?,
        discovered: Boolean,
        value: Long
    ): Boolean? {
        return when {
            range != null -> value in range
            discovered -> false
            else -> null
        }
    }

    private fun rangeSupport(
        range: CameraFloatRange?,
        discovered: Boolean,
        value: Float
    ): Boolean? {
        return when {
            range != null -> value in range
            discovered -> false
            else -> null
        }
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
