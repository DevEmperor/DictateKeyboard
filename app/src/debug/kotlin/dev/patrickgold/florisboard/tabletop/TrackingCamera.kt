/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 * SPDX-License-Identifier: Apache-2.0
 */

package dev.patrickgold.florisboard.tabletop

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Size
import android.view.Surface
import android.view.View
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Composing this opens the rear camera. The caller grants permission first and removes this when
 * the IME panel is hidden. Callbacks run on main. Each bitmap is immutable, display-upright and
 * unmirrored, and its landmarks refer to those exact pixels. Frame times use the camera clock.
 */
// IME composition can remain paused while hidden. Release synchronously in service callbacks.
private var activeCamera: TrackingCameraSession? = null

internal fun stopTabletopCamera() {
    activeCamera?.close()
    activeCamera = null
}

@Composable
fun TrackingCamera(onFrame: (Bitmap, HandsFrame) -> Unit, onError: (String) -> Unit) {
    val view = LocalView.current
    val currentOnFrame = rememberUpdatedState(onFrame)
    val currentOnError = rememberUpdatedState(onError)
    DisposableEffect(view) {
        val session = TrackingCameraSession(
            view,
            onFrame = { bitmap, frame -> currentOnFrame.value(bitmap, frame) },
            onError = { currentOnError.value(it) },
        )
        stopTabletopCamera()
        activeCamera = session
        session.start()
        onDispose {
            if (activeCamera === session) stopTabletopCamera() else session.close()
        }
    }
}

