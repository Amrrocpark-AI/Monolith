
package com.monolith.camera

import android.content.Context
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import com.monolith.camera.core.CameraEngineException
import com.monolith.camera.core.CameraErrorCode
import com.monolith.camera.core.CameraMediaResult
import com.monolith.camera.core.VideoRecordingEngine
import com.monolith.camera.core.VideoRecordingOptions
import com.monolith.camera.core.VideoRecordingState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * CameraX implementation of the isolated video recording engine.
 *
 * Session ownership remains in CameraXSessionRuntime.
 * Video files remain in private application storage.
 */
class CameraXVideoRecordingEngine(
    context: Context,
    private val runtime: CameraXSessionRuntime
) : VideoRecordingEngine {

    private val appContext = context.applicationContext

    private val operationMutex = Mutex()

    private val callbackScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val mutableState =
        MutableStateFlow<VideoRecordingState>(VideoRecordingState.Idle)

    override val state: StateFlow<VideoRecordingState> =
        mutableState.asStateFlow()

    private var activeOperation: RecordingOperation? = null

    private var released = false

    private class RecordingOperation(
        val outputFile: File,
        val width: Int,
        val height: Int,
        val started: CompletableDeferred<Unit>,
        val finalized: CompletableDeferred<CameraMediaResult>
    ) {
        var recording: Recording? = null
        var stopRequested = false
    }

    override suspend fun startRecording(
        options: VideoRecordingOptions
    ) {
        if (options.enableAudio) {
            throw CameraEngineException(
                CameraErrorCode.FEATURE_UNSUPPORTED,
                "Audio recording is not enabled.",
                false
            )
        }

        if (options.targetBitrate != null) {
            throw CameraEngineException(
                CameraErrorCode.FEATURE_UNSUPPORTED,
                "Custom video bitrate is not supported.",
                false
            )
        }

        val operation = operationMutex.withLock {
            check(!released) {
                "Video recording engine has been released."
            }

            check(activeOperation == null) {
                "A video recording operation is already active."
            }

            val videoCapture = runtime.videoCapture
                ?: throw CameraEngineException(
                    CameraErrorCode.SESSION_NOT_ACTIVE,
                    "Camera session is not open.",
                    true
                )

            val resolution = videoCapture.resolutionInfo?.resolution
                ?: throw CameraEngineException(
                    CameraErrorCode.CAMERA_UNAVAILABLE,
                    "Video resolution is unavailable.",
                    true
                )

            val outputDirectory =
                File(appContext.filesDir, "camera/videos")

            if (!outputDirectory.exists() &&
                !outputDirectory.mkdirs()
            ) {
                throw CameraEngineException(
                    CameraErrorCode.STORAGE_UNAVAILABLE,
                    "Could not create the video directory.",
                    true
                )
            }

            val outputFile = File(
                outputDirectory,
                "MONOLITH_${System.currentTimeMillis()}_${UUID.randomUUID()}.mp4"
            )

            val newOperation = RecordingOperation(
                outputFile,
                resolution.width,
                resolution.height,
                CompletableDeferred(),
                CompletableDeferred()
            )

            runtime.markRecordingStartRequested()

            activeOperation = newOperation

            try {
                val outputOptions =
                    FileOutputOptions.Builder(outputFile).build()

                newOperation.recording =
                    videoCapture.output
                        .prepareRecording(appContext, outputOptions)
                        .start(androidx.core.content.ContextCompat.getMainExecutor(appContext)) { event ->
                            callbackScope.launch {
                                handleEvent(newOperation, event)
                            }
                        }

            } catch (error: Exception) {
                activeOperation = null
                outputFile.delete()

                runtime.cancelRecordingStartRequest()

                mutableState.value = VideoRecordingState.Error(
                    CameraErrorCode.VIDEO_RECORDING_FAILED,
                    true
                )

                throw CameraEngineException(
                    CameraErrorCode.VIDEO_RECORDING_FAILED,
                    "CameraX could not start recording.",
                    true,
                    error
                )
            }

            newOperation
        }

        try {
            operation.started.await()
        } catch (error: Throwable) {
            withContext(NonCancellable) {
                runCatching {
                    stopOperation(operation)
                }
            }

            throw error
        }
    }

    override suspend fun stopRecording(): CameraMediaResult {
        val operation = operationMutex.withLock {
            check(!released) {
                "Video recording engine has been released."
            }

            activeOperation
                ?: throw CameraEngineException(
                    CameraErrorCode.SESSION_NOT_ACTIVE,
                    "There is no active video recording.",
                    true
                )
        }

        return stopOperation(operation)
    }

    private suspend fun stopOperation(
        operation: RecordingOperation
    ): CameraMediaResult {
        operationMutex.withLock {
            if (activeOperation === operation &&
                !operation.stopRequested
            ) {
                operation.stopRequested = true
                mutableState.value = VideoRecordingState.Stopping
                operation.recording?.stop()
            }
        }

        return operation.finalized.await()
    }

    private suspend fun handleEvent(
        operation: RecordingOperation,
        event: VideoRecordEvent
    ) {
        when (event) {
            is VideoRecordEvent.Start -> {
                try {
                    operationMutex.withLock {
                        if (activeOperation === operation) {
                            runtime.markRecordingStarted()
                            mutableState.value =
                                VideoRecordingState.Recording
                        }
                    }

                    operation.started.complete(Unit)

                } catch (error: Exception) {
                    operation.started.completeExceptionally(error)

                    operationMutex.withLock {
                        if (activeOperation === operation) {
                            operation.stopRequested = true
                            mutableState.value =
                                VideoRecordingState.Stopping
                        }
                    }

                    operation.recording?.stop()
                }
            }

            is VideoRecordEvent.Finalize -> {
                try {
                    operationMutex.withLock {
                        runtime.markRecordingFinalized()
                    }

                    val failure =
                        when {
                            event.hasError() ->
                                CameraEngineException(
                                    CameraErrorCode.VIDEO_RECORDING_FAILED,
                                    "CameraX recording failed with error ${event.error}.",
                                    true
                                )

                            !operation.outputFile.exists() ||
                                operation.outputFile.length() <= 0L ->
                                CameraEngineException(
                                    CameraErrorCode.MEDIA_FINALIZATION_FAILED,
                                    "The finalized video file is missing or empty.",
                                    true
                                )

                            else -> null
                        }

                    operationMutex.withLock {
                        if (activeOperation === operation) {
                            activeOperation = null

                            mutableState.value =
                                if (failure == null) {
                                    VideoRecordingState.Idle
                                } else {
                                    VideoRecordingState.Error(
                                        failure.code,
                                        failure.recoverable
                                    )
                                }
                        }
                    }

                    if (failure != null) {
                        operation.outputFile.delete()
                        operation.started.completeExceptionally(failure)
                        operation.finalized.completeExceptionally(failure)
                        return
                    }

                    val result = CameraMediaResult(
                        localUri = androidx.core.content.FileProvider.getUriForFile(
                        appContext,
                        "com.monolith.fileprovider",
                        operation.outputFile
                        ).toString(),
                        mimeType = "video/mp4",
                        width = operation.width,
                        height = operation.height,
                        durationMs = (
                            event.recordingStats.recordedDurationNanos /
                                1_000_000L
                            ).coerceAtLeast(0L)
                    )

                    if (!operation.started.isCompleted) {
                        operation.started.completeExceptionally(
                            CameraEngineException(
                                CameraErrorCode.VIDEO_RECORDING_FAILED,
                                "Recording finalized before start confirmation.",
                                true
                            )
                        )
                    }

                    operation.finalized.complete(result)

                } catch (error: Exception) {
                    operation.outputFile.delete()

                    operation.started.completeExceptionally(error)
                    operation.finalized.completeExceptionally(error)

                    operationMutex.withLock {
                        if (activeOperation === operation) {
                            activeOperation = null
                            mutableState.value =
                                VideoRecordingState.Error(
                                    CameraErrorCode.MEDIA_FINALIZATION_FAILED,
                                    true
                                )
                        }
                    }
                }
            }
        }
    }

    override suspend fun release() {
        val operation = operationMutex.withLock {
            if (released) {
                return
            }

            activeOperation
        }

        if (operation != null) {
            stopOperation(operation)
        }

        operationMutex.withLock {
            if (released) {
                return
            }

            released = true
            activeOperation = null
            mutableState.value = VideoRecordingState.Released
        }

        callbackScope.cancel()
    }
}
