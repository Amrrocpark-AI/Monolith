package com.monolith.camera.core

import java.nio.ByteBuffer

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Shared resource contract for processed RGBA8888 images.
 *
 * Memory ownership belongs exclusively to the implementation.
 * Consumers must close the output when processing is complete.
 *
 * Buffer contract:
 * - The returned buffer must be read-only.
 * - Its remaining region must contain the complete image data.
 * - Its position marks the beginning of the valid image data.
 * - Its limit must not expose memory outside the valid output region.
 * - Each getter access must return an independent buffer view.
 * - Reading or changing one returned view must not change
 *   another consumer's buffer position or limit.
 *
 * Lifetime contract:
 * - Buffer data remains valid until close().
 * - Access after close() is invalid.
 * - close() must be safe to call repeatedly.
 * - Consumers must never retain the buffer after close().
 *
 * Layout contract:
 * - Pixels use RGBA8888 channel order.
 * - rowStride is measured in bytes.
 * - Each row contains at least width * 4 valid pixel bytes.
 * - Padding between rows is permitted.
 *
 * Alpha contract:
 * - alphaMode must explicitly describe the alpha representation.
 * - Consumers must not assume a default alpha representation.
 */
interface RgbaFrameOutput : AutoCloseable {

    val width: Int

    val height: Int

    val rowStride: Int

    val alphaMode: RgbaAlphaMode

    val rgbaBuffer: ByteBuffer

    override fun close()
}
