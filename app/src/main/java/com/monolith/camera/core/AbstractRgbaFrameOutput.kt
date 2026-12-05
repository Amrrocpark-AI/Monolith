
package com.monolith.camera.core

import java.nio.ByteBuffer

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Shared lifecycle implementation for processed RGBA outputs.
 *
 * Ownership of the supplied buffer is transferred to this object.
 * The caller must not retain or mutate any writable alias afterward.
 *
 * Subclasses remain responsible for releasing their actual
 * underlying resources through releaseResources().
 */
abstract class AbstractRgbaFrameOutput(
    width: Int,
    height: Int,
    rowStride: Int,
    alphaMode: RgbaAlphaMode,
    ownedBuffer: ByteBuffer
) : RgbaFrameOutput {

    private val lock = Any()

    private var closed = false

    private var backingBuffer: ByteBuffer? =
        ownedBuffer.slice().asReadOnlyBuffer()

    private val outputWidth = width
    private val outputHeight = height
    private val outputRowStride = rowStride
    private val outputAlphaMode = alphaMode

    init {
        val validation = RgbaFrameOutputValidator.validate(this)

        require(validation.isValid) {
            validation.errors.joinToString(separator = " ")
        }
    }

    override val width: Int
        get() = readOpen { outputWidth }

    override val height: Int
        get() = readOpen { outputHeight }

    override val rowStride: Int
        get() = readOpen { outputRowStride }

    override val alphaMode: RgbaAlphaMode
        get() = readOpen { outputAlphaMode }

    override val rgbaBuffer: ByteBuffer
        get() = readOpen {
            checkNotNull(backingBuffer).asReadOnlyBuffer()
        }

    private fun <T> readOpen(operation: () -> T): T {
        return synchronized(lock) {
            check(!closed) {
                "RGBA output has already been closed."
            }

            operation()
        }
    }

    /**
     * Releases resources owned by the concrete implementation.
     *
     * This method is invoked once by close().
     */
    protected abstract fun releaseResources()

    /**
     * Closes this output safely.
     *
     * Repeated calls do not invoke resource release again.
     * Accessing output properties after closing is invalid.
     */
    final override fun close() {
        val shouldRelease = synchronized(lock) {
            if (closed) {
                false
            } else {
                closed = true
                backingBuffer = null
                true
            }
        }

        if (shouldRelease) {
            releaseResources()
        }
    }
}
