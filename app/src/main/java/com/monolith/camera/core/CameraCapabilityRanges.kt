package com.monolith.camera.core

/**
 * Hardware-reported limits for camera controls.
 *
 * A null range has two possible meanings:
 * - discovered = false: capability has not been inspected yet.
 * - discovered = true: capability was inspected but no usable range exists.
 *
 * The engine must never invent missing capability values.
 */
data class CameraCapabilityRanges(
    val zoomRatio: CameraFloatRange? = null,
    val exposureCompensation: CameraIntRange? = null,
    val iso: CameraIntRange? = null,
    val exposureTimeNs: CameraLongRange? = null,
    val focusDistanceDiopters: CameraFloatRange? = null,
    val videoFrameRate: CameraIntRange? = null,

    val zoomRatioDiscovered: Boolean = false,
    val exposureCompensationDiscovered: Boolean = false,
    val isoDiscovered: Boolean = false,
    val exposureTimeDiscovered: Boolean = false,
    val focusDistanceDiscovered: Boolean = false,
    val videoFrameRateDiscovered: Boolean = false
)

/**
 * Inclusive integer range.
 */
data class CameraIntRange(
    val minimum: Int,
    val maximum: Int
) {
    init {
        require(minimum <= maximum) {
            "Minimum value cannot exceed maximum."
        }
    }

    operator fun contains(value: Int): Boolean {
        return value in minimum..maximum
    }
}

/**
 * Inclusive long range.
 */
data class CameraLongRange(
    val minimum: Long,
    val maximum: Long
) {
    init {
        require(minimum > 0L && maximum >= minimum) {
            "Invalid positive long range."
        }
    }

    operator fun contains(value: Long): Boolean {
        return value in minimum..maximum
    }
}

/**
 * Inclusive finite floating-point range.
 */
data class CameraFloatRange(
    val minimum: Float,
    val maximum: Float
) {
    init {
        require(
            minimum.isFinite() &&
                maximum.isFinite() &&
                minimum <= maximum
        ) {
            "Invalid floating-point range."
        }
    }

    operator fun contains(value: Float): Boolean {
        return value.isFinite() &&
            value >= minimum &&
            value <= maximum
    }
}
