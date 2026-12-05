
package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Validates image-plane counts, strides and accessible buffer sizes.
 *
 * This validator does not modify buffers or take ownership of frames.
 */
object CameraFramePlaneLayoutValidator {

    fun validate(
        frame: CameraFrame
    ): CameraFramePlaneLayoutValidationResult {

        val errors = mutableListOf<String>()

        if (frame.width <= 0 || frame.height <= 0) {
            errors += "Frame dimensions must be positive."
            return result(errors)
        }

        when (frame.pixelFormat) {
            CameraPixelFormat.RGBA_8888 -> {
                if (frame.planes.size != 1) {
                    errors += "RGBA_8888 requires exactly one plane."
                } else {
                    validatePlane(
                        plane = frame.planes[0],
                        width = frame.width,
                        height = frame.height,
                        minimumPixelStride = 4,
                        sampleBytes = 4,
                        index = 0,
                        errors = errors
                    )
                }
            }

            CameraPixelFormat.RGB_888 -> {
                if (frame.planes.size != 1) {
                    errors += "RGB_888 requires exactly one plane."
                } else {
                    validatePlane(
                        plane = frame.planes[0],
                        width = frame.width,
                        height = frame.height,
                        minimumPixelStride = 3,
                        sampleBytes = 3,
                        index = 0,
                        errors = errors
                    )
                }
            }

            CameraPixelFormat.YUV_420_888 -> {
                if (frame.planes.size != 3) {
                    errors += "YUV_420_888 requires exactly three planes."
                } else {
                    val yPlane = frame.planes[0]
                    val uPlane = frame.planes[1]
                    val vPlane = frame.planes[2]

                    if (yPlane.pixelStride != 1) {
                        errors += "YUV_420_888 Y plane pixel stride must be 1."
                    }

                    if (uPlane.rowStride != vPlane.rowStride) {
                        errors += "YUV_420_888 U and V planes must have matching row strides."
                    }

                    if (uPlane.pixelStride != vPlane.pixelStride) {
                        errors += "YUV_420_888 U and V planes must have matching pixel strides."
                    }

                    val chromaWidth =
                        frame.width / 2 + frame.width % 2

                    val chromaHeight =
                        frame.height / 2 + frame.height % 2

                    validatePlane(
                        plane = yPlane,
                        width = frame.width,
                        height = frame.height,
                        minimumPixelStride = 1,
                        sampleBytes = 1,
                        index = 0,
                        errors = errors
                    )

                    validatePlane(
                        plane = uPlane,
                        width = chromaWidth,
                        height = chromaHeight,
                        minimumPixelStride = 1,
                        sampleBytes = 1,
                        index = 1,
                        errors = errors
                    )

                    validatePlane(
                        plane = vPlane,
                        width = chromaWidth,
                        height = chromaHeight,
                        minimumPixelStride = 1,
                        sampleBytes = 1,
                        index = 2,
                        errors = errors
                    )
                }
            }

            CameraPixelFormat.UNKNOWN -> {
                errors += "Unknown pixel format has no valid plane layout."
            }
        }

        return result(errors)
    }

    private fun validatePlane(
        plane: CameraFramePlane,
        width: Int,
        height: Int,
        minimumPixelStride: Int,
        sampleBytes: Int,
        index: Int,
        errors: MutableList<String>
    ) {
        if (plane.pixelStride < minimumPixelStride) {
            errors += "Plane $index pixel stride is too small."
            return
        }

        if (plane.rowStride <= 0) {
            errors += "Plane $index row stride must be positive."
            return
        }

        val minimumRowBytes: Long
        val requiredBytes: Long

        try {
            minimumRowBytes = Math.addExact(
                Math.multiplyExact(
                    (width - 1).toLong(),
                    plane.pixelStride.toLong()
                ),
                sampleBytes.toLong()
            )

            if (plane.rowStride.toLong() < minimumRowBytes) {
                errors += "Plane $index row stride is too small."
                return
            }

            requiredBytes = Math.addExact(
                Math.multiplyExact(
                    (height - 1).toLong(),
                    plane.rowStride.toLong()
                ),
                minimumRowBytes
            )
        } catch (_: ArithmeticException) {
            errors += "Plane $index required buffer size overflows."
            return
        }

        if (plane.buffer.remaining().toLong() < requiredBytes) {
            errors += "Plane $index buffer does not contain enough image data."
        }
    }

    private fun result(
        errors: List<String>
    ): CameraFramePlaneLayoutValidationResult {
        return CameraFramePlaneLayoutValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Result of validating camera frame plane memory layout.
 */
data class CameraFramePlaneLayoutValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)
