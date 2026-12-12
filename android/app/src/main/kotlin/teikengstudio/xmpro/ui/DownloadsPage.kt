package teikengstudio.xmpro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import teikengstudio.xmpro.download.DownloadState
import teikengstudio.xmpro.download.DownloadTask
import teikengstudio.xmpro.model.Track

/** One book's share of the download list, in queue order. */
private class DownloadBook(
    val key: String,
    val title: String,
    val cover: String?,
    val tasks: List<DownloadTask>,
    /** Position of the book's newest task, so recent books sort first. */
    val latest: Int,
) {
    val done: List<DownloadTask> = tasks.filter { it.state == DownloadState.DONE }
    val pending: List<DownloadTask> = tasks.filter { it.state != DownloadState.DONE }
    val bytes: Long get() = done.sumOf { it.size }
    val working: Boolean get() = pending.any { it.isWorking }
}

private class Confirm(val title: String, val text: String, val action: String, val onConfirm: () -> Unit)

private val DownloadTask.size: Long get() = total.coerceAtLeast(received)

private val DownloadTask.isWorking: Boolean
    get() = state == DownloadState.RUNNING || state == DownloadState.QUEUED

private fun groupBooks(tasks: List<DownloadTask>): List<DownloadBook> {
    val groups = LinkedHashMap<String, MutableList<DownloadTask>>()
    val latest = HashMap<String, Int>()
    tasks.forEachIndexed { index, task ->
        val key = task.track.albumKey.ifEmpty { "album:${task.track.album}" }
        groups.getOrPut(key) { mutableListOf() }.add(task)
        latest[key] = index
    }
    return groups.map { (key, list) ->
        DownloadBook(
            key = key,
            title = list.firstNotNullOfOrNull { it.track.album.takeIf(String::isNotEmpty) } ?: "未知专辑",
            cover = list.firstNotNullOfOrNull { it.track.coverUrl },
            tasks = list,
            latest = latest[key] ?: 0,
        )
    }
}

