
package com.monolith.camera

// MONOLITH ARCHITECTURE: Read
// app/src/main/java/com/monolith/camera/CAMERA_ARCHITECTURE.md
// before modifying this file.

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MonolithCameraActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var cameraController: CameraXPreviewController

    private var frontCamera = false
    private lateinit var captureButton: Button
    private lateinit var switchButton: Button

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                openCamera()
            } else {
                showMessage("إذن الكاميرا مطلوب لتشغيل التصوير.")
                finish()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        previewView = PreviewView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        cameraController = CameraXPreviewController(
            context = this,
            lifecycleOwner = this,
            previewView = previewView
        )

        setContentView(createCameraLayout())

        if (hasCameraPermission()) {
            openCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun createCameraLayout(): FrameLayout {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        root.addView(previewView)

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(20, 24, 20, 24)
            setBackgroundColor(0xCC000000.toInt())
        }

        switchButton = Button(this).apply {
            text = "تبديل الكاميرا"
            setOnClickListener {
                switchCamera()
            }
        }

        captureButton = Button(this).apply {
            text = "التقاط صورة"
            textSize = 18f
            setOnClickListener {
                takePhoto()
            }
        }

        controls.addView(
            switchButton,
            LinearLayout.LayoutParams(0, 64, 1f)
        )

        controls.addView(
            captureButton,
            LinearLayout.LayoutParams(0, 64, 1f)
        )

        val controlsParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM
        )

        root.addView(controls, controlsParams)

        return root
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun openCamera() {
        if (!hasCameraPermission() || isFinishing) return

        lifecycleScope.launch {
            try {
                if (frontCamera) {
                    cameraController.openFrontCamera()
                } else {
                    cameraController.openRearCamera()
                }

                captureButton.isEnabled = true
                switchButton.isEnabled = true

            } catch (error: Exception) {
                showMessage(
                    "تعذر فتح الكاميرا: " +
                        (error.message ?: "خطأ غير معروف")
                )
            }
        }
    }

    private fun switchCamera() {
        frontCamera = !frontCamera

        lifecycleScope.launch {
            try {
                if (frontCamera) {
                    cameraController.openFrontCamera()
                } else {
                    cameraController.openRearCamera()
                }
            } catch (error: Exception) {
                frontCamera = !frontCamera

                showMessage(
                    "تعذر تبديل الكاميرا: " +
                        (error.message ?: "خطأ غير معروف")
                )
            }
        }
    }

    private fun takePhoto() {
        if (!hasCameraPermission()) return

        captureButton.isEnabled = false

        lifecycleScope.launch {
            try {
                val photo = cameraController.capturePhoto()

                showMessage(
                    "تم حفظ الصورة محليًا:\n${photo.absolutePath}"
                )

            } catch (error: Exception) {
                showMessage(
                    "فشل التقاط الصورة: " +
                        (error.message ?: "خطأ غير معروف")
                )
            } finally {
                captureButton.isEnabled = true
            }
        }
    }
    override fun onRestart() {
        super.onRestart()

        if (::cameraController.isInitialized && hasCameraPermission()) {
            openCamera()
        }
    }

    override fun onStop() {
        super.onStop()

        if (::cameraController.isInitialized) {
            lifecycleScope.launch {
                try {
                    cameraController.closeCamera()
                } catch (_: Exception) {
                    // Lifecycle cleanup must not crash the activity.
                }
            }
        }
    }

    override fun onDestroy() {
        if (::cameraController.isInitialized) {
            kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() +
                    kotlinx.coroutines.Dispatchers.Main.immediate
            ).launch {
                try {
                    cameraController.release()
                } catch (_: Exception) {
                    // Resource cleanup must not crash the activity.
                }
            }
        }

        super.onDestroy()
    }

    private fun showMessage(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_LONG
        ).show()
    }
}
