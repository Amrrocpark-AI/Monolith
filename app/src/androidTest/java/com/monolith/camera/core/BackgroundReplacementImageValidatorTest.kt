
package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Tests RGBA background image memory integrity.
 */
class BackgroundReplacementImageValidatorTest {

    @Test
    fun acceptsValidRgbaImage() {
        val result = validate(createImage())

        assertTrue(result.isValid)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun acceptsPaddedRows() {
        val result = validate(
            createImage(
                rowStride = 12,
                buffer = ByteBuffer.allocate(20)
                    .asReadOnlyBuffer()
            )
        )

        assertTrue(result.isValid)
    }

    @Test
    fun rejectsNonPositiveWidth() {
        val result = validate(
            createImage(width = 0)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("width must be positive")
            }
        )
    }

    @Test
    fun rejectsNonPositiveHeight() {
        val result = validate(
            createImage(height = 0)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("height must be positive")
            }
        )
    }

    @Test
    fun rejectsRowStrideSmallerThanRgbaRow() {
        val result = validate(
            createImage(rowStride = 7)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("row stride is smaller")
            }
        )
    }

    @Test
    fun rejectsWritableBuffer() {
        val result = validate(
            createImage(
                buffer = ByteBuffer.allocate(16)
            )
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("must be read-only")
            }
        )
    }

    @Test
    fun rejectsInsufficientRemainingBuffer() {
        val buffer = ByteBuffer.allocate(24)
            .apply {
                position(9)
            }
            .asReadOnlyBuffer()

        val result = validate(
            createImage(buffer = buffer)
        )

        assertFalse(result.isValid)
        assertTrue(
            result.errors.any {
                it.contains("not contain enough RGBA data")
            }
        )
    }

    private fun validate(
        image: BackgroundReplacementImage
    ): BackgroundReplacementImageValidationResult {
        return BackgroundReplacementImageValidator.validate(image)
    }

    private fun createImage(
        width: Int = 2,
        height: Int = 2,
        rowStride: Int = 8,
        buffer: ByteBuffer = ByteBuffer.allocate(16)
            .asReadOnlyBuffer()
    ): BackgroundReplacementImage {
        return TestBackgroundImage(
            width = width,
            height = height,
            rowStride = rowStride,
            rgbaBuffer = buffer
        )
    }

    private data class TestBackgroundImage(
        override val width: Int,
        override val height: Int,
        override val rowStride: Int,
        override val rgbaBuffer: ByteBuffer
    ) : BackgroundReplacementImage
}
