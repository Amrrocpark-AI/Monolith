
package com.monolith.camera.core

import java.nio.FloatBuffer

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Immutable, privately owned snapshot of a 3D color LUT.
 *
 * Input data is copied during construction.
 * Later mutations through the original buffer cannot affect this LUT.
 * Every values access returns a fresh read-only view at position zero.
 */
class OwnedColorLut3D private constructor(
    override val edgeSize: Int,
    private val components: FloatArray
) : ColorLut3D {

    override val values: FloatBuffer
        get() = FloatBuffer.wrap(components)
            .asReadOnlyBuffer()

    companion object {

        fun create(
            edgeSize: Int,
            source: FloatBuffer
        ): OwnedColorLut3D {
            require(
                edgeSize in ColorLut3DValidator.MIN_EDGE_SIZE..
                    ColorLut3DValidator.MAX_EDGE_SIZE
            ) {
                "LUT edge size must be between 2 and 65."
            }

            val expectedComponents =
                edgeSize.toLong() *
                    edgeSize.toLong() *
                    edgeSize.toLong() *
                    ColorLut3DValidator.COMPONENTS_PER_PIXEL

            require(expectedComponents <= Int.MAX_VALUE) {
                "LUT component count exceeds supported capacity."
            }

            val snapshot = source.duplicate()

            require(snapshot.remaining().toLong() == expectedComponents) {
                "LUT data size does not match its edge size."
            }

            val copiedComponents =
                FloatArray(expectedComponents.toInt())

            for (index in copiedComponents.indices) {
                val component = snapshot.get()

                require(component.isFinite() && component in 0f..1f) {
                    "LUT components must be finite and between 0 and 1."
                }

                copiedComponents[index] = component
            }

            return OwnedColorLut3D(
                edgeSize = edgeSize,
                components = copiedComponents
            )
        }
    }
}
