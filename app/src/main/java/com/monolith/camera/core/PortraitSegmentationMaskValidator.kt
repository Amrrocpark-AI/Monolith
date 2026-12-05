
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates the integrity of portrait segmentation masks.
 *
 * The validator does not take ownership of the mask
 * and does not modify its buffer.
 */
object PortraitSegmentationMaskValidator {

    fun validate(
        mask: PortraitSegmentationMask,
        expectedFrameTimestampNanos: Long
    ): PortraitSegmentationMaskValidationResult {

        val errors = mutableListOf<String>()

        if (expectedFrameTimestampNanos < 0L) {
            errors += "Expected frame timestamp cannot be negative."
        }

        if (mask.frameTimestampNanos < 0L) {
            errors += "Mask frame timestamp cannot be negative."
        } else if (
            mask.frameTimestampNanos != expectedFrameTimestampNanos
        ) {
            errors += "Mask timestamp does not match the camera frame."
        }

        val width = mask.width
        val height = mask.height
        val rowStride = mask.rowStride
        val buffer = mask.alphaBuffer

        if (width <= 0) {
            errors += "Mask width must be positive."
        }

        if (height <= 0) {
            errors += "Mask height must be positive."
        }

        if (rowStride <= 0) {
            errors += "Mask row stride must be positive."
        }

        if (!buffer.isReadOnly) {
            errors += "Mask buffer must be read-only."
        }

        if (width > 0 && rowStride > 0) {
            if (rowStride < width) {
                errors += "Mask row stride is smaller than mask width."
            }
        }

        if (
            width > 0 &&
            height > 0 &&
            rowStride > 0 &&
            rowStride >= width
        ) {
            val requiredBytes = try {
                Math.addExact(
                    Math.multiplyExact(
                        (height - 1).toLong(),
                        rowStride.toLong()
                    ),
                    width.toLong()
                )
            } catch (_: ArithmeticException) {
                errors += "Mask required buffer size overflows."
                null
            }

            if (
                requiredBytes != null &&
                buffer.remaining().toLong() < requiredBytes
            ) {
                errors += "Mask buffer does not contain enough alpha data."
            }
        }

        return PortraitSegmentationMaskValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.toList()
        )
    }
}

/**
 * Result of validating a portrait segmentation mask.
 */
data class PortraitSegmentationMaskValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
