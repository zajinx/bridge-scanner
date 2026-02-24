package com.bridge.scanner.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bridge.scanner.data.ScanHistoryEntity
import com.bridge.scanner.data.ScanHistoryRepository
import com.bridge.scanner.data.SettingsStore
import com.bridge.scanner.network.PhotoUploader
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
    onBack: () -> Unit
) {
    val scans by repository.allScans.collectAsState(initial = emptyList())
    val serverIp by settingsStore.serverIp.collectAsState(initial = "")
    val serverPort by settingsStore.serverPort.collectAsState(initial = 7778)
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Scan History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                        onUpload = {
                            scope.launch {
                                val file = scan.photoPath?.let { File(it) }
                                if (file != null && file.exists() && serverIp.isNotBlank()) {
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
    onUpload: () -> Unit,
    onDelete: () -> Unit
) {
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

            // Actions
            if (scan.photoPath != null) {
                if (scan.photoUploaded) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Uploaded",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    IconButton(onClick = onUpload) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "Upload photo"
                        )
                    }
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
