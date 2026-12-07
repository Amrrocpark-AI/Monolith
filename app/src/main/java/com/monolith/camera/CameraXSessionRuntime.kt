
package com.monolith.camera

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

import android.content.Context
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.Recorder
import androidx.camera.video.VideoCapture
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The single owner of the shared CameraX session.
 *
 * Preview, photo and video use cases are bound together
 * to one camera and one lifecycle.
 *
 * Recording must be finalized by the video subsystem
 * before closeSession() or release() is called.
 */
class CameraXSessionRuntime(
    context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val previewView: PreviewView
) {

    private val appContext = context.applicationContext

    private val mainExecutor: Executor =
        androidx.core.content.ContextCompat.getMainExecutor(appContext)

    private val operationMutex = Mutex()

    private var cameraProvider: ProcessCameraProvider? = null

    private var activeCamera: Camera? = null

    private var previewUseCase: Preview? = null

    private var imageCaptureUseCase: ImageCapture? = null

    private var videoCaptureUseCase: VideoCapture<Recorder>? = null
    private var released = false

    private var recordingStartPending = false

    private var recordingActive = false

    /**
     * Reserves the camera session before CameraX recording starts.
     */
    suspend fun markRecordingStartRequested() {
        operationMutex.withLock {
            check(!released) {
                "Cannot start recording on a released camera runtime."
            }

            check(videoCaptureUseCase != null) {
                "Cannot start recording without an open camera session."
            }

            check(!recordingStartPending && !recordingActive) {
                "A recording operation is already active."
            }

            recordingStartPending = true
        }
    }

    /**
     * Called after CameraX confirms that recording has started.
     */
    suspend fun markRecordingStarted() {
        operationMutex.withLock {
            check(!released) {
                "Cannot start recording on a released camera runtime."
            }

            check(recordingStartPending) {
                "Recording start was not reserved."
            }

            recordingStartPending = false
            recordingActive = true
        }
    }

    /**
     * Cancels a reserved start when CameraX fails before recording begins.
     */
    suspend fun cancelRecordingStartRequest() {
        operationMutex.withLock {
            recordingStartPending = false
        }
    }

    /**
     * Called after CameraX emits VideoRecordEvent.Finalize.
     */
    suspend fun markRecordingFinalized() {
        operationMutex.withLock {
            recordingStartPending = false
            recordingActive = false
        }
    }

    val imageCapture: ImageCapture?
        get() = imageCaptureUseCase

    val videoCapture: VideoCapture<Recorder>?
        get() = videoCaptureUseCase

    val camera: Camera?
        get() = activeCamera

    suspend fun openSession(
        selector: CameraSelector
    ): Camera {
        return operationMutex.withLock {
            withContext(Dispatchers.Main.immediate) {
                check(!released) {
                    "Camera session runtime has been released."
                }

                val provider = getCameraProvider()

                closeSessionLocked(provider)

                val rotation = previewView.display?.rotation
                    ?: Surface.ROTATION_0

                val preview = Preview.Builder()
                    .setTargetRotation(rotation)
                    .build()

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    )
                    .setTargetRotation(rotation)
                    .build()

                val recorder = Recorder.Builder()
                    .build()

                val videoCapture = VideoCapture.withOutput(recorder)

                previewView.implementationMode =
                    PreviewView.ImplementationMode.COMPATIBLE

                preview.setSurfaceProvider(
                    previewView.surfaceProvider
                )

                try {
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imageCapture,
                        videoCapture
                    )

                    previewUseCase = preview
                    imageCaptureUseCase = imageCapture
                    videoCaptureUseCase = videoCapture
                    activeCamera = camera

                    camera
                } catch (error: Exception) {
                    provider.unbind(
                        preview,
                        imageCapture,
                        videoCapture
                    )
                    throw error
                }
            }
        }
    }

    suspend fun closeSession() {
        operationMutex.withLock {
            withContext(Dispatchers.Main.immediate) {
                val provider = cameraProvider
                    ?: return@withContext

                closeSessionLocked(provider)
            }
        }
    }

    suspend fun release() {
        operationMutex.withLock {
            if (released) return@withLock

            withContext(Dispatchers.Main.immediate) {
                cameraProvider?.let { provider ->
                    closeSessionLocked(provider)
                }

                cameraProvider = null
                released = true
            }
        }
    }

    private fun closeSessionLocked(
        provider: ProcessCameraProvider
    ) {
        check(!recordingStartPending && !recordingActive) {
            "Cannot close camera session before recording is finalized."
        }

        val ownedUseCases = listOfNotNull(
            previewUseCase,
            imageCaptureUseCase,
            videoCaptureUseCase
        )

        if (ownedUseCases.isNotEmpty()) {
            provider.unbind(*ownedUseCases.toTypedArray())
        }

        previewUseCase = null
        imageCaptureUseCase = null
        videoCaptureUseCase = null
        activeCamera = null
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
