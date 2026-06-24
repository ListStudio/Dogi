package com.example

import android.app.Application
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val context = application.applicationContext
    private val prefs = context.getSharedPreferences("offtube_prefs", Context.MODE_PRIVATE)

    private val _videos = MutableStateFlow<List<VideoItem>>(emptyList())
    val videos: StateFlow<List<VideoItem>> = _videos.asStateFlow()

    private val _categories = MutableStateFlow<Set<String>>(emptySet())
    val categories: StateFlow<Set<String>> = _categories.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _copyProgress = MutableStateFlow<Float?>(null)
    val copyProgress: StateFlow<Float?> = _copyProgress.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    // Screen states & stats
    private val _totalVideosSize = MutableStateFlow(0L)
    val totalVideosSize: StateFlow<Long> = _totalVideosSize.asStateFlow()

    private val _freeStorageSpace = MutableStateFlow(0L)
    val freeStorageSpace: StateFlow<Long> = _freeStorageSpace.asStateFlow()

    init {
        loadCategories()
        loadVideos()
    }

    private fun loadCategories() {
        val saved = prefs.getStringSet("video_categories", null)
        if (saved == null) {
            val defaults = setOf("Фильмы", "Музыка", "Семья", "Избранное")
            prefs.edit().putStringSet("video_categories", defaults).apply()
            _categories.value = defaults
        } else {
            _categories.value = saved
        }
    }

    fun getVideoCategories(videoFileName: String): Set<String> {
        return prefs.getStringSet("categories_$videoFileName", emptySet()) ?: emptySet()
    }

    fun setVideoCategories(videoFileName: String, videoCats: Set<String>) {
        prefs.edit().putStringSet("categories_$videoFileName", videoCats).apply()
        _videos.value = _videos.value.map {
            if (it.file.name == videoFileName) {
                it.copy(categories = videoCats)
            } else {
                it
            }
        }
    }

    fun addCategory(categoryName: String) {
        val trimmed = categoryName.trim()
        if (trimmed.isEmpty()) return
        val current = _categories.value.toMutableSet()
        if (current.add(trimmed)) {
            prefs.edit().putStringSet("video_categories", current).apply()
            _categories.value = current
        }
    }

    fun deleteCategory(categoryName: String) {
        val current = _categories.value.toMutableSet()
        if (current.remove(categoryName)) {
            prefs.edit().putStringSet("video_categories", current).apply()
            _categories.value = current
            
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    val edit = prefs.edit()
                    _videos.value.forEach { videoItem ->
                        val videoFileName = videoItem.file.name
                        val videoCats = getVideoCategories(videoFileName)
                        if (videoCats.contains(categoryName)) {
                            val newCats = videoCats.filter { it != categoryName }.toSet()
                            edit.putStringSet("categories_$videoFileName", newCats)
                        }
                    }
                    edit.apply()
                }
                loadVideos()
            }
        }
    }

    fun renameCategory(oldName: String, newName: String) {
        val trimmedNew = newName.trim()
        if (trimmedNew.isEmpty() || oldName == trimmedNew) return
        val current = _categories.value.toMutableSet()
        if (current.contains(oldName)) {
            current.remove(oldName)
            current.add(trimmedNew)
            prefs.edit().putStringSet("video_categories", current).apply()
            _categories.value = current
            
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    val edit = prefs.edit()
                    _videos.value.forEach { videoItem ->
                        val videoFileName = videoItem.file.name
                        val videoCats = getVideoCategories(videoFileName)
                        if (videoCats.contains(oldName)) {
                            val newCats = videoCats.map { if (it == oldName) trimmedNew else it }.toSet()
                            edit.putStringSet("categories_$videoFileName", newCats)
                        }
                    }
                    edit.apply()
                }
                loadVideos()
            }
        }
    }

    fun loadVideos() {
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            try {
                val list = withContext(Dispatchers.IO) {
                    val filesDir = context.filesDir
                    val videoFiles = filesDir.listFiles { file ->
                        if (file.isFile) {
                            val ext = file.extension.lowercase()
                            ext == "mp4" || ext == "mkv" || ext == "avi" || ext == "3gp" || ext == "webm"
                        } else {
                            false
                        }
                    } ?: emptyArray()

                    videoFiles.map { file ->
                        val duration = getVideoDuration(file)
                        val lastPos = getPlaybackPosition(file.name)
                        val videoCats = getVideoCategories(file.name)
                        VideoItem(
                            file = file,
                            title = file.nameWithoutExtension,
                            sizeBytes = file.length(),
                            dateAdded = file.lastModified(),
                            durationMs = duration,
                            lastPositionMs = lastPos,
                            categories = videoCats
                        )
                    }
                }
                _videos.value = list.sortedByDescending { it.dateAdded }
                calculateStorageStats(list)
            } catch (e: Exception) {
                Log.e("OFFTUBE", "Error loading videos", e)
                _errorMessage.value = "Ошибка при сканировании памяти: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun getVideoDuration(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durationStr?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            Log.e("OFFTUBE", "Failed metadata retriever for ${file.name}", e)
            0L
        } finally {
            try {
                retriever.release()
            } catch (ex: Exception) {
                // Ignore key release failures
            }
        }
    }

    fun copyVideoToInternal(uri: Uri) {
        viewModelScope.launch {
            _copyProgress.value = 0f
            _errorMessage.value = null
            try {
                val (fileName, totalBytes) = withContext(Dispatchers.IO) {
                    resolveUriDetails(uri)
                }

                val targetFile = File(context.filesDir, fileName)

                withContext(Dispatchers.IO) {
                    val inputStream = context.contentResolver.openInputStream(uri) ?: throw Exception("Не удалось открыть файл")
                    val outputStream = FileOutputStream(targetFile)
                    val buffer = ByteArray(64 * 1024)
                    var bytesRead: Int
                    var copiedBytes = 0L

                    inputStream.use { input ->
                        outputStream.use { output ->
                            while (input.read(buffer).also { bytesRead = it } != -1) {
                                output.write(buffer, 0, bytesRead)
                                copiedBytes += bytesRead
                                if (totalBytes > 0) {
                                    val progress = (copiedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
                                    _copyProgress.value = progress
                                }
                            }
                        }
                    }
                }

                // Refresh the scanned list upon successful copy
                loadVideos()
            } catch (e: Exception) {
                Log.e("OFFTUBE", "Error copying video", e)
                _errorMessage.value = "Не удалось скопировать видео: ${e.localizedMessage}"
            } finally {
                _copyProgress.value = null
            }
        }
    }

    private fun resolveUriDetails(uri: Uri): Pair<String, Long> {
        var displayName = "video_${System.currentTimeMillis()}.mp4"
        var size = -1L

        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1) {
                    val nameValue = cursor.getString(nameIndex)
                    if (!nameValue.isNullOrBlank()) {
                        displayName = nameValue
                    }
                }
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIndex != -1) {
                    size = cursor.getLong(sizeIndex)
                }
            }
        }

        // Clean file name to be fully safe for OS write
        var cleanName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        if (cleanName.isBlank()) {
            cleanName = "video_${System.currentTimeMillis()}.mp4"
        }

        // Avoid overwriting by checking existence
        var finalFile = File(context.filesDir, cleanName)
        var counter = 1
        val baseName = finalFile.nameWithoutExtension
        val ext = finalFile.extension
        while (finalFile.exists()) {
            finalFile = File(context.filesDir, "${baseName}_$counter.$ext")
            counter++
        }

        return Pair(finalFile.name, size)
    }

    private fun calculateStorageStats(videoItems: List<VideoItem>) {
        val totalSize = videoItems.sumOf { it.sizeBytes }
        val freeSpace = context.filesDir.freeSpace
        _totalVideosSize.value = totalSize
        _freeStorageSpace.value = freeSpace
    }

    fun savePlaybackPosition(videoFileName: String, positionMs: Long) {
        prefs.edit().putLong("pos_$videoFileName", positionMs).apply()
        // Update local memory list with new position to instantly reflect progress bars
        _videos.value = _videos.value.map {
            if (it.file.name == videoFileName) {
                it.copy(lastPositionMs = positionMs)
            } else {
                it
            }
        }
    }

    fun getPlaybackPosition(videoFileName: String): Long {
        return prefs.getLong("pos_$videoFileName", 0L)
    }

    fun renameVideo(videoItem: VideoItem, newNameWithoutExtension: String) {
        viewModelScope.launch {
            _isLoading.value = true
            withContext(Dispatchers.IO) {
                try {
                    val originalFile = videoItem.file
                    if (originalFile.exists()) {
                        val ext = originalFile.extension
                        // Sanitise input to avoid illegal filesystem characters but retain Cyrillic and spaces
                        var safeBaseName = newNameWithoutExtension.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
                        if (safeBaseName.isBlank()) {
                            safeBaseName = "video_${System.currentTimeMillis()}"
                        }
                        val newFileName = "$safeBaseName.$ext"
                        val newFile = File(originalFile.parentFile, newFileName)
                        
                        if (!newFile.exists()) {
                            if (originalFile.renameTo(newFile)) {
                                // Migrate the saved playback position and categories to the new filename
                                val savedPos = getPlaybackPosition(originalFile.name)
                                val savedCats = getVideoCategories(originalFile.name)
                                val edit = prefs.edit()
                                    .remove("pos_${originalFile.name}")
                                    .remove("categories_${originalFile.name}")
                                
                                if (savedPos > 0L) {
                                    edit.putLong("pos_${newFile.name}", savedPos)
                                }
                                if (savedCats.isNotEmpty()) {
                                    edit.putStringSet("categories_${newFile.name}", savedCats)
                                }
                                edit.apply()
                            }
                        } else {
                            _errorMessage.value = "Файл с именем '$newFileName' уже существует."
                        }
                    }
                } catch (e: Exception) {
                    Log.e("OFFTUBE", "Failed to rename video", e)
                    _errorMessage.value = "Не удалось переименовать файл: ${e.localizedMessage}"
                }
            }
            loadVideos()
        }
    }

    fun deleteVideo(videoItem: VideoItem) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (videoItem.file.exists()) {
                    videoItem.file.delete()
                }
                prefs.edit()
                    .remove("pos_${videoItem.file.name}")
                    .remove("categories_${videoItem.file.name}")
                    .apply()
            }
            loadVideos()
        }
    }

    fun deleteAllVideos() {
        viewModelScope.launch {
            _isLoading.value = true
            withContext(Dispatchers.IO) {
                val files = context.filesDir.listFiles() ?: emptyArray()
                for (file in files) {
                    val ext = file.extension.lowercase()
                    if (file.isFile && (ext == "mp4" || ext == "mkv" || ext == "avi" || ext == "3gp" || ext == "webm")) {
                        file.delete()
                    }
                }
                // Clear positions
                prefs.edit().clear().apply()
            }
            loadVideos()
        }
    }

    fun clearCache() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                try {
                    context.cacheDir.deleteRecursively()
                } catch (e: Exception) {
                    Log.e("OFFTUBE", "Failed to clear cache", e)
                }
            }
        }
    }

    fun clearErrorMessage() {
        _errorMessage.value = null
    }
}
