package com.example

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    companion object {
        var isInPiPMode by mutableStateOf(false)
            private set
        var isVideoPlaying by mutableStateOf(false)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPiPMode = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isVideoPlaying && !isInPiPMode) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                try {
                    val builder = android.app.PictureInPictureParams.Builder()
                    builder.setAspectRatio(android.util.Rational(16, 9))
                    enterPictureInPictureMode(builder.build())
                } catch (e: Exception) {
                    // Ignore on failure
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    OffTubeApp()
                }
            }
        }
    }
}

@Composable
fun OffTubeApp(viewModel: MainViewModel = viewModel()) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var activePlayingVideo by remember { mutableStateOf<VideoItem?>(null) }

    val videos by viewModel.videos.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val copyProgress by viewModel.copyProgress.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val context = LocalContext.current

    // Error message handling
    LaunchedEffect(errorMessage) {
        errorMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearErrorMessage()
        }
    }

    // Handles absolute full-screen video overlay
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                // Bottom bar is hidden during full watch mode to provide max viewing space
                if (activePlayingVideo == null) {
                    NavigationBar(
                        containerColor = Color(0xFF0F0F0F),
                        contentColor = Color.White,
                        modifier = Modifier.navigationBarsPadding().testTag("bottom_nav_bar")
                    ) {
                        NavigationBarItem(
                            icon = { Icon(Icons.Default.Home, contentDescription = "Главная") },
                            label = { Text("Главная") },
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                indicatorColor = Color(0xFF2E2E2E),
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray
                            )
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Default.Add, contentDescription = "Добавить") },
                            label = { Text("Добавить") },
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                indicatorColor = Color(0xFF2E2E2E),
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray
                            )
                        )
                        NavigationBarItem(
                            icon = { Icon(Icons.Default.Settings, contentDescription = "Настройки") },
                            label = { Text("Настройки") },
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.Red,
                                selectedTextColor = Color.Red,
                                indicatorColor = Color(0xFF2E2E2E),
                                unselectedIconColor = Color.Gray,
                                unselectedTextColor = Color.Gray
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (activePlayingVideo == null) innerPadding else PaddingValues(0.dp))
                    .statusBarsPadding()
            ) {
                when (selectedTab) {
                    0 -> HomeScreen(
                        videos = videos,
                        isLoading = isLoading,
                        onVideoClick = { video -> activePlayingVideo = video },
                        viewModel = viewModel
                    )
                    1 -> AddVideoScreen(viewModel = viewModel)
                    2 -> SettingsScreen(viewModel = viewModel)
                }
            }
        }

        // Animated Watch Overlaid Content
        AnimatedVisibility(
            visible = activePlayingVideo != null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
        ) {
            activePlayingVideo?.let { video ->
                WatchScreen(
                    video = video,
                    viewModel = viewModel,
                    onDismiss = { activePlayingVideo = null }
                )
            }
        }

        // Copy Progress Loading Overlay
        copyProgress?.let { progress ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .clickable(enabled = false) {}, // Scrim block
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1F1F)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.padding(24.dp).widthIn(max = 400.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            progress = { progress },
                            color = Color.Red,
                            strokeWidth = 4.dp,
                            modifier = Modifier.size(56.dp).testTag("copy_progress_indicator")
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Копирование видео...",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Копируем файл во внутреннее хранилище OFFTUBE. Пожалуйста, подождите.",
                            fontSize = 14.sp,
                            color = Color.LightGray,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = String.format("%.0f%%", progress * 100),
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.Red
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    videos: List<VideoItem>,
    isLoading: Boolean,
    onVideoClick: (VideoItem) -> Unit,
    viewModel: MainViewModel
) {
    var searchQuery by remember { mutableStateOf("") }
    val allCategories by viewModel.categories.collectAsState()
    var selectedCategory by remember { mutableStateOf("Все") }
    var showManageCategoriesDialog by remember { mutableStateOf(false) }

    val totalVideosSize by viewModel.totalVideosSize.collectAsState()

    val filteredVideos = remember(videos, searchQuery, selectedCategory) {
        val searchFiltered = if (searchQuery.isBlank()) {
            videos
        } else {
            videos.filter { it.title.contains(searchQuery, ignoreCase = true) }
        }
        if (selectedCategory == "Все") {
            searchFiltered
        } else {
            searchFiltered.filter { it.categories.contains(selectedCategory) }
        }
    }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.2f ГБ", gb)
            else -> String.format("%.1f МБ", mb)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // App header in Sleek style
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Elegant Red WifiOff icon representing the App Logo
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Red.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WifiOff,
                    contentDescription = "OffTube Logo",
                    tint = Color.Red,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "OFFTUBE",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = (-0.5).sp
            )
            Spacer(modifier = Modifier.weight(1f))
            // Profile indicator showing OFF
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1F1F1F))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "OFF",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
        }

        // Horizontal line separator
        Divider(color = Color.White.copy(alpha = 0.05f), thickness = 1.dp)

        // Offline Storage Overview Widget embedded inside custom styling
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF272727)),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Локальное хранилище",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFD1D5DB) // slate-300
                    )
                    Text(
                        text = "${formatBytes(totalVideosSize)} / 128 ГБ",
                        fontSize = 11.sp,
                        color = Color(0xFF9CA3AF) // slate-400
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                // Minimalist Linear progress bar
                val progressFraction = remember(totalVideosSize) {
                    // Safe fraction mapped to 128GB local space
                    (totalVideosSize.toFloat() / (128L * 1024L * 1024L * 1024L)).coerceIn(0.005f, 1f)
                }
                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = Color(0xFFEF4444), // red-500
                    trackColor = Color.Black.copy(alpha = 0.3f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${videos.size} видеофайлов зашифровано внутри OFFTUBE.",
                    fontSize = 11.sp,
                    color = Color(0xFF9CA3AF) // slate-400
                )
            }
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Поиск сохраненных видео...", color = Color.Gray, fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Поиск", tint = Color.Gray) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Очистить", tint = Color.Gray)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = Color(0xFFEF4444),
                unfocusedBorderColor = Color(0xFF2E2E2E),
                focusedContainerColor = Color(0xFF1F1F1F),
                unfocusedContainerColor = Color(0xFF1F1F1F)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("search_field")
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Categories & Folders Horizontal Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = "Папки",
                tint = Color.Red,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            androidx.compose.foundation.lazy.LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    val isSelected = selectedCategory == "Все"
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = "Все" },
                        label = { Text("Все", fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.Red,
                            selectedLabelColor = Color.White,
                            containerColor = Color(0xFF1F1F1F),
                            labelColor = Color.LightGray
                        ),
                        modifier = Modifier.testTag("category_chip_all")
                    )
                }
                
                items(allCategories.toList().sorted()) { cat ->
                    val isSelected = selectedCategory == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, fontSize = 13.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color.Red,
                            selectedLabelColor = Color.White,
                            containerColor = Color(0xFF1F1F1F),
                            labelColor = Color.LightGray
                        ),
                        modifier = Modifier.testTag("category_chip_$cat")
                    )
                }
            }
            
            Spacer(modifier = Modifier.width(8.dp))
            
            // Icon button to open Categories Management Popup Dialog
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1F1F1F))
                    .clickable { showManageCategoriesDialog = true }
                    .testTag("manage_categories_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Управление папками",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Dialog for Categories / Folders Management
        if (showManageCategoriesDialog) {
            var newCategoryName by remember { mutableStateOf("") }
            var categoryToRename by remember { mutableStateOf<String?>(null) }
            var renameNewValue by remember { mutableStateOf("") }
            
            AlertDialog(
                onDismissRequest = { showManageCategoriesDialog = false },
                title = {
                    Text(
                        text = "Управление папками",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                    ) {
                        Text(
                            text = "Создавайте или редактируйте пользовательские папки для фильтрации видеоклипов:",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(allCategories.toList().sorted()) { cat ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = if (selectedCategory == cat) Color.Red else Color.LightGray,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    
                                    if (categoryToRename == cat) {
                                        OutlinedTextField(
                                            value = renameNewValue,
                                            onValueChange = { renameNewValue = it },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White,
                                                focusedBorderColor = Color.Red,
                                                unfocusedBorderColor = Color.Gray,
                                                focusedContainerColor = Color(0xFF1F1F1F),
                                                unfocusedContainerColor = Color(0xFF1F1F1F)
                                            )
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        IconButton(
                                            onClick = {
                                                if (renameNewValue.isNotBlank()) {
                                                    viewModel.renameCategory(cat, renameNewValue)
                                                    if (selectedCategory == cat) {
                                                        selectedCategory = renameNewValue.trim()
                                                    }
                                                }
                                                categoryToRename = null
                                            }
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = "Применить", tint = Color.Green)
                                        }
                                    } else {
                                        Text(
                                            text = cat,
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                categoryToRename = cat
                                                renameNewValue = cat
                                            }
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = "Изменить имя", tint = Color.LightGray, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.deleteCategory(cat)
                                                if (selectedCategory == cat) {
                                                    selectedCategory = "Все"
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Удалить категорию", tint = Color.Red, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        Divider(color = Color.White.copy(alpha = 0.1f))
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Text(
                            text = "Добавить новую папку:",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newCategoryName,
                                onValueChange = { newCategoryName = it },
                                placeholder = { Text("Имя папки/группы...", color = Color.Gray, fontSize = 13.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color.Red,
                                    unfocusedBorderColor = Color.Gray,
                                    focusedContainerColor = Color(0xFF1F1F1F),
                                    unfocusedContainerColor = Color(0xFF1F1F1F)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (newCategoryName.isNotBlank()) {
                                        viewModel.addCategory(newCategoryName)
                                        newCategoryName = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                            ) {
                                Text("Создать", color = Color.White)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showManageCategoriesDialog = false }) {
                        Text("Закрыть", color = Color.White)
                    }
                },
                containerColor = Color(0xFF1F1F1F)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.Red)
            }
        } else if (filteredVideos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = "Empty Folder",
                        tint = Color.Gray,
                        modifier = Modifier.size(80.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (searchQuery.isNotEmpty()) "Ничего не найдено" else "Нет сохраненных видео",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (searchQuery.isNotEmpty()) {
                            "Попробуйте изменить поисковый запрос"
                        } else {
                            "Перейдите во вкладку «Добавить» (иконка '+'), чтобы выбрать видеофайл из памяти телефона."
                        },
                        fontSize = 14.sp,
                        color = Color.Gray,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    if (searchQuery.isEmpty()) {
                        Button(
                            onClick = { viewModel.loadVideos() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F1F1F))
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Обновить")
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Обновить список", color = Color.White)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(filteredVideos, key = { it.file.absolutePath }) { video ->
                    VideoCardItem(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onDelete = { viewModel.deleteVideo(video) },
                        onRename = { newName -> viewModel.renameVideo(video, newName) },
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoCardItem(
    video: VideoItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onRename: (String) -> Unit,
    viewModel: MainViewModel
) {
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf(video.title) }
    var showCategoriesDialog by remember { mutableStateOf(false) }
    val allCategories by viewModel.categories.collectAsState()
    var newCatNameForVideoDialog by remember { mutableStateOf("") }

    // Synchronize text field when video title changes in database
    LaunchedEffect(video.title) {
        newTitle = video.title
    }

    // Derive a unique gradient palette using the video title hash so each placeholder has its own visual personality!
    val gradientColors = remember(video.title) {
        val hash = video.title.hashCode()
        val paletteIndex = kotlin.math.abs(hash) % 5
        when (paletteIndex) {
            0 -> listOf(Color(0xFFCC082F), Color(0xFF1F0E1F))
            1 -> listOf(Color(0xFF880E4F), Color(0xFF1A1F2C))
            2 -> listOf(Color(0xFFD84315), Color(0xFF140D1D))
            3 -> listOf(Color(0xFF00695C), Color(0xFF101B1A))
            else -> listOf(Color(0xFF3F51B5), Color(0xFF1F101F))
        }
    }

    val formattedDate = remember(video.dateAdded) {
        val sdf = SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.getDefault())
        sdf.format(Date(video.dateAdded))
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Переименовать видео", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Введите новое название видео:", color = Color.LightGray, fontSize = 14.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.Red,
                            unfocusedBorderColor = Color.Gray,
                            focusedContainerColor = Color(0xFF1F1F1F),
                            unfocusedContainerColor = Color(0xFF1F1F1F)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newTitle.isNotBlank()) {
                            onRename(newTitle)
                        }
                        showRenameDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Сохранить", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text("Отмена", color = Color.White)
                }
            },
            containerColor = Color(0xFF1F1F1F)
        )
    }

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Удалить видео?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Вы уверены, что хотите удалить видео \"${video.title}\" из встроенной памяти? Это действие нельзя отменить.",
                    color = Color.LightGray,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text("Удалить", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Отмена", color = Color.White)
                }
            },
            containerColor = Color(0xFF1F1F1F)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { showMenu = true }
            )
            .padding(vertical = 10.dp)
    ) {
        // Thumbnail Card (16:9 Aspect Ratio)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color(0xFF121212))
        ) {
            // Visual dynamic gradient thumbnail background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(colors = gradientColors))
            )

            // Centered Play Overlay Accent
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Смотреть",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(64.dp)
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .padding(12.dp)
            )

            // Playback progress bar at the bottom of the thumbnail if the user previously watched it
            if (video.lastPositionMs > 0 && video.durationMs > 0) {
                val progress = (video.lastPositionMs.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .background(Color.Red)
                        .align(Alignment.BottomStart)
                )
            }

            // Duration badge in corner
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.80f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = video.formattedDuration,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Layout underneath thumbnail (Title, metadata info)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            // Red play emblem mimicking channel avatar
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(Brush.linearGradient(colors = gradientColors)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${video.formattedSize} • $formattedDate",
                    fontSize = 12.sp,
                    color = Color.LightGray
                )

                // Render video category tags/badges
                if (video.categories.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(end = 8.dp)
                    ) {
                        items(video.categories.toList().sorted()) { cat ->
                            Box(
                                modifier = Modifier
                                    .background(Color.Red.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = Color.Red,
                                        modifier = Modifier.size(10.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = cat,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Visual progress bar under the details column representing stored position
                if (video.lastPositionMs > 0 && video.durationMs > 0) {
                    val progressFraction = (video.lastPositionMs.toFloat() / video.durationMs.toFloat()).coerceIn(0.01f, 1f)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { progressFraction },
                            color = Color.Red,
                            trackColor = Color.White.copy(alpha = 0.15f),
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                        )
                        Text(
                            text = "${formatTime(video.lastPositionMs)} / ${formatTime(video.durationMs)}",
                            fontSize = 10.sp,
                            color = Color.Red,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = { showDeleteConfirmDialog = true },
                    modifier = Modifier.testTag("delete_video_button_${kotlin.math.abs(video.title.hashCode())}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Удалить видео",
                        tint = Color.Red.copy(alpha = 0.85f)
                    )
                }

                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Меню", tint = Color.LightGray)
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.background(Color(0xFF2E2E2E))
                    ) {
                        DropdownMenuItem(
                            text = { Text("Папки / категории", color = Color.White) },
                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = "Категории", tint = Color.LightGray) },
                            onClick = {
                                showMenu = false
                                showCategoriesDialog = true
                            }
                        )
                        Divider(color = Color.White.copy(alpha = 0.1f))
                        DropdownMenuItem(
                            text = { Text("Переименовать", color = Color.White) },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = "Переименовать", tint = Color.LightGray) },
                            onClick = {
                                showMenu = false
                                showRenameDialog = true
                            }
                        )
                        Divider(color = Color.White.copy(alpha = 0.1f))
                        DropdownMenuItem(
                            text = { Text("Удалить видео", color = Color.White) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = Color.Red) },
                            onClick = {
                                showMenu = false
                                showDeleteConfirmDialog = true
                            }
                        )
                    }
                }
            }
        }

        // Dialog for adding / removing this video inside folders
        if (showCategoriesDialog) {
            AlertDialog(
                onDismissRequest = { showCategoriesDialog = false },
                title = {
                    Text(
                        text = "Папки и группы",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 350.dp)
                    ) {
                        Text(
                            text = "Органайзер видео \"${video.title}\":",
                            color = Color.LightGray,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        val currentVideoCats = video.categories
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(allCategories.toList().sorted()) { cat ->
                                val isChecked = currentVideoCats.contains(cat)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val nextCats = if (isChecked) currentVideoCats - cat else currentVideoCats + cat
                                            viewModel.setVideoCategories(video.file.name, nextCats)
                                        }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            val nextCats = if (checked == true) currentVideoCats + cat else currentVideoCats - cat
                                            viewModel.setVideoCategories(video.file.name, nextCats)
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = Color.Red,
                                            uncheckedColor = Color.Gray
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = cat,
                                        color = Color.White,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        Divider(color = Color.White.copy(alpha = 0.1f))
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Text(
                            text = "Создать новую категорию:",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newCatNameForVideoDialog,
                                onValueChange = { newCatNameForVideoDialog = it },
                                placeholder = { Text("Имя папки...", color = Color.Gray, fontSize = 13.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color.Red,
                                    unfocusedBorderColor = Color.Gray,
                                    focusedContainerColor = Color(0xFF1F1F1F),
                                    unfocusedContainerColor = Color(0xFF1F1F1F)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (newCatNameForVideoDialog.isNotBlank()) {
                                        viewModel.addCategory(newCatNameForVideoDialog)
                                        val nextCats = currentVideoCats + newCatNameForVideoDialog.trim()
                                        viewModel.setVideoCategories(video.file.name, nextCats)
                                        newCatNameForVideoDialog = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { showCategoriesDialog = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) {
                        Text("Готово", color = Color.White)
                    }
                },
                containerColor = Color(0xFF1F1F1F)
            )
        }
    }
}

@Composable
fun AddVideoScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            viewModel.copyVideoToInternal(it)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1F1F)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Red.copy(alpha = 0.1f),
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.FileUpload,
                            contentDescription = "Upload icon",
                            tint = Color.Red,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Добавить видео в OFFTUBE",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Выберите видеофайл (.mp4, .mkv, .avi и др.) с вашего устройства. " +
                            "После копирования файл будет сохранен в приватную изолированную директорию приложения OFFTUBE. " +
                            "Исходный файл пользователя останется нетронутым.",
                    fontSize = 14.sp,
                    color = Color.LightGray,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = { launcher.launch("video/*") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("select_video_button")
                ) {
                    Icon(Icons.Default.VideoCall, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ВЫБРАТЬ ВИДЕОФАЙЛ", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = "Безопасность", tint = Color.Green, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "100% Локально & Конфиденциально",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(viewModel: MainViewModel) {
    val totalVideosSize by viewModel.totalVideosSize.collectAsState()
    val freeStorageSpace by viewModel.freeStorageSpace.collectAsState()
    val context = LocalContext.current

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    fun formatBytes(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format("%.2f ГБ", gb)
            else -> String.format("%.1f МБ", mb)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            // Screen Title
            Text(
                text = "Настройки приложения",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        // Storage Info Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1F1F)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Storage, contentDescription = null, tint = Color.Red)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Управление хранилищем", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Количество видео", color = Color.LightGray, fontSize = 14.sp)
                        val videoCount = viewModel.videos.collectAsState().value.size
                        Text("$videoCount видео", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Память приложения (Видео)", color = Color.LightGray, fontSize = 14.sp)
                        Text(formatBytes(totalVideosSize), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Свободно во внутренней памяти", color = Color.LightGray, fontSize = 14.sp)
                        Text(formatBytes(freeStorageSpace), color = Color.Green, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }

        // Cache and App Actions Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1F1F)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Управление системой", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)

                    // Clear Cache Action
                    Button(
                        onClick = {
                            viewModel.clearCache()
                            Toast.makeText(context, "Временный кэш успешно очищен", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E2E)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Очистить кэш приложения", color = Color.White)
                    }

                    // Simulated Restart Activity Action
                    Button(
                        onClick = {
                            val activity = context as? Activity
                            activity?.recreate()
                            Toast.makeText(context, "Приложение перезапущено", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E2E2E)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Перезапустить приложение", color = Color.White)
                    }
                }
            }
        }

        // Danger Zone
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2E1A1A)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Warning, contentDescription = null, tint = Color.Red)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Опасная зона", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Red)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Внимание: удаление удалит абсолютно все видеофайлы, скопированные внутрь приложения OFFTUBE, а так же сбросит их прогресс воспроизведения. " +
                                "Это действие необратимо.",
                        fontSize = 12.sp,
                        color = Color.LightGray
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { showDeleteConfirmDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_all_button")
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("УДАЛИТЬ ВСЕ ВИДЕОФАЙЛЫ", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // About Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1F1F1F)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "OFFTUBE v1.0",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "100% Безопасный Офлайн-Плеер",
                        fontSize = 12.sp,
                        color = Color.Red,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Разработано для полной автономности. Все файлы дублируются в локальной " +
                                "песочнице приложения и удаляются с телефона автоматически при деинсталляции.",
                        fontSize = 12.sp,
                        color = Color.LightGray,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Divider(color = Color.Gray.copy(alpha = 0.3f))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No trackers • No accounts • No databases",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }

    // Confirmation modal dialog
    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = Color(0xFF1F1F1F),
            titleContentColor = Color.White,
            textContentColor = Color.LightGray,
            title = { Text("Удалить все видео?") },
            text = { Text("Вы действительно хотите стереть все скопированные видеофайлы из изолированной директории OFFTUBE? Восстановление будет невозможно.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAllVideos()
                        showDeleteConfirmDialog = false
                        Toast.makeText(context, "Память приложения успешно очищена", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Удалить", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                ) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
fun WatchScreen(
    video: VideoItem,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val isInPiP = MainActivity.isInPiPMode

    var isLandscape by remember { mutableStateOf(false) }
    var isLandscapeLocked by remember { mutableStateOf(false) }

    // Configures the ExoPlayer
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            val mediaItem = MediaItem.fromUri(Uri.fromFile(video.file))
            setMediaItem(mediaItem)
            prepare()
            val savedPos = video.lastPositionMs
            if (savedPos > 0) {
                seekTo(savedPos)
            }
            playWhenReady = true
        }
    }

    // Control States
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosition by remember { mutableStateOf(video.lastPositionMs) }
    var duration by remember { mutableStateOf(video.durationMs) }
    var showPlayerControls by remember { mutableStateOf(true) }

    var isSeeking by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableStateOf(video.lastPositionMs.toFloat()) }

    var playbackSpeed by remember { mutableStateOf(1.0f) }
    var showSpeedMenu by remember { mutableStateOf(false) }

    // Intercept back actions
    BackHandler {
        onDismiss()
    }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    LaunchedEffect(isPlaying) {
        MainActivity.isVideoPlaying = isPlaying
    }

    // Handle full orientation toggles
    LaunchedEffect(isLandscape, isLandscapeLocked, isInPiP) {
        if (!isInPiP) {
            activity?.requestedOrientation = when {
                isLandscapeLocked -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                isLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
    }

    // Release & Persistence management
    DisposableEffect(video.file.path) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    val d = exoPlayer.duration
                    if (d > 0) {
                        duration = d
                    }
                } else if (state == Player.STATE_ENDED) {
                    currentPosition = duration
                    scrubPosition = duration.toFloat()
                }
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            val finalPos = exoPlayer.currentPosition
            viewModel.savePlaybackPosition(video.file.name, finalPos)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
            MainActivity.isVideoPlaying = false
        }
    }

    // Real-time Compose scrubbing refresh loop
    LaunchedEffect(isPlaying, isSeeking) {
        while (isPlaying) {
            if (!isSeeking) {
                currentPosition = exoPlayer.currentPosition
                scrubPosition = currentPosition.toFloat()
            }
            delay(250)
        }
    }

    // Sync scrub position when paused or position changes externally
    LaunchedEffect(currentPosition) {
        if (!isSeeking) {
            scrubPosition = currentPosition.toFloat()
        }
    }

    // Auto-hide controls timer
    LaunchedEffect(showPlayerControls) {
        if (showPlayerControls) {
            delay(4000)
            showPlayerControls = false
        }
    }

    // Player Scaffold Layout
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .let {
                if (isInPiP) it else it.clickable { showPlayerControls = !showPlayerControls }
            }
    ) {
        // Player View
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false // Custom elegant Compose navigation override
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Custom Overlay Controller UI
        if (!isInPiP) {
            AnimatedVisibility(
            visible = showPlayerControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
            ) {
                // Top controls (Back & Title)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Назад", tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = video.title,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    IconButton(
                        onClick = {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                try {
                                    val builder = android.app.PictureInPictureParams.Builder()
                                    builder.setAspectRatio(android.util.Rational(16, 9))
                                    activity?.enterPictureInPictureMode(builder.build())
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Ошибка входа в режим картинка в картинке", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Режим картинка в картинке не поддерживается на вашем устройстве", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    ) {
                        Icon(Icons.Default.PictureInPicture, contentDescription = "Картинка в картинке", tint = Color.White)
                    }
                }

                // Centered Playback Actions (-10s, Play/Pause, +10s)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    // Replay 10s
                    IconButton(
                        onClick = {
                            val newPos = (exoPlayer.currentPosition - 10000).coerceAtLeast(0L)
                            exoPlayer.seekTo(newPos)
                            currentPosition = newPos
                            scrubPosition = newPos.toFloat()
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    ) {
                        Icon(imageVector = Icons.Default.Replay10, contentDescription = "Назад на 10 секунд", tint = Color.White, modifier = Modifier.size(28.dp))
                    }

                    // Play/Pause Action
                    IconButton(
                        onClick = {
                            if (isPlaying) {
                                exoPlayer.pause()
                            } else {
                                exoPlayer.play()
                            }
                            isPlaying = !isPlaying
                        },
                        modifier = Modifier
                            .size(72.dp)
                            .background(Color.Red, RoundedCornerShape(50))
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Пауза" else "Старт",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    // Forward 10s
                    IconButton(
                        onClick = {
                            val newPos = (exoPlayer.currentPosition + 10000).coerceAtMost(duration)
                            exoPlayer.seekTo(newPos)
                            currentPosition = newPos
                            scrubPosition = newPos.toFloat()
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                    ) {
                        Icon(imageVector = Icons.Default.Forward10, contentDescription = "Вперед на 10 секунд", tint = Color.White, modifier = Modifier.size(28.dp))
                    }
                }

                // Bottom Timeline and full scale tools
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                ) {
                    // Duration text counters
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatTime(currentPosition)} / ${formatTime(duration)}",
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box {
                                TextButton(
                                    onClick = { showSpeedMenu = true },
                                    modifier = Modifier
                                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                                        .height(38.dp),
                                    colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Speed,
                                        contentDescription = "Скорость воспроизведения",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "${playbackSpeed}x",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                DropdownMenu(
                                    expanded = showSpeedMenu,
                                    onDismissRequest = { showSpeedMenu = false },
                                    modifier = Modifier.background(Color(0xFF2E2E2E))
                                ) {
                                    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                                    speeds.forEach { speed ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (speed == 1.0f) "1.0x (Normal)" else "${speed}x",
                                                    color = if (playbackSpeed == speed) Color.Red else Color.White,
                                                    fontWeight = if (playbackSpeed == speed) FontWeight.Bold else FontWeight.Normal,
                                                    fontSize = 14.sp
                                                )
                                            },
                                            onClick = {
                                                playbackSpeed = speed
                                                showSpeedMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = {
                                    isLandscapeLocked = !isLandscapeLocked
                                    if (isLandscapeLocked) {
                                        isLandscape = true
                                        Toast.makeText(context, "Ориентация заблокирована в ландшафтном режиме", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Автоповорот включен (по датчикам)", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(
                                        if (isLandscapeLocked) Color.Red.copy(alpha = 0.8f) else Color.Black.copy(alpha = 0.5f),
                                        RoundedCornerShape(50)
                                    )
                            ) {
                                Icon(
                                    imageVector = if (isLandscapeLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                    contentDescription = "Блокировка ландшафта",
                                    tint = if (isLandscapeLocked) Color.White else Color.LightGray,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = { 
                                    isLandscape = !isLandscape 
                                    if (!isLandscape) {
                                        isLandscapeLocked = false
                                    }
                                },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(50))
                            ) {
                                Icon(
                                    imageVector = if (isLandscape) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = "Ориентация",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Red Crimson Seek bar
                    val maxRangeValue = if (duration > 0) duration.toFloat() else 100f
                    Slider(
                        value = scrubPosition.coerceIn(0f, maxRangeValue),
                        onValueChange = { newValue ->
                            isSeeking = true
                            scrubPosition = newValue
                            currentPosition = newValue.toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(scrubPosition.toLong())
                            isSeeking = false
                            currentPosition = exoPlayer.currentPosition
                            scrubPosition = currentPosition.toFloat()
                        },
                        valueRange = 0f..maxRangeValue,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.Red,
                            activeTrackColor = Color.Red,
                            inactiveTrackColor = Color.Gray.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("video_progress_slider")
                    )
                }
            }
        }
    }
    }
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hours = minutes / 60
    return if (hours > 0) {
        val remMinutes = minutes % 60
        String.format("%d:%02d:%02d", hours, remMinutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
