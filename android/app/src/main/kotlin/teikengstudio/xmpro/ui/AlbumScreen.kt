package teikengstudio.xmpro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import teikengstudio.xmpro.model.Track

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AlbumScreen(
    state: UiState,
    bottomInset: Dp,
    onBack: () -> Unit,
    onPlay: (Track) -> Unit,
    onResume: (Track, Long) -> Unit = { track, _ -> onPlay(track) },
    onSubscribe: (String, Boolean) -> Unit,
    onSelectRange: (Int?, Int?) -> Unit,
    onDownload: (List<Track>) -> Unit = {},
    onOpenComments: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)

    val page = state.album
    val album = page?.album
    val subscribed = album != null && state.subscriptions.any { it.album.id == album.id }
    var expandIntro by remember { mutableStateOf(false) }
    var rangeSheet by remember { mutableStateOf(false) }
    var confirmAll by remember { mutableStateOf(false) }
    // Only a finished file is "downloaded"; queued rows still show the entry.
    val downloaded = state.downloads
        .filter { it.state == teikengstudio.xmpro.download.DownloadState.DONE }
        .map { it.id }
        .toSet()
    val window = state.albumTracks()

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Text(
                album?.title ?: "专辑详情",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (album != null) {
                TextButton(
                    onClick = { onOpenComments(album.id) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Icon(
                        Icons.Filled.ChatBubbleOutline,
                        contentDescription = "全书评论",
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("书评", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (state.albumLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(2.dp)
                    .clip(CircleShape),
            )
        }
        state.albumError?.let {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }

        if (page != null && album != null) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 4.dp, bottom = bottomInset),
            ) {
                item(key = "album-hero") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.Top) {
                                Cover(
                                    url = album.coverUrl ?: page.tracks.firstOrNull()?.coverUrl,
                                    size = 96,
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 14.dp),
                                ) {
                                    Text(
                                        album.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        listOfNotNull(
                                            album.artist.takeIf { it.isNotEmpty() },
                                            "共 ${page.total.coerceAtLeast(album.total)} 集",
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                    if (album.intro.isNotEmpty()) {
                                        Text(
                                            album.intro,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = if (expandIntro) 12 else 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp)
                                                .clickable { expandIntro = !expandIntro },
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.padding(top = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // The cloud history knows the last episode of this
                                // album, so the button resumes it instead of always
                                // restarting from episode one.
                                val resume = state.albumResume
                                val resumeLabel = resume?.let { record ->
                                    val ordinal = record.track.orderNo
                                        ?: record.track.episode
                                        ?: teikengstudio.xmpro.model.episodeHint(record.track.title)
                                    if (ordinal != null) "继续播放 第 $ordinal 集" else "继续播放"
                                }
                                Button(
                                    onClick = {
                                        if (resume != null) {
                                            onResume(
                                                resume.track,
                                                (resume.positionSeconds * 1000).toLong(),
                                            )
                                        } else {
                                            page.tracks.firstOrNull()?.let(onPlay)
                                        }
                                    },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        resumeLabel ?: "播放第 1 集",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { confirmAll = true },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.FileDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        "下载",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                }
                                if (subscribed) {
                                    OutlinedButton(
                                        onClick = { onSubscribe(album.id, false) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "已订阅",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { onSubscribe(album.id, true) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "订阅",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "episodes-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(4.dp)
                                .height(15.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "剧集列表",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "(共 ${page.total.coerceAtLeast(page.tracks.size)} 集)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.weight(1f))
                        // Long serials page 200 at a time; the range picker both
                        // filters and fetches so 900..1000 is reachable.
                        Surface(
                            onClick = { rangeSheet = true },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Filled.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (state.albumRangeStart != null) {
                                        "${state.albumRangeStart}-${state.albumRangeEnd}"
                                    } else {
                                        "选集区间"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                items(window, key = { track -> track.id }) { track ->
                    val active = state.playing?.id == track.id
                    val order = track.orderNo ?: (page.tracks.indexOf(track) + 1)
                    Surface(
                        onClick = { onPlay(track) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.width(34.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) {
                                    Icon(
                                        Icons.Filled.GraphicEq,
                                        contentDescription = "正在播放",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Text(
                                        "%02d".format(order),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                            ) {
                                Text(
                                    track.title.ifEmpty { track.number },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    formatDuration(track.duration),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                            val saved = track.id in downloaded
                            val queued = state.downloads.any { it.id == track.id }
                            IconButton(
                                onClick = { if (!queued) onDownload(listOf(track)) },
                                enabled = !queued,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    if (saved) Icons.Filled.DownloadDone else Icons.Filled.FileDownload,
                                    contentDescription = if (saved) "已下载" else "下载本集",
                                    tint = if (saved) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            FilledTonalIconButton(
                                onClick = { onPlay(track) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "播放",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (confirmAll) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { confirmAll = false },
                    title = { Text("下载整本") },
                    text = {
                        val count = window.count { it.id !in downloaded }
                        Text(
                            if (count == 0) {
                                "这本专辑的剧集都已加入下载。"
                            } else {
                                "将把当前列表里的 $count 集加入下载队列，全部完成前会一直显示在「我的 · 下载」里。"
                            },
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmAll = false
                                onDownload(window.filterNot { it.id in downloaded })
                            },
                            enabled = window.any { it.id !in downloaded },
                        ) {
                            Text("开始下载")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmAll = false }) { Text("取消") }
                    },
                )
            }

            if (rangeSheet) {
                val total = page.total.coerceAtLeast(page.tracks.size)
                ModalBottomSheet(
                    onDismissRequest = { rangeSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                ) {
                    // A long serial has dozens of slices; keep the footer reachable.
                    Column(
                        Modifier
                            .heightIn(max = 560.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                    RangePicker(
                        total = total,
                        currentStart = state.albumRangeStart,
                        currentEnd = state.albumRangeEnd,
                        busy = state.albumRangeBusy,
                        onApply = { start, end ->
                            rangeSheet = false
                            onSelectRange(start, end)
                        },
                    )
                    }
                }
            }
        } else if (!state.albumLoading && state.albumError == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("选择专辑查看内容", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Episode window picker: type a start/end pair or tap a quick segment. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun RangePicker(
    total: Int,
    currentStart: Int?,
    currentEnd: Int?,
    busy: Boolean,
    onApply: (Int?, Int?) -> Unit,
) {
    var startText by rememberSaveable { mutableStateOf(currentStart?.toString() ?: "") }
    var endText by rememberSaveable { mutableStateOf(currentEnd?.toString() ?: "") }
    val start = startText.trim().toIntOrNull()
    val end = endText.trim().toIntOrNull()
    val invalid = (start != null && end != null && start > end) ||
        (start != null && start > total) ||
        (end != null && end > total)

    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(
            "选集区间",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "共 $total 集，点一段只看这一段",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
        TierGrid(
            total = total,
            selectedStart = currentStart,
            selectedEnd = currentEnd,
            enabled = !busy,
            modifier = Modifier.padding(top = 14.dp),
            onPick = { tier -> onApply(tier.from, tier.to) },
        )
        Text(
            "或手动输入",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp, bottom = 2.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = startText,
                onValueChange = { input -> startText = input.filter { it.isDigit() }.take(5) },
                label = { Text("起始集") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            Text("至", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = endText,
                onValueChange = { input -> endText = input.filter { it.isDigit() }.take(5) },
                label = { Text("结束集") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        if (invalid) {
            Text(
                "请填写 1 到 $total 之间的集数，且起始不大于结束",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 18.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { onApply(null, null) }) { Text("显示全部") }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onApply(start, end) },
                enabled = !busy && !invalid && start != null && end != null,
            ) {
                if (busy) {
                    Text("加载中…")
                } else if (start != null && end != null) {
                    Text("查看 $start-$end 集")
                } else {
                    Text("查看")
                }
            }
        }
    }
}
