package app.kadr.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kadr.KadrViewModel
import app.kadr.R
import app.kadr.cloud.CloudViewModel
import app.kadr.data.GalleryRepository
import app.kadr.model.AppLang
import app.kadr.model.ExifDetails
import app.kadr.model.GalleryItem
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private enum class GalleryFilter(@StringRes val labelRes: Int) {
    ALL(R.string.gallery_tab_all),
    PHOTOS(R.string.gallery_tab_photos),
    VIDEOS(R.string.gallery_tab_videos)
}

@Composable
fun GalleryScreen(
    vm: KadrViewModel,
    onBack: () -> Unit,
    onOpenItem: (GalleryItem) -> Unit,
    onOpenCloud: (() -> Unit)? = null
) {
    val items by vm.galleryItems.collectAsStateWithLifecycle()
    val loading by vm.galleryLoading.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(GalleryFilter.ALL) }

    LaunchedEffect(Unit) { vm.refreshGallery() }

    val filtered = remember(items, filter) {
        when (filter) {
            GalleryFilter.ALL -> items
            GalleryFilter.PHOTOS -> items.filter { !it.isVideo }
            GalleryFilter.VIDEOS -> items.filter { it.isVideo }
        }
    }

    val c = KadrThemeTokens.colors
    Scaffold(
        containerColor = c.bg,
        topBar = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.size(48.dp).testTag("gallery_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.gallery_back),
                                tint = c.textPrimary
                            )
                        }
                        ToneTitle(stringResource(R.string.gallery_title), c.quality)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(c.surfaceHigh)
                                .border(1.dp, c.hairline, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "${filtered.size}",
                                color = c.quality,
                                style = KadrMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                        if (onOpenCloud != null) {
                            IconButton(
                                onClick = onOpenCloud,
                                modifier = Modifier.size(48.dp).testTag("gallery_cloud_button")
                            ) {
                                Icon(
                                    Icons.Rounded.CloudQueue,
                                    contentDescription = stringResource(R.string.tool_cloud),
                                    tint = c.quality
                                )
                            }
                        }
                    }
                }

                OptionChips(
                    items = GalleryFilter.entries,
                    selected = filter,
                    label = { stringResource(it.labelRes) },
                    onSelect = { filter = it },
                    tone = c.quality,
                    modifier = Modifier.testTag("gallery_filter_tabs")
                )
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && items.isEmpty() -> {
                    CircularProgressIndicator(color = c.quality, modifier = Modifier.align(Alignment.Center))
                }
                filtered.isEmpty() -> {
                    KadrFeatureCard(
                        accent = c.quality,
                        highlighted = true,
                        modifier = Modifier.align(Alignment.Center).padding(28.dp)
                    ) {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(c.quality.copy(alpha = 0.15f))
                                    .border(1.dp, c.quality.copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = c.quality,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                stringResource(R.string.gallery_empty_title),
                                color = c.textPrimary,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                stringResource(R.string.gallery_empty_body),
                                color = c.textDim,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 112.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize().navigationBarsPadding()
                    ) {
                        items(filtered, key = { "${it.isVideo}_${it.id}" }) { item ->
                            GalleryTile(
                                item = item,
                                onClick = { onOpenItem(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryTile(item: GalleryItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val c = KadrThemeTokens.colors
    var videoThumb by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    if (item.isVideo) {
        LaunchedEffect(item.uri) {
            videoThumb = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.loadThumbnail(item.uri, Size(360, 360), null) }.getOrNull()
            }
        }
    }

    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .border(1.dp, c.hairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("gallery_item_${item.id}")
    ) {
        if (item.isVideo) {
            videoThumb?.let { bmp ->
                Image(
                    bmp.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } ?: Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Videocam, contentDescription = item.displayName, tint = c.textDim)
            }
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = KadrRec, modifier = Modifier.size(12.dp))
                val secs = (item.durationMs / 1000L).coerceAtLeast(0L)
                Text(
                    String.format(Locale.US, "%02d:%02d", secs / 60, secs % 60),
                    color = Color.White,
                    style = KadrMonoStyle.copy(fontSize = 10.sp)
                )
            }
        } else {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.uri)
                    .size(384)
                    .crossfade(true)
                    .build(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaViewerScreen(
    vm: KadrViewModel,
    uriString: String,
    onBack: () -> Unit,
    onEditInStudio: (Uri) -> Unit,
    onGhostSelected: () -> Unit,
    cloudVm: CloudViewModel? = null
) {
    val context = LocalContext.current
    val c = KadrThemeTokens.colors
    val items by vm.galleryItems.collectAsStateWithLifecycle()
    val aiState by vm.aiState.collectAsStateWithLifecycle()
    val options by vm.options.collectAsStateWithLifecycle()
    val sysLang = LocalConfiguration.current.locales[0]?.language

    val uri = remember(uriString) { Uri.parse(uriString) }
    val item = remember(items, uriString) {
        items.firstOrNull { it.uri.toString() == uriString }
            ?: GalleryItem(
                id = 0L,
                uri = uri,
                isVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true,
                displayName = uri.lastPathSegment ?: "Kadr",
                dateAddedSec = System.currentTimeMillis() / 1000L,
                sizeBytes = 0L,
                width = 0,
                height = 0
            )
    }

    val isEnglish = when (options.lang) {
        AppLang.EN -> true
        AppLang.AR -> false
        AppLang.AUTO -> sysLang != "ar"
    }

    var showExif by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAiSheet by remember { mutableStateOf(false) }
    var exif by remember { mutableStateOf<ExifDetails?>(null) }
    var critiqueSaved by remember(aiState) { mutableStateOf(false) }

    var zoom by remember(uriString) { mutableFloatStateOf(1f) }
    var pan by remember(uriString) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(cloudVm) {
        cloudVm?.events?.collect { msgRes ->
            Toast.makeText(context, msgRes, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(item) {
        exif = GalleryRepository.readExif(context, item)
    }

    Scaffold(
        containerColor = Color(0xFF04070D),
        topBar = {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF04070D).copy(alpha = 0.78f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("viewer_back_button")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.gallery_back),
                            tint = Color.White
                        )
                    }
                    Text(
                        item.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showExif = true },
                    modifier = Modifier.size(48.dp).testTag("viewer_exif_button")
                ) {
                    Icon(
                        Icons.Rounded.Info,
                        contentDescription = stringResource(R.string.gallery_exif),
                        tint = KadrCapture
                    )
                }
            }
        },
        bottomBar = {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(12.dp),
                alwaysDark = true
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!item.isVideo) {
                        ViewerAction(
                            icon = Icons.Rounded.AutoAwesome,
                            label = stringResource(R.string.gallery_ai_critique),
                            tone = KadrQuality,
                            modifier = Modifier.testTag("viewer_ai_button"),
                            onClick = {
                                showAiSheet = true
                                vm.analyzeWithAi(item.uri, isEnglish)
                            }
                        )
                        ViewerAction(
                            icon = Icons.Rounded.AutoFixHigh,
                            label = stringResource(R.string.gallery_send_studio),
                            tone = KadrQuality,
                            modifier = Modifier.testTag("viewer_studio_button"),
                            onClick = { onEditInStudio(item.uri) }
                        )
                        ViewerAction(
                            icon = Icons.Rounded.Layers,
                            label = stringResource(R.string.gallery_set_ghost),
                            tone = KadrGuide,
                            modifier = Modifier.testTag("viewer_ghost_button"),
                            onClick = {
                                vm.setGhost(item.uri)
                                Toast.makeText(context, R.string.gallery_ghost_done, Toast.LENGTH_SHORT).show()
                                onGhostSelected()
                            }
                        )
                    }
                    ViewerAction(
                        icon = Icons.Rounded.Share,
                        label = stringResource(R.string.gallery_share),
                        tone = KadrCapture,
                        modifier = Modifier.testTag("viewer_share_button"),
                        onClick = {
                            val mime = if (item.isVideo) "video/*" else "image/*"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = mime
                                putExtra(Intent.EXTRA_STREAM, item.uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, item.displayName))
                        }
                    )
                    ViewerAction(
                        icon = Icons.Rounded.Delete,
                        label = stringResource(R.string.gallery_delete),
                        tone = KadrRec,
                        modifier = Modifier.testTag("viewer_delete_button"),
                        onClick = { showDeleteConfirm = true }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            if (item.isVideo) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            val controller = MediaController(ctx)
                            controller.setAnchorView(this)
                            setMediaController(controller)
                            setVideoURI(item.uri)
                            setOnPreparedListener { mp ->
                                mp.isLooping = false
                                start()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (zoom > 1.1f) { zoom = 1f; pan = Offset.Zero }
                                    else zoom = 2.4f
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, panDelta, zoomDelta, _ ->
                                val nextZoom = (zoom * zoomDelta).coerceIn(1f, 5f)
                                zoom = nextZoom
                                pan = if (nextZoom <= 1.05f) Offset.Zero else pan + panDelta
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(item.uri).build(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = pan.x
                                translationY = pan.y
                            }
                    )
                }
            }
        }
    }

    if (showExif) {
        ModalBottomSheet(
            onDismissRequest = { showExif = false },
            containerColor = c.surface,
            contentColor = c.textPrimary,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ToneTitle(stringResource(R.string.gallery_exif), c.capture)
                val d = exif ?: ExifDetails()
                ExifRow(R.string.exif_camera, d.cameraModel)
                ExifRow(R.string.exif_dims, d.dimensions)
                ExifRow(R.string.exif_iso, d.iso)
                ExifRow(R.string.exif_shutter, d.shutter)
                ExifRow(R.string.exif_aperture, d.aperture)
                ExifRow(R.string.exif_focal, d.focalLength)
                ExifRow(R.string.exif_date, d.dateTaken)
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.surface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(stringResource(R.string.gallery_delete_confirm), color = c.textPrimary) },
            text = { Text(stringResource(R.string.gallery_delete_msg), color = c.textDim) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        vm.deleteGalleryItem(item.uri) { deleted ->
                            if (deleted) onBack()
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_button")
                ) {
                    Text(stringResource(R.string.gallery_delete), color = c.rec, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.gallery_cancel), color = c.textPrimary)
                }
            }
        )
    }

    if (showAiSheet) {
        AiCoachSheet(
            state = aiState,
            onApplyRecipe = { recipe ->
                vm.queueStudioRecipe(recipe)
                showAiSheet = false
                onEditInStudio(item.uri)
            },
            onRetry = { vm.analyzeWithAi(item.uri, isEnglish) },
            onDismiss = {
                showAiSheet = false
                vm.resetAiState()
            },
            onSaveCritique = if (cloudVm != null) { critique ->
                cloudVm.saveCritique(item.displayName, critique)
                critiqueSaved = true
            } else null,
            critiqueSaved = critiqueSaved
        )
    }
}

@Composable
private fun ViewerAction(
    icon: ImageVector,
    label: String,
    tone: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier
            .pressable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(tone.copy(alpha = 0.16f))
                .border(1.dp, tone.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tone, modifier = Modifier.size(20.dp))
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun ExifRow(@StringRes labelRes: Int, value: String?) {
    val c = KadrThemeTokens.colors
    Surface(
        color = c.surfaceHigh,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, c.hairline)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(labelRes), color = c.textDim, style = MaterialTheme.typography.bodySmall)
            Text(
                value ?: stringResource(R.string.exif_none),
                color = c.textPrimary,
                style = KadrMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
            )
        }
    }
}
