package teikengstudio.xmpro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt
import teikengstudio.xmpro.model.Track
import teikengstudio.xmpro.player.PlaybackMode
import teikengstudio.xmpro.ui.theme.ThemedContent

/**
 * Full-screen "now playing" page: artwork, transport controls, speed, sleep
 * timer and the play queue.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(
    state: UiState,
    positionMs: StateFlow<Long>,
    onDismiss: () -> Unit,
    onToggle: () -> Unit,
    onLocalResume: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSkip: (Long) -> Unit,
    onSeek: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onEffect: (teikengstudio.xmpro.player.OutputKind, teikengstudio.xmpro.player.EffectState) -> Unit = { _, _ -> },
    onFavorite: () -> Unit,
    onBookmark: () -> Unit,
    isFavorite: Boolean,
    onSleepTimer: (Int?) -> Unit,
    onSleepAtTrackEnd: () -> Unit = {},
    onVolume: (Float) -> Unit = {},
    onSelectQueue: (Int) -> Unit,
    onPlaybackMode: (PlaybackMode) -> Unit = {},
    onQueueRange: (Int?, Int?) -> Unit = { _, _ -> },
    onOpenAlbum: (String) -> Unit = {},
    onSkipTrim: (Boolean, Int, Int, String) -> Unit = { _, _, _, _ -> },
    onToggleDanmaku: () -> Unit = {},
    onDownload: (String?) -> Unit = {},
    commentsOpen: Boolean = false,
    commentsScope: String = "track",
    commentsHot: Boolean = true,
    comments: List<teikengstudio.xmpro.model.Comment> = emptyList(),
    commentsLoading: Boolean = false,
    commentsError: String? = null,
    commentsTotal: Int = 0,
    commentsHasMore: Boolean = false,
    onOpenComments: () -> Unit = {},
    onCloseComments: () -> Unit = {},
    onLoadMoreComments: () -> Unit = {},
    onRetryComments: () -> Unit = {},
    onSelectCommentsScope: (String) -> Unit = {},
    onSelectCommentsHot: (Boolean) -> Unit = {},
) {
    val track = state.playing
    androidx.compose.runtime.LaunchedEffect(state.playRequestedAt) {
        if (state.playRequestedAt > 0) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - state.playRequestedAt
            if (elapsed < 5000) android.util.Log.d("XMProStart", "player UI composed in ${elapsed}ms")
        }
    }
    val radio = track?.isRadio == true
    val live = track?.isLive == true
    val online = track != null && !track.isLocal && !radio
    val waiting = state.preparing || state.buffering
    var queueOpen by remember { mutableStateOf(false) }
    var timerOpen by remember { mutableStateOf(false) }
    var timerCustom by remember { mutableStateOf(false) }
    var timerCustomText by remember { mutableStateOf("") }
    var trimOpen by remember { mutableStateOf(false) }
    var speedOpen by remember { mutableStateOf(false) }
    var effectOpen by remember { mutableStateOf(false) }
    var downloadOpen by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(-1f) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val activeQueueIndex = remember(state.playing?.id, state.queue, state.queueIndex) {
        state.playing?.id?.let { id ->
            state.queue.indexOfFirst { it.id == id }
        }?.takeIf { it >= 0 } ?: state.queueIndex
    }
    val savedState = state.downloads.firstOrNull { it.id == track?.id }
    val effectPreset = teikengstudio.xmpro.player.EffectPreset.of(state.effectPreset)
    val effectActive = effectPreset != teikengstudio.xmpro.player.EffectPreset.Off
    val qualityLabel = when {
        radio -> if (live) "直播" else "回听"
        state.playingQuality == "本地文件" -> "本地"
        state.audioInfo.isNotEmpty() -> state.audioInfo.substringBefore(" · ")
        else -> ""
    }
    val surface = MaterialTheme.colorScheme.surface
    val ambientGlow = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
    val backgroundModifier = if (surface == Color.Black) {
        Modifier.background(Color.Black)
    } else {
        Modifier
            .background(surface)
            .background(
                Brush.verticalGradient(
                    0f to ambientGlow,
                    0.48f to Color.Transparent,
                ),
            )
    }

    BackHandler {
        when {
            queueOpen -> queueOpen = false
            timerOpen -> timerOpen = false
            trimOpen -> trimOpen = false
            speedOpen -> speedOpen = false
            effectOpen -> effectOpen = false
            downloadOpen -> downloadOpen = false
            else -> onDismiss()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .then(backgroundModifier)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        ThemedContent {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val viewportHeight = maxHeight
                val compact = maxHeight < 680.dp
                val controls = if (compact) 466.dp else 493.dp
                val coverSize = minOf(maxHeight - controls, maxWidth - 72.dp).coerceIn(132.dp, 288.dp)
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = viewportHeight)
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    // 1. Top bar: dismiss, audio quality/effect pill, offline download.
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription = "收起",
                                modifier = Modifier.size(28.dp),
                            )
                        }
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                onClick = { effectOpen = true },
                                shape = CircleShape,
                                color = if (effectActive) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                                },
                                contentColor = if (effectActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.GraphicEq,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (effectActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                    val effectText = if (effectActive) effectPreset.label else "音效"
                                    val badgeText = listOf(qualityLabel, effectText)
                                        .filter { it.isNotEmpty() }
                                        .joinToString(" · ")
                                    Text(
                                        badgeText,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (effectActive) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        val downloadDone = savedState?.state == teikengstudio.xmpro.download.DownloadState.DONE
                        val downloadFailed = savedState?.state == teikengstudio.xmpro.download.DownloadState.FAILED
                        val downloadLabel = when (savedState?.state) {
                            null -> "下载"
                            teikengstudio.xmpro.download.DownloadState.DONE -> "已下载"
                            teikengstudio.xmpro.download.DownloadState.FAILED -> "重试下载"
                            teikengstudio.xmpro.download.DownloadState.PAUSED -> "继续下载"
                            else -> "下载中"
                        }
                        if (!online) Spacer(Modifier.size(48.dp)) else IconButton(
                            onClick = { if (savedState == null) downloadOpen = true else onDownload(null) },
                            enabled = online && !downloadDone,
                        ) {
                            Icon(
                                imageVector = when (savedState?.state) {
                                    null -> Icons.Filled.FileDownload
                                    teikengstudio.xmpro.download.DownloadState.DONE -> Icons.Filled.DownloadDone
                                    teikengstudio.xmpro.download.DownloadState.FAILED -> Icons.Filled.Refresh
                                    else -> Icons.Filled.FileDownload
                                },
                                contentDescription = downloadLabel,
                                tint = when {
                                    downloadFailed -> MaterialTheme.colorScheme.error
                                    downloadDone -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                    savedState != null -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }

                    // 2. Hero artwork: responsive size, unified 24dp corners, gentle play/pause scale.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (compact) 6.dp else 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayerArtwork(
                            coverUrl = track?.coverUrl,
                            size = coverSize,
                            isPlaying = state.isPlaying,
                            trackKey = track?.number.orEmpty(),
                            danmakuComments = if (state.danmakuTrackNumber == track?.number) {
                                state.danmakuComments
                            } else {
                                emptyList()
                            },
                            danmakuEnabled = online && state.danmakuEnabled,
                        )
                    }

                    // 3. Lower control deck: metadata, seekbar, transport, volume, tools, queue.
                    Column(Modifier.fillMaxWidth()) {
                        // Episode metadata (left-aligned) + Favorite action on the right.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            ) {
                                Text(
                                    track?.title ?: "尚未选择声音",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Start,
                                )
                                val subtitle = listOfNotNull(
                                    track?.album?.takeIf { it.isNotEmpty() },
                                    track?.artist?.takeIf { it.isNotEmpty() },
                                ).joinToString(" · ")
                                if (subtitle.isNotEmpty()) {
                                    val albumKey = track?.albumKey?.takeIf { it.isNotEmpty() }
                                    Row(
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .then(
                                                if (albumKey != null) {
                                                    Modifier.clickable { onOpenAlbum(albumKey) }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            subtitle,
                                            modifier = Modifier.weight(1f, fill = false),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (albumKey != null) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (albumKey != null) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = "查看专辑",
                                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            if (online) IconButton(
                                onClick = onFavorite,
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) {
                                        Icons.Filled.Favorite
                                    } else {
                                        Icons.Filled.FavoriteBorder
                                    },
                                    contentDescription = if (isFavorite) "取消收藏" else "收藏",
                                    tint = when {
                                        isFavorite -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        val status = when {
                            state.playError != null -> state.playError + " · 点击重试"
                            state.checkingCloud -> "正在核对云端进度…"
                            state.preparing -> "正在准备音频…"
                            state.buffering -> "正在缓冲…"
                            state.audioInfo.isNotEmpty() -> "音轨 · " + state.audioInfo
                            state.restoredSession -> "点击播放, 从上次进度继续"
                            else -> ""
                        }
                        if (status.isNotEmpty()) Text(
                            status,
                            color = if (state.playError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp).then(
                                if (state.playError != null) Modifier.clickable(onClick = onToggle) else Modifier,
                            ),
                        )

                        if (state.cloudConflict) {
                            TextButton(onClick = onLocalResume) {
                                Text("使用本机记录 · " + formatDuration(state.deviceResumeMs / 1000.0))
                            }
                        }
                        // Playback progress slider + tabular timestamps.
                        val total = state.durationMs.coerceAtLeast(0)
                        val livePosition by positionMs.collectAsState()
                        val dragging = dragPosition >= 0f
                        val shown = if (dragging) dragPosition.toLong() else livePosition
                        if (!live) Slider(
                            value = if (total > 0) (shown.toFloat() / total).coerceIn(0f, 1f) else 0f,
                            onValueChange = { value ->
                                if (total > 0) dragPosition = value * total
                            },
                            onValueChangeFinished = {
                                if (dragPosition >= 0f) {
                                    onSeek(dragPosition.toLong())
                                    dragPosition = -1f
                                }
                            },
                            enabled = total > 0 && !state.preparing && state.playError == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        )
                        if (!live) Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                formatDuration(shown / 1000.0),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = if (dragging) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (dragging) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                formatDuration(total / 1000.0),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Primary transport controls with M3 expressive play/pause corner morph.
                        val playCorner by animateDpAsState(
                            targetValue = if (state.isPlaying) 18.dp else 29.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "playCorner",
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!live) IconButton(
                                onClick = { onSkip(-10_000) },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Replay10,
                                    contentDescription = "后退 10 秒",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            if (!radio) IconButton(
                                onClick = onPrevious,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    Icons.Filled.SkipPrevious,
                                    contentDescription = "上一集",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            FilledIconButton(
                                onClick = onToggle,
                                enabled = !waiting,
                                modifier = Modifier.size(58.dp),
                                shape = RoundedCornerShape(playCorner),
                            ) {
                                if (waiting) androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp,
                                ) else Icon(
                                    when {
                                        state.playError != null -> Icons.Filled.Refresh
                                        state.isPlaying -> Icons.Filled.Pause
                                        else -> Icons.Filled.PlayArrow
                                    },
                                    contentDescription = if (state.playError != null) "重试" else if (state.isPlaying) "暂停" else "播放",
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            if (!radio) IconButton(
                                onClick = onNext,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    Icons.Filled.SkipNext,
                                    contentDescription = "下一集",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            if (!live) IconButton(
                                onClick = { onSkip(30_000) },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Forward30,
                                    contentDescription = "前进 30 秒",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        // Unified 5-slot secondary toolbar: aligned M3 active pills and labels.
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!live) PlayerToolAction(
                                label = "倍速",
                                active = state.speed != 1f,
                                onClick = { speedOpen = true },
                                modifier = Modifier.weight(1f),
                            ) { contentColor ->
                                Text(
                                    speedChipLabel(state.speed),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            val timerActive = state.sleepAtMillis != null || state.sleepAtTrackEnd
                            PlayerToolAction(
                                label = when {
                                    state.sleepAtTrackEnd -> "播完停"
                                    state.sleepAtMillis != null -> "已定时"
                                    else -> "定时"
                                },
                                active = timerActive,
                                onClick = { timerOpen = true },
                                modifier = Modifier.weight(1f),
                            ) { contentColor ->
                                Icon(
                                    Icons.Filled.Timer,
                                    contentDescription = "定时关闭",
                                    tint = contentColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            // Tap opens the trim sheet; long press quick-toggles skip trim.
                            if (!radio) PlayerToolAction(
                                label = "跳过头尾",
                                active = state.skipTrimEnabled,
                                enabled = track != null,
                                onClick = { trimOpen = true },
                                onLongClick = {
                                    onSkipTrim(
                                        !state.skipTrimEnabled,
                                        state.introSkipSeconds,
                                        state.outroSkipSeconds,
                                        state.skipTrimMode,
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            ) { contentColor ->
                                Icon(
                                    if (state.skipTrimEnabled) {
                                        Icons.Filled.TaskAlt
                                    } else {
                                        Icons.Filled.SkipNext
                                    },
                                    contentDescription = "跳过头尾",
                                    tint = contentColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            // Tap toggles cover danmaku; long press opens the full comments sheet.
                            if (online) PlayerToolAction(
                                label = "弹幕",
                                active = state.danmakuEnabled,
                                onClick = onToggleDanmaku,
                                onLongClick = onOpenComments,
                                modifier = Modifier.weight(1f),
                            ) { contentColor ->
                                Icon(
                                    Icons.Filled.ChatBubbleOutline,
                                    contentDescription = "弹幕",
                                    tint = contentColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            if (!radio) PlayerToolAction(
                                label = "书签",
                                active = false,
                                enabled = track != null,
                                onClick = onBookmark,
                                modifier = Modifier.weight(1f),
                            ) { contentColor ->
                                Icon(
                                    Icons.Filled.BookmarkBorder,
                                    contentDescription = "书签",
                                    tint = contentColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        // Queue entry bar anchored at the bottom.
                        Spacer(Modifier.height(12.dp))
                        val queueSummary = when {
                            state.queue.isEmpty() -> "暂无剧集"
                            activeQueueIndex in state.queue.indices -> "第 ${activeQueueIndex + 1} / ${state.queue.size} 集"
                            else -> "共 ${state.queue.size} 集"
                        }
                        if (radio) {
                            TextButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
                                Text(if (live) "结束直播收听" else "结束回听")
                            }
                        } else Surface(
                            onClick = { queueOpen = true },
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(18.dp),
                                ),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "待播列表",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${state.playbackMode.label} · $queueSummary",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(if (compact) 6.dp else 14.dp))
                    }
                }
            }
        }
    }

    if (queueOpen) {
        var rangeOpen by remember { mutableStateOf(false) }
        val activeIndex = activeQueueIndex
        val initialIndex = if (state.queue.isNotEmpty() && activeIndex in state.queue.indices) {
            (activeIndex - 1).coerceAtLeast(0)
        } else {
            0
        }
        val queueListState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
        LaunchedEffect(state.queueFrom, state.queueTo) {
            val target = state.playing?.id?.let { id ->
                state.queue.indexOfFirst { it.id == id }
            }?.takeIf { it >= 0 } ?: 0
            queueListState.scrollToItem((target - 1).coerceAtLeast(0))
        }
        ModalBottomSheet(onDismissRequest = { queueOpen = false }, sheetState = sheetState) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (state.queueLoading) "播放列表 · 加载全部集数" else "播放列表",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                // Same slice picker as the album page, applied to the queue.
                Surface(
                    onClick = { rangeOpen = !rangeOpen },
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        if (state.queueFrom != null && state.queueTo != null) {
                            "${state.queueFrom}-${state.queueTo}"
                        } else {
                            "共 ${state.queue.size} 集"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                TextButton(onClick = onStop) { Text("清空") }
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    "播放模式",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PlaybackMode.entries.chunked(3).forEach { modes ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        modes.forEach { mode ->
                            FilterChip(
                                selected = state.playbackMode == mode,
                                onClick = { onPlaybackMode(mode) },
                                label = {
                                    Text(mode.label, maxLines = 1, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Text(
                    state.playbackMode.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            AnimatedVisibility(visible = rangeOpen) {
                val full = state.queueAll.ifEmpty { state.queue }
                Column(
                    Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    TierGrid(
                        total = full.size,
                        selectedStart = state.queueFrom,
                        selectedEnd = state.queueTo,
                        onPick = { tier ->
                            onQueueRange(tier.from, tier.to)
                            rangeOpen = false
                        },
                    )
                    TextButton(
                        onClick = {
                            onQueueRange(null, null)
                            rangeOpen = false
                        },
                        modifier = Modifier.padding(top = 4.dp),
                    ) { Text("显示全部") }
                }
            }
            LazyColumn(
                state = queueListState,
                modifier = Modifier.navigationBarsPadding(),
            ) {
                itemsIndexed(state.queue) { index, item ->
                    val active = index == activeIndex
                    Surface(
                        onClick = {
                            onSelectQueue(index)
                            queueOpen = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        // The tinted colour above matches no scheme role, so the
                        // content colour has to be supplied explicitly.
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 3.dp),
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (item.isLocal) AudioArtwork(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)))
                            else Cover(item.coverUrl, 42)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                            ) {
                                Text(
                                    item.title.ifEmpty { item.number },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                Text(
                                    listOfNotNull(
                                        item.album.takeIf { it.isNotEmpty() },
                                        formatDuration(item.duration),
                                    ).joinToString(" · "),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            if (active) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "正在播放",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (trimOpen) {
        ModalBottomSheet(
            onDismissRequest = { trimOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            TrimSheet(
                enabled = state.skipTrimEnabled,
                mode = state.skipTrimMode,
                intro = state.introSkipSeconds,
                outro = state.outroSkipSeconds,
                recommendedIntro = state.recommendedIntroSeconds,
                recommendedOutro = state.recommendedOutroSeconds,
                onChange = { on, head, tail, next -> onSkipTrim(on, head, tail, next) },
            )
        }
    }

    if (speedOpen) {
        SpeedSheet(
            speed = state.speed,
            onChange = onSpeedChange,
            onDismiss = { speedOpen = false },
        )
    }

    if (downloadOpen) {
        DownloadQualitySheet(
            onPick = { quality ->
                downloadOpen = false
                onDownload(quality)
            },
            onDismiss = { downloadOpen = false },
        )
    }

    if (effectOpen) {
        EffectSheet(
            outputs = state.outputs,
            onSave = onEffect,
            onDismiss = { effectOpen = false },
        )
    }

    if (commentsOpen) {
        CommentsSheet(
            total = commentsTotal,
            comments = comments,
            loading = commentsLoading,
            error = commentsError,
            hasMore = commentsHasMore,
            onLoadMore = onLoadMoreComments,
            onRetry = onRetryComments,
            onDismiss = onCloseComments,
            scope = commentsScope,
            canSwitchScope = !track?.albumKey.isNullOrEmpty(),
            onSelectScope = onSelectCommentsScope,
            hot = commentsHot,
            onSelectHot = onSelectCommentsHot,
        )
    }

    if (timerOpen) {
        val remaining = state.sleepAtMillis?.let { deadline ->
            ((deadline - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
        }
        AlertDialog(
            onDismissRequest = { timerOpen = false },
            title = { Text("定时关闭") },
            text = {
                Column {
                    Text(
                        when {
                            state.sleepAtTrackEnd -> "当前会在一集播完后停止播放。"
                            remaining != null -> "还有约 $remaining 分钟停止播放。"
                            else -> "到达时间后停止播放。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        15 to "15 分钟",
                        30 to "30 分钟",
                        45 to "45 分钟",
                        60 to "60 分钟",
                    ).forEach { (minutes, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onSleepTimer(minutes)
                                    timerOpen = false
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSleepAtTrackEnd()
                                timerOpen = false
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("本集播完后", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { timerCustom = !timerCustom }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("自定义分钟…", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (timerCustom) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = timerCustomText,
                                onValueChange = { input ->
                                    timerCustomText = input.filter(Char::isDigit).take(4)
                                },
                                singleLine = true,
                                placeholder = { Text("分钟") },
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    val minutes = timerCustomText.toIntOrNull() ?: 0
                                    if (minutes > 0) {
                                        onSleepTimer(minutes)
                                        timerCustomText = ""
                                        timerOpen = false
                                    }
                                },
                                enabled = (timerCustomText.toIntOrNull() ?: 0) > 0,
                            ) { Text("确定") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onSleepTimer(null)
                    timerOpen = false
                }) { Text("关闭定时") }
            },
            dismissButton = {
                TextButton(onClick = { timerOpen = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PlayerArtwork(
    coverUrl: String?,
    size: Dp,
    isPlaying: Boolean,
    trackKey: String = "",
    danmakuComments: List<teikengstudio.xmpro.model.Comment> = emptyList(),
    danmakuEnabled: Boolean = false,
) {
    val scale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.93f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "artworkScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (isPlaying) 18.dp else 8.dp,
        animationSpec = tween(durationMillis = 220),
        label = "artworkElevation",
    )
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation = elevation, shape = shape, clip = false)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AudioArtwork(Modifier.fillMaxSize())
        }
        CoverDanmakuOverlay(
            trackKey = trackKey,
            comments = danmakuComments,
            enabled = danmakuEnabled,
            isPlaying = isPlaying,
        )
    }
}

@Composable
private fun AudioArtwork(modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val waves = remember { listOf(0.14f, 0.32f, 0.62f, 0.37f, 0.84f, 1f, 0.48f, 0.68f, 0.27f, 0.44f, 0.15f) }
    androidx.compose.foundation.Canvas(
        modifier.background(Brush.linearGradient(listOf(scheme.primaryContainer, scheme.secondaryContainer))),
    ) {
        val unit = size.minDimension
        drawCircle(accent.copy(alpha = 0.06f), unit * 0.43f)
        drawCircle(accent.copy(alpha = 0.09f), unit * 0.34f)
        waves.forEachIndexed { index, height ->
            val x = center.x + (index - waves.size / 2) * unit * 0.046f
            val half = unit * 0.19f * height
            drawLine(
                accent, androidx.compose.ui.geometry.Offset(x, center.y - half),
                androidx.compose.ui.geometry.Offset(x, center.y + half),
                strokeWidth = unit * 0.026f, cap = androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
    }
}

/**
 * Picks the quality for one offline episode.
 *
 * Following the global setting is the default; the other three match the
 * settings page so the same words mean the same bitrates everywhere.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DownloadQualitySheet(onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Text(
                "下载音质",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            Text(
                "只影响这一集；批量下载仍使用播放设置里的音质。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            listOf(
                null to "跟随播放设置",
                "m4a_128" to "高清 · AAC 128k",
                "m4a_64" to "标准 · AAC 64k",
                "mp3_64" to "省流 · MP3 64k",
            ).forEach { (quality, label) ->
                androidx.compose.material3.Surface(
                    onClick = { onPick(quality) },
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PlayerToolAction(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    content: @Composable (contentColor: Color) -> Unit,
) {
    val contentColor = when {
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .alpha(if (enabled) 1f else 0.4f)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .widthIn(min = 48.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (active) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                )
                .padding(horizontal = 8.dp),
        ) {
            content(contentColor)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            color = if (active) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Compact preview used by tests/previews. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun QueueRow(track: Track, active: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp),
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    track.title.ifEmpty { track.number },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    formatDuration(track.duration),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (active) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = "正在播放",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** Head/tail trim editor: official Ximalaya recommended skip positions or manual seconds. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun TrimSheet(
    enabled: Boolean,
    mode: String,
    intro: Int,
    outro: Int,
    recommendedIntro: Int?,
    recommendedOutro: Int?,
    onChange: (Boolean, Int, Int, String) -> Unit,
) {
    val smart = mode == teikengstudio.xmpro.player.SmartSkip.MODE_SMART
    val hasRecommended = recommendedIntro != null || recommendedOutro != null
    val recHead = recommendedIntro ?: 0
    val recTail = recommendedOutro ?: 0
    Column(Modifier.padding(horizontal = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "跳过头尾",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.Switch(
                checked = enabled,
                onCheckedChange = { onChange(it, intro, outro, mode) },
            )
        }
        Text(
            if (smart) {
                "优先按喜马拉雅官方推荐的片头片尾位置自动跳过。"
            } else {
                "按固定秒数跳过每集开头与结尾，片尾到点后自动切下一集。"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(3.dp),
        ) {
            listOf(
                teikengstudio.xmpro.player.SmartSkip.MODE_SMART to "智能推荐",
                teikengstudio.xmpro.player.SmartSkip.MODE_MANUAL to "手动",
            ).forEach { (value, label) ->
                val active = mode == value
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                        )
                        .clickable { onChange(enabled, intro, outro, value) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        if (hasRecommended) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "已为你定位该专辑片头片尾",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "建议位置：片头 ${recHead}s · 片尾 ${recTail}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    if (!smart) {
                        Surface(
                            onClick = { onChange(true, recHead, recTail, mode) },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                "定位到建议位置",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        } else if (smart) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
            ) {
                Text(
                    "当前专辑暂无官方推荐位置，可切换为「手动」自定义秒数。",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }
        if (!smart) {
            TrimSlider(
                title = "片头",
                seconds = intro,
                enabled = enabled,
                onChange = { onChange(enabled, it, outro, mode) },
            )
            TrimSlider(
                title = "片尾",
                seconds = outro,
                enabled = enabled,
                onChange = { onChange(enabled, intro, it, mode) },
            )
        }
        TextButton(
            onClick = { onChange(false, intro, outro, mode) },
            modifier = Modifier.padding(bottom = 12.dp),
        ) {
            Text("关闭跳过头尾")
        }
    }
}

@Composable
private fun TrimSlider(
    title: String,
    seconds: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.weight(1f))
            Text(
                if (seconds == 0) {
                    "不跳过"
                } else {
                    "$seconds 秒"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = seconds.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = 0f..teikengstudio.xmpro.data.MAX_SKIP_SECONDS.toFloat(),
            enabled = enabled,
        )
    }
}

/** `1.0×`, or `1.25×` when the step is not a half. */
private fun speedChipLabel(value: Float): String {
    val text = if (value * 2f == kotlin.math.round(value * 2f)) "%.1f".format(value) else "%.2f".format(value)
    return "${text}×"
}
