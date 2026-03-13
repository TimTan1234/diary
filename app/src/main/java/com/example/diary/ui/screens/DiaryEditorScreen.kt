package com.example.diary.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.Editable
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.AbsoluteSizeSpan
import android.text.style.ReplacementSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.view.Gravity
import android.view.View
import android.widget.EditText
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.diary.data.DiaryMediaType
import com.example.diary.ui.theme.LightSepia
import com.example.diary.ui.theme.SepiaAccent
import com.example.diary.ui.viewmodel.ContentStyleSpan
import com.example.diary.ui.viewmodel.DiaryAttachmentUiItem
import com.example.diary.ui.viewmodel.DiaryEditorUiState
import com.example.diary.ui.viewmodel.DiaryEditorViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryEditorScreen(
    navController: NavController,
    entryId: String?,
    diaryEditorViewModel: DiaryEditorViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by diaryEditorViewModel.uiState.collectAsState()

    var contentFieldValue by remember(uiState.entryId) {
        mutableStateOf(TextFieldValue(uiState.content, TextRange(uiState.content.length)))
    }

    var showTextSettingsBar by remember { mutableStateOf(false) }
    var showCameraPicker by remember { mutableStateOf(false) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showWeatherInput by remember { mutableStateOf(false) }
    var showLocationInput by remember { mutableStateOf(false) }

    var weatherInput by remember { mutableStateOf("") }
    var locationInput by remember { mutableStateOf("") }

    var pendingCaptureRequest by remember { mutableStateOf<CameraCaptureRequest?>(null) }
    var pendingCaptureCursorPosition by remember { mutableStateOf<Int?>(null) }
    var selectedInlineMediaId by remember { mutableStateOf<String?>(null) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        diaryEditorViewModel.onLocationPermissionResult(granted)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val request = pendingCaptureRequest
        if (success && request != null) {
            diaryEditorViewModel.onMediaCaptured(
                mediaPath = request.absolutePath,
                type = DiaryMediaType.PHOTO,
                fileName = request.fileName,
                insertAtPosition = pendingCaptureCursorPosition
            )
        }
        pendingCaptureRequest = null
        pendingCaptureCursorPosition = null
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val request = pendingCaptureRequest
        if (success && request != null) {
            diaryEditorViewModel.onMediaCaptured(
                mediaPath = request.absolutePath,
                type = DiaryMediaType.VIDEO,
                fileName = request.fileName,
                insertAtPosition = pendingCaptureCursorPosition
            )
        }
        pendingCaptureRequest = null
        pendingCaptureCursorPosition = null
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val request = pendingCaptureRequest
        if (!granted || request == null) {
            pendingCaptureRequest = null
            pendingCaptureCursorPosition = null
            return@rememberLauncherForActivityResult
        }

        if (request.type == DiaryMediaType.VIDEO) {
            captureVideoLauncher.launch(request.contentUri)
        } else {
            takePictureLauncher.launch(request.contentUri)
        }
    }

    fun launchCameraCapture(type: String) {
        val request = createCaptureRequest(context, type) ?: return
        pendingCaptureRequest = request
        pendingCaptureCursorPosition = contentFieldValue.selection.end

        val hasCameraPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCameraPermission) {
            if (type == DiaryMediaType.VIDEO) {
                captureVideoLauncher.launch(request.contentUri)
            } else {
                takePictureLauncher.launch(request.contentUri)
            }
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(entryId) {
        diaryEditorViewModel.loadEntry(entryId)
    }

    LaunchedEffect(uiState.entryId) {
        contentFieldValue = TextFieldValue(uiState.content, TextRange(uiState.content.length))
    }

    LaunchedEffect(uiState.content) {
        if (uiState.content != contentFieldValue.text) {
            val safeCursor = contentFieldValue.selection.end.coerceIn(0, uiState.content.length)
            contentFieldValue = TextFieldValue(uiState.content, TextRange(safeCursor))
        }
    }

    LaunchedEffect(uiState.mediaItems) {
        selectedInlineMediaId = selectedInlineMediaId?.takeIf { selectedId ->
            uiState.mediaItems.any { it.id == selectedId }
        }
    }

    LaunchedEffect(uiState.shouldRequestLocationPermission) {
        if (uiState.shouldRequestLocationPermission) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                diaryEditorViewModel.onEditorForegrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            diaryEditorViewModel.flushPendingAutoSave()
        }
    }

    val autoWeather = uiState.autoWeather.ifBlank { "Detecting weather..." }
    val autoLocation = uiState.autoLocation.ifBlank { "Detecting location..." }

    val selectionStart = contentFieldValue.selection.start
    val selectionEnd = contentFieldValue.selection.end

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(uiState.dateLabel, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            text = if (uiState.isDraft) "Draft" else "Completed",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isDraft) SepiaAccent else Color(0xFF2E7D32)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        enabled = !uiState.isSaving,
                        onClick = {
                            diaryEditorViewModel.deleteEntry {
                                navController.popBackStack()
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete entry",
                            tint = Color.Red
                        )
                    }

                    IconButton(
                        enabled = !uiState.isSaving,
                        onClick = {
                            diaryEditorViewModel.saveEntry(onSuccess = {})
                        }
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save")
                    }
                }
            )
        },
        bottomBar = {
            Column {
                if (uiState.mediaItems.isNotEmpty()) {
                    AttachedFilesBottomBar(mediaItems = uiState.mediaItems)
                }

                if (showTextSettingsBar) {
                    InlineTextSettingsBar(
                        uiState = uiState,
                        onFontFamilyChange = { family ->
                            diaryEditorViewModel.applyFontFamilyToSelection(
                                fontFamily = family,
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd
                            )
                        },
                        onIncreaseFontSize = {
                            diaryEditorViewModel.applyFontSizeDeltaToSelection(
                                delta = 1f,
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd
                            )
                        },
                        onDecreaseFontSize = {
                            diaryEditorViewModel.applyFontSizeDeltaToSelection(
                                delta = -1f,
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd
                            )
                        },
                        onApplyBold = {
                            diaryEditorViewModel.applyBoldToSelection(
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd
                            )
                        },
                        onApplyItalic = {
                            diaryEditorViewModel.applyItalicToSelection(
                                selectionStart = selectionStart,
                                selectionEnd = selectionEnd
                            )
                        }
                    )
                }

                EditorToolbar(
                    isBookmarked = uiState.isBookmarked,
                    onTextStyleClick = { showTextSettingsBar = !showTextSettingsBar },
                    onCameraClick = { showCameraPicker = true },
                    onWeatherClick = {
                        weatherInput = uiState.weather
                        showWeatherInput = true
                    },
                    onLocationClick = {
                        locationInput = uiState.location
                        showLocationInput = true
                    },
                    onEmojiClick = { showEmojiPicker = true },
                    onBookmarkClick = { diaryEditorViewModel.toggleBookmark() }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            TextField(
                value = uiState.title,
                onValueChange = diaryEditorViewModel::onTitleChange,
                placeholder = { Text("Title", style = MaterialTheme.typography.headlineMedium) },
                modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                textStyle = MaterialTheme.typography.headlineMedium
            )

            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = Color.Gray
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "$autoWeather • $autoLocation",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }

            uiState.errorMessage?.takeIf { it.isNotBlank() }?.let { errorMessage ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (uiState.weather.isNotBlank() || uiState.location.isNotBlank()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.weather.isNotBlank()) {
                        MarkerChip(icon = Icons.Default.WbSunny, text = uiState.weather) {
                            diaryEditorViewModel.onWeatherChange("")
                        }
                    }
                    if (uiState.location.isNotBlank()) {
                        MarkerChip(icon = Icons.Default.LocationOn, text = uiState.location) {
                            diaryEditorViewModel.onLocationChange("")
                        }
                    }
                }
            }

            MediaPreviewPanel(
                mediaItems = uiState.mediaItems,
                onRemove = diaryEditorViewModel::removeMedia,
                onMoveToCursor = { mediaId ->
                    diaryEditorViewModel.moveMediaMarkerToCursor(
                        mediaId = mediaId,
                        cursorPosition = contentFieldValue.selection.end
                    )
                },
                onSelect = { mediaId ->
                    selectedInlineMediaId = mediaId
                }
            )
            Spacer(modifier = Modifier.height(8.dp))

            selectedInlineMediaId?.let { selectedMediaId ->
                val selectedMediaItem = uiState.mediaItems.firstOrNull { it.id == selectedMediaId }
                val selectedSize = selectedMediaItem?.let { media ->
                    findInlineMediaMarkerSize(
                        content = uiState.content,
                        fileName = media.displayName
                    )
                }
                InlineMediaControlsBar(
                    selectedSize = selectedSize,
                    onMoveUp = { diaryEditorViewModel.moveMediaMarkerByLine(selectedMediaId, -1) },
                    onMoveDown = { diaryEditorViewModel.moveMediaMarkerByLine(selectedMediaId, 1) },
                    onMoveToCursor = {
                        diaryEditorViewModel.moveMediaMarkerToCursor(
                            mediaId = selectedMediaId,
                            cursorPosition = contentFieldValue.selection.end
                        )
                    },
                    onSetSmall = {
                        diaryEditorViewModel.updateMediaMarkerSize(
                            mediaId = selectedMediaId,
                            size = DiaryEditorViewModel.MEDIA_SIZE_SMALL
                        )
                    },
                    onSetMedium = {
                        diaryEditorViewModel.updateMediaMarkerSize(
                            mediaId = selectedMediaId,
                            size = DiaryEditorViewModel.MEDIA_SIZE_MEDIUM
                        )
                    },
                    onSetLarge = {
                        diaryEditorViewModel.updateMediaMarkerSize(
                            mediaId = selectedMediaId,
                            size = DiaryEditorViewModel.MEDIA_SIZE_LARGE
                        )
                    },
                    onDelete = {
                        diaryEditorViewModel.removeMedia(selectedMediaId)
                        selectedInlineMediaId = null
                    }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            InlineMediaContentEditor(
                value = contentFieldValue,
                styleSpans = uiState.contentStyleSpans,
                mediaItems = uiState.mediaItems,
                onValueChange = { updatedValue ->
                    contentFieldValue = updatedValue
                    diaryEditorViewModel.onContentFieldChanged(
                        value = updatedValue.text,
                        selectionStart = updatedValue.selection.start,
                        selectionEnd = updatedValue.selection.end
                    )
                },
                onInlineMediaTapped = { fileName ->
                    selectedInlineMediaId = uiState.mediaItems
                        .firstOrNull { it.displayName == fileName }
                        ?.id
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showCameraPicker) {
        CameraPickerDialog(
            onDismiss = { showCameraPicker = false },
            onPhotoClick = {
                showCameraPicker = false
                launchCameraCapture(DiaryMediaType.PHOTO)
            },
            onVideoClick = {
                showCameraPicker = false
                launchCameraCapture(DiaryMediaType.VIDEO)
            }
        )
    }

    if (showWeatherInput) {
        SimpleInputDialog(
            title = "Weather",
            value = weatherInput,
            onValueChange = { weatherInput = it },
            placeholder = "e.g. Sunny, Rainy",
            onDismiss = { showWeatherInput = false },
            onSave = {
                diaryEditorViewModel.onWeatherChange(weatherInput.trim())
                showWeatherInput = false
            }
        )
    }

    if (showLocationInput) {
        SimpleInputDialog(
            title = "Location",
            value = locationInput,
            onValueChange = { locationInput = it },
            placeholder = "e.g. Kuala Lumpur",
            onDismiss = { showLocationInput = false },
            onSave = {
                diaryEditorViewModel.onLocationChange(locationInput.trim())
                showLocationInput = false
            }
        )
    }

    if (showEmojiPicker) {
        EmojiPickerDialog(
            onDismiss = { showEmojiPicker = false },
            onEmojiSelected = {
                diaryEditorViewModel.insertEmoji(it)
                showEmojiPicker = false
            }
        )
    }
}

@Composable
private fun AttachedFilesBottomBar(mediaItems: List<DiaryAttachmentUiItem>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = Color(0xFFF5F5F5),
        shadowElevation = 1.dp
    ) {
        LazyRow(
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(mediaItems, key = { it.id }) { item ->
                val icon = if (item.type == DiaryMediaType.VIDEO) {
                    Icons.Default.PlayCircle
                } else {
                    Icons.Default.Image
                }

                Surface(
                    color = Color(0xFFEAF1FF),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = Color(0xFF1E3A8A),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF1E3A8A),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineMediaControlsBar(
    selectedSize: String?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveToCursor: () -> Unit,
    onSetSmall: () -> Unit,
    onSetMedium: () -> Unit,
    onSetLarge: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = Color(0xFFEFF6FF),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        LazyRow(
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                IconButton(onClick = onMoveUp) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move image up")
                }
            }
            item {
                IconButton(onClick = onMoveDown) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move image down")
                }
            }
            item {
                StyleChip(
                    label = "S",
                    selected = selectedSize == DiaryEditorViewModel.MEDIA_SIZE_SMALL,
                    onClick = onSetSmall
                )
            }
            item {
                StyleChip(
                    label = "M",
                    selected = selectedSize == DiaryEditorViewModel.MEDIA_SIZE_MEDIUM,
                    onClick = onSetMedium
                )
            }
            item {
                StyleChip(
                    label = "L",
                    selected = selectedSize == DiaryEditorViewModel.MEDIA_SIZE_LARGE,
                    onClick = onSetLarge
                )
            }
            item {
                OutlinedButton(onClick = onMoveToCursor) {
                    Text("Move to Cursor")
                }
            }
            item {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete image",
                        tint = Color.Red
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineMediaContentEditor(
    value: TextFieldValue,
    styleSpans: List<ContentStyleSpan>,
    mediaItems: List<DiaryAttachmentUiItem>,
    onValueChange: (TextFieldValue) -> Unit,
    onInlineMediaTapped: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var suppressCallbacks by remember { mutableStateOf(false) }
    val drawableCache = remember { mutableMapOf<String, Drawable>() }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            DiaryInlineEditText(context).apply {
                hint = "Start writing..."
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                setTextColor(android.graphics.Color.BLACK)
                setHintTextColor(android.graphics.Color.GRAY)
                textSize = 18f
                gravity = Gravity.TOP or Gravity.START
                minLines = 12
                setPadding(0, 0, 0, 0)
                isVerticalScrollBarEnabled = true
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS

                setText(value.text)
                val safeStart = value.selection.start.coerceIn(0, value.text.length)
                val safeEnd = value.selection.end.coerceIn(0, value.text.length)
                setSelection(safeStart, safeEnd)

                onSelectionChangedCallback = { start, end ->
                    if (!suppressCallbacks) {
                        val currentText = text?.toString().orEmpty()
                        onValueChange(TextFieldValue(currentText, TextRange(start, end)))
                    }
                }
                this.onInlineMediaTapped = { fileName ->
                    onInlineMediaTapped(fileName)
                }

                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

                    override fun afterTextChanged(s: Editable?) {
                        if (suppressCallbacks) return
                        val updatedText = s?.toString().orEmpty()
                        val currentSelectionStart = this@apply.selectionStart.coerceAtLeast(0)
                        val currentSelectionEnd = this@apply.selectionEnd.coerceAtLeast(0)
                        onValueChange(
                            TextFieldValue(
                                updatedText,
                                TextRange(currentSelectionStart, currentSelectionEnd)
                            )
                        )
                    }
                })
            }
        },
        update = { editText ->
            val currentText = editText.text?.toString().orEmpty()
            if (currentText != value.text) {
                suppressCallbacks = true
                editText.setText(value.text)
                val safeStart = value.selection.start.coerceIn(0, value.text.length)
                val safeEnd = value.selection.end.coerceIn(0, value.text.length)
                editText.setSelection(safeStart, safeEnd)
                suppressCallbacks = false
            } else {
                val safeStart = value.selection.start.coerceIn(0, currentText.length)
                val safeEnd = value.selection.end.coerceIn(0, currentText.length)
                if (editText.selectionStart != safeStart || editText.selectionEnd != safeEnd) {
                    suppressCallbacks = true
                    editText.setSelection(safeStart, safeEnd)
                    suppressCallbacks = false
                }
            }

            applyInlineEditorSpans(
                context = editText.context,
                editable = editText.text ?: return@AndroidView,
                styleSpans = styleSpans,
                mediaItems = mediaItems,
                drawableCache = drawableCache
            )
        }
    )
}

private fun applyInlineEditorSpans(
    context: Context,
    editable: Editable,
    styleSpans: List<ContentStyleSpan>,
    mediaItems: List<DiaryAttachmentUiItem>,
    drawableCache: MutableMap<String, Drawable>
) {
    clearInlineEditorSpans(editable)
    applyManagedTextStyleSpans(editable, styleSpans)
    applyInlineMediaSpans(context, editable, mediaItems, drawableCache)
}

private fun clearInlineEditorSpans(editable: Editable) {
    editable.getSpans(0, editable.length, InlineMediaReplacementSpan::class.java).forEach {
        editable.removeSpan(it)
    }
    editable.getSpans(0, editable.length, StyleSpan::class.java).forEach {
        editable.removeSpan(it)
    }
    editable.getSpans(0, editable.length, AbsoluteSizeSpan::class.java).forEach {
        editable.removeSpan(it)
    }
    editable.getSpans(0, editable.length, TypefaceSpan::class.java).forEach {
        editable.removeSpan(it)
    }
}

private fun applyManagedTextStyleSpans(
    editable: Editable,
    styleSpans: List<ContentStyleSpan>
) {
    styleSpans.forEach { styleSpan ->
        val safeStart = styleSpan.start.coerceIn(0, editable.length)
        val safeEnd = styleSpan.end.coerceIn(0, editable.length)
        if (safeStart >= safeEnd) return@forEach

        val fontFamily = when (styleSpan.fontFamily) {
            DiaryEditorViewModel.FONT_FAMILY_SERIF -> "serif"
            DiaryEditorViewModel.FONT_FAMILY_MONO -> "monospace"
            DiaryEditorViewModel.FONT_FAMILY_SANS -> "sans-serif"
            else -> null
        }
        if (fontFamily != null) {
            editable.setSpan(
                TypefaceSpan(fontFamily),
                safeStart,
                safeEnd,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        val fontSizeSp = styleSpan.fontSizeSp
        if (fontSizeSp != null) {
            editable.setSpan(
                AbsoluteSizeSpan(fontSizeSp.toInt().coerceAtLeast(1), true),
                safeStart,
                safeEnd,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }

        val style = when {
            styleSpan.isBold == true && styleSpan.isItalic == true -> Typeface.BOLD_ITALIC
            styleSpan.isBold == true -> Typeface.BOLD
            styleSpan.isItalic == true -> Typeface.ITALIC
            styleSpan.isBold == false || styleSpan.isItalic == false -> Typeface.NORMAL
            else -> null
        }
        if (style != null) {
            editable.setSpan(
                StyleSpan(style),
                safeStart,
                safeEnd,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
    }
}

private data class InlineMediaMarkerInfo(
    val fileName: String,
    val size: String
)

private fun parseInlineMediaMarker(line: String): InlineMediaMarkerInfo? {
    val trimmed = line.trim()
    val markerBody = when {
        trimmed.startsWith("📷 ") -> trimmed.removePrefix("📷 ").trim()
        trimmed.startsWith("🎥 ") -> trimmed.removePrefix("🎥 ").trim()
        else -> return null
    }

    val sizeRegex = Regex("""\s+\[size:(small|medium|large)]$""")
    val sizeMatch = sizeRegex.find(markerBody)
    val markerSize = sizeMatch?.groupValues?.getOrNull(1) ?: DiaryEditorViewModel.MEDIA_SIZE_MEDIUM
    val fileName = markerBody.removeSuffix(sizeMatch?.value.orEmpty()).trim()
    if (fileName.isBlank()) return null

    return InlineMediaMarkerInfo(
        fileName = fileName,
        size = markerSize
    )
}

private fun findInlineMediaMarkerSize(content: String, fileName: String): String {
    return content.lineSequence()
        .mapNotNull { line -> parseInlineMediaMarker(line) }
        .firstOrNull { marker -> marker.fileName == fileName }
        ?.size
        ?: DiaryEditorViewModel.MEDIA_SIZE_MEDIUM
}

private fun applyInlineMediaSpans(
    context: Context,
    editable: Editable,
    mediaItems: List<DiaryAttachmentUiItem>,
    drawableCache: MutableMap<String, Drawable>
) {
    if (mediaItems.isEmpty() || editable.isEmpty()) return

    val validUris = mediaItems.map { it.uri }.toSet()
    drawableCache.keys.retainAll { key ->
        validUris.any { uri -> key.startsWith("$uri|") }
    }
    val mediaByDisplayName = mediaItems.associateBy { it.displayName }

    val text = editable.toString()
    var lineStart = 0
    while (lineStart <= text.length) {
        val lineEnd = text.indexOf('\n', lineStart).takeIf { it >= 0 } ?: text.length
        val line = text.substring(lineStart, lineEnd)

        val marker = parseInlineMediaMarker(line)
        val mediaItem = marker?.fileName?.let { mediaByDisplayName[it] }
        if (mediaItem != null && lineStart < lineEnd) {
            val markerSize = marker.size
            val cacheKey = "${mediaItem.uri}|$markerSize"
            val drawable = drawableCache[cacheKey]
                ?: createInlineMediaDrawable(context, mediaItem, markerSize)?.also {
                    drawableCache[cacheKey] = it
                }

            if (drawable != null) {
                editable.setSpan(
                    InlineMediaReplacementSpan(drawable),
                    lineStart,
                    lineEnd,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }

        if (lineEnd == text.length) break
        lineStart = lineEnd + 1
    }
}

private fun createInlineMediaDrawable(
    context: Context,
    mediaItem: DiaryAttachmentUiItem,
    markerSize: String
): Drawable? {
    val parsedUri = mediaItem.uri.toMediaUriIfPossible()
    val absolutePath = mediaItem.uri.toAbsolutePathIfPossible()

    val sourceBitmap = if (mediaItem.type == DiaryMediaType.VIDEO) {
        loadVideoFrame(context, parsedUri, absolutePath)
    } else {
        loadImageBitmap(context, parsedUri, absolutePath)
    } ?: return null

    val density = context.resources.displayMetrics.density
    val (maxWidthDp, maxHeightDp) = when (markerSize) {
        DiaryEditorViewModel.MEDIA_SIZE_SMALL -> 140f to 110f
        DiaryEditorViewModel.MEDIA_SIZE_LARGE -> 300f to 220f
        else -> 220f to 160f
    }
    val maxWidth = (density * maxWidthDp).toInt().coerceAtLeast(1)
    val maxHeight = (density * maxHeightDp).toInt().coerceAtLeast(1)
    val widthScale = maxWidth.toFloat() / sourceBitmap.width.coerceAtLeast(1)
    val heightScale = maxHeight.toFloat() / sourceBitmap.height.coerceAtLeast(1)
    val scale = minOf(1f, widthScale, heightScale)

    val displayBitmap = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            sourceBitmap,
            (sourceBitmap.width * scale).toInt().coerceAtLeast(1),
            (sourceBitmap.height * scale).toInt().coerceAtLeast(1),
            true
        )
    } else {
        sourceBitmap
    }

    return BitmapDrawable(context.resources, displayBitmap).apply {
        setBounds(0, 0, displayBitmap.width, displayBitmap.height)
    }
}

private class DiaryInlineEditText(context: Context) : EditText(context) {
    var onSelectionChangedCallback: ((start: Int, end: Int) -> Unit)? = null
    var onInlineMediaTapped: ((fileName: String) -> Unit)? = null

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        onSelectionChangedCallback?.invoke(selStart.coerceAtLeast(0), selEnd.coerceAtLeast(0))
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (event.action == android.view.MotionEvent.ACTION_UP) {
            val layout = layout
            if (layout != null) {
                val line = layout.getLineForVertical((event.y + scrollY).toInt())
                val start = layout.getLineStart(line).coerceAtLeast(0)
                val end = layout.getLineEnd(line).coerceAtLeast(start)
                val lineText = text?.substring(start, end).orEmpty().trimEnd('\n')
                parseInlineMediaMarker(lineText)?.fileName?.let { fileName ->
                    onInlineMediaTapped?.invoke(fileName)
                }
            }
        }
        return super.onTouchEvent(event)
    }
}

private class InlineMediaReplacementSpan(
    private val drawable: Drawable
) : ReplacementSpan() {
    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        val rect = drawable.bounds
        fm?.let {
            val lineHeight = rect.height().coerceAtLeast(paint.fontMetricsInt.descent - paint.fontMetricsInt.ascent)
            it.ascent = -lineHeight
            it.descent = 0
            it.top = it.ascent
            it.bottom = it.descent
        }
        return rect.width()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val translationY = bottom - drawable.bounds.bottom
        canvas.save()
        canvas.translate(x, translationY.toFloat())
        drawable.draw(canvas)
        canvas.restore()
    }
}

@Composable
private fun InlineTextSettingsBar(
    uiState: DiaryEditorUiState,
    onFontFamilyChange: (String) -> Unit,
    onIncreaseFontSize: () -> Unit,
    onDecreaseFontSize: () -> Unit,
    onApplyBold: () -> Unit,
    onApplyItalic: () -> Unit
) {
    Surface(
        color = Color(0xFFF7EFD9),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        LazyRow(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item {
                StyleChip(
                    label = "Sans",
                    selected = uiState.fontFamily == DiaryEditorViewModel.FONT_FAMILY_SANS,
                    onClick = { onFontFamilyChange(DiaryEditorViewModel.FONT_FAMILY_SANS) }
                )
            }
            item {
                StyleChip(
                    label = "Serif",
                    selected = uiState.fontFamily == DiaryEditorViewModel.FONT_FAMILY_SERIF,
                    onClick = { onFontFamilyChange(DiaryEditorViewModel.FONT_FAMILY_SERIF) }
                )
            }
            item {
                StyleChip(
                    label = "Mono",
                    selected = uiState.fontFamily == DiaryEditorViewModel.FONT_FAMILY_MONO,
                    onClick = { onFontFamilyChange(DiaryEditorViewModel.FONT_FAMILY_MONO) }
                )
            }
            item {
                IconButton(
                    onClick = {
                        onDecreaseFontSize()
                    }
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Decrease font size")
                }
            }
            item {
                Text(
                    text = "${uiState.fontSizeSp.toInt()}sp",
                    style = MaterialTheme.typography.labelSmall
                )
            }
            item {
                IconButton(
                    onClick = {
                        onIncreaseFontSize()
                    }
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Increase font size")
                }
            }
            item {
                IconButton(onClick = onApplyBold) {
                    Icon(
                        imageVector = Icons.Default.FormatBold,
                        contentDescription = "Bold",
                        tint = if (uiState.isBold) SepiaAccent else Color.Gray
                    )
                }
            }
            item {
                IconButton(onClick = onApplyItalic) {
                    Icon(
                        imageVector = Icons.Default.FormatItalic,
                        contentDescription = "Italic",
                        tint = if (uiState.isItalic) SepiaAccent else Color.Gray
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(onClick = onClick) {
        Text(
            text = label,
            color = if (selected) SepiaAccent else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MediaPreviewPanel(
    mediaItems: List<DiaryAttachmentUiItem>,
    onRemove: (String) -> Unit,
    onMoveToCursor: (String) -> Unit,
    onSelect: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        if (mediaItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "No media yet. Capture photo/video to attach.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
            }
            return@Surface
        }

        LazyRow(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(mediaItems, key = { it.id }) { item ->
                MediaPreviewCard(
                    item = item,
                    onDelete = { onRemove(item.id) },
                    onMoveToCursor = { onMoveToCursor(item.id) },
                    onSelect = { onSelect(item.id) }
                )
            }
        }
    }
}

@Composable
private fun MediaPreviewCard(
    item: DiaryAttachmentUiItem,
    onDelete: () -> Unit,
    onMoveToCursor: () -> Unit,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    val previewBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = item.uri,
        key2 = item.type
    ) {
        value = loadMediaPreview(context, item)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 2.dp,
        shadowElevation = 1.dp,
        modifier = Modifier
            .size(width = 150.dp, height = 100.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                onSelect()
                onMoveToCursor()
            }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap!!,
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.type == DiaryMediaType.VIDEO) {
                            Icons.Default.PlayCircle
                        } else {
                            Icons.Default.Image
                        },
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            if (item.type == DiaryMediaType.VIDEO) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Remove media",
                        tint = Color.White,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onDelete() }
                            .padding(2.dp)
                    )
                }
            }
        }
    }
}

private suspend fun loadMediaPreview(context: Context, item: DiaryAttachmentUiItem): ImageBitmap? {
    val parsedUri = item.uri.toMediaUriIfPossible()
    val absolutePath = item.uri.toAbsolutePathIfPossible()
    val bitmap = withContext(Dispatchers.IO) {
        runCatching {
            if (item.type == DiaryMediaType.VIDEO) {
                loadVideoFrame(context, parsedUri, absolutePath)
            } else {
                loadImageBitmap(context, parsedUri, absolutePath)
            }
        }.getOrNull()
    }
    return bitmap?.asImageBitmap()
}

private fun loadVideoFrame(context: Context, uri: Uri?, absolutePath: String?): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        when {
            absolutePath != null -> retriever.setDataSource(absolutePath)
            uri != null -> retriever.setDataSource(context, uri)
            else -> return null
        }
        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

@Suppress("DEPRECATION")
private fun loadImageBitmap(context: Context, uri: Uri?, absolutePath: String?): Bitmap? {
    if (absolutePath != null) {
        val decodedBitmap = BitmapFactory.decodeFile(absolutePath) ?: return null
        val maxSide = max(decodedBitmap.width, decodedBitmap.height).coerceAtLeast(1)
        return if (maxSide > 720) {
            val scale = 720f / maxSide
            Bitmap.createScaledBitmap(
                decodedBitmap,
                (decodedBitmap.width * scale).toInt().coerceAtLeast(1),
                (decodedBitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            decodedBitmap
        }
    }

    if (uri == null) return null

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val width = info.size.width
            val height = info.size.height
            val maxSide = max(width, height).coerceAtLeast(1)
            if (maxSide > 720) {
                val scale = 720f / maxSide
                decoder.setTargetSize(
                    (width * scale).toInt().coerceAtLeast(1),
                    (height * scale).toInt().coerceAtLeast(1)
                )
            }
        }
    } else {
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
}

@Composable
private fun CameraPickerDialog(
    onDismiss: () -> Unit,
    onPhotoClick: () -> Unit,
    onVideoClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attach from Camera") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onPhotoClick) {
                    Text("Take Photo")
                }
                TextButton(onClick = onVideoClick) {
                    Text("Record Video")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SimpleInputDialog(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            TextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(placeholder) },
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = onSave) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun EmojiPickerDialog(
    onDismiss: () -> Unit,
    onEmojiSelected: (String) -> Unit
) {
    val emojis = listOf("😀", "😂", "😍", "😢", "🎉", "✨", "👍", "🙏", "🔥", "🌙")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert Emoji") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    emojis.take(5).forEach { emoji ->
                        TextButton(onClick = { onEmojiSelected(emoji) }) {
                            Text(emoji)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    emojis.drop(5).forEach { emoji ->
                        TextButton(onClick = { onEmojiSelected(emoji) }) {
                            Text(emoji)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun MarkerChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onDelete: () -> Unit
) {
    Surface(
        color = LightSepia,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = SepiaAccent)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.labelSmall, color = SepiaAccent)
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                Icons.Default.Close,
                contentDescription = "Remove",
                modifier = Modifier
                    .size(14.dp)
                    .clickable { onDelete() },
                tint = SepiaAccent
            )
        }
    }
}

@Composable
fun EditorToolbar(
    isBookmarked: Boolean,
    onTextStyleClick: () -> Unit,
    onCameraClick: () -> Unit,
    onWeatherClick: () -> Unit,
    onLocationClick: () -> Unit,
    onEmojiClick: () -> Unit,
    onBookmarkClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp
    ) {
        LazyRow(
            modifier = Modifier
                .padding(8.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { IconButton(onClick = onTextStyleClick) { Icon(Icons.Default.FormatBold, "Text settings") } }
            item { IconButton(onClick = onCameraClick) { Icon(Icons.Default.PhotoCamera, "Camera") } }
            item { IconButton(onClick = onWeatherClick) { Icon(Icons.Default.WbSunny, "Weather") } }
            item { IconButton(onClick = onLocationClick) { Icon(Icons.Default.LocationOn, "Location") } }
            item { IconButton(onClick = onEmojiClick) { Icon(Icons.Default.SentimentSatisfied, "Emoji") } }
            item {
                IconButton(onClick = onBookmarkClick) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Bookmark"
                    )
                }
            }
        }
    }
}

private fun createCaptureRequest(context: Context, type: String): CameraCaptureRequest? {
    return runCatching {
        val directory = File(context.filesDir, "diary_media").apply { mkdirs() }
        val originalName = if (type == DiaryMediaType.VIDEO) "camera_video.mp4" else "camera_photo.jpg"
        val fileName = "${System.currentTimeMillis()}_$originalName"
        val file = File(directory, fileName).apply {
            if (!exists()) {
                createNewFile()
            }
        }
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        CameraCaptureRequest(
            contentUri = contentUri,
            absolutePath = file.absolutePath,
            fileName = fileName,
            type = type
        )
    }.getOrNull()
}

private fun String.toMediaUriIfPossible(): Uri? {
    return runCatching {
        val parsed = Uri.parse(this)
        if (parsed.scheme.isNullOrBlank()) null else parsed
    }.getOrNull()
}

private fun String.toAbsolutePathIfPossible(): String? {
    if (startsWith("content://")) return null
    if (startsWith("file://")) {
        return Uri.parse(this).path?.takeIf { it.isNotBlank() }
    }

    val candidate = File(this)
    return candidate.absolutePath.takeIf { candidate.exists() }
}

private data class CameraCaptureRequest(
    val contentUri: Uri,
    val absolutePath: String,
    val fileName: String,
    val type: String
)











