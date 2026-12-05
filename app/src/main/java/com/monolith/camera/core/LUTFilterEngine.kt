
package com.monolith.camera.core

import java.nio.ByteBuffer
import java.nio.FloatBuffer
import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Applies a validated 3D color lookup table to camera frames.
 *
 * LUT filtering is independent from basic color grading.
 * This contract does not own the camera session, input frame,
 * LUT data, or returned output.
 *
 * All processing must remain local and offline.
 */
interface LUTFilterEngine {

    val state: StateFlow<LUTFilterState>

    suspend fun initialize()

    suspend fun process(
        frame: CameraFrame,
        lut: ColorLut3D,
        intensity: Float = 1f
    ): LUTFilterResult

    suspend fun release()
}

/**
 * Runtime state owned by LUT filtering.
 */
sealed interface LUTFilterState {

    data object Uninitialized : LUTFilterState

    data object Initializing : LUTFilterState

    data object Ready : LUTFilterState

    data class Processing(
        val frameTimestampNanos: Long
    ) : LUTFilterState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : LUTFilterState

    data object Released : LUTFilterState
}

/**
 * Immutable 3D RGB lookup table contract.
 *
 * Values are normalized floating-point RGB components.
 * Every component must be finite and within 0..1.
 *
 * Storage order:
 * - RGB components are interleaved.
 * - Red coordinate changes fastest.
 * - Green coordinate changes next.
 * - Blue coordinate changes slowest.
 *
 * Index:
 * ((blue * edgeSize + green) * edgeSize + red) * 3
 *
 * The values getter must return a fresh read-only view
 * positioned at zero on every access.
 *
 * The caller retains ownership of the underlying data.
 */
interface ColorLut3D {

    val edgeSize: Int

    val values: FloatBuffer
}

/**
 * Structural validation for 3D LUT data.
 *
 * This validator does not copy or take ownership of LUT data.
 */
object ColorLut3DValidator {

    const val MIN_EDGE_SIZE = 2
    const val MAX_EDGE_SIZE = 65
    const val COMPONENTS_PER_PIXEL = 3

    fun validate(lut: ColorLut3D): ColorLut3DValidationResult {

        val errors = mutableListOf<String>()

        if (lut.edgeSize !in MIN_EDGE_SIZE..MAX_EDGE_SIZE) {
            errors += "LUT edge size must be between 2 and 65."
        }

        val expectedComponents = if (
            lut.edgeSize in MIN_EDGE_SIZE..MAX_EDGE_SIZE
        ) {
            lut.edgeSize.toLong() *
                lut.edgeSize.toLong() *
                lut.edgeSize.toLong() *
                COMPONENTS_PER_PIXEL
        } else {
            -1L
        }

        val buffer = lut.values

        if (!buffer.isReadOnly) {
            errors += "LUT values must use a read-only buffer."
        }

        if (
            expectedComponents > 0L &&
            buffer.remaining().toLong() != expectedComponents
        ) {
            errors += "LUT data size does not match its edge size."
        }

        if (expectedComponents > 0L && buffer.remaining().toLong() == expectedComponents) {
            val values = buffer.duplicate()

            while (values.hasRemaining()) {
                val component = values.get()

                if (!component.isFinite() || component !in 0f..1f) {
                    errors += "LUT components must be finite and between 0 and 1."
                    break
                }
            }
        }

        return ColorLut3DValidationResult(
            isValid = errors.isEmpty(),
            errors = errors
        )
    }
}

/**
 * Result of validating a 3D LUT.
 */
data class ColorLut3DValidationResult(
    val isValid: Boolean,
    val errors: List<String>
)

/**
 * Result of one LUT filtering operation.
 *
 * The caller owns the returned output and must close it.
 */
data class LUTFilterResult(
    val frameTimestampNanos: Long,
    val output: LUTFilterOutput
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }
    }
}

/**
 * Processed RGBA image produced by LUT filtering.
 *
 * The buffer must be read-only.
 * Its contents remain valid only until close().
 */
interface LUTFilterOutput : AutoCloseable {

    val width: Int

    val height: Int

    val rowStride: Int

    val rgbaBuffer: ByteBuffer

    override fun close()
}
