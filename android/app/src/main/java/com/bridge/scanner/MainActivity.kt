package com.bridge.scanner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.bridge.scanner.data.AppDatabase
import com.bridge.scanner.data.ScanHistoryRepository
import com.bridge.scanner.data.SettingsStore
import com.bridge.scanner.network.PhotoUploader
import com.bridge.scanner.network.WebSocketClient
import com.bridge.scanner.ui.screens.HistoryScreen
import com.bridge.scanner.ui.screens.ScannerScreen
import com.bridge.scanner.ui.screens.SettingsScreen
import com.bridge.scanner.ui.theme.BarcodeBridgeTheme
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {

    private val webSocketClient = WebSocketClient()
    private val photoUploader = PhotoUploader()

    @OptIn(ExperimentalPermissionsApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val settingsStore = SettingsStore(applicationContext)
        val database = AppDatabase.getInstance(applicationContext)
        val repository = ScanHistoryRepository(database.scanHistoryDao())

        setContent {
            BarcodeBridgeTheme {
                val cameraPermission = rememberPermissionState(
                    android.Manifest.permission.CAMERA
                )

                if (cameraPermission.status.isGranted) {
                    val navController = rememberNavController()

                    NavHost(navController = navController, startDestination = "scanner") {
                        composable("scanner") {
                            ScannerScreen(
                                settingsStore = settingsStore,
                                webSocketClient = webSocketClient,
                                repository = repository,
                                onOpenSettings = { navController.navigate("settings") },
                                onOpenHistory = { navController.navigate("history") }
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                settingsStore = settingsStore,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("history") {
                            HistoryScreen(
                                repository = repository,
                                settingsStore = settingsStore,
                                photoUploader = photoUploader,
                                webSocketClient = webSocketClient,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                } else {
                    // Camera permission request screen
                    Surface(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "Camera Permission Required",
                                style = MaterialTheme.typography.headlineSmall
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "This app needs camera access to scan barcodes."
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(onClick = { cameraPermission.launchPermissionRequest() }) {
                                Text("Grant Camera Permission")
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        webSocketClient.destroy()
    }
}
