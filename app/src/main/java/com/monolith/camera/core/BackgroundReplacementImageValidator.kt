
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

import java.nio.ByteBuffer

/**
 * Validates local RGBA background image memory integrity.
 *
 * This validator does not modify the image buffer
 * and does not take ownership of the image.
 */
object BackgroundReplacementImageValidator {

    fun validate(
        image: BackgroundReplacementImage
    ): BackgroundReplacementImageValidationResult {

        val errors = mutableListOf<String>()

        val width = image.width
        val height = image.height
        val rowStride = image.rowStride
        val buffer = image.rgbaBuffer

        if (width <= 0) {
            errors += "Background width must be positive."
        }

        if (height <= 0) {
            errors += "Background height must be positive."
        }

        if (rowStride <= 0) {
            errors += "Background row stride must be positive."
        }

        if (!buffer.isReadOnly) {
            errors += "Background RGBA buffer must be read-only."
        }

        if (width > 0 && rowStride > 0) {
            val minimumRowBytes = try {
                Math.multiplyExact(
                    width.toLong(),
                    4L
                )
            } catch (_: ArithmeticException) {
                errors += "Background row size overflows."
                null
            }

            if (
                minimumRowBytes != null &&
                rowStride.toLong() < minimumRowBytes
            ) {
                errors += "Background row stride is smaller than RGBA row size."
            }

            if (
                minimumRowBytes != null &&
                rowStride.toLong() >= minimumRowBytes &&
                height > 0
            ) {
                val requiredBytes = try {
                    Math.addExact(
                        Math.multiplyExact(
                            (height - 1).toLong(),
                            rowStride.toLong()
                        ),
                        minimumRowBytes
                    )
                } catch (_: ArithmeticException) {
                    errors += "Background required buffer size overflows."
                    null
                }

                if (
                    requiredBytes != null &&
                    buffer.remaining().toLong() < requiredBytes
                ) {
                    errors += "Background buffer does not contain enough RGBA data."
                }
            }
        }

        return BackgroundReplacementImageValidationResult(
            isValid = errors.isEmpty(),
            errors = errors.toList()
        )
    }
}

/**
 * Result of validating a background replacement image.
 */
data class BackgroundReplacementImageValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
