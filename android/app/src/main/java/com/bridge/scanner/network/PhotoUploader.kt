package com.bridge.scanner.network

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class PhotoUploader {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Sends scan data to the server via HTTP POST /scan.
     * Returns true on success.
     */
    suspend fun sendScanData(
        serverIp: String,
        serverPort: Int,
        barcodeData: String,
        format: String,
        scanId: Long
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = "http://$serverIp:$serverPort/scan"
            val json = JSONObject().apply {
                put("data", barcodeData)
                put("format", format)
                put("scan_id", scanId)
            }
            val body = json.toString()
                .toRequestBody("application/json".toMediaType())

            val request = Request.Builder()
                .url(url)
                .post(body)
                .build()

            val response = client.newCall(request).execute()
            response.use {
                if (it.isSuccessful) {
                    Log.d("PhotoUploader", "Scan data sent for scan_id=$scanId")
                    true
                } else {
                    Log.e("PhotoUploader", "Scan data send failed: ${it.code}")
                    false
                }
            }
        } catch (e: Exception) {
            Log.e("PhotoUploader", "Scan data send error", e)
            false
        }
    }

    /**
     * Uploads a photo to the server.
     * Returns the filename on success, null on failure.
     */
    suspend fun upload(
        serverIp: String,
        serverPort: Int,
        photoFile: File,
        barcodeData: String,
        format: String,
        timestamp: Long,
        scanId: Long
    ): String? = withContext(Dispatchers.IO) {
        try {
            val url = "http://$serverIp:$serverPort/upload"

            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "photo",
                    photoFile.name,
                    photoFile.asRequestBody("image/jpeg".toMediaType())
                )
                .addFormDataPart("barcode_data", barcodeData)
                .addFormDataPart("format", format)
                .addFormDataPart("timestamp", timestamp.toString())
                .addFormDataPart("scan_id", scanId.toString())
                .build()

            val request = Request.Builder()
                .url(url)
                .post(body)
                .build()

            val response = client.newCall(request).execute()
            response.use {
                if (it.isSuccessful) {
                    val json = JSONObject(it.body?.string() ?: "{}")
                    val filename = json.optString("filename", "")
                    Log.d("PhotoUploader", "Upload success: $filename")
                    filename.ifEmpty { null }
                } else {
                    Log.e("PhotoUploader", "Upload failed: ${it.code}")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("PhotoUploader", "Upload error", e)
            null
        }
    }
}
