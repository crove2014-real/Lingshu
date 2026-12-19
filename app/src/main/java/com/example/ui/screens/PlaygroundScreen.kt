package com.example.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ApiProviderType
import com.example.model.ChatMessage
import com.example.model.EndpointPresetCatalog
import com.example.model.OutputMode
import com.example.model.StudioUiState
import com.example.ui.components.FullScreenImagePreviewDialog
import com.example.ui.components.ImageSourcePickerSheet
import com.example.ui.components.RichResponseContent
import com.example.ui.media.ImageCaptureHelper
import com.example.viewmodel.PlaygroundState
import com.example.viewmodel.StreamingProgress
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PlaygroundScreen(
    state: PlaygroundState,
    messagesState: StudioUiState<List<ChatMessage>>,
    onInputChange: (String) -> Unit,
    onAttachImage: (Bitmap?) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onRegenerate: () -> Unit,
    onNewSession: () -> Unit,
    onOpenParameters: () -> Unit,
    onOpenEndpointConfig: () -> Unit,
    onOpenQuickPrompts: () -> Unit,
    onClearSystemPrompt: () -> Unit,
    onSaveMessageAsPrompt: (String) -> Unit,
    onOpenInReader: (title: String, content: String) -> Unit,
    onCopyNotice: (String) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    val hasCamera = remember(context) { ImageCaptureHelper.hasCameraHardware(context) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var attachedSourceLabel by remember { mutableStateOf("已附加图片") }
    var showImageSourceSheet by remember { mutableStateOf(false) }
    var showFullImagePreview by remember { mutableStateOf(false) }

    fun loadDecodedImage(uri: Uri, sourceLabel: String) {
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                ImageCaptureHelper.decodeOrientedBitmap(context, uri, maxDimension = 1440)
            }
            if (decoded != null) {
                attachedSourceLabel = sourceLabel
                onAttachImage(decoded)
            } else {
                onCopyNotice("无法读取所选图片，请重试")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            loadDecodedImage(uri, "相册图片")
        }
    }

    val legacyGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            loadDecodedImage(uri, "相册图片")
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            loadDecodedImage(uri, "相机拍摄")
        }
    }

    fun launchCameraCapture() {
        if (!hasCamera) {
            onCopyNotice("当前设备未检测到可用相机，可从相册选择图片")
            return
        }
        val targetUri = ImageCaptureHelper.createTempCameraImageUri(context)
        if (targetUri == null) {
            onCopyNotice("无法创建临时拍照文件，请重试")
            return
        }
        pendingCameraUri = targetUri
        try {
            takePictureLauncher.launch(targetUri)
        } catch (_: ActivityNotFoundException) {
            pendingCameraUri = null
            onCopyNotice("未找到系统相机应用，请从相册选择图片")
        } catch (_: SecurityException) {
            pendingCameraUri = null
            onCopyNotice("相机权限被拒绝，请在系统设置中授权后重试")
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted: Boolean ->
        if (granted) {
            launchCameraCapture()
        } else {
            onCopyNotice("未授予相机权限，无法拍照；你仍可免权限从相册选图")
        }
    }

    fun requestCameraAndCapture() {
        if (!hasCamera) {
            onCopyNotice("当前设备未检测到可用相机，可从相册选择图片")
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraCapture()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun launchAlbumPicker() {
        try {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        } catch (_: ActivityNotFoundException) {
            try {
                legacyGalleryLauncher.launch("image/*")
            } catch (_: ActivityNotFoundException) {
                onCopyNotice("未找到系统相册选择器")
            }
        }
    }

    val messages = (messagesState as? StudioUiState.Success)?.data.orEmpty()

    LaunchedEffect(messages.size, state.streaming.text.length, state.streaming.active) {
        val totalItems = messages.size + if (state.streaming.active) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            // Top Model Telemetry & Control Header
            PlaygroundTopBar(
                state = state,
                onOpenParameters = onOpenParameters,
                onOpenEndpointConfig = onOpenEndpointConfig,
                onNewSession = onNewSession
            )

            // Active System Prompt Strip
            AnimatedVisibility(visible = state.config.systemPrompt.isNotBlank()) {
                ActiveSystemPromptBanner(
                    title = state.config.systemPromptTitle.ifBlank { "系统提示词" },
                    preview = state.config.systemPrompt,
                    onClick = onOpenParameters,
                    onClear = onClearSystemPrompt
                )
            }

            // Error Banner
            AnimatedVisibility(visible = state.errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenEndpointConfig,
                            modifier = Modifier.testTag("error_banner_open_endpoint_button")
                        ) {
                            Text(
                                text = "配接口",
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        IconButton(onClick = onDismissError) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "关闭错误提示",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // Main Chat Stream Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty() && !state.streaming.active) {
                    PlaygroundEmptyCanvas(
                        hasCamera = hasCamera,
                        onQuickPrompt = { text ->
                            onInputChange(text)
                        },
                        onTakePhoto = ::requestCameraAndCapture,
                        onPickAlbum = ::launchAlbumPicker,
                        onOpenQuickPrompts = onOpenQuickPrompts,
                        onOpenParameters = onOpenParameters,
                        onOpenEndpointConfig = onOpenEndpointConfig
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(
                            items = messages,
                            key = { index, msg -> msg.id.ifBlank { "msg_$index" } }
                        ) { index, message ->
                            val isLastModel = !message.isFromUser && index == messages.lastIndex
                            if (message.isFromUser) {
                                UserMessageBubble(
                                    message = message,
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(message.text))
                                        onCopyNotice("已复制消息")
                                    },
                                    onSavePrompt = { onSaveMessageAsPrompt(message.text) }
                                )
                            } else {
                                ModelResponseCard(
                                    message = message,
                                    canRegenerate = isLastModel && !state.streaming.active,
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(message.text))
                                        onCopyNotice("已复制模型回复")
                                    },
                                    onRegenerate = onRegenerate,
                                    onSavePrompt = { onSaveMessageAsPrompt(message.text) },
                                    onOpenInReader = {
                                        val title = EndpointPresetCatalog.formatModelDisplayName(message.modelId) + " 回复阅读"
                                        onOpenInReader(title, message.text)
                                    },
                                    onCopyNotice = onCopyNotice
                                )
                            }
                        }

                        if (state.streaming.active) {
                            item(key = "active_stream_card") {
                                LiveStreamingCard(
                                    streaming = state.streaming,
                                    outputMode = state.config.outputMode,
                                    onCopyNotice = onCopyNotice
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Composer Dock
            PlaygroundComposerDock(
                inputText = state.inputText,
                attachedBitmap = state.attachedBitmap,
                attachedSourceLabel = attachedSourceLabel,
                hasCamera = hasCamera,
                isStreaming = state.streaming.active,
                onInputChange = onInputChange,
                onOpenMediaSheet = { showImageSourceSheet = true },
                onTakePhoto = ::requestCameraAndCapture,
                onPickAlbum = ::launchAlbumPicker,
                onPreviewAttachedImage = { showFullImagePreview = true },
                onRemoveImage = { onAttachImage(null) },
                onOpenQuickPrompts = onOpenQuickPrompts,
                onSend = onSend,
                onStop = onStop
            )
        }
    }

    if (showImageSourceSheet) {
        ImageSourcePickerSheet(
            hasCamera = hasCamera,
            onTakePhoto = ::requestCameraAndCapture,
            onPickFromAlbum = ::launchAlbumPicker,
            onDismiss = { showImageSourceSheet = false }
        )
    }

    val previewBitmap = state.attachedBitmap
    if (showFullImagePreview && previewBitmap != null) {
        FullScreenImagePreviewDialog(
            bitmap = previewBitmap,
            sourceLabel = attachedSourceLabel,
            onRetakePhoto = ::requestCameraAndCapture,
            onPickAlbum = ::launchAlbumPicker,
            onRemove = { onAttachImage(null) },
            onDismiss = { showFullImagePreview = false }
        )
    }
}

@Composable
private fun PlaygroundTopBar(
    state: PlaygroundState,
    onOpenParameters: () -> Unit,
    onOpenEndpointConfig: () -> Unit,
    onNewSession: () -> Unit
) {
    val activeModelDisplay = state.endpoint.resolveDisplayModelName(state.config.model)
    val subtitleText = buildString {
        if (state.endpoint.provider == ApiProviderType.FIREBASE_AI) {
            append(state.config.thinkingLevel.labelZh)
        } else {
            append(state.endpoint.provider.badge)
            if (state.endpoint.provider == ApiProviderType.OPENAI_COMPATIBLE && state.endpoint.openAiApiKey.isBlank()) {
                append("(未填Key)")
            } else if (state.endpoint.provider == ApiProviderType.GEMINI_API_KEY && state.endpoint.geminiApiKey.isBlank()) {
                append("(未填Key)")
            }
        }
        append(" · T=")
        append(String.format(Locale.US, "%.1f", state.config.temperature))
        append(if (state.config.outputMode == OutputMode.STRUCTURED_JSON) " · JSON" else if (state.config.streamingEnabled) " · 流式" else " · 整段")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Model Selector Pill
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .weight(1f)
                .testTag("model_selector_pill")
                .clickable(
                    onClick = if (state.endpoint.provider == ApiProviderType.FIREBASE_AI) {
                        onOpenParameters
                    } else {
                        onOpenEndpointConfig
                    }
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.endpoint.provider == ApiProviderType.FIREBASE_AI) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = activeModelDisplay,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "切换模型或接口",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.width(4.dp))

        IconButton(
            onClick = onOpenEndpointConfig,
            modifier = Modifier.testTag("open_endpoint_config_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Hub,
                contentDescription = "接口与 API Key 配置",
                tint = MaterialTheme.colorScheme.secondary
            )
        }

        IconButton(
            onClick = onOpenParameters,
            modifier = Modifier.testTag("open_parameters_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "模型参数调节",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }

        IconButton(
            onClick = onNewSession,
            modifier = Modifier.testTag("new_session_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.AddComment,
                contentDescription = "新建会话",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ActiveSystemPromptBanner(
    title: String,
    preview: String,
    onClick: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "系统设定 · $title",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preview.replace("\n", " "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "清除系统提示词",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaygroundEmptyCanvas(
    hasCamera: Boolean,
    onQuickPrompt: (String) -> Unit,
    onTakePhoto: () -> Unit,
    onPickAlbum: () -> Unit,
    onOpenQuickPrompts: () -> Unit,
    onOpenParameters: () -> Unit,
    onOpenEndpointConfig: () -> Unit
) {
    val starterIdeas = listOf(
        "用 Kotlin 协程写一个带背压和超时的流式重试封装",
        "将「零信任架构」用 3 分钟通俗类比讲给产品经理听",
        "帮我对比微服务与模块化单体的演进边界与决策清单",
        "设计一个支持多变量替换的 AI 工作流数据结构"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            shadowElevation = 6.dp
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_lingshu_logo_1797646755817),
                contentDescription = "灵枢模型标识",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "灵枢实时调用台",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "支持多模型即时切换、毫秒级流式输出、识图解析与变量提示词注入",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(22.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            starterIdeas.forEach { idea ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onQuickPrompt(idea) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = idea,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hasCamera) {
                TextButton(
                    onClick = onTakePhoto,
                    modifier = Modifier.testTag("empty_take_photo_button")
                ) {
                    Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("拍照识图")
                }
            }
            TextButton(
                onClick = onPickAlbum,
                modifier = Modifier.testTag("empty_pick_album_button")
            ) {
                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("相册选图")
            }
            TextButton(onClick = onOpenEndpointConfig) {
                Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("接口与 API Key")
            }
            TextButton(onClick = onOpenQuickPrompts) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("载入提示词模板")
            }
            TextButton(onClick = onOpenParameters) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("调节推理参数")
            }
        }
    }
}

@Composable
private fun UserMessageBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onSavePrompt: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier.widthIn(max = 600.dp)
        ) {
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
            ) {
                if (message.hasAttachment) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        modifier = Modifier.padding(bottom = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Image,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "已附加图片",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.align(Alignment.End),
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "复制我的提问",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onSavePrompt) {
                        Icon(
                            imageVector = Icons.Outlined.BookmarkAdd,
                            contentDescription = "保存为提示词模板",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelResponseCard(
    message: ChatMessage,
    canRegenerate: Boolean,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onSavePrompt: () -> Unit,
    onOpenInReader: () -> Unit,
    onCopyNotice: (String) -> Unit
) {
    val modelName = EndpointPresetCatalog.formatModelDisplayName(message.modelId)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Telemetry Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = modelName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (message.totalMs > 0L) {
                    val totalSec = String.format(Locale.US, "%.1fs", message.totalMs / 1000.0)
                    Text(
                        text = "首字 ${message.ttftMs}ms · 共 $totalSec",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            RichResponseContent(
                text = message.text,
                outputMode = message.outputModeEnum,
                isStreaming = false,
                onCopied = onCopyNotice
            )

            // Action Bar (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenInReader,
                    modifier = Modifier.testTag("open_reply_in_reader_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoStories,
                        contentDescription = "在 Markdown 与公式阅读器中打开",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = "复制回复",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onSavePrompt) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = "存为提示词",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (canRegenerate) {
                    IconButton(
                        onClick = onRegenerate,
                        modifier = Modifier.testTag("regenerate_response_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "重新生成",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStreamingCard(
    streaming: StreamingProgress,
    outputMode: OutputMode,
    onCopyNotice: (String) -> Unit
) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse_dot"
    )
    val modelName = EndpointPresetCatalog.formatModelDisplayName(streaming.activeModelId)
    val speedCharsPerSec = if (streaming.elapsedMs > 200L && streaming.text.isNotEmpty()) {
        (streaming.text.length * 1000.0 / streaming.elapsedMs).toInt()
    } else 0

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_streaming_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (streaming.usedFallback) "$modelName (容灾接管)" else modelName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = if (streaming.waitingForFirstToken) {
                        "思考连接中..."
                    } else {
                        "TTFT ${streaming.ttftMs}ms · ${speedCharsPerSec}字/s"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (streaming.waitingForFirstToken || streaming.text.isEmpty()) {
                Text(
                    text = "模型正在实时解析与推理，首字即将到达...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                RichResponseContent(
                    text = streaming.text,
                    outputMode = outputMode,
                    isStreaming = true,
                    onCopied = onCopyNotice
                )
            }
        }
    }
}

@Composable
private fun PlaygroundComposerDock(
    inputText: String,
    attachedBitmap: Bitmap?,
    attachedSourceLabel: String,
    hasCamera: Boolean,
    isStreaming: Boolean,
    onInputChange: (String) -> Unit,
    onOpenMediaSheet: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickAlbum: () -> Unit,
    onPreviewAttachedImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onOpenQuickPrompts: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val showSeparateMediaButtons = maxWidth >= 500.dp

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (attachedBitmap != null) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                bitmap = attachedBitmap.asImageBitmap(),
                                contentDescription = "点击查看大图预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onPreviewAttachedImage)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = onPreviewAttachedImage)
                            ) {
                                Text(
                                    text = "$attachedSourceLabel · 点击查看大图",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${attachedBitmap.width} × ${attachedBitmap.height} px",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hasCamera) {
                                IconButton(onClick = onTakePhoto) {
                                    Icon(
                                        imageVector = Icons.Outlined.PhotoCamera,
                                        contentDescription = "重新拍摄",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = onPickAlbum) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoLibrary,
                                    contentDescription = "更换相册图片",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = onRemoveImage) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "移除附加图片",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (inputText.isBlank()) {
                            val quickVisionPrompts = listOf(
                                "提取文字与公式" to "请精准提取图片中的全部文字与数学公式，并使用标准 Markdown 与 LaTeX 格式输出。",
                                "逐步解析题目" to "请识别图片中的题目，给出清晰的分步推导过程（公式用 LaTeX 排版）与最终结论。",
                                "总结图表要点" to "请分析这张图片或图表中的核心信息、关键数据与主要结论。"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                quickVisionPrompts.forEach { (label, prompt) ->
                                    Surface(
                                        onClick = { onInputChange(prompt) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onOpenQuickPrompts,
                        modifier = Modifier.testTag("quick_prompt_inject_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = "快速插入提示词模板",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }

                    if (showSeparateMediaButtons) {
                        if (hasCamera) {
                            IconButton(
                                onClick = onTakePhoto,
                                modifier = Modifier.testTag("take_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PhotoCamera,
                                    contentDescription = "拍摄照片",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(
                            onClick = onPickAlbum,
                            modifier = Modifier.testTag("pick_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = "从相册选择图片",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onOpenMediaSheet,
                            modifier = Modifier.testTag("pick_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                contentDescription = "拍照或从相册选择图片",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        placeholder = { Text("输入指令、拍照识图或注入模板...") },
                        maxLines = 5,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prompt_composer_input")
                    )

                    Spacer(Modifier.width(4.dp))

                    if (isStreaming) {
                        Surface(
                            onClick = onStop,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stop_streaming_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "停止流式生成",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    } else {
                        val canSend = inputText.isNotBlank() || attachedBitmap != null
                        Surface(
                            onClick = onSend,
                            enabled = canSend,
                            shape = CircleShape,
                            color = if (canSend) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_prompt_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "发送并流式调用",
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
