
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates the structural integrity of processed RGBA outputs.
 *
 * This validator does not take ownership of the output
 * and never changes the original buffer position.
 */
object RgbaFrameOutputValidator {

    private const val BYTES_PER_PIXEL = 4L

    fun validate(output: RgbaFrameOutput): RgbaFrameOutputValidationResult {
        val errors = mutableListOf<String>()

        val width = output.width
        val height = output.height
        val rowStride = output.rowStride
        val buffer = output.rgbaBuffer

        if (width <= 0) {
            errors += "Output width must be positive."
        }

        if (height <= 0) {
            errors += "Output height must be positive."
        }

        if (rowStride <= 0) {
            errors += "Output row stride must be positive."
        }

        if (!buffer.isReadOnly) {
            errors += "Output buffer must be read-only."
        }

        if (width > 0 && rowStride > 0) {
            val minimumRowBytes = width.toLong() * BYTES_PER_PIXEL

            if (rowStride.toLong() < minimumRowBytes) {
                errors += "Output row stride is smaller than the RGBA row size."
            }
        }

        if (
            width > 0 &&
            height > 0 &&
            rowStride > 0 &&
            rowStride.toLong() >= width.toLong() * BYTES_PER_PIXEL
        ) {
            val minimumRowBytes = width.toLong() * BYTES_PER_PIXEL

            val requiredBytes =
                (height.toLong() - 1L) * rowStride.toLong() +
                    minimumRowBytes

            if (buffer.remaining().toLong() < requiredBytes) {
                errors += "Output buffer does not contain enough RGBA data."
            }
        }

        return RgbaFrameOutputValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.toList()
        )
    }
}

/**
 * Result of validating a processed RGBA output.
 */
data class RgbaFrameOutputValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
