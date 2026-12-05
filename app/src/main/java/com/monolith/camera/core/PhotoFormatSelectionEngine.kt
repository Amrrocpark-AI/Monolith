
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Independent photo output format selection subsystem.
 */
interface PhotoFormatSelectionEngine {

    val state: StateFlow<PhotoFormatSelectionState>

    suspend fun configure(hardware: CameraHardwareProfile)

    suspend fun selectFormat(format: PhotoFormat)

    suspend fun release()
}

/**
 * Runtime state owned exclusively by photo format selection.
 */
sealed interface PhotoFormatSelectionState {

    data object Uninitialized : PhotoFormatSelectionState

    data class Ready(
        val cameraId: String,
        val selectedFormat: PhotoFormat?,
        val supportedFormats: Set<PhotoFormat>,
        val supportVerified: Boolean
    ) : PhotoFormatSelectionState

    data class Applying(
        val requestedFormat: PhotoFormat
    ) : PhotoFormatSelectionState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : PhotoFormatSelectionState

    data object Released : PhotoFormatSelectionState
}

/**
 * Pure validation for photo output format requests.
 */
object PhotoFormatSelectionValidator {

    fun validate(
        format: PhotoFormat,
        hardware: CameraHardwareProfile
    ): PhotoFormatSelectionValidationResult {

        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (!hardware.camera.supports(CameraFeature.PHOTO_CAPTURE)) {
            errors += "Photo capture is not supported."

            return PhotoFormatSelectionValidationResult(
                false,
                errors,
                warnings
            )
        }

        if (
            format == PhotoFormat.RAW &&
            !hardware.camera.supports(CameraFeature.RAW_CAPTURE)
        ) {
            errors += "RAW capture is not supported."
        }

        when (hardware.photoFormatSupport(format)) {
            true -> Unit

            false -> {
                errors += "Requested photo format is not supported."
            }

            null -> {
                warnings += "Photo format support has not been verified."
            }
        }

        return PhotoFormatSelectionValidationResult(
            isValid = errors.isEmpty(),
            errors = errors,
            warnings = warnings
        )
    }
}

/**
 * Result of validating a photo format request.
 */
data class PhotoFormatSelectionValidationResult(
    val isValid: Boolean,
    val errors: List<String>,
    val warnings: List<String>
)
