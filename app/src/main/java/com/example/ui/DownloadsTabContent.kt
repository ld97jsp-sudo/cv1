package com.example.ui

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.MovieStreamItem
import com.example.data.SeriesItem
import kotlinx.coroutines.launch

@Composable
fun DownloadsTabContent(viewModel: MainViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val appLanguage by viewModel.appLanguage.collectAsState()
    
    // Download tasks state
    val tasks by LocalDownloadManager.tasks.collectAsState()
    
    // Potential download suggestions state
    val movies by viewModel.movieStreams.collectAsState()
    val seriesList by viewModel.seriesItems.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.ensureMoviesAndSeriesLoaded()
    }
    
    var selectedMovieForDl by remember { mutableStateOf<MovieStreamItem?>(null) }
    var selectedSeriesForDl by remember { mutableStateOf<SeriesItem?>(null) }
    
    val rtl = appLanguage == "ar"
    
    val titleText = if (rtl) "المحتوى المحمل محلياً" else "Local Offline Downloads"
    val subtitleText = if (rtl) "شاهد أفلامك ومسلسلاتك المفضلة بدون انترنت 100%" else "Watch your movies & series completely offline"
    val emptyText = if (rtl) "لم يتم تنزيل أي محتوى بعد. اضغط على أيقونة التحميل بجانب الأفلام للبدء!" else "No downloaded files yet. Tap load icons on media items!"
    val suggestionsHeader = if (rtl) "فيديوهات مقترحة للتنزيل السريع" else "Suggested Offline Movies & Series"

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Card banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1E26))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.OfflineBolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        
                        Column {
                            Text(
                                text = titleText,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = subtitleText,
                                color = Color.Gray,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
            
            // List of download tasks
            if (tasks.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.FileDownloadOff,
                                contentDescription = null,
                                tint = Color.Gray,
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = emptyText,
                                color = Color.Gray,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 24.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(tasks, key = { it.id }) { task ->
                    DownloadTaskRow(
                        task = task,
                        appLanguage = appLanguage,
                        onPlay = {
                            viewModel.playOfflineFile(task.localPath, task.title)
                        },
                        onCancel = {
                            LocalDownloadManager.cancelDownload(task.id)
                        },
                        onDelete = {
                            LocalDownloadManager.deleteDownload(context, task.id)
                        }
                    )
                }
            }
            
            // Separator & Suggested movies/series
            if (movies.isNotEmpty() || seriesList.isNotEmpty()) {
                item {
                    Text(
                        text = suggestionsHeader,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                    )
                }
                
                // Suggested Horizontal Row (Mix of Movies and Series)
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        // Max 6 movies
                        items(movies.take(6)) { movie ->
                            SuggestedCard(
                                title = movie.name,
                                imageUrl = movie.streamIcon,
                                typeLabel = if (rtl) "فيلم" else "Movie",
                                onDownloadClick = { selectedMovieForDl = movie }
                            )
                        }
                        // Max 6 series
                        items(seriesList.take(6)) { series ->
                            SuggestedCard(
                                title = series.name,
                                imageUrl = series.cover,
                                typeLabel = if (rtl) "مسلسل" else "Series",
                                onDownloadClick = { selectedSeriesForDl = series }
                            )
                        }
                    }
                }
            }
            
            item {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
        
        // Quality Selector Dialog for Movie
        selectedMovieForDl?.let { movie ->
            val cleanHost = viewModel.activeHostState.trimEnd('/')
            val ext = movie.containerExtension ?: "mp4"
            val streamUrl = "$cleanHost/movie/${viewModel.activeUsernameState}/${viewModel.activePasswordState}/${movie.streamId}.$ext"
            
            DownloadQualityDialog(
                title = movie.name,
                imageUrl = movie.streamIcon,
                streamUrl = streamUrl,
                appLanguage = appLanguage,
                onDismiss = { selectedMovieForDl = null },
                onSelectQuality = { quality ->
                    LocalDownloadManager.startDownload(
                        context = context,
                        id = "movie_${movie.streamId}",
                        title = movie.name,
                        type = "movie",
                        imageUrl = movie.streamIcon,
                        streamUrl = streamUrl,
                        quality = quality
                    )
                    selectedMovieForDl = null
                    Toast.makeText(context, if (rtl) "بدأ تحميل: ${movie.name}" else "Starting download: ${movie.name}", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Quality Selector Dialog for Series
        selectedSeriesForDl?.let { series ->
            // For a suggested series, we can download the first episode as representative or prompt
            val cleanHost = viewModel.activeHostState.trimEnd('/')
            val streamUrl = "$cleanHost/series/${viewModel.activeUsernameState}/${viewModel.activePasswordState}/1.mp4" // Placeholder ID or custom episode mapping
            
            DownloadQualityDialog(
                title = series.name,
                imageUrl = series.cover,
                streamUrl = streamUrl,
                appLanguage = appLanguage,
                onDismiss = { selectedSeriesForDl = null },
                onSelectQuality = { quality ->
                    LocalDownloadManager.startDownload(
                        context = context,
                        id = "series_${series.seriesId}",
                        title = series.name,
                        type = "series",
                        imageUrl = series.cover,
                        streamUrl = streamUrl,
                        quality = quality
                    )
                    selectedSeriesForDl = null
                    Toast.makeText(context, if (rtl) "بدأ تحميل: ${series.name}" else "Starting download: ${series.name}", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
fun DownloadTaskRow(
    task: LocalDownloadTask,
    appLanguage: String,
    onPlay: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    val rtl = appLanguage == "ar"
    
    val isDone = task.status == "COMPLETED"
    val isDownloading = task.status == "DOWNLOADING"
    val isFailed = task.status == "FAILED"
    
    val statusLabel = when (task.status) {
        "PENDING" -> if (rtl) "قيد الانتظار..." else "Queued..."
        "DOWNLOADING" -> if (rtl) "جاري التنزيل..." else "Downloading..."
        "COMPLETED" -> if (rtl) "مكتمل وحفظ محلياً" else "Offline Completed"
        "FAILED" -> if (rtl) "فشل التنزيل" else "Failed"
        else -> task.status
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131519)),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Item thumbnail
                Box(
                    modifier = Modifier
                        .size(60.dp, 80.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1B1E26))
                ) {
                    if (!task.imageUrl.isNullOrEmpty()) {
                        AsyncImage(
                            model = task.imageUrl,
                            contentDescription = task.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (task.type == "movie") Icons.Default.Movie else Icons.Default.Tv,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier
                                .size(24.dp)
                                .align(Alignment.Center)
                        )
                    }
                }
                
                // Content Titles / Progress text
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = task.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        
                        // Quality badge
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = task.selectedQuality,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Status subtitle
                    Text(
                        text = statusLabel,
                        color = if (isDone) Color.Green else if (isFailed) Color.Red else MaterialTheme.colorScheme.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    
                    if (isDownloading) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format("%.1f MB / %.1f MB", task.downloadedSizeMb, task.totalSizeMb),
                                color = Color.Gray,
                                fontSize = 10.sp
                            )
                            
                            Text(
                                text = String.format("%.2f MB/s", task.speedMbps),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
            
            // Progress bar
            if (isDownloading || task.status == "PENDING") {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { task.progress / 100f },
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.1f),
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = String.format("%.0f%%", task.progress),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            // Path display for 100% active actual display path!
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = (if (rtl) "مسار الملف: " else "Path: ") + task.localPath,
                color = Color.DarkGray,
                fontSize = 8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            if (task.errorMessage != null && isFailed) {
                Text(
                    text = (if (rtl) "خطأ: " else "Error: ") + task.errorMessage,
                    color = Color.Red,
                    fontSize = 9.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Action button buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isDownloading) {
                    TextButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Red)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (rtl) "إلغاء المؤقت" else "Cancel", fontSize = 11.sp)
                    }
                }
                
                if (isDone) {
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (rtl) "بث محلي" else "Play Offline", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                
                Spacer(modifier = Modifier.width(8.dp))
                
                // Delete button always there (except when downloading)
                if (!isDownloading) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = "Delete",
                            tint = Color.Gray,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SuggestedCard(
    title: String,
    imageUrl: String?,
    typeLabel: String,
    onDownloadClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1E26)),
        modifier = Modifier
            .width(110.dp)
            .border(1.dp, Color.White.copy(alpha = 0.03f), RoundedCornerShape(10.dp))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(Color(0xFF222631))
            ) {
                if (!imageUrl.isNullOrEmpty()) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MovieFilter, contentDescription = null, tint = Color.DarkGray, modifier = Modifier.size(24.dp))
                    }
                }
                
                // Top Left Type Label
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = typeLabel,
                        color = Color.White,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = title,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onDownloadClick() }
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FileDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = "تنزيل",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp
                    )
                }
            }
        }
    }
}

