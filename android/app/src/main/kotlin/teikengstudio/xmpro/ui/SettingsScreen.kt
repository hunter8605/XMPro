package teikengstudio.xmpro.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import teikengstudio.xmpro.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import teikengstudio.xmpro.data.AccountSummary
import teikengstudio.xmpro.ui.theme.SeedPresets

private enum class SettingsPage { Root, Account, Playback, Downloads, Appearance, Backup, About }

/**
 * Release notes as headings plus bullets.
 *
 * Long notes scroll inside a capped box so the dialog never grows past the
 * screen and hides its own buttons.
 */
@Composable
private fun ReleaseNotesBody(notes: ReleaseNotes) {
    Column(
        Modifier
            .padding(top = 10.dp)
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        notes.sections.forEach { section ->
            if (section.title.isNotEmpty()) {
                Text(
                    section.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            section.items.forEach { item ->
                Row(Modifier.padding(vertical = 1.dp)) {
                    Text(
                        "·",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        item,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
    }
}

/**
 * Start-up update offer: download in place, then hand over to the installer.
 *
 * The same download path as the about page is used, so the SHA-256 check and the
 * progress reporting stay in one place.
 */
@Composable
fun UpdatePromptDialog(
    tag: String,
    progress: Int,
    ready: Boolean,
    notes: String?,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val downloading = progress in 0..99 && !ready
    val parsed = remember(notes) { ReleaseNotes.parse(notes) }
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null) },
        title = { Text("发现新版本 $tag") },
        text = {
            Column {
                Text(
                    when {
                        ready -> "安装包已下载并通过校验。"
                        downloading -> "正在下载安装包…"
                        parsed.isEmpty -> "可以下载并安装这个版本。"
                        // The notes speak for themselves once downloading starts.
                        else -> "本次更新的内容："
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (!downloading && !parsed.isEmpty) {
                    ReleaseNotesBody(parsed)
                }
                if (downloading) {
                    LinearProgressIndicator(
                        progress = { (progress.coerceAtLeast(0) / 100f) },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                    Text(
                        if (progress < 0) "下载中…" else "$progress%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            when {
                ready -> TextButton(onClick = onInstall) { Text("安装") }
                downloading -> TextButton(onClick = {}, enabled = false) { Text("下载中") }
                else -> TextButton(onClick = onDownload) { Text("立即更新") }
            }
        },
        dismissButton = {
            if (!ready) {
                TextButton(onClick = onDismiss, enabled = !downloading) { Text("稍后") }
            }
        },
    )
}

/**
 * "我的" tab: the personal summary on top, then one page per topic. Every page
 * keeps the same rounded card grouping so the whole tab reads as one surface.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: UiState,
    bottomInset: Dp,
    themeMode: String,
    oledBlack: Boolean,
    onSignIn: (String) -> Unit,
    onSignOut: () -> Unit,
    onThemeMode: (String) -> Unit,
    onOledBlack: (Boolean) -> Unit,
    onSetPrimary: (String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onCopyCookie: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onQueryQuota: (String) -> Unit,
    onClaimOnce: (String) -> Unit,
    onAutoClaim: (Boolean) -> Unit,
    onResumeRewards: (String) -> Unit,
    onSyncProfile: () -> Unit,
    onRenameAccount: (String, String) -> Unit,
    onQuality: (String) -> Unit,
    onEffect: (String) -> Unit = {},
    onEffectStrength: (Int) -> Unit = {},
    onSkipTrim: (Boolean, Int, Int, String) -> Unit,
    onDanmakuEnabled: (Boolean) -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onMirror: (String) -> Unit = {},
    onAutoCheckUpdate: (Boolean) -> Unit = {},
    onOpenLink: (String) -> Unit = {},
    onDismissUpdate: () -> Unit = {},
    onDynamicColor: (Boolean) -> Unit,
    onSeedColor: (Int) -> Unit,
    onOpenSocial: (String) -> Unit,
    onPauseDownload: (String) -> Unit = {},
    onResumeDownload: (String) -> Unit = {},
    onRemoveDownload: (String) -> Unit = {},
    onPauseDownloads: (List<String>) -> Unit = {},
    onResumeDownloads: (List<String>) -> Unit = {},
    onRemoveDownloads: (List<String>) -> Unit = {},
    onClearDownloads: () -> Unit = {},
    onImportAudio: (List<android.net.Uri>) -> Unit = {},
    onRemoveLocal: (teikengstudio.xmpro.model.Track) -> Unit = {},
    onPlayDownload: (teikengstudio.xmpro.model.Track) -> Unit = {},
    onCloseSocial: () -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onExportBackup: (android.net.Uri, Boolean) -> Unit,
    onImportBackup: (android.net.Uri) -> Unit,
    smsLogin: SmsLoginCallbacks,
) {
    var page by remember { mutableStateOf(SettingsPage.Root) }
    var showCookie by remember { mutableStateOf(false) }
    var showSms by remember { mutableStateOf(false) }
    var showEffectSheet by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    val current = state.accounts.firstOrNull { it.active }
        ?: state.accounts.firstOrNull { it.primary }
        ?: state.accounts.firstOrNull()

    BackHandler(enabled = page != SettingsPage.Root) { page = SettingsPage.Root }

    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    val isOled = isDark && oledBlack
    val topGlowPrimary = scheme.primaryContainer.copy(
        alpha = when {
            isOled -> 0.10f
            isDark -> 0.20f
            else -> 0.34f
        },
    )
    val topGlowTertiary = scheme.tertiaryContainer.copy(
        alpha = when {
            isOled -> 0.05f
            isDark -> 0.12f
            else -> 0.22f
        },
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .drawBehind {
                // Soft ambient radial glow behind translucent glass surfaces so
                // cards read as frosted material rather than flat grey blocks.
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlowPrimary, Color.Transparent),
                        center = Offset(size.width * 0.18f, size.height * 0.04f),
                        radius = size.width * 0.95f,
                    ),
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlowTertiary, Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.width * 0.78f,
                    ),
                )
            },
    ) {
        AnimatedContent(
            targetState = page,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
            transitionSpec = {
                val enteringSubpage = targetState != SettingsPage.Root
                if (enteringSubpage) {
                    (slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        initialOffsetX = { it / 4 },
                    ) + fadeIn(tween(220))) togetherWith (
                        slideOutHorizontally(
                            animationSpec = tween(200),
                            targetOffsetX = { -it / 10 },
                        ) + fadeOut(tween(150)) + scaleOut(
                            targetScale = 0.97f,
                            animationSpec = tween(200),
                        )
                        )
                } else {
                    (slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        initialOffsetX = { -it / 8 },
                    ) + fadeIn(tween(220)) + scaleIn(
                        initialScale = 0.97f,
                        animationSpec = tween(220),
                    )) togetherWith (
                        slideOutHorizontally(
                            animationSpec = tween(190),
                            targetOffsetX = { it / 4 },
                        ) + fadeOut(tween(140))
                        )
                }
            },
            label = "settingsPageTransition",
        ) { activePage ->
            Column(Modifier.fillMaxSize()) {
                when (activePage) {
                    SettingsPage.Root -> SettingsRoot(
                        state = state,
                        current = current,
                        themeMode = themeMode,
                        bottomInset = bottomInset,
                        onNavigate = { page = it },
                        onQueryQuota = onQueryQuota,
                        onClaimOnce = onClaimOnce,
                        onAutoClaim = onAutoClaim,
                        onSwitchAccount = onSwitchAccount,
                        onCopyCookie = onCopyCookie,
                        onOpenSocial = onOpenSocial,
                        onAddCookie = { showCookie = true },
                        onAddSms = { showSms = true },
                    )

                    SettingsPage.Account -> {
                        PageHeader("账号与听时", onBack = { page = SettingsPage.Root })
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp),
                        ) {
                            AccountContent(
                                state = state,
                                current = current,
                                onSignOut = onSignOut,
                                onSetPrimary = onSetPrimary,
                                onSwitchAccount = onSwitchAccount,
                                onCopyCookie = onCopyCookie,
                                onRemoveAccount = onRemoveAccount,
                                onQueryQuota = onQueryQuota,
                                onResumeRewards = onResumeRewards,
                                onAutoClaim = onAutoClaim,
                                onSyncProfile = onSyncProfile,
                                onRename = { renameTarget = it },
                                onAddCookie = { showCookie = true },
                                onAddSms = { showSms = true },
                            )
                            Spacer(Modifier.height(bottomInset))
                        }
                    }

                    SettingsPage.Playback -> {
                        PageHeader("播放设置", onBack = { page = SettingsPage.Root })
                        val smart = state.skipTrimMode == teikengstudio.xmpro.player.SmartSkip.MODE_SMART
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp),
                        ) {
                            SettingsGroup {
                                GroupTitle("音质")
                                ChoiceRow(
                                    options = listOf(
                                        "auto" to "自动",
                                        "m4a_128" to "高清",
                                        "m4a_64" to "标准",
                                        "mp3_64" to "省流",
                                        "mp3_32" to "流畅",
                                    ),
                                    selected = state.quality,
                                    onSelect = onQuality,
                                )
                                Text(
                                    "高清优先使用 AAC 128k；会员/听时权限不足时回落到可用码率。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                )
                            }
                            SettingsGroup {
                                val activeEffect = teikengstudio.xmpro.player.EffectPreset.of(state.effectPreset)
                                GroupTitle("音效")
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showEffectSheet = true }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            activeEffect.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            activeEffect.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                    Text(
                                        "选择全部 ${teikengstudio.xmpro.player.EffectPreset.entries.size - 1} 档",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(end = 4.dp),
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (activeEffect != teikengstudio.xmpro.player.EffectPreset.Off) {
                                    GroupDivider()
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("强度", style = MaterialTheme.typography.bodyMedium)
                                        Slider(
                                            value = state.effectStrength / 100f,
                                            onValueChange = { onEffectStrength((it * 100).roundToInt()) },
                                            steps = 0,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(horizontal = 12.dp),
                                        )
                                        Text(
                                            "${state.effectStrength}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            SettingsGroup {
                                SettingSwitchRow(
                                    title = "跳过头尾",
                                    subtitle = if (smart) {
                                        "优先按喜马拉雅官方推荐位置自动跳过片头片尾"
                                    } else {
                                        "按固定秒数跳过开头与结尾"
                                    },
                                    checked = state.skipTrimEnabled,
                                    onCheckedChange = {
                                        onSkipTrim(it, state.introSkipSeconds, state.outroSkipSeconds, state.skipTrimMode)
                                    },
                                )
                                if (state.skipTrimEnabled) {
                                    GroupDivider()
                                    ChoiceRow(
                                        options = listOf(
                                            teikengstudio.xmpro.player.SmartSkip.MODE_SMART to "智能",
                                            teikengstudio.xmpro.player.SmartSkip.MODE_MANUAL to "手动",
                                        ),
                                        selected = state.skipTrimMode,
                                        onSelect = {
                                            onSkipTrim(true, state.introSkipSeconds, state.outroSkipSeconds, it)
                                        },
                                    )
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                            if (state.skipTrimEnabled && !smart) {
                                SettingsGroup {
                                    SkipSlider(
                                        title = "片头",
                                        seconds = state.introSkipSeconds,
                                        onValueChange = {
                                            onSkipTrim(true, it, state.outroSkipSeconds, state.skipTrimMode)
                                        },
                                    )
                                    GroupDivider()
                                    SkipSlider(
                                        title = "片尾",
                                        seconds = state.outroSkipSeconds,
                                        onValueChange = {
                                            onSkipTrim(true, state.introSkipSeconds, it, state.skipTrimMode)
                                        },
                                    )
                                    Text(
                                        "每集起播时自动跳过片头，临近片尾剩余时长时自动切下一集。",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    )
                                }
                            }
                            SettingsGroup {
                                SettingSwitchRow(
                                    title = "封面评论弹幕",
                                    subtitle = "播放页封面以弹幕形式飘过当前单集评论",
                                    checked = state.danmakuEnabled,
                                    onCheckedChange = onDanmakuEnabled,
                                )
                            }
                            Spacer(Modifier.height(bottomInset))
                        }
                    }

                    SettingsPage.Downloads -> DownloadsPage(
                        tasks = state.downloads,
                        localTracks = state.localTracks,
                        importing = state.importingAudio,
                        onImport = onImportAudio,
                        onRemoveLocal = onRemoveLocal,
                        bottomInset = bottomInset,
                        header = { title, onBack -> PageHeader(title, onBack = onBack) },
                        onExit = { page = SettingsPage.Root },
                        onPlay = onPlayDownload,
                        onPause = onPauseDownload,
                        onResume = onResumeDownload,
                        onRemove = onRemoveDownload,
                        onPauseMany = onPauseDownloads,
                        onResumeMany = onResumeDownloads,
                        onRemoveMany = onRemoveDownloads,
                        onClearFinished = onClearDownloads,
                    )

                    SettingsPage.Appearance -> {
                        PageHeader("外观", onBack = { page = SettingsPage.Root })
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp),
                        ) {
                            SettingsGroup {
                                GroupTitle("主题模式")
                                ChoiceRow(
                                    options = listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色"),
                                    selected = themeMode,
                                    onSelect = onThemeMode,
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            SettingsGroup {
                                SettingSwitchRow(
                                    title = "动态取色",
                                    subtitle = "使用系统壁纸配色（Android 12 及以上）",
                                    checked = state.dynamicColor,
                                    onCheckedChange = onDynamicColor,
                                )
                                GroupDivider()
                                SettingSwitchRow(
                                    title = "OLED 纯黑",
                                    subtitle = "暗色模式下使用纯黑背景",
                                    checked = oledBlack,
                                    onCheckedChange = onOledBlack,
                                )
                            }
                            SettingsGroup {
                                GroupTitle("预设主题")
                                SeedSwatches(
                                    selected = state.seedColor,
                                    enabled = !state.dynamicColor,
                                    onSelect = onSeedColor,
                                )
                            }
                            Spacer(Modifier.height(bottomInset))
                        }
                    }

                    SettingsPage.Backup -> {
                        PageHeader("备份与恢复", onBack = { page = SettingsPage.Root })
                        BackupPage(
                            bottomInset = bottomInset,
                            onExport = onExportBackup,
                            onImport = onImportBackup,
                        )
                    }

                    SettingsPage.About -> {
                        PageHeader("关于", onBack = { page = SettingsPage.Root })
                        AboutPage(
                            state = state,
                            bottomInset = bottomInset,
                            onCheckUpdate = onCheckUpdate,
                            onDownloadUpdate = onDownloadUpdate,
                            onInstallUpdate = onInstallUpdate,
                            onMirror = onMirror,
                            onAutoCheckUpdate = onAutoCheckUpdate,
                            onOpenLink = onOpenLink,
                            onDismissResult = onDismissUpdate,
                        )
                    }
                }
            }
        }
    }

    state.socialKind?.let { kind ->
        SocialSheet(
            kind = kind,
            state = state,
            onDismiss = onCloseSocial,
            onOpenUser = onOpenUser,
            onOpenAlbum = onOpenAlbum,
        )
    }

    renameTarget?.let { identity ->
        RenameDialog(
            initial = state.accounts.firstOrNull { it.identity == identity }?.nickname ?: "",
            onDismiss = { renameTarget = null },
            onConfirm = {
                onRenameAccount(identity, it)
                renameTarget = null
            },
        )
    }
    if (showEffectSheet) {
        EffectSheet(
            preset = state.effectPreset,
            strength = state.effectStrength,
            onPreset = onEffect,
            onStrength = onEffectStrength,
            onDismiss = { showEffectSheet = false },
        )
    }

    if (showCookie) {
        CookieDialog(
            onDismiss = { showCookie = false },
            onConfirm = {
                onSignIn(it)
                showCookie = false
                page = SettingsPage.Account
            },
        )
    }
    if (showSms) {
        SmsLoginDialog(
            callbacks = smsLogin,
            onDismiss = { showSms = false },
            onSignedIn = {
                showSms = false
                page = SettingsPage.Account
            },
        )
    }
}

@Composable
private fun SettingsRoot(
    state: UiState,
    current: AccountSummary?,
    themeMode: String,
    bottomInset: Dp,
    onNavigate: (SettingsPage) -> Unit,
    onQueryQuota: (String) -> Unit,
    onClaimOnce: (String) -> Unit,
    onAutoClaim: (Boolean) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onCopyCookie: (String) -> Unit,
    onOpenSocial: (String) -> Unit,
    onAddCookie: () -> Unit,
    onAddSms: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        Text(
            "我的",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 6.dp, top = 16.dp, bottom = 10.dp),
        )
        SettingsGroup(elevated = true) {
            ProfileHeader(
                state = state,
                account = current,
                onQueryQuota = onQueryQuota,
                onClaimOnce = onClaimOnce,
                onAutoClaim = onAutoClaim,
                onSwitchAccount = onSwitchAccount,
                onCopyCookie = onCopyCookie,
                onOpenSocial = onOpenSocial,
                onAddCookie = onAddCookie,
                onAddSms = onAddSms,
            )
        }
        SettingsSectionLabel("账号与媒体")
        SettingsGroup {
            SettingsRow(
                title = "账号与听时",
                subtitle = if (current == null) "未登录" else "多账号、听时领取与登录方式",
                icon = Icons.Filled.Person,
                accent = scheme.primary,
                onClick = { onNavigate(SettingsPage.Account) },
            )
            InsetGroupDivider()
            SettingsRow(
                title = "播放设置",
                subtitle = "音质 · 音效 · 跳过头尾",
                icon = Icons.Filled.PlayCircleOutline,
                accent = scheme.tertiary,
                onClick = { onNavigate(SettingsPage.Playback) },
            )
            InsetGroupDivider()
            SettingsRow(
                title = "下载与本地音频",
                subtitle = if (state.downloads.isEmpty()) {
                    "管理离线剧集, 导入手机音频"
                } else {
                    "已下载 ${state.downloads.count { it.state == teikengstudio.xmpro.download.DownloadState.DONE }} 集 · " +
                        formatBytes(state.downloads.sumOf { it.total.coerceAtLeast(it.received) })
                },
                icon = Icons.Filled.FileDownload,
                accent = scheme.secondary,
                onClick = { onNavigate(SettingsPage.Downloads) },
            )
        }
        SettingsSectionLabel("偏好与系统")
        SettingsGroup {
            SettingsRow(
                title = "外观",
                subtitle = themeLabel(themeMode),
                icon = Icons.Filled.Palette,
                accent = scheme.primary,
                onClick = { onNavigate(SettingsPage.Appearance) },
            )
            InsetGroupDivider()
            SettingsRow(
                title = "备份与恢复",
                subtitle = "导出订阅、书签与登录信息",
                icon = Icons.Filled.SaveAlt,
                accent = scheme.secondary,
                onClick = { onNavigate(SettingsPage.Backup) },
            )
            InsetGroupDivider()
            SettingsRow(
                title = "关于",
                subtitle = "版本信息与更新",
                icon = Icons.Filled.Info,
                accent = scheme.tertiary,
                onClick = { onNavigate(SettingsPage.About) },
            )
        }
        Spacer(Modifier.height(bottomInset))
    }
}

@Composable
private fun ProfileHeader(
    state: UiState,
    account: AccountSummary?,
    onQueryQuota: (String) -> Unit,
    onClaimOnce: (String) -> Unit,
    onAutoClaim: (Boolean) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onCopyCookie: (String) -> Unit,
    onOpenSocial: (String) -> Unit,
    onAddCookie: () -> Unit,
    onAddSms: () -> Unit,
) {
    var switchOpen by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f

    Column(Modifier.fillMaxWidth().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = !state.accountBusy) { switchOpen = true }
                    .padding(vertical = 2.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    scheme.primary.copy(alpha = 0.38f),
                                    scheme.tertiary.copy(alpha = 0.24f),
                                ),
                            ),
                        )
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    val avatar = account?.avatarUrl
                    if (avatar != null) {
                        coil.compose.AsyncImage(
                            model = avatar,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (account != null) {
                        Text(
                            (account.nickname.take(1).ifEmpty { account.uid.take(1) }).ifEmpty { "我" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = scheme.onPrimaryContainer,
                        )
                    } else {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = null,
                            tint = scheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            account?.nickname?.ifEmpty { "喜马拉雅账号" } ?: "未登录",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (account?.primary == true) {
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(scheme.primary.copy(alpha = if (isDark) 0.22f else 0.13f))
                                    .border(
                                        0.7.dp,
                                        scheme.primary.copy(alpha = if (isDark) 0.36f else 0.22f),
                                        CircleShape,
                                    )
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    "主账号",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = scheme.primary,
                                )
                            }
                        }
                    }
                    Text(
                        if (account == null) {
                            "登录后同步订阅、听更新与云历史"
                        } else {
                            listOfNotNull(
                                account.mobile.takeIf { it.isNotEmpty() },
                                "UID ${account.uid}",
                            ).joinToString(" · ")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (account != null && state.accounts.size > 1) {
                GlassPillButton(
                    onClick = { switchOpen = true },
                    enabled = !state.accountBusy,
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    Icon(
                        Icons.Filled.SwapHoriz,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = scheme.primary,
                    )
                    Text(
                        "切换",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }

        // Inset translucent stats tray with hairline vertical dividers.
        val trayBg = if (isDark) {
            scheme.surfaceContainerHighest.copy(alpha = 0.42f)
        } else {
            Color.White.copy(alpha = 0.58f)
        }
        val trayBorder = if (isDark) {
            Color.White.copy(alpha = 0.08f)
        } else {
            Color.White.copy(alpha = 0.85f)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(trayBg)
                .border(0.8.dp, trayBorder, RoundedCornerShape(18.dp))
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Stat(
                account?.following?.toString() ?: "—",
                "关注",
                Modifier.weight(1f).clickable { onOpenSocial("following") },
            )
            StatDivider()
            Stat(
                account?.followers?.toString() ?: "—",
                "粉丝",
                Modifier.weight(1f).clickable { onOpenSocial("fans") },
            )
            StatDivider()
            Stat(
                account?.subscriptionCount?.toString() ?: "${state.subscriptions.size}",
                "订阅",
                Modifier.weight(1f).clickable { onOpenSocial("subscriptions") },
            )
            StatDivider()
            Stat(
                "${state.favorites.size}",
                "收藏",
                Modifier.weight(1f).clickable { onOpenSocial("favorites") },
            )
        }

        if (account != null) {
            val balance = account.balance
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (isDark) {
                            scheme.primaryContainer.copy(alpha = 0.18f)
                        } else {
                            scheme.primaryContainer.copy(alpha = 0.34f)
                        },
                    )
                    .border(
                        0.7.dp,
                        scheme.primary.copy(alpha = if (isDark) 0.22f else 0.16f),
                        RoundedCornerShape(14.dp),
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    balance?.let { "本机听时  ${formatListeningTime(it.remainingSeconds)}" }
                        ?: if (account.quotaRejected) "听时核验被拒绝" else "尚未核验听时",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = if (account.quotaRejected && balance == null) scheme.error else scheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (balance != null) {
                    Text(
                        SimpleDateFormat("M-d HH:mm", Locale.CHINA)
                            .format(Date(balance.checkedAt.toEpochMilli())),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassPillButton(
                    onClick = { onQueryQuota(account.identity) },
                    enabled = !state.accountBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        "查询时长",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                GlassPillButton(
                    onClick = { onClaimOnce(account.identity) },
                    enabled = !state.accountBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        "单次领取",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                GlassPillButton(
                    onClick = { onAutoClaim(!state.autoClaim) },
                    enabled = !state.accountBusy,
                    active = state.autoClaim,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        if (state.autoClaim) "自动领 · 开" else "自动领 · 关",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (state.autoClaim) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (state.autoClaim) scheme.primary else scheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }

    if (switchOpen) {
        AccountPicker(
            accounts = state.accounts,
            current = account,
            onPick = { identity ->
                switchOpen = false
                onSwitchAccount(identity)
            },
            onAddCookie = {
                switchOpen = false
                onAddCookie()
            },
            onAddSms = {
                switchOpen = false
                onAddSms()
            },
            onDismiss = { switchOpen = false },
        )
    }
}

@Composable
private fun StatDivider() {
    Box(
        Modifier
            .width(0.6.dp)
            .height(20.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    )
}

@Composable
private fun GlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    val bg by animateColorAsState(
        targetValue = when {
            active && isDark -> scheme.primary.copy(alpha = 0.22f)
            active -> scheme.primaryContainer.copy(alpha = 0.72f)
            isDark -> scheme.surfaceContainerHighest.copy(alpha = 0.55f)
            else -> Color.White.copy(alpha = 0.72f)
        },
        animationSpec = tween(180),
        label = "glassPillBg",
    )
    val rim by animateColorAsState(
        targetValue = when {
            active -> scheme.primary.copy(alpha = if (isDark) 0.45f else 0.35f)
            isDark -> Color.White.copy(alpha = 0.12f)
            else -> scheme.outlineVariant.copy(alpha = 0.40f)
        },
        animationSpec = tween(180),
        label = "glassPillRim",
    )
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(bg)
            .border(0.8.dp, rim, CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Picks which account is in use or adds a new login from a glass bottom sheet. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun AccountPicker(
    accounts: List<AccountSummary>,
    current: AccountSummary?,
    onPick: (String) -> Unit,
    onAddCookie: () -> Unit,
    onAddSms: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "切换账号",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (accounts.isEmpty()) "未登录" else "共 ${accounts.size} 个",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (accounts.isNotEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (row in accounts) {
                        val active = row.identity == current?.identity
                        val name = row.nickname.ifEmpty { "账号 ${row.uid.ifEmpty { row.identity.take(8) }}" }
                        val cardBg = when {
                            active && isDark -> scheme.primary.copy(alpha = 0.16f)
                            active -> scheme.primaryContainer.copy(alpha = 0.48f)
                            isDark -> scheme.surfaceContainerHigh.copy(alpha = 0.55f)
                            else -> scheme.surfaceContainerLow
                        }
                        val cardRim = when {
                            active -> scheme.primary.copy(alpha = if (isDark) 0.45f else 0.32f)
                            isDark -> Color.White.copy(alpha = 0.10f)
                            else -> scheme.outlineVariant.copy(alpha = 0.35f)
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(cardBg)
                                .border(0.85.dp, cardRim, RoundedCornerShape(18.dp))
                                .clickable(enabled = !active) { onPick(row.identity) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Avatar(url = row.avatarUrl, fallback = name, size = 42)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (row.primary) {
                                        Box(
                                            Modifier
                                                .clip(CircleShape)
                                                .background(scheme.primary.copy(alpha = if (isDark) 0.22f else 0.13f))
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        ) {
                                            Text(
                                                "主账号",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = scheme.primary,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    "UID ${row.uid.ifEmpty { "—" }} · " +
                                        (row.balance?.let { formatListeningTime(it.remainingSeconds) } ?: "听时未核验"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            if (active) {
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(scheme.primary.copy(alpha = if (isDark) 0.26f else 0.14f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        "使用中",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = scheme.primary,
                                    )
                                }
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "切换",
                                    tint = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassPillButton(
                    onClick = onAddCookie,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Filled.Key,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        "Cookie 登录",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                GlassPillButton(
                    onClick = onAddSms,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        Icons.Filled.Sms,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        "短信登录",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BackupPage(
    bottomInset: Dp,
    onExport: (android.net.Uri, Boolean) -> Unit,
    onImport: (android.net.Uri) -> Unit,
) {
    var includeCredentials by remember { mutableStateOf(true) }
    var pendingExport by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) onExport(uri, includeCredentials)
        pendingExport = false
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) onImport(uri) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        SettingsGroup {
            Column(Modifier.padding(16.dp)) {
                Text("导出备份", style = MaterialTheme.typography.titleMedium)
                Text(
                    "订阅、云历史、书签与外观设置打包为一个 JSON 文件。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("包含登录信息", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "备份文件将含账号令牌，请勿分享给他人",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Switch(
                        checked = includeCredentials,
                        onCheckedChange = { includeCredentials = it },
                    )
                }
                Button(
                    onClick = {
                        pendingExport = true
                        exportLauncher.launch("xmpro-backup.json")
                    },
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 12.dp),
                ) { Text("选择保存位置") }
            }
        }
        SettingsGroup {
            Column(Modifier.padding(16.dp)) {
                Text("从备份恢复", style = MaterialTheme.typography.titleMedium)
                Text(
                    "会覆盖当前的订阅、书签与设置；若备份含登录信息，账号也会一并恢复。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 12.dp),
                ) { Text("选择备份文件") }
            }
        }
        Spacer(Modifier.height(bottomInset))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SeedSwatches(
    selected: Int,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for ((_, color) in SeedPresets) {
            val argb = color.toArgb()
            val active = argb == selected
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .then(
                        if (active) {
                            Modifier
                                .border(2.dp, color, CircleShape)
                                .padding(3.dp)
                        } else {
                            Modifier.padding(2.dp)
                        },
                    )
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        0.8.dp,
                        Color.White.copy(alpha = 0.45f),
                        CircleShape,
                    )
                    .alpha(if (enabled) 1f else 0.4f)
                    .clickable(enabled = enabled) { onSelect(argb) },
                contentAlignment = Alignment.Center,
            ) {
                if (active) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    val trackBg = if (isDark) {
        scheme.surfaceContainerHighest.copy(alpha = 0.50f)
    } else {
        scheme.surfaceContainerHigh.copy(alpha = 0.65f)
    }
    val trackRim = if (isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.70f)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(CircleShape)
            .background(trackBg)
            .border(0.7.dp, trackRim, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((value, label) in options) {
            val active = value == selected
            val pillBg by animateColorAsState(
                targetValue = when {
                    active && isDark -> scheme.primary.copy(alpha = 0.28f)
                    active -> Color.White.copy(alpha = 0.94f)
                    else -> Color.Transparent
                },
                animationSpec = tween(180),
                label = "choiceBg",
            )
            val pillRim by animateColorAsState(
                targetValue = when {
                    active && isDark -> scheme.primary.copy(alpha = 0.52f)
                    active -> scheme.outlineVariant.copy(alpha = 0.28f)
                    else -> Color.Transparent
                },
                animationSpec = tween(180),
                label = "choiceRim",
            )
            val textColor by animateColorAsState(
                targetValue = when {
                    active -> scheme.primary
                    else -> scheme.onSurfaceVariant
                },
                animationSpec = tween(180),
                label = "choiceText",
            )
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(0.8.dp, pillRim, CircleShape)
                    .clickable { if (!active) onSelect(value) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = textColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    elevated: Boolean = false,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    val fillBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(
                scheme.surfaceContainerHigh.copy(alpha = if (elevated) 0.58f else 0.48f),
                scheme.surfaceContainerLow.copy(alpha = if (elevated) 0.46f else 0.38f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (elevated) 0.84f else 0.74f),
                scheme.surfaceContainerLow.copy(alpha = if (elevated) 0.74f else 0.66f),
            ),
        )
    }
    val rimBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (elevated) 0.18f else 0.13f),
                scheme.outlineVariant.copy(alpha = 0.16f),
                Color.White.copy(alpha = 0.04f),
            ),
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.96f),
                scheme.outlineVariant.copy(alpha = 0.30f),
            ),
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .then(
                if (!isDark) {
                    Modifier.shadow(
                        elevation = if (elevated) 10.dp else 4.dp,
                        shape = shape,
                        ambientColor = scheme.primary.copy(alpha = 0.08f),
                        spotColor = scheme.primary.copy(alpha = 0.10f),
                        clip = false,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(fillBrush)
            .border(0.85.dp, rimBrush, shape),
    ) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.55.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
    )
}

@Composable
private fun InsetGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 16.dp),
        thickness = 0.55.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f),
    )
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f))
                .border(
                    0.7.dp,
                    accent.copy(alpha = if (isDark) 0.30f else 0.20f),
                    RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun InfoRow(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, top = 10.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (isDark) {
                        scheme.surfaceContainerHigh.copy(alpha = 0.65f)
                    } else {
                        Color.White.copy(alpha = 0.78f)
                    },
                )
                .border(
                    0.8.dp,
                    if (isDark) Color.White.copy(alpha = 0.14f) else scheme.outlineVariant.copy(alpha = 0.35f),
                    CircleShape,
                )
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
                tint = scheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun AccountContent(
    state: UiState,
    current: AccountSummary?,
    onSignOut: () -> Unit,
    onSetPrimary: (String) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onCopyCookie: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onQueryQuota: (String) -> Unit,
    onResumeRewards: (String) -> Unit,
    onAutoClaim: (Boolean) -> Unit,
    onSyncProfile: () -> Unit,
    onRename: (String) -> Unit,
    onAddCookie: () -> Unit,
    onAddSms: () -> Unit,
) {
    if (current == null) {
        LoginEntry(onAddCookie = onAddCookie, onAddSms = onAddSms)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    val displayName = current.nickname.ifEmpty { "账号 ${current.uid.ifEmpty { current.identity.take(8) }}" }

    SettingsGroup(elevated = true) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(url = current.avatarUrl, fallback = displayName, size = 50)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (current.primary) {
                            Box(
                                Modifier
                                    .clip(CircleShape)
                                    .background(scheme.primary.copy(alpha = if (isDark) 0.22f else 0.13f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    "主账号",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.primary,
                                )
                            }
                        }
                    }
                    Text(
                        listOfNotNull(
                            current.uid.takeIf { it.isNotEmpty() }?.let { "UID $it" },
                            current.balance?.let { "听时 ${formatListeningTime(it.remainingSeconds)}" } ?: "听时未核验",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassPillButton(
                    onClick = { onRename(current.identity) },
                    enabled = !state.accountBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Badge, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(15.dp))
                    Text("改名", style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp))
                }
                GlassPillButton(
                    onClick = onSyncProfile,
                    enabled = !state.accountBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(15.dp))
                    Text("同步", style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp))
                }
                GlassPillButton(
                    onClick = { onCopyCookie(current.identity) },
                    enabled = !state.accountBusy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(15.dp))
                    Text("复制", style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }

    if (state.accounts.size > 1) {
        SettingsSectionLabel("其他账号 · 点击即可切换")
        for (account in state.accounts.filter { it.identity != current.identity }) {
            SettingsGroup {
                AccountCard(
                    account = account,
                    busy = state.accountBusy,
                    onSetPrimary = onSetPrimary,
                    onSwitch = onSwitchAccount,
                    onRemove = onRemoveAccount,
                    onCopyCookie = onCopyCookie,
                )
            }
        }
    }

    SettingsSectionLabel("添加账号")
    SettingsGroup {
        ActionRow(
            title = "Cookie 登录",
            subtitle = "粘贴 Cookie 或登录 JSON",
            icon = Icons.Filled.Key,
            accent = scheme.primary,
            onClick = onAddCookie,
        )
        InsetGroupDivider()
        ActionRow(
            title = "短信登录",
            subtitle = "手机号 + 安全验证",
            icon = Icons.Filled.Sms,
            accent = scheme.tertiary,
            onClick = onAddSms,
        )
    }

    SettingsSectionLabel("听时")
    SettingsGroup {
        ActionRow(
            title = "查询听时",
            subtitle = current.balance?.let {
                "上次核验 " + SimpleDateFormat("M-d HH:mm", Locale.CHINA).format(Date(it.checkedAt.toEpochMilli()))
            } ?: "查询本机可用听时余额",
            icon = Icons.Filled.Schedule,
            accent = scheme.secondary,
            onClick = { if (!state.accountBusy) onQueryQuota(current.identity) },
        )
        InsetGroupDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("自动领听时", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "后台自动领取可用听时",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = state.autoClaim,
                enabled = !state.accountBusy,
                onCheckedChange = onAutoClaim,
            )
        }
        if (current.paused) {
            GroupDivider()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "自动领取已暂停",
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.error,
                    )
                    Text(
                        "请在官方 App 核对后恢复",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                TextButton(
                    onClick = { onResumeRewards(current.identity) },
                    enabled = !state.accountBusy,
                ) { Text("恢复") }
            }
        }
    }

    SettingsSectionLabel("当前会话")
    SettingsGroup {
        ActionRow(
            title = "退出登录",
            subtitle = "仅清除本机凭据，听时记录保留",
            icon = Icons.AutoMirrored.Filled.Logout,
            accent = scheme.error,
            danger = true,
            onClick = onSignOut,
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 2.dp),
    )
}

@Composable
private fun LoginEntry(onAddCookie: () -> Unit, onAddSms: () -> Unit) {
    Spacer(Modifier.height(6.dp))
    SettingsGroup {
        Column(Modifier.padding(20.dp)) {
            Text("还没有登录账号", style = MaterialTheme.typography.titleMedium)
            Text(
                "登录后可同步订阅、听更新与云历史，并查看本机可用听时",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(
                Modifier.padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onAddCookie,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                ) { Text("Cookie 登录") }
                FilledTonalButton(
                    onClick = onAddSms,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                ) { Text("短信登录") }
            }
            Text(
                "主账号用于默认请求",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun ActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    accent: Color = MaterialTheme.colorScheme.primary,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = if (isDark) 0.18f else 0.12f))
                    .border(
                        0.7.dp,
                        accent.copy(alpha = if (isDark) 0.30f else 0.20f),
                        RoundedCornerShape(11.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (danger) {
                    scheme.error
                } else {
                    scheme.onSurface
                },
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(
    account: AccountSummary,
    busy: Boolean,
    onSetPrimary: (String) -> Unit,
    onSwitch: (String) -> Unit,
    onRemove: (String) -> Unit,
    onCopyCookie: (String) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.surface.luminance() < 0.25f
    val name = account.nickname.ifEmpty { "账号 ${account.uid.ifEmpty { account.identity.take(8) }}" }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy) { onSwitch(account.identity) }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(url = account.avatarUrl, fallback = name, size = 40)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (account.primary) {
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(scheme.primary.copy(alpha = if (isDark) 0.22f else 0.13f))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                "主账号",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                            )
                        }
                    }
                }
                Text(
                    "设备 ${account.deviceHint} · " +
                        (account.balance?.let { formatListeningTime(it.remainingSeconds) } ?: "听时未核验"),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "切换到此账号",
                tint = scheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(20.dp),
            )
        }
        if (account.paused) {
            Text(
                "领取已暂停，请先在官方 App 核对上一次结果。",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!account.primary) {
                    GlassPillButton(onClick = { onSetPrimary(account.identity) }, enabled = !busy) {
                        Text("设为主号", style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, softWrap = false)
                    }
                }
                GlassPillButton(onClick = { onSwitch(account.identity) }, enabled = !busy, active = true) {
                    Text("切换", style = MaterialTheme.typography.labelMedium, color = scheme.primary, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
                GlassPillButton(onClick = { onCopyCookie(account.identity) }, enabled = !busy) {
                    Text("复制", style = MaterialTheme.typography.labelMedium, color = scheme.onSurface, maxLines = 1, softWrap = false)
                }
            }
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(scheme.error.copy(alpha = if (isDark) 0.16f else 0.10f))
                    .border(0.7.dp, scheme.error.copy(alpha = 0.25f), CircleShape)
                    .clickable(enabled = !busy) { onRemove(account.identity) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "移除账号",
                    tint = scheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SocialSheet(
    kind: String,
    state: UiState,
    onDismiss: () -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenAlbum: (String) -> Unit = {},
) {
    val title = when (kind) {
        "following" -> "\u5173\u6ce8"
        "fans" -> "\u7c89\u4e1d"
        "subscriptions" -> "\u8ba2\u9605"
        else -> "\u6536\u85cf"
    }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                when (kind) {
                    "subscriptions" -> "\u5171 " + state.subscriptions.size + " \u4e2a"
                    "favorites" -> "\u5171 " + state.favorites.size + " \u6761"
                    else -> "\u5171 " + state.socialUsers.size + " \u4f4d"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.socialLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .height(2.dp)
                    .clip(CircleShape),
            )
        }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.padding(bottom = 24.dp)) {
            when (kind) {
                "following", "fans" -> {
                    items(state.socialUsers, key = { it.uid }) { user ->
                        SocialRow(
                            title = user.nickname.ifEmpty { "\u7528\u6237 " + user.uid },
                            subtitle = formatCount(user.followers) + " \u7c89\u4e1d \u00b7 " +
                                user.albums + " \u4e13\u8f91",
                            avatar = user.avatarUrl,
                            onClick = {
                                onDismiss()
                                onOpenUser(user.uid)
                            },
                        )
                    }
                    if (!state.socialLoading && state.socialUsers.isEmpty()) {
                        item { SheetEmpty("\u6682\u65e0" + title) }
                    }
                }

                "subscriptions" -> {
                    items(state.subscriptions, key = { it.album.id }) { item ->
                        // The feed carries no episode count, so the shelf fills
                        // it in; until then the latest episode still says
                        // something useful instead of "0 集".
                        val total = state.subscriptionTotals[item.album.id] ?: item.album.total
                        SocialRow(
                            title = item.album.title,
                            subtitle = listOfNotNull(
                                item.album.artist.takeIf { it.isNotEmpty() },
                                total.takeIf { it > 0 }?.let { "\u5171 " + it + " \u96c6" },
                                item.latestTitle.takeIf { it.isNotEmpty() },
                            ).joinToString(" \u00b7 "),
                            avatar = item.album.coverUrl,
                            onClick = {
                                onDismiss()
                                onOpenAlbum(item.album.id)
                            },
                        )
                    }
                    if (state.subscriptions.isEmpty()) item { SheetEmpty("\u6682\u65e0\u8ba2\u9605") }
                }

                else -> {
                    items(state.favorites, key = { it.id }) { track ->
                        SocialRow(
                            title = track.title.ifEmpty { track.number },
                            subtitle = track.album.ifEmpty { track.artist },
                            avatar = track.coverUrl,
                        )
                    }
                    if (state.favorites.isEmpty()) item { SheetEmpty("\u6682\u65e0\u6536\u85cf") }
                }
            }
        }
    }
}

@Composable
private fun SocialRow(
    title: String,
    subtitle: String,
    avatar: String?,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(url = avatar, fallback = title, size = 44)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun SheetEmpty(text: String) {
    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Avatar(url: String?, fallback: String, size: Int) {
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            coil.compose.AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                fallback.take(1).ifEmpty { "?" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatCount(value: Int): String = when {
    value >= 100_000_000 -> "%.1f\u4ebf".format(value / 100_000_000.0)
    value >= 10_000 -> "%.1f\u4e07".format(value / 10_000.0)
    else -> value.toString()
}

@Composable
private fun RenameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改账号名") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(24) },
                label = { Text("显示名称") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun CookieDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cookie 导入") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Cookie 或登录信息 JSON") },
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }, enabled = text.isNotBlank()) {
                Text("核验并保存")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** Everything the SMS dialog needs from the view model. */
class SmsLoginCallbacks(
    val captchaId: String,
    val sendSms: (String, Map<String, String>, (String?, String?) -> Unit) -> Unit,
    val verifySms: (String, String, Boolean, (String?) -> Unit) -> Unit,
    val cancel: () -> Unit,
)

@Composable
private fun SmsLoginDialog(
    callbacks: SmsLoginCallbacks,
    onDismiss: () -> Unit,
    onSignedIn: () -> Unit,
) {
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var challenge by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var showCaptcha by remember { mutableStateOf(false) }
    var makePrimary by remember { mutableStateOf(true) }

    fun verify() {
        val active = challenge ?: return
        busy = true
        error = null
        callbacks.verifySms(active, code, makePrimary) { failure ->
            busy = false
            if (failure == null) onSignedIn() else error = failure
        }
    }

    LaunchedEffect(Unit) {
        callbacks.cancel()
    }

    AlertDialog(
        onDismissRequest = {
            if (!busy) {
                callbacks.cancel()
                onDismiss()
            }
        },
        title = { Text("手机号登录") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "先完成安全验证，再由你确认发送短信。登录后会核验极速版可用听时。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' }.take(19) },
                    label = { Text("手机号") },
                    singleLine = true,
                    enabled = !busy && challenge == null,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                OutlinedButton(
                    onClick = { showCaptcha = true },
                    enabled = !busy && challenge == null && phone.length >= 6,
                    shape = CircleShape,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(if (challenge == null) "安全验证并发送短信" else "短信已发送")
                }
                if (challenge != null) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.filter(Char::isDigit).take(8) },
                        label = { Text("短信验证码") },
                        singleLine = true,
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (!busy && code.length >= 4) verify()
                        }),
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                    Text(
                        "验证码 10 分钟内有效，最多尝试 5 次。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    TextButton(onClick = { makePrimary = !makePrimary }) {
                        Text(if (makePrimary) "☑ 设为主账号" else "☐ 设为主账号")
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (challenge != null) {
                TextButton(
                    onClick = { if (!busy && code.length >= 4) verify() },
                    enabled = !busy && code.length >= 4,
                ) { Text(if (busy) "登录中…" else "验证并登录") }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    callbacks.cancel()
                    onDismiss()
                },
                enabled = !busy,
            ) { Text("取消") }
        },
    )

    if (showCaptcha) {
        GeetestDialog(
            captchaId = callbacks.captchaId,
            onDismiss = { showCaptcha = false },
            onSuccess = { fields ->
                showCaptcha = false
                busy = true
                error = null
                callbacks.sendSms(phone, fields) { result, failure ->
                    busy = false
                    if (result != null) {
                        challenge = result
                    } else {
                        error = failure ?: "短信发送未完成，请重试"
                    }
                }
            },
        )
    }

    // The dialog used to close itself whenever the app was already signed in,
    // so adding a second account flashed and vanished. Closing is driven by the
    // verify callback below instead.
}

private fun themeLabel(mode: String): String = when (mode) {
    "light" -> "浅色"
    "dark" -> "深色"
    else -> "跟随系统"
}

/** Row with a title, an explanation and a switch. */
@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Trim point in fixed seconds (0–180s). */
@Composable
private fun SkipSlider(title: String, seconds: Int, onValueChange: (Int) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.weight(1f))
            Text(
                if (seconds == 0) "不跳过" else "$seconds 秒",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            value = seconds.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = 0f..teikengstudio.xmpro.data.MAX_SKIP_SECONDS.toFloat(),
        )
    }
}

/**
 * About page: identity at the top, then the three things a user actually needs
 * here — check for updates, pick a GitHub mirror, open the repository.
 */
@Composable
private fun AboutPage(
    state: UiState,
    bottomInset: Dp,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onMirror: (String) -> Unit,
    onAutoCheckUpdate: (Boolean) -> Unit,
    onOpenLink: (String) -> Unit,
    onDismissResult: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: ""
    }
    var mirrorOpen by remember { mutableStateOf(false) }
    val mirrorLabel = teikengstudio.xmpro.updater.Updater.MIRRORS
        .firstOrNull { it.first == state.updateMirror }
        ?.second
        ?: state.updateMirror.ifBlank { "直连 GitHub" }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
    ) {
        val scheme = MaterialTheme.colorScheme
        val isDark = scheme.surface.luminance() < 0.25f
        Column(
            Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val iconShape = RoundedCornerShape(26.dp)
            val iconBgBrush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF1A4D38),
                    Color(0xFF103828),
                    Color(0xFF0A2419),
                ),
            )
            val iconRimBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.34f else 0.72f),
                    Color(0xFF8CD5B5).copy(alpha = if (isDark) 0.16f else 0.24f),
                    Color.Black.copy(alpha = 0.22f),
                ),
            )
            val iconGlossBrush = Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.20f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent,
                ),
            )
            Box(
                Modifier
                    .size(94.dp)
                    .shadow(
                        elevation = if (isDark) 8.dp else 16.dp,
                        shape = iconShape,
                        ambientColor = Color(0xFF0D2E20).copy(alpha = 0.35f),
                        spotColor = Color(0xFF0D2E20).copy(alpha = 0.40f),
                        clip = false,
                    )
                    .clip(iconShape)
                    .background(iconBgBrush)
                    .border(1.1.dp, iconRimBrush, iconShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .align(Alignment.TopCenter)
                        .background(iconGlossBrush),
                )
                Image(
                    painter = painterResource(R.mipmap.ic_launcher_foreground),
                    contentDescription = "XMPro",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.24f
                            scaleY = 1.24f
                        },
                )
            }
            Text(
                "XMPro",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 14.dp),
            )
            Row(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(
                            if (isDark) {
                                scheme.surfaceContainerHigh.copy(alpha = 0.65f)
                            } else {
                                Color.White.copy(alpha = 0.75f)
                            },
                        )
                        .border(
                            0.7.dp,
                            if (isDark) Color.White.copy(alpha = 0.14f) else scheme.outlineVariant.copy(alpha = 0.35f),
                            CircleShape,
                        )
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        if (version.isEmpty()) "版本未知" else "v$version",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }

        SettingsSectionLabel("信息")
        SettingsGroup {
            SettingSwitchRow(
                title = "自动检查更新",
                subtitle = "每次启动或回到前台都会检测，发现新版本立即弹窗提示",
                checked = state.autoCheckUpdate,
                onCheckedChange = onAutoCheckUpdate,
            )
            GroupDivider()
            SettingsRow(
                title = "检查更新",
                subtitle = if (state.updateChecking) "正在连接 GitHub…" else "从本项目获取同签名更新",
                icon = Icons.Filled.Refresh,
                accent = scheme.primary,
                onClick = { if (!state.updateChecking) onCheckUpdate() },
            )
            InsetGroupDivider()
            SettingsRow(
                title = "反代加速",
                subtitle = mirrorLabel,
                icon = Icons.Filled.SwapHoriz,
                accent = scheme.secondary,
                onClick = { mirrorOpen = true },
            )
            InsetGroupDivider()
            SettingsRow(
                title = "GitHub 仓库",
                subtitle = "查看源码与提交记录",
                icon = Icons.Filled.Code,
                accent = scheme.tertiary,
                onClick = { onOpenLink(teikengstudio.xmpro.updater.Updater.WEB_URL) },
            )
        }
        Spacer(Modifier.height(bottomInset))
    }

    if (mirrorOpen) {
        AlertDialog(
            onDismissRequest = { mirrorOpen = false },
            title = { Text("反代加速") },
            text = {
                Column {
                    Text(
                        "检查更新与下载安装包时可走镜像，直连较慢时再切换。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    teikengstudio.xmpro.updater.Updater.MIRRORS.forEach { (value, label) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onMirror(value)
                                    mirrorOpen = false
                                }
                                .padding(vertical = 11.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            if (state.updateMirror == value) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { mirrorOpen = false }) { Text("关闭") }
            },
        )
    }

    state.updateResult?.let { message ->
        val downloading = state.updateProgress >= 0 && !state.updateReady
        AlertDialog(
            onDismissRequest = { if (!downloading) onDismissResult() },
            title = {
                Text(
                    when {
                        state.updateReady -> "可以安装"
                        downloading -> "正在下载"
                        state.updateUrl != null -> "发现更新"
                        else -> "检查结果"
                    },
                )
            },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (downloading) {
                        if (state.updateProgress > 0) {
                            LinearProgressIndicator(
                                progress = { state.updateProgress / 100f },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                "${state.updateProgress}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                    }
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = if (downloading) 12.dp else 0.dp),
                    )
                }
            },
            confirmButton = {
                when {
                    state.updateReady ->
                        TextButton(onClick = onInstallUpdate) { Text("安装") }

                    downloading -> Unit

                    state.updateUrl != null ->
                        TextButton(onClick = onDownloadUpdate) { Text("立即更新") }

                    else -> Unit
                }
            },
            dismissButton = {
                if (!downloading) {
                    TextButton(onClick = onDismissResult) { Text("关闭") }
                }
            },
        )
    }
}

/** Welfare tiers with their last grant time, plus the raw payload on demand. */
