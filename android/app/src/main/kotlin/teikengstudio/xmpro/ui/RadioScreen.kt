package teikengstudio.xmpro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import teikengstudio.xmpro.api.*
import teikengstudio.xmpro.model.Track

@Composable
internal fun RadioScreen(
    directory: RadioDirectory,
    bottomInset: Dp,
    playerOpen: Boolean,
    onPlay: (Track) -> Unit,
    onExit: () -> Unit,
) {
    var filters by remember { mutableStateOf<RadioFilters?>(null) }
    var category by remember { mutableStateOf(RadioFilter()) }
    var region by remember { mutableStateOf(RadioFilter()) }
    var query by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    var station by remember { mutableStateOf<Station?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var loaded by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(emptyList<Station>()) }
    var fetching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    val scroll = rememberLazyListState()
    fun reset() { page = 1; refresh++ }
    LaunchedEffect(category, region, page, search, refresh) {
        fetching = true
        error = null
        try {
            if (page == 1) {
                list = emptyList()
                loaded = 0
                scroll.scrollToItem(0)
            }
            if (filters == null) filters = withContext(Dispatchers.IO) { directory.filters() }
            val result = withContext(Dispatchers.IO) { directory.page(category, region, page) }
            val all = (if (page == 1) result.items else list + result.items).toMutableList()
            var last = result
            while (search.isNotBlank() && last.more) {
                loaded = all.size
                last = withContext(Dispatchers.IO) { directory.page(category, region, last.page + 1) }
                check(last.total == result.total) { "电台目录有更新, 请重新搜索" }
                all.addAll(last.items)
            }
            check(all.distinctBy { it.id }.size == all.size) { "电台目录有重复, 请刷新" }
            loaded = all.size
            more = last.more
            list = all.filter { (it.name + " " + it.category + " " + it.program).contains(search, true) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            error = "电台目录加载不完整, 点击重试"
        } finally {
            fetching = false
        }
    }
    fun back() { if (station == null) onExit() else station = null }
    BackHandler(enabled = !playerOpen) { back() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
            Text(
                station?.name ?: "电台", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (station == null) TextButton(onClick = { reset() }) { Text("刷新") }
        }
        val current = station
        if (current != null) {
            SchedulePage(directory, current, bottomInset, onPlay)
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; if (it.isEmpty()) { search = ""; reset() } },
                singleLine = true, placeholder = { Text("搜索电台或节目") },
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { search = query.trim(); reset() }) { Text("搜索") }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterMenu("分类", category, filters?.categories.orEmpty()) { category = it; reset() }
            FilterMenu("地区", region, filters?.regions.orEmpty()) { region = it; reset() }
            Spacer(Modifier.weight(1f))
            Text(
                if (fetching) "已读取 $loaded 台" else if (search.isEmpty()) "$loaded 台" else "匹配 ${list.size} / $loaded 台",
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (fetching) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = bottomInset)) {
            items(list, key = { it.id }) { row ->
                ListItem(
                    modifier = Modifier.clickable { station = row },
                    headlineContent = { Text(row.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = {
                        Text(listOf(row.category, row.program).filter(String::isNotBlank).joinToString(" · "),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    leadingContent = { Cover(row.cover, 46) },
                    trailingContent = { TextButton(onClick = { onPlay(row.track()) }) { Text("直播") } },
                )
            }
            if (!fetching) item {
                when {
                    error != null -> TextButton(onClick = { refresh++ }, Modifier.fillMaxWidth()) { Text(error.orEmpty()) }
                    more -> TextButton(onClick = { page++ }, Modifier.fillMaxWidth()) { Text("加载更多电台") }
                    list.isEmpty() -> Text("当前筛选范围内没有匹配的电台", Modifier.padding(20.dp))
                }
            }
        }
    }
}

@Composable
private fun FilterMenu(label: String, current: RadioFilter, options: List<RadioFilter>, select: (RadioFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text((if (current == RadioFilter()) label else current.name) + " ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 350.dp)) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option.name) }, onClick = { open = false; select(option) })
            }
        }
    }
}

@Composable
private fun SchedulePage(directory: RadioDirectory, station: Station, bottomInset: Dp, onPlay: (Track) -> Unit) {
    var data by remember { mutableStateOf<RadioSchedule?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var day by rememberSaveable(station.id) { mutableIntStateOf(1) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(station.id, refresh) {
        failed = false
        try {
            data = withContext(Dispatchers.IO) { directory.schedule(station.id) }
            val fetched = System.currentTimeMillis()
            while (isActive) {
                delay(15_000)
                now = System.currentTimeMillis()
                if ((now + 28_800_000) / 86_400_000 != (fetched + 28_800_000) / 86_400_000 ||
                    data?.days?.get(1)?.any { it.end in (fetched + 1)..now } == true
                ) { refresh++; break }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        }
    }
    if (failed) {
        TextButton(onClick = { refresh++ }) { Text("节目单加载失败, 点击重试") }
        return
    }
    val schedule = data
    if (schedule == null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(schedule.station.cover, 60)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("正在直播", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
            Text(schedule.station.program.ifBlank { station.name }, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(enabled = schedule.live != null, onClick = { onPlay(schedule.station.track()) }) {
            Icon(Icons.Filled.PlayArrow, null)
            Text("直播")
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf("昨天", "今天", "明天").forEachIndexed { i, title ->
            FilterChip(day == i, onClick = { day = i }, label = { Text(title) })
        }
    }
    val rows = schedule.days[day]
    key(day) {
        val first = rows.indexOfFirst { now in it.start until it.end }.coerceAtLeast(0)
        LazyColumn(state = rememberLazyListState(first), contentPadding = PaddingValues(bottom = bottomInset)) {
            if (rows.isEmpty()) item { Text("当天暂无节目单", Modifier.padding(20.dp)) }
            items(rows, key = { it.start }) { slot ->
                val live = now in slot.start until slot.end
                val replay = slot.end <= now && slot.replay != null
                val action = when {
                    live -> "直播"
                    replay -> "回听"
                    now < slot.start -> "待播"
                    else -> "已结束"
                }
                ListItem(
                    modifier = Modifier.clickable(enabled = replay || live && schedule.live != null) {
                        onPlay(schedule.station.track(slot.takeIf { replay }))
                    },
                    leadingContent = { Text(slot.time, style = MaterialTheme.typography.labelLarge) },
                    headlineContent = { Text(slot.name) },
                    trailingContent = {
                        Text(action, color = if (replay || live) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                )
            }
        }
    }
}
