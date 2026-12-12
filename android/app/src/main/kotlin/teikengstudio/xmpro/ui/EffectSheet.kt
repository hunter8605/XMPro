package teikengstudio.xmpro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import teikengstudio.xmpro.player.EffectState
import teikengstudio.xmpro.player.OutputKind
import teikengstudio.xmpro.player.OutputState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import teikengstudio.xmpro.player.EffectPreset

/**
 * Sound preset picker modeled after Ximalaya's official card-list sound-effect sheet.
 *
 * Presets apply in real time (~20ms) via [teikengstudio.xmpro.player.HiSoundAudioProcessor].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectSheet(
    outputs: OutputState,
    onSave: (OutputKind, EffectState) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf(outputs.active) }
    var choosing by remember { mutableStateOf(false) }
    val profile = outputs.profile(editing)
    val current = profile.preset
    val strength = profile.strength
    fun onPreset(id: String) = onSave(editing, profile.copy(preset = EffectPreset.of(id)))
    fun onStrength(level: Int) = onSave(editing, profile.copy(strength = level))
    val selectable = EffectPreset.entries.filter { it != EffectPreset.Off }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "音效",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (current == EffectPreset.Off) "当前已关闭 · 共 ${selectable.size} 档实时 DSP 音效"
                        else "当前使用：${current.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (current == EffectPreset.Off) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (current != EffectPreset.Off) {
                    TextButton(onClick = { onPreset(EffectPreset.Off.id) }) {
                        Text("关闭音效")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    (if (outputs.confirmed) "正在输出 · " else "上次配置 · ") + outputs.active.label,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f),
                )
                androidx.compose.foundation.layout.Box {
                    TextButton(onClick = { choosing = true }) { Text("编辑 · " + editing.label + " ▾") }
                    androidx.compose.material3.DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                        OutputKind.entries.forEach { kind ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(kind.label + " · " + outputs.profile(kind).preset.label) },
                                onClick = { editing = kind; choosing = false },
                            )
                        }
                    }
                }
            }
            if (current != EffectPreset.Off) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("强度", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = strength / 100f,
                        onValueChange = { onStrength((it * 100).roundToInt()) },
                        steps = 0,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                    )
                    Text(
                        "$strength%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .padding(top = 8.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(selectable, key = { it.id }) { option ->
                    val active = option == current
                    Surface(
                        onClick = {
                            onPreset(if (active) EffectPreset.Off.id else option.id)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (active) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (active) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    option.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    option.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (active) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = if (active) {
                                    null
                                } else {
                                    BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                },
                            ) {
                                Text(
                                    if (active) "使用中" else "使用",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
