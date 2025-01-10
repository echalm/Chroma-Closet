package com.example.cameraxdemo

import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var colorTextView: TextView
    private val CAMERA_PERMISSION = android.Manifest.permission.CAMERA
    private val REQUEST_CODE_PERMISSIONS = 10
    private val REQUIRED_PERMISSIONS = arrayOf(CAMERA_PERMISSION)
    private lateinit var cameraExecutor: ExecutorService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize views
        previewView = findViewById(R.id.view_finder)
        colorTextView = findViewById(R.id.color_text) // Add this TextView in your XML layout

        // Edge-to-edge insets
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Request permissions
        if (allPermissionsGranted()) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS)
        }

        // Initialize executor for background tasks
        cameraExecutor = Executors.newSingleThreadExecutor()
    }

    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_PERMISSIONS) {
            if (allPermissionsGranted()) {
                startCamera()
            } else {
                Toast.makeText(this, "Permissions not granted.", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()

            // Preview use case
            val preview = Preview.Builder()
                .build()
                .also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

            // Image Analysis use case
            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, ColorAnalyzer { colorName ->
                        runOnUiThread {
                            colorTextView.text = "Detected Color: $colorName"
                        }
                    })
                }

            // Select back camera
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                // Unbind use cases before rebinding
                cameraProvider.unbindAll()

                // Bind use cases to camera
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalyzer)
            } catch (exc: Exception) {
                Log.e("CameraXDemo", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }

    private class ColorAnalyzer(private val listener: (String) -> Unit) : ImageAnalysis.Analyzer {

        override fun analyze(image: ImageProxy) {
            val averageColor = calculateAverageColor(image)

            // Map the RGB value to a color name
            listener(getColorNameFromRGB(averageColor))

            image.close() // Close image after processing
        }



    private fun calculateAverageColor(image: ImageProxy): Int {
            val rgbArray = yuvToRgb(image)
            val width = image.width
            val height = image.height

            // Define the cursor region
            val cursorSize = 50 // Cursor size in pixels
            val startX = maxOf(0, width / 2 - cursorSize / 2)
            val startY = maxOf(0, height / 2 - cursorSize / 2)
            val endX = minOf(width, width / 2 + cursorSize / 2)
            val endY = minOf(height, height / 2 + cursorSize / 2)

            var redSum = 0
            var greenSum = 0
            var blueSum = 0
            var pixelCount = 0

            for (y in startY until endY) {
                for (x in startX until endX) {
                    val pixelIndex = y * width + x
                    val color = rgbArray[pixelIndex]

                    redSum += Color.red(color)
                    greenSum += Color.green(color)
                    blueSum += Color.blue(color)
                    pixelCount++
                }
            }

            if (pixelCount == 0) return Color.BLACK // Fallback to black if no pixels

            val avgRed = redSum / pixelCount
            val avgGreen = greenSum / pixelCount
            val avgBlue = blueSum / pixelCount

            return Color.rgb(avgRed, avgGreen, avgBlue)
        }


        private fun yuvToRgb(image: ImageProxy): IntArray {
            val width = image.width
            val height = image.height
            val yPlane = image.planes[0]
            val uPlane = image.planes[1]
            val vPlane = image.planes[2]

            val yStride = yPlane.rowStride
            val uvStride = uPlane.rowStride
            val uvPixelStride = uPlane.pixelStride

            val rgbArray = IntArray(width * height)

            for (y in 0 until height) {
                for (x in 0 until width) {
                    val yIndex = y * yStride + x
                    val uvIndex = (y / 2) * uvStride + (x / 2) * uvPixelStride

                    val yValue = (yPlane.buffer[yIndex].toInt() and 0xFF)
                    val uValue = (uPlane.buffer[uvIndex].toInt() and 0xFF) - 128
                    val vValue = (vPlane.buffer[uvIndex].toInt() and 0xFF) - 128

                    // YUV to RGB conversion
                    val r = (yValue + 1.402 * vValue).toInt().coerceIn(0, 255)
                    val g = (yValue - 0.344136 * uValue - 0.714136 * vValue).toInt().coerceIn(0, 255)
                    val b = (yValue + 1.772 * uValue).toInt().coerceIn(0, 255)

                    rgbArray[y * width + x] = Color.rgb(r, g, b)
                }
            }

            return rgbArray
        }



        private fun ByteBuffer.toByteArray(): ByteArray {
            rewind() // Rewind the buffer to read from the beginning
            val data = ByteArray(remaining())
            get(data)
            return data
        }

        private fun getColorNameFromRGB(color: Int): String {
            val red = Color.red(color)
            val green = Color.green(color)
            val blue = Color.blue(color)

            return when {
                red > 200 && green > 200 && blue > 200 -> "White"
                red < 50 && green < 50 && blue < 50 -> "Black"
                red in 100..200 && green in 100..200 && blue in 100..200 -> "Gray"
                red > 200 && green > 200 && blue < 100 -> "Yellow"
                red > 200 && green < 100 && blue < 100 -> "Red"
                red < 100 && green > 200 && blue < 100 -> "Green"
                red < 100 && green < 100 && blue > 200 -> "Blue"
                red > 150 && green > 100 && blue < 50 -> "Brown"
                red > 200 && green < 150 && blue > 200 -> "Pink"
                red > 250 && green > 150 && blue < 50 -> "Orange"
                red > 150 && green < 100 && blue > 150 -> "Purple"
                else -> "Unknown"
            }
        }


        private fun getColorNameFromHSV(hue: Float, saturation: Float, value: Float): String {
            return when {
                // Black, White, and Grey
                value < 0.2 -> "Black"
                saturation < 0.2 && value > 0.8 -> "White"
                saturation < 0.2 -> "Grey"

                // Colors based on Hue
                hue in 0.0..15.0 || hue in 345.0..360.0 -> "Red"
                hue in 15.0..45.0 -> "Orange"
                hue in 45.0..75.0 -> "Yellow"
                hue in 75.0..150.0 -> "Green"
                hue in 150.0..210.0 -> "Cyan"
                hue in 210.0..270.0 -> "Blue"
                hue in 270.0..330.0 -> "Purple"

                // Additional colors
                hue in 330.0..345.0 && saturation > 0.4 -> "Pink"
                hue in 15.0..30.0 && saturation > 0.5 && value > 0.3 -> "Brown"

                else -> "Unknown"
            }
        }
    }


}
