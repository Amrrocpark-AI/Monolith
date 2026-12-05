
package com.monolith.camera.core

import java.io.InputStream

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

/**
 * Imports local 3D LUT files.
 *
 * This subsystem is independent from LUT filtering.
 * It does not access Android APIs, camera sessions,
 * network services, or external AI models.
 *
 * The caller retains ownership of the input stream.
 * Implementations must not close or retain that stream.
 */
interface LUTImportEngine {

    suspend fun import(
        input: InputStream,
        options: LUTImportOptions = LUTImportOptions()
    ): LUTImportResult
}

/**
 * Import limits and parsing configuration.
 */
data class LUTImportOptions(
    val maximumInputBytes: Long = 8L * 1024L * 1024L,
    val maximumLineLength: Int = 4096,
    val maximumEdgeSize: Int = ColorLut3DValidator.MAX_EDGE_SIZE
) {
    init {
        require(maximumInputBytes in 1L..64L * 1024L * 1024L) {
            "Maximum input size must be between 1 byte and 64 MiB."
        }

        require(maximumLineLength in 64..16384) {
            "Maximum line length must be between 64 and 16384."
        }

        require(
            maximumEdgeSize in
                ColorLut3DValidator.MIN_EDGE_SIZE..
                ColorLut3DValidator.MAX_EDGE_SIZE
        ) {
            "Maximum LUT edge size is outside supported limits."
        }
    }
}

/**
 * Result of importing a LUT file.
 */
sealed interface LUTImportResult {

    data class Success(
        val lut: ColorLut3D,
        val metadata: LUTImportMetadata
    ) : LUTImportResult

    data class Failure(
        val reason: LUTImportFailureReason,
        val message: String
    ) : LUTImportResult
}

/**
 * Metadata extracted during import.
 */
data class LUTImportMetadata(
    val format: LUTImportFormat,
    val edgeSize: Int,
    val title: String?,
    val domainMinimum: List<Float>,
    val domainMaximum: List<Float>,
    val inputBytes: Long
)

/**
 * Supported LUT file formats.
 */
enum class LUTImportFormat {
    CUBE_3D
}

/**
 * Explicit import failure categories.
 */
enum class LUTImportFailureReason {
    EMPTY_INPUT,
    INPUT_TOO_LARGE,
    INVALID_ENCODING,
    INVALID_SYNTAX,
    UNSUPPORTED_FORMAT,
    MISSING_LUT_SIZE,
    INVALID_LUT_SIZE,
    INVALID_DOMAIN,
    INVALID_COLOR_VALUE,
    INCOMPLETE_COLOR_DATA,
    EXCESS_COLOR_DATA,
    INVALID_LUT_DATA,
    PROCESSING_FAILED
}
