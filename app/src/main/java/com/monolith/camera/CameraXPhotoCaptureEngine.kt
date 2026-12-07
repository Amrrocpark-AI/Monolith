
package com.monolith.camera

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md

import android.content.Context
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.FileProvider
import com.monolith.camera.core.CameraEngineException
import com.monolith.camera.core.CameraErrorCode
import com.monolith.camera.core.CameraMediaResult
import com.monolith.camera.core.PhotoCaptureEngine
import com.monolith.camera.core.PhotoCaptureOptions
import com.monolith.camera.core.PhotoCaptureState
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
 /**
 * Independent CameraX photo capture implementation.
 *
 * Session ownership remains in CameraXSessionRuntime.
 * This engine never opens or closes the camera session.
 */
class CameraXPhotoCaptureEngine(
    context: Context,
    private val runtime: CameraXSessionRuntime
) : PhotoCaptureEngine {

    private val appContext = context.applicationContext

    private val operationMutex = Mutex()

    private val mutableState =
        kotlinx.coroutines.flow.MutableStateFlow<PhotoCaptureState>(
            PhotoCaptureState.Idle
        )

    override val state =
        mutableState.asStateFlow()

    private var released = false

    override suspend fun capture(
        options: PhotoCaptureOptions
    ): CameraMediaResult = operationMutex.withLock {

        if (released) {
            throw CameraEngineException(
                CameraErrorCode.ENGINE_RELEASED,
                "Photo capture engine has been released.",
                false
            )
        }

        if (options.jpegQuality != 95) {
            throw CameraEngineException(
                CameraErrorCode.FEATURE_UNSUPPORTED,
                "Custom JPEG quality is not supported by the current session configuration.",
                false
            )
        }

        val capture = runtime.imageCapture
            ?: throw CameraEngineException(
                CameraErrorCode.SESSION_NOT_ACTIVE,
                "Camera session is not open.",
                true
            )

        val resolution = capture.resolutionInfo?.resolution
            ?: throw CameraEngineException(
                CameraErrorCode.CAMERA_UNAVAILABLE,
                "Photo resolution is unavailable.",
                true
            )

        val outputDirectory =
            File(appContext.filesDir, "camera/photos")

        if (!outputDirectory.exists() &&
            !outputDirectory.mkdirs()
        ) {
            throw CameraEngineException(
                CameraErrorCode.STORAGE_UNAVAILABLE,
                "Could not create the photo directory.",
                true
            )
        }

        val outputFile = File(
            outputDirectory,
            "MONOLITH_${System.currentTimeMillis()}_${UUID.randomUUID()}.jpg"
        )

        mutableState.value = PhotoCaptureState.Capturing

        try {
            val outputOptions =
                ImageCapture.OutputFileOptions.Builder(outputFile)
                    .build()

            suspendCoroutine<CameraMediaResult> { continuation ->

                capture.takePicture(
                    outputOptions,
                    androidx.core.content.ContextCompat.getMainExecutor(appContext),
                    object : ImageCapture.OnImageSavedCallback {

                        override fun onImageSaved(
                            result: ImageCapture.OutputFileResults
                        ) {
                            try {
                                check(outputFile.exists() &&
                                    outputFile.length() > 0L
                                ) {
                                    "Captured photo is missing or empty."
                                }

                                val contentUri =
                                    FileProvider.getUriForFile(
                                        appContext,
                                        "com.monolith.fileprovider",
                                        outputFile
                                    )

                                mutableState.value =
                                    PhotoCaptureState.Idle

                                continuation.resume(
                                    CameraMediaResult(
                                        localUri = contentUri.toString(),
                                        mimeType = "image/jpeg",
                                        width = resolution.width,
                                        height = resolution.height
                                    )
                                )
                            } catch (error: Exception) {
                                outputFile.delete()

                                mutableState.value =
                                    PhotoCaptureState.Error(
                                        CameraErrorCode.PHOTO_CAPTURE_FAILED,
                                        true
                                    )

                                continuation.resumeWithException(
                                    CameraEngineException(
                                        CameraErrorCode.PHOTO_CAPTURE_FAILED,
                                        error.message
                                            ?: "Captured photo could not be finalized.",
                                        true,
                                        error
                                    )
                                )
                            }
                        }

                        override fun onError(
                            exception: ImageCaptureException
                        ) {
                            outputFile.delete()

                            mutableState.value =
                                PhotoCaptureState.Error(
                                    CameraErrorCode.PHOTO_CAPTURE_FAILED,
                                    true
                                )

                            continuation.resumeWithException(
                                CameraEngineException(
                                    CameraErrorCode.PHOTO_CAPTURE_FAILED,
                                    exception.message
                                        ?: "Photo capture failed.",
                                    true,
                                    exception
                                )
                            )
                        }
                    }
                )
            }
        } catch (error: Exception) {
            outputFile.delete()

            if (mutableState.value !is PhotoCaptureState.Error) {
                mutableState.value =
                    PhotoCaptureState.Error(
                        CameraErrorCode.PHOTO_CAPTURE_FAILED,
                        true
                    )
            }

            throw error
        }
    }

    override suspend fun release() {
        operationMutex.withLock {
            if (released) return@withLock

            released = true
            mutableState.value = PhotoCaptureState.Released
        }
    }
}
