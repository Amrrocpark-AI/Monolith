
package com.monolith.camera.core

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Lifecycle and memory-boundary tests for
 * AbstractRgbaFrameOutput.
 */
class AbstractRgbaFrameOutputTest {

    @Test
    fun outputCapacityDoesNotExposeTrailingMemory() {
        val output = TestOutput(
            width = 2,
            height = 2,
            rowStride = 12,
            buffer = ByteBuffer.allocate(64)
        )

        val view = output.rgbaBuffer

        assertEquals(20, view.capacity())
        assertEquals(20, view.limit())
        assertTrue(view.isReadOnly)

        view.clear()

        assertEquals(20, view.remaining())

        output.close()
    }

    @Test
    fun outputUsesOnlyRemainingInputRegion() {
        val buffer = ByteBuffer.allocate(40)
        buffer.position(5)

        val output = TestOutput(
            width = 2,
            height = 2,
            rowStride = 12,
            buffer = buffer
        )

        val view = output.rgbaBuffer

        assertEquals(20, view.capacity())
        assertEquals(0, view.position())
        assertEquals(20, view.remaining())
        assertEquals(5, buffer.position())

        output.close()
    }

    @Test
    fun everyBufferAccessReturnsIndependentViews() {
        val output = TestOutput(
            width = 2,
            height = 2,
            rowStride = 8,
            buffer = ByteBuffer.allocate(16)
        )

        val first = output.rgbaBuffer
        val second = output.rgbaBuffer

        assertNotSame(first, second)
        assertTrue(first.isReadOnly)
        assertTrue(second.isReadOnly)

        first.position(4)

        assertEquals(0, second.position())

        output.close()
    }

    @Test
    fun closeReleasesResourcesOnlyOnce() {
        val output = TestOutput(
            width = 1,
            height = 1,
            rowStride = 4,
            buffer = ByteBuffer.allocate(4)
        )

        output.close()
        output.close()
        output.close()

        assertEquals(1, output.releaseCount)
    }

    @Test
    fun accessAfterCloseIsRejected() {
        val output = TestOutput(
            width = 1,
            height = 1,
            rowStride = 4,
            buffer = ByteBuffer.allocate(4)
        )

        output.close()

        var accessRejected = false

        try {
            output.rgbaBuffer
        } catch (exception: IllegalStateException) {
            accessRejected = true
        }

        assertTrue(accessRejected)
    }

    @Test
    fun rejectsBufferSmallerThanRequiredImageData() {
        var rejected = false

        try {
            TestOutput(
                width = 2,
                height = 2,
                rowStride = 12,
                buffer = ByteBuffer.allocate(19)
            )
        } catch (exception: IllegalArgumentException) {
            rejected = true
        }

        assertTrue(rejected)
    }

    @Test
    fun rejectsInvalidDimensions() {
        var rejected = false

        try {
            TestOutput(
                width = 0,
                height = 1,
                rowStride = 4,
                buffer = ByteBuffer.allocate(4)
            )
        } catch (exception: IllegalArgumentException) {
            rejected = true
        }

        assertTrue(rejected)
    }

    @Test
    fun outputBufferCannotBeWrittenTo() {
        val output = TestOutput(
            width = 1,
            height = 1,
            rowStride = 4,
            buffer = ByteBuffer.allocate(4)
        )

        val view = output.rgbaBuffer

        assertFalse(!view.isReadOnly)

        var writeRejected = false

        try {
            view.put(0, 1)
        } catch (exception: java.nio.ReadOnlyBufferException) {
            writeRejected = true
        }

        assertTrue(writeRejected)

        output.close()
    }

    private class TestOutput(
        width: Int,
        height: Int,
        rowStride: Int,
        buffer: ByteBuffer
    ) : AbstractRgbaFrameOutput(
        width = width,
        height = height,
        rowStride = rowStride,
        alphaMode = RgbaAlphaMode.STRAIGHT,
        ownedBuffer = buffer
    ) {

        var releaseCount = 0
            private set

        override fun releaseResources() {
            releaseCount++
        }
    }
}
