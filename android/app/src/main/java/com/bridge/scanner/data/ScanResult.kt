package com.bridge.scanner.data

data class ScanResult(
    val data: String,
    val format: String,
    val timestamp: Long = System.currentTimeMillis()
)