private class TrackingCameraSession(
    private val view: View,
    private val onFrame: (Bitmap, HandsFrame) -> Unit,
    private val onError: (String) -> Unit,
) : LifecycleOwner {
    private val context: Context = view.context.applicationContext
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "tabletop-tracking") }
    private val closed = AtomicBoolean()
    private val deliveryPending = AtomicBoolean()

    // Detector and clock are confined to the worker, including native initialization and close.
    private var landmarker: HandLandmarker? = null
    private val clock = TrackingVideoClock()

    // Binding, display updates, callbacks, and shutdown are main-thread only.
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var displayManager: DisplayManager? = null
    private val frameTimeout = Runnable { fail(CAMERA_UNAVAILABLE) }
    private val rotationListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            val display = view.display ?: return
            if (display.displayId == displayId) analysis?.targetRotation = display.rotation
        }
    }

    fun start() {
        registry.currentState = Lifecycle.State.CREATED
        // Report asynchronously: start() is called from a Compose effect.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            main.post { fail(PERMISSION_REQUIRED) }
            return
        }
        armFrameTimeout()
        worker.execute {
            if (closed.get()) return@execute
            try {
                landmarker = HandLandmarker.createFromOptions(
                    context,
                    HandLandmarker.HandLandmarkerOptions.builder()
                        .setBaseOptions(
                            BaseOptions.builder()
                                .setModelAssetPath("hand_landmarker.task")
                                .setDelegate(Delegate.CPU)
                                .build(),
                        )
                        .setRunningMode(RunningMode.VIDEO)
                        .setNumHands(2)
                        .build(),
                )
                main.post { openCamera() }
            } catch (e: Exception) {
                main.post { fail(MODEL_UNAVAILABLE, e) }
            } catch (e: LinkageError) {
                main.post { fail(MODEL_UNAVAILABLE, e) }
            }
        }
    }

    private fun openCamera() {
        if (closed.get()) return
        try {
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener({
                if (!closed.get()) {
                    try {
                        bind(future.get())
                    } catch (e: Exception) {
                        cameraFailure(e)
                    }
                }
            }, ContextCompat.getMainExecutor(context))
        } catch (e: Exception) {
            cameraFailure(e)
        }
    }

    private fun bind(cameraProvider: ProcessCameraProvider) {
        val useCase = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            // Keep the default YUV stream; toBitmap converts only the frames we actually analyze.
            .setResolutionSelector(
                ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER),
                ).build(),
            )
            .setTargetRotation(view.display?.rotation ?: Surface.ROTATION_0)
            .build()
        provider = cameraProvider
        analysis = useCase
        displayManager = context.getSystemService(DisplayManager::class.java)?.also {
            it.registerDisplayListener(rotationListener, main)
        }
        useCase.setAnalyzer(worker, ::analyze)
        val camera = cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, useCase)
        camera.cameraInfo.cameraState.observe(this) { state ->
            val error = state.error ?: return@observe
            val message = when (error.code) {
                CameraState.ERROR_CAMERA_DISABLED ->
                    "Tabletop camera is disabled. Check Android camera access and permissions."
                CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED ->
                    "Turn off Do Not Disturb to use the tabletop camera."
                else -> CAMERA_UNAVAILABLE
            }
            // Do not unbind inside CameraX's lifecycle dispatch.
            main.post { fail(message, error.cause) }
        }
        registry.currentState = Lifecycle.State.STARTED
    }

    private fun analyze(image: ImageProxy) {
        try {
            // Don't queue more bitmaps if the UI is busy. CameraX drops old sensor frames while
            // this worker is busy; this guard also bounds pending deliveries on the main thread.
            if (closed.get() || deliveryPending.get()) return
            val detector = checkNotNull(landmarker)
            val timestamp = clock.advance(image.imageInfo.timestamp)
            val upright = image.uprightBitmap()
            BitmapImageBuilder(upright).build().use {
                val result = detector.detectForVideo(it, timestamp)
                val hands = result.landmarks().map { hand ->
                    hand.map { point -> Point3(point.x(), point.y(), point.z()) }
                }
                if (closed.get()) return
                // Closing MPImage recycles its wrapped bitmap. Publish a separate immutable copy.
                val bitmap = checkNotNull(upright.copy(Bitmap.Config.ARGB_8888, false))
                val frame = HandsFrame(timestamp, hands)
                deliveryPending.set(true)
                main.post {
                    deliveryPending.set(false)
                    if (!closed.get()) {
                        armFrameTimeout()
                        onFrame(bitmap, frame)
                    }
                }
            }
        } catch (e: Exception) {
            main.post { fail("Hand tracking stopped. Reopen the tabletop panel to retry.", e) }
        } catch (e: LinkageError) {
            main.post { fail(MODEL_UNAVAILABLE, e) }
        } finally {
            image.close()
        }
    }

    private fun armFrameTimeout() {
        main.removeCallbacks(frameTimeout)
        main.postDelayed(frameTimeout, FRAME_TIMEOUT_MS)
    }

    private fun cameraFailure(error: Exception) {
        val permissionDenied = error is SecurityException || error.cause is SecurityException ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        fail(if (permissionDenied) PERMISSION_REQUIRED else CAMERA_UNAVAILABLE, error)
    }

    private fun fail(message: String, error: Throwable? = null) {
        if (closed.get()) return
        if (error != null) Log.w(TAG, message, error)
        close()
        onError(message)
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        main.removeCallbacksAndMessages(null)
        cleanup { displayManager?.unregisterDisplayListener(rotationListener) }
        val useCase = analysis
        if (useCase != null) {
            cleanup { useCase.clearAnalyzer() }
            cleanup { provider?.unbind(useCase) }
        }
        cleanup { registry.currentState = Lifecycle.State.DESTROYED }
        // Queue native close after any running detect; never wait for inference on the UI thread.
        worker.execute {
            cleanup { landmarker?.close() }
            landmarker = null
        }
        worker.shutdown()
    }

    private inline fun cleanup(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            Log.w(TAG, "Tabletop camera cleanup failed", e)
        }
    }

    private companion object {
        const val TAG = "TabletopCamera"
        const val FRAME_TIMEOUT_MS = 10_000L
        const val PERMISSION_REQUIRED = "Allow camera access to use tabletop typing."
        const val MODEL_UNAVAILABLE = "Could not load the tabletop hand tracking model."
        const val CAMERA_UNAVAILABLE = "Rear camera unavailable. Close other camera apps and reopen the tabletop panel."
    }
}

/** Capture time in whole milliseconds, strictly increasing for MediaPipe VIDEO mode. */
internal class TrackingVideoClock {
    private var lastMs = -1L

    fun advance(timestampNs: Long): Long {
        lastMs = maxOf(lastMs + 1, TimeUnit.NANOSECONDS.toMillis(timestampNs))
        return lastMs
    }
}

private fun ImageProxy.uprightBitmap(): Bitmap {
    val rotation = imageInfo.rotationDegrees
    val raw = toBitmap()
    if (rotation == 0) return raw
    // ImageInfo gives the clockwise sensor-to-display correction. Do not mirror the rear image.
    val matrix = Matrix().apply { setRotate(rotation.toFloat()) }
    return try {
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, false)
    } finally {
        raw.recycle()
    }
}
