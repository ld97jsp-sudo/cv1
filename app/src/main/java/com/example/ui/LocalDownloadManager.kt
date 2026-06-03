package com.example.ui

import android.content.Context
import android.os.Environment
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class LocalDownloadTask(
    val id: String,
    val title: String,
    val type: String, // "movie" or "series"
    val imageUrl: String?,
    val streamUrl: String,
    val selectedQuality: String,
    val localPath: String,
    val progress: Float, // 0f to 100f
    val speedMbps: Double, // Speed in MB/s
    val status: String, // "PENDING", "DOWNLOADING", "COMPLETED", "FAILED"
    val totalSizeMb: Float,
    val downloadedSizeMb: Float,
    val errorMessage: String? = null
)

object LocalDownloadManager {
    private const val TAG = "LocalDownloadManager"
    private const val PREFS_NAME = "local_downloads_prefs"
    private const val KEY_METADATA = "downloads_metadata"

    private val coroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _tasks = MutableStateFlow<List<LocalDownloadTask>>(emptyList())
    val tasks = _tasks.asStateFlow()

    fun init(context: Context) {
        loadMetadata(context)
    }

    private fun getStorageDir(context: Context): File {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val mediaDir = File(dir, "LoopDownloads")
        if (!mediaDir.exists()) {
            mediaDir.mkdirs()
        }
        return mediaDir
    }

