package com.bridge.scanner.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.bridge.scanner.data.SettingsStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()

    val serverIp by settingsStore.serverIp.collectAsState(initial = "")
    val serverPort by settingsStore.serverPort.collectAsState(initial = 7778)
    val suffix by settingsStore.suffix.collectAsState(initial = "enter")
    val vibrateOnScan by settingsStore.vibrateOnScan.collectAsState(initial = true)
    val capturePhoto by settingsStore.capturePhotoOnScan.collectAsState(initial = false)

    var ipText by remember(serverIp) { mutableStateOf(serverIp) }
    var portText by remember(serverPort) { mutableStateOf(serverPort.toString()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Server IP
            OutlinedTextField(
                value = ipText,
                onValueChange = { ipText = it },
                label = { Text("Server IP Address") },
                placeholder = { Text("192.168.1.100") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            // Server Port
            OutlinedTextField(
                value = portText,
                onValueChange = { portText = it },
                label = { Text("Server Port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            // Save button for IP/Port
            Button(
                onClick = {
                    scope.launch {
                        settingsStore.setServerIp(ipText.trim())
                        val port = portText.toIntOrNull() ?: 7778
                        settingsStore.setServerPort(port)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Connection")
            }

            @Suppress("DEPRECATION") Divider()

            // Suffix key selection
            Text("After barcode, send:", style = MaterialTheme.typography.titleMedium)

            val suffixOptions = listOf("enter" to "Enter", "tab" to "Tab", "none" to "None")
            suffixOptions.forEach { (value, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    RadioButton(
                        selected = suffix == value,
                        onClick = { scope.launch { settingsStore.setSuffix(value) } }
                    )
                    Text(label, modifier = Modifier.padding(start = 8.dp))
                }
            }

            @Suppress("DEPRECATION") Divider()

            // Vibrate toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Vibrate on scan")
                Switch(
                    checked = vibrateOnScan,
                    onCheckedChange = { scope.launch { settingsStore.setVibrateOnScan(it) } }
                )
            }

            @Suppress("DEPRECATION") Divider()

            // Camera section
            Text("Camera", style = MaterialTheme.typography.titleMedium)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Capture photo on scan")
                    Text(
                        "Save a photo with each barcode scan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = capturePhoto,
                    onCheckedChange = { scope.launch { settingsStore.setCapturePhotoOnScan(it) } }
                )
            }
        }
    }
}
