
package com.monolith.camera.core

import java.nio.ByteBuffer
import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Applies configurable color adjustments to camera frames.
 *
 * This engine does not own the camera session or input frame.
 * Processing must remain local and must not require internet.
 *
 * LUT processing belongs to a separate engine.
 */
interface ColorGradingEngine {

    val state: StateFlow<ColorGradingState>

    suspend fun initialize()

    suspend fun process(
        frame: CameraFrame,
        settings: ColorGradingSettings =
            ColorGradingSettings()
    ): ColorGradingResult

    suspend fun release()
}

/**
 * Runtime state owned by color grading.
 */
sealed interface ColorGradingState {

    data object Uninitialized : ColorGradingState

    data object Initializing : ColorGradingState

    data object Ready : ColorGradingState

    data class Processing(
        val frameTimestampNanos: Long
    ) : ColorGradingState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : ColorGradingState

    data object Released : ColorGradingState
}

/**
 * User-configurable color adjustment values.
 *
 * Neutral values preserve the original image.
 * All values use normalized ranges.
 */
data class ColorGradingSettings(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f
) {
    init {
        require(brightness.isFinite() && brightness in -1f..1f) {
            "Brightness must be between -1 and 1."
        }

        require(contrast.isFinite() && contrast in 0f..2f) {
            "Contrast must be between 0 and 2."
        }

        require(saturation.isFinite() && saturation in 0f..2f) {
            "Saturation must be between 0 and 2."
        }

        require(temperature.isFinite() && temperature in -1f..1f) {
            "Temperature must be between -1 and 1."
        }

        require(tint.isFinite() && tint in -1f..1f) {
            "Tint must be between -1 and 1."
        }
    }
}

/**
 * Output of one color grading operation.
 *
 * The returned image is owned by the caller
 * and must be closed after use.
 */
data class ColorGradingResult(
    val frameTimestampNanos: Long,
    val output: ColorGradingOutput
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }
    }
}

/**
 * Processed RGBA image.
 *
 * Buffer contents remain valid only until close().
 */
interface ColorGradingOutput : AutoCloseable {

    val width: Int

    val height: Int

    val rowStride: Int

    val rgbaBuffer: ByteBuffer

    override fun close()
}