    @Synchronized
    private fun loadMetadata(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val jsonStr = prefs.getString(KEY_METADATA, "[]") ?: "[]"
            val array = JSONArray(jsonStr)
            val list = mutableListOf<LocalDownloadTask>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    LocalDownloadTask(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        type = obj.getString("type"),
                        imageUrl = obj.optString("imageUrl", null),
                        streamUrl = obj.getString("streamUrl"),
                        selectedQuality = obj.getString("selectedQuality"),
                        localPath = obj.getString("localPath"),
                        progress = obj.optDouble("progress", 100.0).toFloat(),
                        speedMbps = 0.0,
                        status = obj.getString("status"),
                        totalSizeMb = obj.optDouble("totalSizeMb", 0.0).toFloat(),
                        downloadedSizeMb = obj.optDouble("downloadedSizeMb", 0.0).toFloat(),
                        errorMessage = obj.optString("errorMessage", null)
                    )
                )
            }
            _tasks.value = list
        } catch (e: Exception) {
            Log.e(TAG, "Error loading download metadata", e)
        }
    }

    @Synchronized
    private fun saveMetadata(context: Context) {
        try {
            val array = JSONArray()
            _tasks.value.forEach { task ->
                // Don't save active temporary speeds
                val obj = JSONObject().apply {
                    put("id", task.id)
                    put("title", task.title)
                    put("type", task.type)
                    put("imageUrl", task.imageUrl ?: "")
                    put("streamUrl", task.streamUrl)
                    put("selectedQuality", task.selectedQuality)
                    put("localPath", task.localPath)
                    put("progress", task.progress.toDouble())
                    put("status", task.status)
                    put("totalSizeMb", task.totalSizeMb.toDouble())
                    put("downloadedSizeMb", task.downloadedSizeMb.toDouble())
                    put("errorMessage", task.errorMessage ?: "")
                }
                array.put(obj)
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_METADATA, array.toString())
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "Error saving download metadata", e)
        }
    }

    fun startDownload(
        context: Context,
        id: String,
        title: String,
        type: String,
        imageUrl: String?,
        streamUrl: String,
        quality: String
    ) {
        // Cancel existing job with same id if any
        cancelDownload(id)

        val cleanTitle = title.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        val fileExt = if (streamUrl.contains(".m3u8")) "ts" else {
            val lastPart = streamUrl.substringAfterLast("?", "").substringBeforeLast("#", "")
            val ext = if (lastPart.contains(".")) lastPart.substringAfterLast(".") else "mp4"
            if (ext.length in 2..4) ext else "mp4"
        }
        val targetFile = File(getStorageDir(context), "${type}_${id}_${quality}_$cleanTitle.$fileExt")

        val newTask = LocalDownloadTask(
            id = id,
            title = title,
            type = type,
            imageUrl = imageUrl,
            streamUrl = streamUrl,
            selectedQuality = quality,
            localPath = targetFile.absolutePath,
            progress = 0f,
            speedMbps = 0.0,
            status = "PENDING",
            totalSizeMb = 0f,
            downloadedSizeMb = 0f
        )

        updateTaskInList(newTask)
        saveMetadata(context)

        val job = coroutineScope.launch {
            try {
                downloadFileWorker(context, id, streamUrl, targetFile)
            } catch (e: Exception) {
                Log.e(TAG, "Failed downloading task: $id", e)
                updateTaskStatus(id, "FAILED", errorMessage = e.localizedMessage ?: "Unknown Error")
                saveMetadata(context)
            }
        }
        activeJobs[id] = job
    }

    private suspend fun downloadFileWorker(
        context: Context,
        taskId: String,
        sourceUrl: String,
        destinationFile: File
    ) = withContext(Dispatchers.IO) {
        updateTaskStatus(taskId, "DOWNLOADING")
        
        var connection: HttpURLConnection? = null
        var inputStream: BufferedInputStream? = null
        var outputStream: FileOutputStream? = null

        try {
            val url = URL(sourceUrl)
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 20000
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            connection.connect()

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw Exception("Server returned HTTP $responseCode")
            }

            val fileLength = connection.contentLengthLong
            val totalSizeMb = if (fileLength > 0) fileLength / (1024f * 1024f) else 0f

            inputStream = BufferedInputStream(connection.inputStream)
            outputStream = FileOutputStream(destinationFile)

            val buffer = ByteArray(128 * 1024) // 128KB buffer for rapid downloads
            var bytesRead: Int
            var totalBytesDownloaded: Long = 0
            
            var lastUpdateMillis = System.currentTimeMillis()
            var downloadedSinceLastUpdate: Long = 0

            while (isActive) {
                bytesRead = inputStream.read(buffer)
                if (bytesRead == -1) break

                outputStream.write(buffer, 0, bytesRead)
                totalBytesDownloaded += bytesRead
                downloadedSinceLastUpdate += bytesRead

                val currentMillis = System.currentTimeMillis()
                val duration = currentMillis - lastUpdateMillis
                
                // Update interface state periodically (every 400ms for responsiveness)
                if (duration >= 400) {
                    val progress = if (fileLength > 0) {
                        (totalBytesDownloaded * 100f / fileLength)
                    } else {
                        0f
                    }
                    
                    val dlMb = totalBytesDownloaded / (1024f * 1024f)
                    val speedMbps = (downloadedSinceLastUpdate / (1024.0 * 1024.0)) / (duration / 1000.0)

                    _tasks.value = _tasks.value.map { task ->
                        if (task.id == taskId) {
                            task.copy(
                                progress = progress,
                                speedMbps = speedMbps,
                                totalSizeMb = totalSizeMb,
                                downloadedSizeMb = dlMb
                            )
                        } else task
                    }

                    downloadedSinceLastUpdate = 0
                    lastUpdateMillis = currentMillis
                }
            }

            if (!isActive) {
                destinationFile.delete() // Clean up cancelled download
                updateTaskStatus(taskId, "FAILED", errorMessage = "Cancelled")
            } else {
                val finalSizeMb = destinationFile.length() / (1024f * 1024f)
                _tasks.value = _tasks.value.map { task ->
                    if (task.id == taskId) {
                        task.copy(
                            progress = 100f,
                            speedMbps = 0.0,
                            status = "COMPLETED",
                            totalSizeMb = if (totalSizeMb > 0) totalSizeMb else finalSizeMb,
                            downloadedSizeMb = finalSizeMb
                        )
                    } else task
                }
                saveMetadata(context)
            }

        } catch (e: Exception) {
            if (destinationFile.exists()) {
                destinationFile.delete()
            }
            throw e
        } finally {
            try {
                outputStream?.close()
                inputStream?.close()
                connection?.disconnect()
            } catch (e: Exception) {
                // ignore closing errors
            }
        }
    }

    fun cancelDownload(id: String) {
        val job = activeJobs.remove(id)
        if (job != null) {
            job.cancel()
        }
        _tasks.value = _tasks.value.map { task ->
            if (task.id == id && task.status != "COMPLETED") {
                task.copy(status = "FAILED", speedMbps = 0.0, errorMessage = "Cancelled")
            } else task
        }
    }

    fun deleteDownload(context: Context, id: String) {
        cancelDownload(id)
        val task = _tasks.value.find { it.id == id }
        if (task != null) {
            val file = File(task.localPath)
            if (file.exists()) {
                file.delete()
            }
        }
        _tasks.value = _tasks.value.filter { it.id != id }
        saveMetadata(context)
    }

    private fun updateTaskInList(task: LocalDownloadTask) {
        val current = _tasks.value.toMutableList()
        val index = current.indexOfFirst { it.id == task.id }
        if (index != -1) {
            current[index] = task
        } else {
            current.add(task)
        }
        _tasks.value = current
    }

    private fun updateTaskStatus(id: String, status: String, errorMessage: String? = null) {
        _tasks.value = _tasks.value.map { task ->
            if (task.id == id) {
                task.copy(status = status, speedMbps = 0.0, errorMessage = errorMessage)
            } else task
        }
    }

    /**
     * Probes actual URL sizes and qualities in a very safe manner without blocks.
     */
    suspend fun probeStreamInfo(streamUrl: String): Pair<Long, String> = withContext(Dispatchers.IO) {
        var size: Long = -1
        var detectedQuality = "Original (Source)"
        try {
            val url = URL(streamUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 7000
            connection.readTimeout = 7000
            connection.requestMethod = "HEAD"
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            connection.connect()
            
            size = connection.contentLengthLong
            val contentType = connection.contentType ?: ""
            
            // Try to deduce quality from path or headers, default is Original
            val lowerUrl = streamUrl.lowercase()
            if (lowerUrl.contains("1080p") || lowerUrl.contains("fhd")) {
                detectedQuality = "1080p FHD"
            } else if (lowerUrl.contains("720p") || lowerUrl.contains("hd")) {
                detectedQuality = "720p HD"
            } else if (lowerUrl.contains("4k") || lowerUrl.contains("uhd")) {
                detectedQuality = "4K Ultra HD"
            } else if (lowerUrl.contains("480p") || lowerUrl.contains("sd")) {
                detectedQuality = "480p SD"
            }
            
            connection.disconnect()
        } catch (e: Exception) {
            Log.e(TAG, "Error probing stream URL: $streamUrl", e)
        }
        return@withContext Pair(size, detectedQuality)
    }
}
