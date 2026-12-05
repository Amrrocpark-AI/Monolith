package com.monolith.camera.core

/**
 * Complete hardware description for one physical camera.
 *
 * Separates detected hardware capabilities from user preferences.
 * Only values reported by the active camera implementation are allowed.
 */
data class CameraHardwareProfile(
    val camera: CameraCapabilityProfile,
    val ranges: CameraCapabilityRanges = CameraCapabilityRanges(),

    val supportedPhotoResolutions: Set<CameraResolution> = emptySet(),
    val supportedVideoResolutions: Set<CameraResolution> = emptySet(),

    val supportedPhotoFormats: Set<PhotoFormat> = emptySet(),
    val supportedVideoCodecs: Set<VideoCodec> = emptySet(),
    val supportedVideoFrameRates: Set<Int> = emptySet(),

    val photoResolutionsDiscovered: Boolean = false,
    val videoResolutionsDiscovered: Boolean = false,
    val photoFormatsDiscovered: Boolean = false,
    val videoCodecsDiscovered: Boolean = false,
    val videoFrameRatesDiscovered: Boolean = false
) {
    init {
        require(camera.cameraId.isNotBlank()) {
            "Camera ID cannot be empty."
        }

        require(
            camera.maxDigitalZoom.isFinite() &&
                camera.maxDigitalZoom >= 1f
        ) {
            "Maximum digital zoom must be finite and at least 1."
        }

        require(
            ranges.zoomRatio == null ||
                ranges.zoomRatio.maximum <= camera.maxDigitalZoom
        ) {
            "Zoom range cannot exceed the camera maximum zoom."
        }

        require(
            camera.supportsFlash ==
                camera.supports(CameraFeature.FLASH_CONTROL)
        ) {
            "Flash capability declarations are inconsistent."
        }

        require(supportedVideoFrameRates.all { it > 0 }) {
            "Supported frame rates must be positive."
        }

        require(
            ranges.videoFrameRate == null ||
                supportedVideoFrameRates.all {
                    it in ranges.videoFrameRate
                }
        ) {
            "A supported frame rate is outside the reported range."
        }
    }

fun supportsPhotoFormat(format: PhotoFormat): Boolean {
    return photoFormatSupport(format) == true
}

fun supportsVideoCodec(codec: VideoCodec): Boolean {
    return videoCodecSupport(codec) == true
}

fun supportsVideoFrameRate(frameRate: Int): Boolean {
    return videoFrameRateSupport(frameRate) == true
}

fun photoFormatSupport(format: PhotoFormat): Boolean? {
    return if (!photoFormatsDiscovered) null
    else format in supportedPhotoFormats
}

fun videoCodecSupport(codec: VideoCodec): Boolean? {
    return if (!videoCodecsDiscovered) null
    else codec in supportedVideoCodecs
}

fun videoFrameRateSupport(frameRate: Int): Boolean? {
    return if (!videoFrameRatesDiscovered) null
    else frameRate in supportedVideoFrameRates
}

fun photoResolutionSupport(resolution: CameraResolution): Boolean? {
    return if (!photoResolutionsDiscovered) null
    else resolution in supportedPhotoResolutions
}

fun videoResolutionSupport(resolution: CameraResolution): Boolean? {
    return if (!videoResolutionsDiscovered) null
    else resolution in supportedVideoResolutions
}
}