/** Two tabs: finished books to open, and the unfinished queue grouped by book. */
@Composable
fun DownloadsPage(
    localTracks: List<Track>,
    importing: Boolean,
    onImport: (List<android.net.Uri>) -> Unit,
    onRemoveLocal: (Track) -> Unit,
    tasks: List<DownloadTask>,
    bottomInset: Dp,
    header: @Composable (title: String, onBack: () -> Unit) -> Unit,
    onExit: () -> Unit,
    onPlay: (Track) -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRemove: (String) -> Unit,
    onPauseMany: (List<String>) -> Unit,
    onResumeMany: (List<String>) -> Unit,
    onRemoveMany: (List<String>) -> Unit,
    onClearFinished: () -> Unit,
) {
    val books = remember(tasks) { groupBooks(tasks) }
    val finished = remember(books) { books.filter { it.done.isNotEmpty() }.sortedByDescending { it.latest } }
    val unfinished = remember(books) { books.filter { it.pending.isNotEmpty() } }

    var openKey by rememberSaveable { mutableStateOf<String?>(null) }
    // A book can sit in both tabs; remember which one it was opened from.
    var openQueued by rememberSaveable { mutableStateOf(false) }
    val openBook = openKey?.let { key -> (if (openQueued) unfinished else finished).firstOrNull { it.key == key } }
    // A book page left with no episodes has nothing to show; go back to the list.
    val vanished = openKey != null && openBook == null
    LaunchedEffect(vanished) { if (vanished) openKey = null }
    BackHandler(enabled = openKey != null) { openKey = null }

    val pagerState = rememberPagerState(
        initialPage = if (finished.isEmpty() && unfinished.isNotEmpty()) 1 else 0,
        pageCount = { 3 },
    )
    val shelfState = rememberLazyListState()
    val queueState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    val confirmCancel: (List<DownloadTask>, String) -> Unit = { list, label ->
        confirm = Confirm(
            title = "取消下载",
            text = "将取消$label${list.size} 集未完成的下载，已下载完成的集不受影响。",
            action = "取消下载",
            onConfirm = { onRemoveMany(list.map { it.id }) },
        )
    }

    Column(Modifier.fillMaxSize()) {
        header(openBook?.title ?: "下载") { if (openKey != null) openKey = null else onExit() }

        AnimatedContent(
            targetState = openKey,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = targetState != null
                (slideInHorizontally(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    initialOffsetX = { if (forward) it / 4 else -it / 8 },
                ) + fadeIn(tween(220))) togetherWith (
                    slideOutHorizontally(
                        animationSpec = tween(200),
                        targetOffsetX = { if (forward) -it / 10 else it / 4 },
                    ) + fadeOut(tween(150))
                    )
            },
            label = "downloadsBook",
        ) { key ->
            if (key == null) {
                Column(Modifier.fillMaxSize()) {
                    val pendingCount = unfinished.sumOf { it.pending.size }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PillChip(
                            selected = pagerState.currentPage == 0,
                            label = "已下载",
                            onClick = { scope.launch { pagerState.animateScrollToPage(0) } },
                        )
                        PillChip(
                            selected = pagerState.currentPage == 1,
                            label = if (pendingCount > 0) "下载中 $pendingCount" else "下载中",
                            onClick = { scope.launch { pagerState.animateScrollToPage(1) } },
                        )
                        PillChip(
                            selected = pagerState.currentPage == 2,
                            label = "本地",
                            onClick = { scope.launch { pagerState.animateScrollToPage(2) } },
                        )
                    }
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        if (page == 2) {
                            LocalAudioPage(localTracks, importing, bottomInset, onImport, onPlay, onRemoveLocal)
                        } else if (page == 0) {
                            ShelfTab(
                                books = finished,
                                state = shelfState,
                                bottomInset = bottomInset,
                                onOpen = {
                                    openQueued = false
                                    openKey = it.key
                                },
                                onClear = {
                                    val count = finished.sumOf { it.done.size }
                                    confirm = Confirm(
                                        title = "清空已下载",
                                        text = "将删除 ${finished.size} 本书共 $count 集的离线文件，下载中的任务不受影响。",
                                        action = "清空",
                                        onConfirm = onClearFinished,
                                    )
                                },
                            )
                        } else {
                            QueueTab(
                                books = unfinished,
                                state = queueState,
                                bottomInset = bottomInset,
                                onOpen = {
                                    openQueued = true
                                    openKey = it.key
                                },
                                onPauseMany = onPauseMany,
                                onResumeMany = onResumeMany,
                                onCancel = confirmCancel,
                            )
                        }
                    }
                }
            } else if (openQueued) {
                val book = unfinished.firstOrNull { it.key == key }
                if (book != null) {
                    QueueDetail(
                        book = book,
                        bottomInset = bottomInset,
                        onPause = onPause,
                        onResume = onResume,
                        onRemove = onRemove,
                        onPauseAll = { onPauseMany(book.pending.map { it.id }) },
                        onResumeAll = { onResumeMany(book.pending.map { it.id }) },
                        onCancel = { confirmCancel(book.pending, "《${book.title}》") },
                    )
                }
            } else {
                val book = finished.firstOrNull { it.key == key }
                if (book != null) {
                    BookDetail(
                        book = book,
                        bottomInset = bottomInset,
                        onPlay = onPlay,
                        onRemove = onRemove,
                        onRemoveBook = {
                            confirm = Confirm(
                                title = "删除本书",
                                text = "将删除《${book.title}》已下载的 ${book.done.size} 集离线文件。",
                                action = "删除",
                                onConfirm = { onRemoveMany(book.done.map { it.id }) },
                            )
                        },
                    )
                }
            }
        }
    }

    confirm?.let { pending ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(pending.title) },
            text = { Text(pending.text) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirm = null
                        pending.onConfirm()
                    },
                ) {
                    Text(pending.action)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ShelfTab(
    books: List<DownloadBook>,
    state: LazyListState,
    bottomInset: Dp,
    onOpen: (DownloadBook) -> Unit,
    onClear: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        if (books.isEmpty()) {
            item { EmptyHint("还没有已下载的内容") }
            return@LazyColumn
        }
        item(key = "summary") {
            SummaryRow(
                text = "${books.size} 本 · ${books.sumOf { it.done.size }} 集 · ${formatBytes(books.sumOf { it.bytes })}",
            ) {
                TextButton(onClick = onClear) { Text("清空") }
            }
        }
        items(books, key = { it.key }) { book ->
            Surface(
                onClick = { onOpen(book) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(book.cover, 56)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(
                            book.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${book.done.size} 集 · ${formatBytes(book.bytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                        if (book.pending.isNotEmpty()) {
                            Text(
                                "另有 ${book.pending.size} 集未完成",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 1.dp),
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTab(
    books: List<DownloadBook>,
    state: LazyListState,
    bottomInset: Dp,
    onOpen: (DownloadBook) -> Unit,
    onPauseMany: (List<String>) -> Unit,
    onResumeMany: (List<String>) -> Unit,
    onCancel: (List<DownloadTask>, String) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        if (books.isEmpty()) {
            item { EmptyHint("没有正在进行的下载") }
            return@LazyColumn
        }
        val pending = books.flatMap { it.pending }
        val working = pending.any { it.isWorking }
        val failed = pending.count { it.state == DownloadState.FAILED }
        item(key = "summary") {
            SummaryRow(
                text = buildString {
                    append("${pending.size} 集未完成")
                    if (failed > 0) append(" · $failed 集失败")
                },
            ) {
                TextButton(
                    onClick = {
                        val ids = pending.map { it.id }
                        if (working) onPauseMany(ids) else onResumeMany(ids)
                    },
                ) {
                    Text(if (working) "全部暂停" else "全部开始")
                }
                TextButton(onClick = { onCancel(pending, "全部 ") }) { Text("清空") }
            }
        }
        items(books, key = { it.key }) { book ->
            QueueBook(
                book = book,
                onOpen = { onOpen(book) },
                onPauseAll = { onPauseMany(book.pending.map { it.id }) },
                onResumeAll = { onResumeMany(book.pending.map { it.id }) },
                onCancel = { onCancel(book.pending, "《${book.title}》") },
            )
        }
    }
}

@Composable
private fun QueueBook(
    book: DownloadBook,
    onOpen: () -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(book.cover, 40)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    book.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "已下载 ${book.done.size}/${book.tasks.size} 集",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                LinearProgressIndicator(
                    progress = { book.done.size.toFloat() / book.tasks.size },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 5.dp)
                        .height(3.dp)
                        .clip(CircleShape),
                )
            }
            if (book.working) {
                IconButton(onClick = onPauseAll, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.Pause, contentDescription = "暂停本书下载", modifier = Modifier.size(20.dp))
                }
            } else {
                IconButton(onClick = onResumeAll, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "继续本书下载", modifier = Modifier.size(20.dp))
                }
            }
            IconButton(onClick = onCancel, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "取消本书下载",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
            )
        }
    }
}

@Composable
private fun QueueDetail(
    book: DownloadBook,
    bottomInset: Dp,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRemove: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onCancel: () -> Unit,
) {
    val failed = book.pending.count { it.state == DownloadState.FAILED }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        item(key = "summary") {
            SummaryRow(
                text = buildString {
                    append("已下载 ${book.done.size}/${book.tasks.size} 集")
                    if (failed > 0) append(" · $failed 集失败")
                },
            ) {
                TextButton(onClick = if (book.working) onPauseAll else onResumeAll) {
                    Text(if (book.working) "全部暂停" else "全部开始")
                }
                TextButton(onClick = onCancel) { Text("全部取消") }
            }
        }
        items(book.pending, key = { it.id }) { task ->
            DownloadRow(
                task = task,
                showAlbum = false,
                onPlay = {},
                onPause = { onPause(task.id) },
                onResume = { onResume(task.id) },
                onRemove = { onRemove(task.id) },
            )
        }
    }
}

@Composable
private fun BookDetail(
    book: DownloadBook,
    bottomInset: Dp,
    onPlay: (Track) -> Unit,
    onRemove: (String) -> Unit,
    onRemoveBook: () -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        item(key = "summary") {
            SummaryRow(
                text = buildString {
                    append("${book.done.size} 集 · ${formatBytes(book.bytes)}")
                    if (book.pending.isNotEmpty()) append(" · 另有 ${book.pending.size} 集未完成")
                },
            ) {
                TextButton(onClick = onRemoveBook) { Text("删除本书") }
            }
        }
        items(book.done, key = { it.id }) { task ->
            DownloadRow(
                task = task,
                showAlbum = false,
                onPlay = { onPlay(task.track) },
                onPause = {},
                onResume = {},
                onRemove = { onRemove(task.id) },
            )
        }
    }
}

