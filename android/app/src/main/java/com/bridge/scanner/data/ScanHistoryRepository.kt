package com.bridge.scanner.data

import kotlinx.coroutines.flow.Flow

class ScanHistoryRepository(private val dao: ScanHistoryDao) {

    val allScans: Flow<List<ScanHistoryEntity>> = dao.getAll()

    suspend fun insertScan(scan: ScanResult, photoPath: String? = null): Long {
        return dao.insert(
            ScanHistoryEntity(
                barcodeData = scan.data,
                format = scan.format,
                timestamp = scan.timestamp,
                photoPath = photoPath
            )
        )
    }

    suspend fun setPhotoPath(id: Long, path: String) {
        dao.setPhotoPath(id, path)
    }

    suspend fun markPhotoUploaded(id: Long) {
        dao.markPhotoUploaded(id)
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
    }

    suspend fun markDataSent(id: Long) {
        dao.markDataSent(id)
    }

    suspend fun getUnsynced(): List<ScanHistoryEntity> {
        return dao.getUnsynced()
    }
}
