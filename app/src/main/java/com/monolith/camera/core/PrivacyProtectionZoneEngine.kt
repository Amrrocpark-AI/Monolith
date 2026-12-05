
package com.monolith.camera.core

import kotlinx.coroutines.flow.StateFlow

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Manages user-defined privacy protection zones.
 *
 * Zones are independent of person detection and target tracking.
 * This contract does not identify people or determine their identity.
 *
 * It evaluates configured zones against incoming frame dimensions.
 * Actual pixel concealment must be enforced by a separate
 * image-processing stage before media is saved or published.
 */
interface PrivacyProtectionZoneEngine {

    val state: StateFlow<PrivacyProtectionZoneState>

    suspend fun initialize()

    /**
     * Replaces the complete configured zone collection.
     *
     * The supplied list is treated as an immutable snapshot.
     */
    suspend fun replaceZones(
        zones: List<PrivacyProtectionZone>
    )

    /**
     * Evaluates configured zones for one frame.
     *
     * The caller retains ownership of the frame.
     * This operation must not retain frame buffers.
     */
    suspend fun evaluate(
        frame: CameraFrame
    ): PrivacyProtectionEvaluation

    suspend fun release()
}

/**
 * Runtime state owned by privacy protection zones.
 */
sealed interface PrivacyProtectionZoneState {

    data object Uninitialized : PrivacyProtectionZoneState

    data object Initializing : PrivacyProtectionZoneState

    data object Ready : PrivacyProtectionZoneState

    data class Evaluating(
        val frameTimestampNanos: Long
    ) : PrivacyProtectionZoneState

    data class Error(
        val code: CameraErrorCode,
        val recoverable: Boolean
    ) : PrivacyProtectionZoneState

    data object Released : PrivacyProtectionZoneState
}

/**
 * User-configured privacy zone.
 *
 * The identifier must remain stable while the zone exists.
 */
data class PrivacyProtectionZone(
    val id: String,
    val bounds: PrivacyZoneBounds,
    val protection: PrivacyZoneProtection
) {
    init {
        require(id.isNotBlank()) {
            "Privacy zone identifier cannot be empty."
        }
    }
}

/**
 * Normalized rectangular region relative to the frame.
 *
 * Coordinates range from 0 to 1.
 * Right and bottom are exclusive boundaries.
 */
data class PrivacyZoneBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    init {
        require(
            left.isFinite() &&
                top.isFinite() &&
                right.isFinite() &&
                bottom.isFinite() &&
                left >= 0f &&
                top >= 0f &&
                right <= 1f &&
                bottom <= 1f &&
                right > left &&
                bottom > top
        ) {
            "Privacy zone must be a valid normalized rectangle."
        }
    }
}

/**
 * Concealment policy requested for a privacy zone.
 *
 * These values describe the required output.
 * They do not claim that concealment has already been applied.
 */
enum class PrivacyZoneProtection {
    SOLID_CONCEALMENT,
    BLUR_CONCEALMENT
}

/**
 * Evaluation result for one frame.
 *
 * Every returned zone must be enforced by the downstream
 * image-processing pipeline before the frame is persisted.
 */
data class PrivacyProtectionEvaluation(
    val frameTimestampNanos: Long,
    val frameWidth: Int,
    val frameHeight: Int,
    val zones: List<PrivacyProtectionZone>
) {
    init {
        require(frameTimestampNanos >= 0L) {
            "Frame timestamp cannot be negative."
        }

        require(frameWidth > 0 && frameHeight > 0) {
            "Frame dimensions must be positive."
        }

        require(zones.map { it.id }.distinct().size == zones.size) {
            "Privacy zone identifiers must be unique."
        }
    }
}
