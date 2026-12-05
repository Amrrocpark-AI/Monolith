
package com.monolith.camera.core

import java.nio.ByteBuffer

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Shared contract for processed RGBA image outputs.
 *
 * Implementations own their output memory.
 * Consumers must close the output when processing is complete.
 *
 * The buffer must be read-only and remain valid until close().
 * Implementations must make close() safe to call repeatedly.
 */
interface RgbaFrameOutput : AutoCloseable {

    val width: Int

    val height: Int

    val rowStride: Int

    val rgbaBuffer: ByteBuffer

    override fun close()
}
