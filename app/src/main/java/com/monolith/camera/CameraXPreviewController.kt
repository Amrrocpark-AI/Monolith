
package com.monolith.camera

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

import android.content.Context
import android.os.Environment
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Real Android CameraX runtime.
 *
 * Responsibilities:
 * - Bind a live camera preview to PreviewView.
 * - Select front or rear camera.
 * - Capture JPEG photos.
 * - Save photos locally without internet access.
 * - Release only resources owned by this controller.
 */
class CameraXPreviewController(
    context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView
) {

    private val appContext = context.applicationContext
    private val mainExecutor: Executor =
        appContext.mainExecutor

    private val mutableState =
        MutableStateFlow<CameraXPreviewState>(
            CameraXPreviewState.Idle
        )

    val state: StateFlow<CameraXPreviewState> =
        mutableState.asStateFlow()

        private var cameraProvider: ProcessCameraProvider? = null
    private var previewUseCase: Preview? = null
    private var imageCapture: ImageCapture? = null

    private val operationMutex =
        kotlinx.coroutines.sync.Mutex()

    private var released = false

    suspend fun openRearCamera() {
        openCamera(CameraSelector.DEFAULT_BACK_CAMERA)
    }

    suspend fun openFrontCamera() {
        openCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
    }

    private suspend fun openCamera(selector: CameraSelector) {
        kotlinx.coroutines.sync.withLock(operationMutex) {
            withContext(Dispatchers.Main.immediate) {
                check(!released) {
                    "Camera controller has been released."
                }

                mutableState.value = CameraXPreviewState.Opening

                try {
                    val provider = getCameraProvider()

                    previewUseCase?.let { oldPreview ->
                        imageCapture?.let { oldCapture ->
                            provider.unbind(oldPreview, oldCapture)
                        }
                    }

                    val preview = Preview.Builder()
                        .setTargetRotation(
                            previewView.display?.rotation
                                ?: Surface.ROTATION_0
                        )
                        .build()

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(
                            ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                        )
                        .setTargetRotation(
                            previewView.display?.rotation
                                ?: Surface.ROTATION_0
                        )
                        .build()

                    previewView.implementationMode =
                        PreviewView.ImplementationMode.COMPATIBLE

                    preview.setSurfaceProvider(
                        previewView.surfaceProvider
                    )

                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        capture
                    )

                    previewUseCase = preview
                    imageCapture = capture

                    mutableState.value =
                        CameraXPreviewState.Open(
                            frontCamera =
                                selector == CameraSelector.DEFAULT_FRONT_CAMERA
                        )

                } catch (error: Exception) {
                    mutableState.value =
                        CameraXPreviewState.Error(
                            error.message
                                ?: "Camera initialization failed."
                        )
                    throw error
                }
            }
        }
    }

    suspend fun capturePhoto(): File {
        return kotlinx.coroutines.sync.withLock(operationMutex) {
            withContext(Dispatchers.Main.immediate) {
                check(!released) {
                    "Camera controller has been released."
                }

                val capture = imageCapture
                    ?: error("Open the camera before taking a photo.")

                val wasFrontCamera =
                    (mutableState.value as? CameraXPreviewState.Open)
                        ?.frontCamera ?: false

                mutableState.value = CameraXPreviewState.Capturing

                val directory = File(
                    appContext.getExternalFilesDir(
                        Environment.DIRECTORY_PICTURES
                    ) ?: File(appContext.filesDir, "Pictures"),
                    "Monolith"
                )

                check(directory.exists() || directory.mkdirs()) {
                    "Cannot create local photo directory."
                }

                val photoFile = File(
                    directory,
                    "MONOLITH_${System.currentTimeMillis()}.jpg"
                )

                val output = ImageCapture.OutputFileOptions
                    .Builder(photoFile)
                    .build()

                try {
                    kotlin.coroutines.suspendCoroutine<File> { continuation ->

                        capture.takePicture(
                            output,
                            mainExecutor,
                            object : ImageCapture.OnImageSavedCallback {

                                override fun onImageSaved(
                                    result: ImageCapture.OutputFileResults
                                ) {
                                    mutableState.value =
                                        CameraXPreviewState.Open(
                                            frontCamera = wasFrontCamera
                                        )
                                    continuation.resume(photoFile)
                                }

                                override fun onError(
                                    exception: ImageCaptureException
                                ) {
                                    photoFile.delete()
                                    mutableState.value =
                                        CameraXPreviewState.Error(
                                            exception.message
                                                ?: "Photo capture failed."
                                        )
                                    continuation.resumeWithException(
                                        exception
                                    )
                                }
                            }
                        )
                    }
                } catch (error: Exception) {
                    photoFile.delete()
                    mutableState.value =
                        CameraXPreviewState.Error(
                            error.message ?: "Photo capture failed."
                        )
                    throw error
                }
                } catch (error: Exception) {
                    photoFile.delete()
                    mutableState.value =
                        CameraXPreviewState.Error(
                            error.message ?: "Photo capture failed."
                        )
                    throw error
                }
            }
        }
    }

    suspend fun closeCamera() {
        kotlinx.coroutines.sync.withLock(operationMutex) {
            closeCameraLocked()
        }
    }

    private suspend fun closeCameraLocked() {
        withContext(Dispatchers.Main.immediate) {
            val provider = cameraProvider

            if (provider != null) {
                val ownedUseCases = listOfNotNull(
                    previewUseCase,
                    imageCapture
                )

                if (ownedUseCases.isNotEmpty()) {
                    provider.unbind(*ownedUseCases.toTypedArray())
                }
            }

            previewUseCase = null
            imageCapture = null

            if (!released) {
                mutableState.value = CameraXPreviewState.Idle
            }
        }
    }

    suspend fun release() {
        kotlinx.coroutines.sync.withLock(operationMutex) {
            if (released) return@withLock

            closeCameraLocked()

            withContext(Dispatchers.Main.immediate) {
                cameraProvider = null
                released = true
                mutableState.value = CameraXPreviewState.Released
            }
        }
    }

    private suspend fun getCameraProvider(): ProcessCameraProvider {
        cameraProvider?.let { return it }

        val future = ProcessCameraProvider.getInstance(appContext)

        val provider = suspendCancellableCoroutine<
            ProcessCameraProvider
        > { continuation ->

            future.addListener(
                {
                    try {
                        if (continuation.isActive) {
                            continuation.resume(future.get())
                        }
                    } catch (error: Exception) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(error)
                        }
                    }
                },
                mainExecutor
            )
        }

        cameraProvider = provider
        return provider
    }
}

sealed interface CameraXPreviewState {

    data object Idle : CameraXPreviewState

    data object Opening : CameraXPreviewState

    data class Open(
        val frontCamera: Boolean
    ) : CameraXPreviewState

    data object Capturing : CameraXPreviewState

    data class Error(
        val message: String
    ) : CameraXPreviewState

    data object Released : CameraXPreviewState
}
