package com.bridge.scanner.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val barcodeData: String,
    val format: String,
    val timestamp: Long,
    val photoPath: String? = null,
    val photoUploaded: Boolean = false,
    val dataSent: Boolean = false
)
