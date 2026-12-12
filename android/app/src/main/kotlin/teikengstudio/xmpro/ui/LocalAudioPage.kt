package teikengstudio.xmpro.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import teikengstudio.xmpro.model.Track

@Composable
internal fun LocalAudioPage(
    tracks: List<Track>,
    importing: Boolean,
    bottomInset: Dp,
    onImport: (List<Uri>) -> Unit,
    onPlay: (Track) -> Unit,
    onRemove: (Track) -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), onImport)
    var remove by remember { mutableStateOf<Track?>(null) }
    var search by remember { mutableStateOf("") }
    val albums = remember(tracks, search) {
        tracks.filter {
            it.title.contains(search, true) || it.album.contains(search, true) || it.artist.contains(search, true)
        }.groupBy { it.album }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${tracks.size} 首本地音频", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            FilledTonalButton(enabled = !importing, onClick = { picker.launch(arrayOf("audio/*")) }) {
                Text(if (importing) "正在导入…" else "导入音频")
            }
        }
        if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (tracks.isEmpty()) {
            Text(
                "可多选音频文件, 按专辑连续播放. 导入后保存在应用内, 不会移动原文件.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            OutlinedTextField(
                value = search, onValueChange = { search = it }, singleLine = true,
                placeholder = { Text("搜索标题, 专辑或作者") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset)) {
                if (albums.isEmpty()) item { Text("没有匹配的音频", Modifier.padding(16.dp)) }
                albums.forEach { (album, entries) ->
                    item(key = "album:$album") {
                        Text(
                            "$album · ${entries.size} 首",
                            modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp, end = 16.dp),
                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    items(entries, key = { it.id }) { track ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPlay(track) }.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.PlayArrow, "播放", tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOf(track.artist, formatDuration(track.duration)).filter { it.isNotEmpty() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(enabled = !importing, onClick = { remove = track }) {
                                Icon(Icons.Filled.DeleteOutline, "移除本地副本")
                            }
                        }
                    }
                }
            }
        }
    }
    remove?.let { track ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text("移除本地副本?") },
            text = { Text("将移除 ${track.title} 的应用内副本和进度, 保留原文件.") },
            confirmButton = { TextButton(onClick = { remove = null; onRemove(track) }) { Text("移除") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("取消") } },
        )
    }
}
