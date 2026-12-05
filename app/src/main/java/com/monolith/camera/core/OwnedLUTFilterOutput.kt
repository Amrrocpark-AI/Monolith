
package com.monolith.camera.core

import java.nio.ByteBuffer

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Default resource-owning output implementation for LUT filtering.
 *
 * The supplied buffer ownership is transferred to this output.
 * The caller must not retain or mutate writable aliases afterward.
 *
 * The shared base class validates the RGBA layout, restricts the
 * exposed buffer region, and enforces the close lifecycle.
 */
class OwnedLUTFilterOutput(
    width: Int,
    height: Int,
    rowStride: Int,
    alphaMode: RgbaAlphaMode,
    ownedBuffer: ByteBuffer
) : AbstractRgbaFrameOutput(
    width = width,
    height = height,
    rowStride = rowStride,
    alphaMode = alphaMode,
    ownedBuffer = ownedBuffer
), LUTFilterOutput {

    /**
     * This implementation owns only a ByteBuffer reference.
     *
     * The base class releases that reference during close().
     * No additional native resource is owned here.
     */
    override fun releaseResources() {
        // No additional resources to release.
    }
}
