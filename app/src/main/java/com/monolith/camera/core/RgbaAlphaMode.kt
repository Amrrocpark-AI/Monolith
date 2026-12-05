package com.monolith.camera.core

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Defines how the alpha channel is represented
 * in an RGBA8888 output buffer.
 */
enum class RgbaAlphaMode {

    /**
     * RGB channels contain their original color values.
     * Alpha is stored independently.
     */
    STRAIGHT,

    /**
     * RGB channels are already multiplied by alpha.
     */
    PREMULTIPLIED,

    /**
     * Every pixel is fully opaque.
     * Alpha must represent 255.
     */
    OPAQUE
}