@Composable
private fun SummaryRow(text: String, actions: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 60.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadRow(
    task: DownloadTask,
    showAlbum: Boolean,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        onClick = { if (task.state == DownloadState.DONE) onPlay() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showAlbum) Cover(task.track.coverUrl, 52)
            Column(Modifier.weight(1f).padding(start = if (showAlbum) 12.dp else 4.dp, end = 12.dp)) {
                Text(
                    task.track.title.ifEmpty { task.track.number },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        task.track.album.takeIf { showAlbum && it.isNotEmpty() },
                        when (task.state) {
                            DownloadState.DONE -> formatBytes(task.size)
                            DownloadState.RUNNING -> progressLabel(task)
                            DownloadState.QUEUED -> "等待下载"
                            DownloadState.PAUSED -> "已暂停"
                            DownloadState.FAILED -> task.error ?: "下载失败"
                        },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (task.state == DownloadState.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
                if (task.state == DownloadState.RUNNING || task.state == DownloadState.PAUSED) {
                    LinearProgressIndicator(
                        progress = { task.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(4.dp)
                            .clip(CircleShape),
                    )
                }
            }
            when (task.state) {
                DownloadState.DONE -> IconButton(onClick = onPlay, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = "播放离线音频",
                        modifier = Modifier.size(20.dp),
                    )
                }

                DownloadState.RUNNING, DownloadState.QUEUED -> IconButton(onClick = onPause, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Pause,
                        contentDescription = "暂停下载",
                        modifier = Modifier.size(20.dp),
                    )
                }

                else -> IconButton(onClick = onResume, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = if (task.state == DownloadState.FAILED) "重试" else "继续下载",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = "删除下载",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Small "已下载" chip shown next to an episode that plays from disk. */
@Composable
fun DownloadBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        ) {
            Icon(
                Icons.Filled.DownloadDone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(10.dp),
            )
            Spacer(Modifier.width(3.dp))
            Text(
                "已下载",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

private fun progressLabel(task: DownloadTask): String {
    val received = formatBytes(task.received)
    return if (task.total > 0) {
        "$received / ${formatBytes(task.total)}"
    } else {
        received
    }
}

/** Rounds to KB / MB / GB; download rows never need more precision than that. */
fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
