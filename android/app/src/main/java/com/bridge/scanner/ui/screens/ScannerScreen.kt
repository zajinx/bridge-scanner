package com.bridge.scanner.ui.screens

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.bridge.scanner.data.ScanHistoryRepository
import com.bridge.scanner.data.ScanResult
import com.bridge.scanner.data.SettingsStore
import com.bridge.scanner.network.WebSocketClient
import com.bridge.scanner.scanner.BarcodeAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    settingsStore: SettingsStore,
    webSocketClient: WebSocketClient,
    repository: ScanHistoryRepository,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val serverIp by settingsStore.serverIp.collectAsState(initial = "")
    val serverPort by settingsStore.serverPort.collectAsState(initial = 7778)
    val vibrateOnScan by settingsStore.vibrateOnScan.collectAsState(initial = true)
    val capturePhoto by settingsStore.capturePhotoOnScan.collectAsState(initial = false)

    val isConnected by webSocketClient.connected.collectAsState()
    var lastScan by remember { mutableStateOf<ScanResult?>(null) }
    var scanning by remember { mutableStateOf(false) }

    val analyzerRef = remember { mutableStateOf<BarcodeAnalyzer?>(null) }
    val imageCaptureRef = remember { mutableStateOf<ImageCapture?>(null) }

    // Ensure photo directory exists
    val photoDir = remember {
        File(context.filesDir, "scan_photos").also { it.mkdirs() }
    }

    // Connect/reconnect when server settings change
    LaunchedEffect(serverIp, serverPort) {
        if (serverIp.isNotBlank()) {
            webSocketClient.connect(serverIp, serverPort)
        }
    }

    val onBarcode: (ScanResult) -> Unit = remember(vibrateOnScan, capturePhoto) {
        { scan: ScanResult ->
            lastScan = scan
            scanning = false
            if (vibrateOnScan) {
                vibrate(context)
            }

            // Save to Room first to get scan_id, then send via WebSocket if connected
            scope.launch(Dispatchers.IO) {
                val scanId = repository.insertScan(scan)
                if (webSocketClient.connected.value) {
                    webSocketClient.sendScan(scan, scanId)
                    repository.markDataSent(scanId)
                }

                if (capturePhoto) {
                    val imageCapture = imageCaptureRef.value
                    if (imageCapture != null) {
                        val photoFile = File(photoDir, "${scan.timestamp}_${scanId}.jpg")
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
                        imageCapture.takePicture(
                            outputOptions,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                    Log.d("ScannerScreen", "Photo saved: ${photoFile.absolutePath}")
                                    scope.launch(Dispatchers.IO) {
                                        repository.setPhotoPath(scanId, photoFile.absolutePath)
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    Log.e("ScannerScreen", "Photo capture failed", exception)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Barcode Bridge") },
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) Color(0xFF4CAF50) else Color(0xFFF44336))
                    )
                    IconButton(onClick = onOpenHistory) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "History")
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // Camera preview
            CameraPreview(
                onBarcodeDetected = onBarcode,
                analyzerRef = analyzerRef,
                imageCaptureRef = imageCaptureRef,
                modifier = Modifier.fillMaxSize()
            )

            // Targeting overlay
            TargetOverlay(
                scanning = scanning,
                modifier = Modifier.fillMaxSize()
            )

            // Scan button
            Button(
                onClick = {
                    scanning = true
                    analyzerRef.value?.scanRequested?.set(true)
                },
                enabled = !scanning,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 180.dp)
                    .height(56.dp)
                    .width(180.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (scanning) Color(0xFFFFA726) else Color(0xFF1565C0)
                )
            ) {
                Text(
                    text = if (scanning) "Scanning..." else "SCAN",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Bottom info overlay
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (serverIp.isBlank()) "Set server IP in Settings"
                           else if (isConnected) "Connected to $serverIp:$serverPort"
                           else "Offline mode — scans saved locally",
                    color = if (isConnected) Color(0xFF4CAF50) else Color(0xFFFFA726),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )

                lastScan?.let { scan ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = scan.format,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = scan.data,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetOverlay(
    scanning: Boolean,
    modifier: Modifier = Modifier
) {
    val reticleColor = if (scanning) Color(0xFFFFA726) else Color.White
    val cornerLen = 40f
    val strokeW = 4f

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Target rect: center 60% width, 40% height (landscape-friendly for barcodes)
        val rectW = w * 0.7f
        val rectH = h * 0.3f
        val left = (w - rectW) / 2f
        val top = (h - rectH) / 2f
        val right = left + rectW
        val bottom = top + rectH

        // Dim everything outside the target zone
        // Top
        drawRect(Color.Black.copy(alpha = 0.45f), Offset.Zero, Size(w, top))
        // Bottom
        drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, bottom), Size(w, h - bottom))
        // Left
        drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, top), Size(left, rectH))
        // Right
        drawRect(Color.Black.copy(alpha = 0.45f), Offset(right, top), Size(w - right, rectH))

        // Corner brackets
        val stroke = Stroke(width = strokeW)

        // Top-left
        drawLine(reticleColor, Offset(left, top + cornerLen), Offset(left, top), strokeWidth = strokeW)
        drawLine(reticleColor, Offset(left, top), Offset(left + cornerLen, top), strokeWidth = strokeW)

        // Top-right
        drawLine(reticleColor, Offset(right - cornerLen, top), Offset(right, top), strokeWidth = strokeW)
        drawLine(reticleColor, Offset(right, top), Offset(right, top + cornerLen), strokeWidth = strokeW)

        // Bottom-left
        drawLine(reticleColor, Offset(left, bottom - cornerLen), Offset(left, bottom), strokeWidth = strokeW)
        drawLine(reticleColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokeWidth = strokeW)

        // Bottom-right
        drawLine(reticleColor, Offset(right - cornerLen, bottom), Offset(right, bottom), strokeWidth = strokeW)
        drawLine(reticleColor, Offset(right, bottom), Offset(right, bottom - cornerLen), strokeWidth = strokeW)

        // Center crosshair dot
        val cx = w / 2f
        val cy = h / 2f
        drawCircle(reticleColor, radius = 4f, center = Offset(cx, cy))
        drawLine(reticleColor, Offset(cx - 16f, cy), Offset(cx + 16f, cy), strokeWidth = 2f)
        drawLine(reticleColor, Offset(cx, cy - 16f), Offset(cx, cy + 16f), strokeWidth = 2f)
    }
}

@Composable
private fun CameraPreview(
    onBarcodeDetected: (ScanResult) -> Unit,
    analyzerRef: MutableState<BarcodeAnalyzer?>,
    imageCaptureRef: MutableState<ImageCapture?>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { cameraExecutor.shutdown() }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }

            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val analyzer = BarcodeAnalyzer(onBarcodeDetected)
                analyzerRef.value = analyzer

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also {
                        it.setAnalyzer(cameraExecutor, analyzer)
                    }

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                imageCaptureRef.value = imageCapture

                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        cameraSelector,
                        preview,
                        imageAnalysis,
                        imageCapture
                    )
                } catch (e: Exception) {
                    Log.e("CameraPreview", "Camera bind failed", e)
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        },
        modifier = modifier
    )
}

private fun vibrate(context: Context) {
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator.vibrate(
                VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(100)
            }
        }
    } catch (e: Exception) {
        Log.e("Vibrate", "Vibration failed: ${e.message}")
    }
}
