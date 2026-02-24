package com.bridge.scanner.scanner

import android.graphics.Rect
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.bridge.scanner.data.ScanResult
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.atomic.AtomicBoolean

class BarcodeAnalyzer(
    private val onBarcodeDetected: (ScanResult) -> Unit
) : ImageAnalysis.Analyzer {

    companion object {
        private const val TAG = "BarcodeAnalyzer"
        private const val DEBOUNCE_MS = 2000L
        // Target zone: center 40% of the image
        private const val TARGET_FRACTION = 0.4f
    }

    /** Set to true to allow one scan, resets to false after a barcode is accepted. */
    val scanRequested = AtomicBoolean(false)

    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_CODABAR,
                Barcode.FORMAT_PDF417,
                Barcode.FORMAT_AZTEC
            )
            .build()
    )

    private var lastScannedData: String? = null
    private var lastScannedTime: Long = 0

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (!scanRequested.get()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        val imgWidth = imageProxy.width
        val imgHeight = imageProxy.height

        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                if (!scanRequested.get()) return@addOnSuccessListener

                // Build target rect (center 40%)
                val marginX = ((1f - TARGET_FRACTION) / 2f * imgWidth).toInt()
                val marginY = ((1f - TARGET_FRACTION) / 2f * imgHeight).toInt()
                val targetRect = Rect(marginX, marginY, imgWidth - marginX, imgHeight - marginY)

                // Pick the barcode closest to center that overlaps the target zone
                val centerX = imgWidth / 2f
                val centerY = imgHeight / 2f

                val best = barcodes
                    .filter { it.rawValue != null && it.boundingBox != null }
                    .filter { Rect.intersects(targetRect, it.boundingBox!!) }
                    .minByOrNull { bc ->
                        val box = bc.boundingBox!!
                        val dx = box.exactCenterX() - centerX
                        val dy = box.exactCenterY() - centerY
                        dx * dx + dy * dy
                    }

                if (best != null) {
                    val rawValue = best.rawValue!!
                    val now = System.currentTimeMillis()

                    // Debounce: skip if same barcode within 2 seconds
                    if (rawValue == lastScannedData && now - lastScannedTime < DEBOUNCE_MS) {
                        return@addOnSuccessListener
                    }

                    lastScannedData = rawValue
                    lastScannedTime = now
                    scanRequested.set(false)

                    val format = formatName(best.format)
                    Log.d(TAG, "Detected [$format]: $rawValue")
                    onBarcodeDetected(ScanResult(rawValue, format, now))
                }
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Barcode analysis failed: ${e.message}")
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun formatName(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR_CODE"
        Barcode.FORMAT_DATA_MATRIX -> "DATA_MATRIX"
        Barcode.FORMAT_CODE_128 -> "CODE_128"
        Barcode.FORMAT_CODE_39 -> "CODE_39"
        Barcode.FORMAT_EAN_13 -> "EAN_13"
        Barcode.FORMAT_EAN_8 -> "EAN_8"
        Barcode.FORMAT_UPC_A -> "UPC_A"
        Barcode.FORMAT_UPC_E -> "UPC_E"
        Barcode.FORMAT_ITF -> "ITF"
        Barcode.FORMAT_CODABAR -> "CODABAR"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_AZTEC -> "AZTEC"
        else -> "UNKNOWN"
    }
}
