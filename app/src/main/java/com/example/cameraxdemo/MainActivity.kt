package com.example.cameraxdemo

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import android.graphics.Bitmap
import android.widget.ImageView


class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var colorTextView: TextView
    private val CAMERA_PERMISSION = android.Manifest.permission.CAMERA
    private val REQUEST_CODE_PERMISSIONS = 10
    private val REQUIRED_PERMISSIONS = arrayOf(CAMERA_PERMISSION)
    private lateinit var cameraExecutor: ExecutorService
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var detectedColor: String
    private lateinit var colorBox: View
    private lateinit var matchingColorsRecycler: RecyclerView
    private val PICK_IMAGE_REQUEST = 1
    private lateinit var camera: Camera
    private var isFlashOn = false
    private lateinit var selectedImageView: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main) // Set the layout first

        // Initialise the ImageView
        selectedImageView = findViewById(R.id.selected_image_view)

        // Initialise the flash toggle button after setContentView
        val flashToggleButton: Button = findViewById(R.id.flash_toggle_button)
        flashToggleButton.setOnClickListener {
            toggleFlash(flashToggleButton)
        }

        // Initialise other UI elements
        val selectImageButton: Button = findViewById(R.id.select_image_button)
        selectImageButton.setOnClickListener {
            openGallery()
        }

        colorBox = findViewById(R.id.color_box)

        // RecyclerView setup
        matchingColorsRecycler = findViewById(R.id.matching_colors_recycler)
        matchingColorsRecycler.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)

        // After detecting colours — show the matching colors
        val matchingColorList = listOf(
            Pair("White", Color.WHITE),
            Pair("Black", Color.BLACK),
            Pair("Blue", Color.BLUE)
        )

        matchingColorsRecycler.adapter = ColorAdapter(matchingColorList)

        // Initialize views
        previewView = findViewById(R.id.view_finder)
        colorTextView = findViewById(R.id.color_text)

        // Edge-to-edge insets
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main_layout)) { v, insets ->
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

        // Initialise executor for background tasks
        cameraExecutor = Executors.newSingleThreadExecutor()
    }

    private fun openGallery() {
        val intent = Intent(Intent.ACTION_PICK)
        intent.type = "image/*"
        startActivityForResult(intent, PICK_IMAGE_REQUEST)
    }

    private fun toggleFlash(button: Button) {
        if (::camera.isInitialized) {
            isFlashOn = !isFlashOn
            camera.cameraControl.enableTorch(isFlashOn)
            button.text = if (isFlashOn) "Flash On" else "Flash Off"
        }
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
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

                val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor, ColorAnalyzer { colorName, matchSuggestion, averageColor ->
                        runOnUiThread {
                            detectedColor = colorName

                            colorTextView.text = "Detected Color: $colorName"
                            colorBox.setBackgroundColor(averageColor)

                            // Update the matching colors RecyclerView
                            updateMatchingColors(colorName)

                            // Create a dynamic list of matching colors based on the suggestion
                            val matchingColorList = when (colorName) {
                                "Red" -> listOf(Pair("White", Color.WHITE), Pair("Black", Color.BLACK), Pair("Blue", Color.BLUE))
                                "Blue" -> listOf(Pair("Yellow", Color.YELLOW), Pair("White", Color.WHITE), Pair("Gray", Color.GRAY))
                                "Yellow" -> listOf(Pair("Blue", Color.BLUE), Pair("Gray", Color.GRAY), Pair("Black", Color.BLACK))
                                "Green" -> listOf(Pair("White", Color.WHITE), Pair("Brown", Color.rgb(165, 42, 42)), Pair("Black", Color.BLACK))
                                "Orange" -> listOf(Pair("Blue", Color.BLUE), Pair("Black", Color.BLACK), Pair("White", Color.WHITE))
                                "Purple" -> listOf(Pair("Yellow", Color.YELLOW), Pair("White", Color.WHITE), Pair("Gray", Color.GRAY))
                                "Pink" -> listOf(Pair("Gray", Color.GRAY), Pair("White", Color.WHITE), Pair("Light Blue", Color.CYAN))
                                "Brown" -> listOf(Pair("Green", Color.GREEN), Pair("White", Color.WHITE), Pair("Blue", Color.BLUE))
                                "Cyan" -> listOf(Pair("Dark Blue", Color.rgb(0, 0, 139)), Pair("Gray", Color.GRAY), Pair("White", Color.WHITE))
                                "Black" -> listOf(Pair("Any Color", Color.WHITE))
                                "White" -> listOf(Pair("Any Color", Color.BLACK))
                                "Gray" -> listOf(Pair("Red", Color.RED), Pair("Blue", Color.BLUE), Pair("Yellow", Color.YELLOW))
                                else -> listOf(Pair("No Matches", Color.LTGRAY))
                            }

                            // Update the RecyclerView adapter
                            matchingColorsRecycler.adapter = ColorAdapter(matchingColorList)

                        }
                    })
                }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            try {
                cameraProvider.unbindAll()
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

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK) {
            val imageUri = data?.data
            if (imageUri != null) {
                val inputStream = contentResolver.openInputStream(imageUri)
                val bitmap = BitmapFactory.decodeStream(inputStream)

                if (bitmap != null) {
                    // Display the selected image in the ImageView
                    selectedImageView.setImageBitmap(bitmap)
                    selectedImageView.visibility = View.VISIBLE

                    // Hide the camera preview
                    previewView.visibility = View.GONE

                    // Detect the colour from the selected image
                    detectColorFromBitmap(bitmap)

                    // Add a click listener to the ImageView to return to the camera view
                    selectedImageView.setOnClickListener {
                        // Hide the selected image
                        selectedImageView.visibility = View.GONE

                        // Show the camera preview
                        previewView.visibility = View.VISIBLE
                    }
                }
            }
        }
    }

    private fun getColorNameFromRGB(color: Int): String {
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)

        // Convert RGB to HSV
        val hsv = FloatArray(3)
        Color.RGBToHSV(red, green, blue, hsv)

        val hue = hsv[0]
        val saturation = hsv[1]
        val value = hsv[2]

        return getColorNameFromHSV(hue, saturation, value)
    }

    private fun getColorNameFromHSV(hue: Float, saturation: Float, value: Float): String {
        return when {
            value < 0.2 -> "Black"
            saturation < 0.2 && value > 0.8 -> "White"
            saturation < 0.2 -> "Gray"

            hue in 0.0..15.0 || hue in 345.0..360.0 -> "Red"
            hue in 15.0..45.0 -> "Orange"
            hue in 45.0..75.0 -> "Yellow"
            hue in 75.0..150.0 -> "Green"
            hue in 150.0..210.0 -> "Cyan"
            hue in 210.0..270.0 -> "Blue"
            hue in 270.0..330.0 -> "Purple"

            hue in 330.0..345.0 && saturation > 0.4 -> "Pink"
            hue in 15.0..30.0 && saturation > 0.5 && value > 0.3 -> "Brown"

            else -> "Unknown"
        }
    }





    private class ColorAnalyzer(private val listener: (String, String, Int) -> Unit) : ImageAnalysis.Analyzer {

        override fun analyze(image: ImageProxy) {
            val averageColor = calculateAverageColor(image)
            val colorName = getColorNameFromRGB(averageColor)
            val colorSuggestion = getColorMatchSuggestion(colorName)

            val red = Color.red(averageColor)
            val green = Color.green(averageColor)
            val blue = Color.blue(averageColor)

            Log.d("ColorAnalyzer", "RGB: R=$red, G=$green, B=$blue")
            Log.d("ColorAnalyzer", "Detected: $colorName | Matches with: $colorSuggestion")

            // Update the UI with detected color and suggested match
            listener(colorName, colorSuggestion, averageColor)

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

            // Convert RGB to HSV
            val hsv = FloatArray(3)
            Color.RGBToHSV(red, green, blue, hsv)

            val hue = hsv[0]
            val saturation = hsv[1]
            val value = hsv[2]

            Log.d("ColorAnalyzer", "HSV: H=$hue, S=$saturation, V=$value")

            return getColorNameFromHSV(hue, saturation, value)



        }

        //suggest matching colours
        private fun getColorMatchSuggestion(color: String): String {
            return when (color) {
                "Red" -> "Matches with White, Black, Blue"
                "Blue" -> "Matches with Yellow, White, Gray"
                "Yellow" -> "Matches with Blue, Gray, Black"
                "Green" -> "Matches with White, Brown, Black"
                "Orange" -> "Matches with Blue, Black, White"
                "Purple" -> "Matches with Yellow, White, Gray"
                "Pink" -> "Matches with Gray, White, Light Blue"
                "Brown" -> "Matches with Green, White, Blue"
                "Cyan" -> "Matches with Dark Blue, Gray, White"
                "Black" -> "Matches with Any Color"
                "White" -> "Matches with Any Color"
                "Gray" -> "Matches with Red, Blue, Yellow, Green, White, Black"
                else -> "No matches found"
            }
        }





        private fun getColorNameFromHSV(hue: Float, saturation: Float, value: Float): String {
            return when {
                value < 0.2 -> "Black"
                saturation < 0.2 && value > 0.8 -> "White"
                saturation < 0.2 -> "Gray"

                hue in 0.0..15.0 || hue in 345.0..360.0 -> "Red"
                hue in 15.0..45.0 -> "Orange"
                hue in 45.0..75.0 -> "Yellow"
                hue in 75.0..150.0 -> "Green"
                hue in 150.0..210.0 -> "Cyan"
                hue in 210.0..270.0 -> "Blue"
                hue in 270.0..330.0 -> "Purple"

                hue in 330.0..345.0 && saturation > 0.4 -> "Pink"
                hue in 15.0..30.0 && saturation > 0.5 && value > 0.3 -> "Brown"

                else -> "Unknown"
            }
        }
    }

    private fun detectColorFromBitmap(bitmap: Bitmap) {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)

        // Get all pixels from the bitmap
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var redSum = 0
        var greenSum = 0
        var blueSum = 0
        var pixelCount = 0

        // Calculate the average color
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = pixels[y * width + x]
                redSum += Color.red(pixel)
                greenSum += Color.green(pixel)
                blueSum += Color.blue(pixel)
                pixelCount++
            }
        }

        if (pixelCount == 0) return // Avoid division by zero

        // Calculate the average colour
        val avgRed = redSum / pixelCount
        val avgGreen = greenSum / pixelCount
        val avgBlue = blueSum / pixelCount
        val averageColor = Color.rgb(avgRed, avgGreen, avgBlue)

        // Convert the average color to a color name
        val colorName = getColorNameFromRGB(averageColor)

        // Update the UI with the detected color
        runOnUiThread {
            colorTextView.text = "Detected Color: $colorName"
            colorBox.setBackgroundColor(averageColor)

            // Update the matching colors RecyclerView
            updateMatchingColors(colorName)
        }
    }

    private fun updateMatchingColors(colorName: String) {
        val matchingColorList = when (colorName) {
            "Red" -> listOf(Pair("White", Color.WHITE), Pair("Black", Color.BLACK), Pair("Blue", Color.BLUE))
            "Blue" -> listOf(Pair("Yellow", Color.YELLOW), Pair("White", Color.WHITE), Pair("Gray", Color.GRAY))
            "Yellow" -> listOf(Pair("Blue", Color.BLUE), Pair("Gray", Color.GRAY), Pair("Black", Color.BLACK))
            "Green" -> listOf(Pair("White", Color.WHITE), Pair("Brown", Color.rgb(165, 42, 42)), Pair("Black", Color.BLACK))
            "Orange" -> listOf(Pair("Blue", Color.BLUE), Pair("Black", Color.BLACK), Pair("White", Color.WHITE))
            "Purple" -> listOf(Pair("Yellow", Color.YELLOW), Pair("White", Color.WHITE), Pair("Gray", Color.GRAY))
            "Pink" -> listOf(Pair("Gray", Color.GRAY), Pair("White", Color.WHITE), Pair("Light Blue", Color.CYAN))
            "Brown" -> listOf(Pair("Green", Color.GREEN), Pair("White", Color.WHITE), Pair("Blue", Color.BLUE))
            "Cyan" -> listOf(Pair("Dark Blue", Color.rgb(0, 0, 139)), Pair("Gray", Color.GRAY), Pair("White", Color.WHITE))
            "Black" -> listOf(Pair("Any Color", Color.WHITE))
            "White" -> listOf(Pair("Any Color", Color.BLACK))
            "Gray" -> listOf(Pair("Red", Color.RED), Pair("Blue", Color.BLUE), Pair("Yellow", Color.YELLOW))
            else -> listOf(Pair("No Matches", Color.LTGRAY))
        }

        // Update the RecyclerView adapter
        matchingColorsRecycler.adapter = ColorAdapter(matchingColorList)
    }


}