@Composable
fun DownloadQualityDialog(
    title: String,
    imageUrl: String?,
    streamUrl: String,
    appLanguage: String,
    onDismiss: () -> Unit,
    onSelectQuality: (String) -> Unit
) {
    val rtl = appLanguage == "ar"
    var isProbing by remember { mutableStateOf(true) }
    var probedSizeStr by remember { mutableStateOf("") }
    var detectedQuality by remember { mutableStateOf("Original") }
    
    LaunchedEffect(streamUrl) {
        val result = LocalDownloadManager.probeStreamInfo(streamUrl)
        val fileLengthBytes = result.first
        detectedQuality = result.second
        probedSizeStr = if (fileLengthBytes > 0) {
            val sizeMb = fileLengthBytes / (1024.0 * 1024.0)
            if (sizeMb > 1024) {
                String.format("%.2f GB", sizeMb / 1024.0)
            } else {
                String.format("%.1f MB", sizeMb)
            }
        } else {
            if (rtl) "حجم مرن (سيرفر)" else "Dynamic Size"
        }
        isProbing = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (rtl) "اختر جودة التنزيل وموثوقيته" else "Select Video Destination Quality",
                fontSize = 15.sp,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Thumbnail
                Box(
                    modifier = Modifier
                        .size(100.dp, 130.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF229ED9).copy(alpha = 0.05f))
                ) {
                    if (!imageUrl.isNullOrEmpty()) {
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MovieFilter,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier
                                .size(36.dp)
                                .align(Alignment.Center)
                        )
                    }
                }
                
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                Divider(color = Color.White.copy(alpha = 0.05f))
                
                if (isProbing) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = if (rtl) "جاري فحص جودة وحجم البث الفعلي..." else "Probing size & header formats...",
                            color = Color.Gray,
                            fontSize = 11.sp
                        )
                    }
                } else {
                    Text(
                        text = (if (rtl) "الحجم الفعلي المقدر: " else "Actual Probed Size: ") + probedSizeStr,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                
                Spacer(modifier = Modifier.height(4.dp))
                
                // Qualities List
                val options = listOf(
                    "Original SOURCE",
                    "1080p FHD",
                    "720p HD",
                    "480p SD"
                )
                
                options.forEach { opt ->
                    val isRecommend = opt.lowercase().contains(detectedQuality.substringBefore(" ").lowercase()) || (opt.contains("Original") && detectedQuality.contains("Original"))
                    Button(
                        onClick = { onSelectQuality(opt) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecommend) MaterialTheme.colorScheme.primary else Color(0xFF1B1E26),
                            contentColor = if (isRecommend) Color.Black else Color.White
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = opt, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            if (isRecommend) {
                                Text(
                                    text = if (rtl) "الأنسب للفيديو" else "detected",
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black.copy(alpha = 0.8f)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = if (rtl) "إلغاء" else "Cancel")
            }
        },
        containerColor = Color(0xFF131519),
        shape = RoundedCornerShape(16.dp)
    )
}
