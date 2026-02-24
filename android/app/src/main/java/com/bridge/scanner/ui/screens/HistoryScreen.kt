package com.bridge.scanner.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.bridge.scanner.data.ScanHistoryEntity
import com.bridge.scanner.data.ScanHistoryRepository
import com.bridge.scanner.data.SettingsStore
import com.bridge.scanner.network.PhotoUploader
import com.bridge.scanner.network.WebSocketClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    repository: ScanHistoryRepository,
    settingsStore: SettingsStore,
    photoUploader: PhotoUploader,
    webSocketClient: WebSocketClient,
    onBack: () -> Unit
) {
    val scans by repository.allScans.collectAsState(initial = emptyList())
    val serverIp by settingsStore.serverIp.collectAsState(initial = "")
    val serverPort by settingsStore.serverPort.collectAsState(initial = 7778)
    val isConnected by webSocketClient.connected.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    var syncingAll by remember { mutableStateOf(false) }

    val pendingCount = scans.count { !it.dataSent || (it.photoPath != null && !it.photoUploaded) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Scan History")
                        if (pendingCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Badge(containerColor = Color(0xFFFFA726)) {
                                Text("$pendingCount", color = Color.White)
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (pendingCount > 0) {
                        TextButton(
                            onClick = {
                                if (serverIp.isBlank() || syncingAll) return@TextButton
                                syncingAll = true
                                scope.launch(Dispatchers.IO) {
                                    val unsynced = repository.getUnsynced()
                                    for (scan in unsynced) {
                                        // Send scan data if needed
                                        if (!scan.dataSent) {
                                            val sent = photoUploader.sendScanData(
                                                serverIp = serverIp,
                                                serverPort = serverPort,
                                                barcodeData = scan.barcodeData,
                                                format = scan.format,
                                                scanId = scan.id
                                            )
                                            if (sent) {
                                                repository.markDataSent(scan.id)
                                            }
                                        }
                                        // Upload photo if needed
                                        if (scan.photoPath != null && !scan.photoUploaded) {
                                            val file = File(scan.photoPath)
                                            if (file.exists()) {
                                                val result = photoUploader.upload(
                                                    serverIp = serverIp,
                                                    serverPort = serverPort,
                                                    photoFile = file,
                                                    barcodeData = scan.barcodeData,
                                                    format = scan.format,
                                                    timestamp = scan.timestamp,
                                                    scanId = scan.id
                                                )
                                                if (result != null) {
                                                    repository.markPhotoUploaded(scan.id)
                                                }
                                            }
                                        }
                                    }
                                    syncingAll = false
                                }
                            },
                            enabled = !syncingAll && serverIp.isNotBlank()
                        ) {
                            if (syncingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text("Sync All")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (scans.isEmpty()) {
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("No scans yet", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(scans, key = { it.id }) { scan ->
                    ScanHistoryItem(
                        scan = scan,
                        dateFormat = dateFormat,
                        onSync = {
                            if (serverIp.isBlank()) return@ScanHistoryItem
                            scope.launch(Dispatchers.IO) {
                                // Send scan data if needed
                                if (!scan.dataSent) {
                                    val sent = photoUploader.sendScanData(
                                        serverIp = serverIp,
                                        serverPort = serverPort,
                                        barcodeData = scan.barcodeData,
                                        format = scan.format,
                                        scanId = scan.id
                                    )
                                    if (sent) {
                                        repository.markDataSent(scan.id)
                                    }
                                }
                                // Upload photo if needed
                                if (scan.photoPath != null && !scan.photoUploaded) {
                                    val file = File(scan.photoPath)
                                    if (file.exists()) {
                                        val result = photoUploader.upload(
                                            serverIp = serverIp,
                                            serverPort = serverPort,
                                            photoFile = file,
                                            barcodeData = scan.barcodeData,
                                            format = scan.format,
                                            timestamp = scan.timestamp,
                                            scanId = scan.id
                                        )
                                        if (result != null) {
                                            repository.markPhotoUploaded(scan.id)
                                        }
                                    }
                                }
                            }
                        },
                        onShare = {
                            val file = File(scan.photoPath!!)
                            if (file.exists()) {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/jpeg"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(
                                    Intent.createChooser(shareIntent, "Share photo")
                                )
                            }
                        },
                        onReupload = {
                            if (serverIp.isBlank()) return@ScanHistoryItem
                            scope.launch(Dispatchers.IO) {
                                val file = File(scan.photoPath!!)
                                if (file.exists()) {
                                    val result = photoUploader.upload(
                                        serverIp = serverIp,
                                        serverPort = serverPort,
                                        photoFile = file,
                                        barcodeData = scan.barcodeData,
                                        format = scan.format,
                                        timestamp = scan.timestamp,
                                        scanId = scan.id
                                    )
                                    if (result != null) {
                                        repository.markPhotoUploaded(scan.id)
                                    }
                                }
                            }
                        },
                        onDelete = {
                            scope.launch { repository.delete(scan.id) }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScanHistoryItem(
    scan: ScanHistoryEntity,
    dateFormat: SimpleDateFormat,
    onSync: () -> Unit,
    onShare: () -> Unit,
    onReupload: () -> Unit,
    onDelete: () -> Unit
) {
    val needsSync = !scan.dataSent || (scan.photoPath != null && !scan.photoUploaded)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Sync status indicator
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(
                        if (needsSync) Color(0xFFFFA726) else Color(0xFF4CAF50)
                    )
            )
            Spacer(modifier = Modifier.width(8.dp))

            // Thumbnail
            if (scan.photoPath != null) {
                AsyncImage(
                    model = File(scan.photoPath),
                    contentDescription = "Scan photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
            }

            // Text info
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = scan.barcodeData,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = scan.format,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = dateFormat.format(Date(scan.timestamp)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Sync action (for unsynced items)
            if (needsSync) {
                IconButton(onClick = onSync) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Sync",
                        tint = Color(0xFFFFA726)
                    )
                }
            }

            // Share & Re-upload (for items with photos)
            if (scan.photoPath != null) {
                IconButton(onClick = onShare) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = "Share photo",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onReupload) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Re-upload photo",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
