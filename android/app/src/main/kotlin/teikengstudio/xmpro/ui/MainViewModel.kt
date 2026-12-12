package teikengstudio.xmpro.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import teikengstudio.xmpro.api.AlbumSkipSegment
import teikengstudio.xmpro.api.XmlyExperience
import teikengstudio.xmpro.api.XmlyHistory
import teikengstudio.xmpro.api.XmlyLogin
import teikengstudio.xmpro.data.AccountSummary
import teikengstudio.xmpro.data.AppContainer
import teikengstudio.xmpro.model.Album
import teikengstudio.xmpro.model.AlbumPage
import teikengstudio.xmpro.model.FavoritePage
import teikengstudio.xmpro.model.HistoryRecord
import teikengstudio.xmpro.model.HomeAlbumStats
import teikengstudio.xmpro.model.HomeCategoryGroup
import teikengstudio.xmpro.model.HomeChannel
import teikengstudio.xmpro.model.HomeSection
import teikengstudio.xmpro.model.HomeTab
import teikengstudio.xmpro.model.SearchPage
import teikengstudio.xmpro.model.SubscriptionItem
import teikengstudio.xmpro.model.SubscriptionPage
import teikengstudio.xmpro.model.Track
import teikengstudio.xmpro.model.UpdateItem
import teikengstudio.xmpro.model.UpdatePage
import teikengstudio.xmpro.model.xmlyIdentifier
import teikengstudio.xmpro.model.XmlyException
import teikengstudio.xmpro.model.episodeHint
import teikengstudio.xmpro.player.EffectState
import teikengstudio.xmpro.player.OutputKind
import teikengstudio.xmpro.player.OutputState
import teikengstudio.xmpro.player.PlaybackMode
import teikengstudio.xmpro.player.PlaybackQueueBridge
import teikengstudio.xmpro.player.PlaybackTransition
import teikengstudio.xmpro.player.nextPlaybackIndex
import teikengstudio.xmpro.player.previousPlaybackIndex
import kotlin.random.Random

/** Result bundle of the four independent library requests. */
private data class ListeningLoad(
    val subscriptions: Result<SubscriptionPage>,
    val updates: Result<UpdatePage>,
    val history: Result<List<HistoryRecord>>,
    val favorites: Result<FavoritePage>,
)

data class UiState(
    val signedIn: Boolean = false,
    val account: String? = null,
    val query: String = "",
    val searching: Boolean = false,
    val searchError: String? = null,
    val searchKind: String = "album",
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    /** Page the search has loaded so far; 0 before the first answer. */
    val searchPage: Int = 0,
    val searchTotal: Int = 0,
    /** Whether another result page can be requested. */
    val searchMore: Boolean = false,
    val searchLoadingMore: Boolean = false,
    val album: AlbumPage? = null,
    /** Episode window currently shown for the open album, if limited. */
    val albumRangeStart: Int? = null,
    val albumRangeEnd: Int? = null,
    val albumRangeBusy: Boolean = false,
    val albumLoading: Boolean = false,
    /** Where this album was left off, when the cloud history knows about it. */
    val albumResume: HistoryRecord? = null,
    val albumError: String? = null,
    val playing: Track? = null,
    val playRequestedAt: Long = 0L,
    val checkingCloud: Boolean = false,
    val cloudConflict: Boolean = false,
    val deviceResumeMs: Long = 0,
    val preparing: Boolean = false,
    val buffering: Boolean = false,
    val playError: String? = null,
    val audioInfo: String = "",
    val localTracks: List<Track> = emptyList(),
    val importingAudio: Boolean = false,
    val playingTitle: String? = null,
    val isPlaying: Boolean = false,
    /** Shows the episode recovered from disk; cleared once the player has it. */
    val restoredSession: Boolean = false,
    val durationMs: Long = 0,
    val message: String? = null,
    val channels: List<HomeChannel> = emptyList(),
    /** Channels the user removed from the header; editable in the channel sheet. */
    val hiddenChannels: List<HomeChannel> = emptyList(),
    val channelId: Int = 0,
    val tabs: List<HomeTab> = emptyList(),
    val tabId: Int? = null,
    val sections: List<HomeSection> = emptyList(),
    val homeLoading: Boolean = false,
    val homeError: String? = null,
    val categoryGroups: List<HomeCategoryGroup> = emptyList(),
    val visibleCategories: List<teikengstudio.xmpro.model.HomeCategory> = emptyList(),
    val hiddenCategories: List<teikengstudio.xmpro.model.HomeCategory> = emptyList(),
    val selectedCategoryId: Int = 3,
    val selectedSubcategory: String? = null,
    val categorySort: Int = 1,
    val categoryAlbums: List<Album> = emptyList(),
    val categoryAlbumStats: Map<String, HomeAlbumStats> = emptyMap(),
    val categoryPage: Int = 0,
    val categoryHasMore: Boolean = false,
    val categoryLoading: Boolean = false,
    val categoryLoadingMore: Boolean = false,
    val novelSubcategory: String? = null,
    val novelSort: Int = 1,
    val novelAlbums: List<Album> = emptyList(),
    val novelAlbumStats: Map<String, HomeAlbumStats> = emptyMap(),
    val novelPage: Int = 0,
    val novelHasMore: Boolean = false,
    val novelLoading: Boolean = false,
    val novelLoadingMore: Boolean = false,
    val rankings: List<teikengstudio.xmpro.model.RankingListInfo> = emptyList(),
    val selectedRankingKey: String? = null,
    val rankingAlbums: List<Album> = emptyList(),
    val rankingAlbumStats: Map<String, HomeAlbumStats> = emptyMap(),
    val rankingTotal: Int = 0,
    val rankingPage: Int = 0,
    val rankingHasMore: Boolean = false,
    val rankingLoading: Boolean = false,
    val rankingLoadingMore: Boolean = false,
    val rankingError: String? = null,
    val subscriptions: List<SubscriptionItem> = emptyList(),
    val moreSubscriptions: Boolean = false,
    val updates: List<UpdateItem> = emptyList(),
    val moreUpdates: Boolean = false,
    val nextTimeline: Long? = null,
    val history: List<HistoryRecord> = emptyList(),
    val favorites: List<Track> = emptyList(),
    val moreFavorites: Boolean = false,
    val favoritePage: Int = 0,
    val subscriptionPage: Int = 0,
    val listeningLoading: Boolean = false,
    val listeningError: String? = null,
    val accounts: List<AccountSummary> = emptyList(),
    val autoClaim: Boolean = true,    val accountBusy: Boolean = false,
    /** Playback queue and the index of the track that is loaded. */
    val queue: List<Track> = emptyList(),
    /** The unfiltered queue, kept so a range can be re-picked. */
    val queueAll: List<Track> = emptyList(),
    /** Active slice of the queue, if the user narrowed it. */
    val queueFrom: Int? = null,
    val queueTo: Int? = null,
    val queueIndex: Int = 0,
    /** Persistent queue order, including repeat and current-only modes. */
    val playbackMode: PlaybackMode = PlaybackMode.Sequential,
    /** True while the whole album is being pulled into the play list. */
    val queueLoading: Boolean = false,
    val speed: Float = 1f,
    val sleepAtMillis: Long? = null,
    /** Sleep timer that fires when the current episode ends instead of on a clock. */
    val sleepAtTrackEnd: Boolean = false,
    val bookmarks: List<teikengstudio.xmpro.data.Bookmark> = emptyList(),
    /** Requested audio quality (auto / m4a_128 / m4a_64 / mp3_32). */
    val quality: String = "auto",
    /** Trim points as per-thousand of each track, so they fit any episode length. */
    /** App-level playback volume, 0..1. */
    val playVolume: Float = 1f,
    /** Sound preset id, see EffectPreset. */
    val outputs: OutputState = OutputState(),
    val effectPreset: String = "off",
    /** Preset intensity, 0..100. */
    val effectStrength: Int = 50,
    /** Bitrate the current stream actually resolved to, e.g. m4a_128. */
    val playingQuality: String = "",
    /** About page: mirror choice and the update probe result. */
    val updateMirror: String = "",
    val updateChecking: Boolean = false,
    val updateResult: String? = null,
    val updateUrl: String? = null,
    /** In-app download progress 0..100, or -1 while a mirror hides the length. */
    val updateProgress: Int = -1,
    /** True once the APK is downloaded and waiting for the installer. */
    val updateReady: Boolean = false,
    /** A newer release was found on start-up; the shell offers it as a dialog. */
    val updatePrompt: Boolean = false,
    /** Version label shown in that dialog. */
    val updatePromptTag: String? = null,
    /** Release notes with markdown markers stripped, for the dialog body. */
    val updateNotes: String? = null,
    /** About page switch: probe for a new release on start-up. */
    val autoCheckUpdate: Boolean = true,
    /**
     * Positions remembered locally per album, newest first.
     *
     * The cloud history answers one row per album, so earlier places only exist
     * on this device.
     */
    val albumPositions: Map<String, List<teikengstudio.xmpro.model.PlayPosition>> = emptyMap(),

    /** Chip order of the 听书 tabs; always normalised against [ListeningTabs]. */
    val listeningTabOrder: List<String> = ListeningTabs.defaultOrder,
    /** Offline episodes, mirrored from the download queue. */
    val downloads: List<teikengstudio.xmpro.download.DownloadTask> = emptyList(),
    /** Episodes whose file is complete; list rows show an offline mark. */
    val downloadedIds: Set<String> = emptySet(),
    val skipTrimEnabled: Boolean = false,
    val skipTrimMode: String = teikengstudio.xmpro.player.SmartSkip.MODE_SMART,
    val introSkipSeconds: Int = teikengstudio.xmpro.data.DEFAULT_SKIP_SECONDS,
    val outroSkipSeconds: Int = teikengstudio.xmpro.data.DEFAULT_SKIP_SECONDS,
    /** Official Ximalaya recommended intro/outro seconds for the playing album (null if unavailable). */
    val recommendedIntroSeconds: Int? = null,
    val recommendedOutroSeconds: Int? = null,
    val recommendedAlbumId: String = "",
    val dynamicColor: Boolean = false,
    val seedColor: Int = 0xFFE57373.toInt(),
    /** Open social sheet: null closed, otherwise 关注 / 粉丝 / 订阅 / 收藏. */
    /** Anchor homepage overlay opened from a following / fans row. */
    val userPage: teikengstudio.xmpro.model.UserPage? = null,
    val userLoading: Boolean = false,
    val userError: String? = null,
    val socialKind: String? = null,
    /** Episode counts for subscribed albums; the subscription feed omits them. */
    val subscriptionTotals: Map<String, Int> = emptyMap(),
    val socialUsers: List<teikengstudio.xmpro.model.SocialUser> = emptyList(),
    val socialLoading: Boolean = false,
    val favoriteIds: Set<String> = emptySet(),
    /** Comments sheet for the playing track or open album ("track" / "album"). */
    val commentsOpen: Boolean = false,
    val commentsScope: String = "track",
    val commentsHot: Boolean = true,
    val commentsAlbumId: String? = null,
    val comments: List<teikengstudio.xmpro.model.Comment> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsError: String? = null,
    /** Last page that loaded successfully; 0 before the first reply. */
    val commentsPage: Int = 0,
    val commentsTotal: Int = 0,
    val commentsHasMore: Boolean = false,
    /** Cover danmaku overlay for the currently playing episode. */
    val danmakuEnabled: Boolean = true,
    val danmakuComments: List<teikengstudio.xmpro.model.Comment> = emptyList(),
    val danmakuTrackNumber: String = "",
)

/**
 * Episodes the album screen should show: everything, or only the selected
 * `albumRangeStart..albumRangeEnd` window.
 */
fun UiState.albumTracks(): List<teikengstudio.xmpro.model.Track> {
    val page = album ?: return emptyList()
    val from = albumRangeStart ?: return page.tracks
    val to = albumRangeEnd ?: Int.MAX_VALUE
    return page.tracks.filterIndexed { index, track ->
        (track.orderNo ?: (index + 1)) in from..to
    }
}

/** Playback speed bounds, shared by the player sheet and the stored setting. */
const val MIN_SPEED = 0.5f
const val MAX_SPEED = 3f
const val SPEED_STEP = 0.01f

/**
 * Clamps a speed to the supported range and snaps it to the sheet's step, so a
 * value restored from storage can never differ from what the slider shows.
 */
fun normalizeSpeed(raw: Float): Float {
    if (!raw.isFinite()) return 1f
    val clamped = raw.coerceIn(MIN_SPEED, MAX_SPEED)
    val snapped = kotlin.math.round(clamped * 100f) / 100f
    return snapped.coerceIn(MIN_SPEED, MAX_SPEED)
}

private data class PreparedEpisode(
    val queueIndex: Int,
    val track: Track,
    val url: String,
    val quality: String,
    val accountIdentity: String?,
    val durationMs: Long,
    val startPositionMs: Long = 0,
)

class MainViewModel(private val context: Context, private val container: AppContainer) : ViewModel() {
    val radio = teikengstudio.xmpro.api.RadioDirectory(teikengstudio.xmpro.api.XmlyHttp())
    private val cloud = teikengstudio.xmpro.api.CloudProgress()
    private var ticker: Job? = null
    private val playback = container.playback
    private val login = XmlyLogin(deviceOverride = container.deviceId)

    /**
     * Bumped on every play request. A slow resolve from an earlier tap must not
     * start over the track the user picked afterwards.
     */
    private var playJob: Job? = null
    private var startPending = false
    private var playRequest = 0
    private var preloadRequest = 0
    private var preloadJob: Job? = null
    private var preloadedNext: PreparedEpisode? = null
    /** True while a track URL is being resolved before the player starts it. */
    private var resolvingPlayRequest = false
    /** Background album pagination job for the active queue. */
    private var extendQueueJob: Job? = null
    /** Album whose episodes are being pulled into the play list. */
    private var queueAlbumId: String? = null
    /** Episode count of that album once the first page reported it. */
    private var queueAlbumTotal = 0
    /** Tracks the episode that already triggered manual outro skip to avoid repeats. */
    private var outroSkippedTrackId: String? = null
    private val skipSegmentCache = ConcurrentHashMap<String, AlbumSkipSegment>()
    private val skipSegmentMissing = ConcurrentHashMap.newKeySet<String>()
    /** Guards the automatic recovery so a dead stream cannot loop for ever. */
    private var recoverTrack: String? = null
    private var recoverAttempts = 0

    private var sessionTrack: Track? = null
    private var sessionStartedAt = 0L

    /**
     * Account that started the current session. Progress must be reported to the
     * account that consumed the listening time, not to whatever is active later.
     */
    private var sessionIdentity: String? = null

    private val initialAccounts = container.accounts()

    private val _state = MutableStateFlow(
        UiState(
            // Any stored account counts as signed in; the active one may be unset
            // after a partial import and must not look like a logout.
            signedIn = initialAccounts.isNotEmpty(),
            account = container.activeAccount ?: initialAccounts.firstOrNull()?.identity,
            accounts = initialAccounts,
            autoClaim = container.autoClaim(),
            bookmarks = container.bookmarks(),
            quality = container.playbackQuality(),
            playVolume = container.playVolume(),
            speed = normalizeSpeed(container.playSpeed()),
            playbackMode = container.playbackMode(),
            effectPreset = container.effectPreset(),
            effectStrength = container.effectStrength(),
            updateMirror = container.updateMirror(),
            autoCheckUpdate = container.autoCheckUpdate(),
            listeningTabOrder = ListeningTabs.normalize(container.listeningTabOrder()),
            skipTrimEnabled = container.skipTrimEnabled(),
            skipTrimMode = container.skipTrimMode(),
            introSkipSeconds = container.introSkipSeconds(),
            outroSkipSeconds = container.outroSkipSeconds(),
            danmakuEnabled = container.danmakuEnabled(),
            dynamicColor = container.dynamicColor(),
            seedColor = container.seedColor(),
        ),
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    /**
     * Playback position, published at the tick rate.
     *
     * It sits outside [UiState] on purpose: the ticker runs twice a second while
     * audio plays, and copying the whole UI state that often invalidated every
     * screen that receives it, including the home feed.
     */
    /** Set for the whole request so two entry points cannot check at once. */
    private var updateCheckInFlight = false

    /**
     * Tag the user waved away in this process.
     *
     * Entering the app asks again, but re-opening the same dialog the user just
     * dismissed is noise; a new release, or a fresh process, asks again.
     */
    private var suppressedUpdateTag: String? = null

    private val _position = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _position.asStateFlow()

    private val danmakuCache = LinkedHashMap<String, List<teikengstudio.xmpro.model.Comment>>()
    private var danmakuJob: Job? = null

    init {
        viewModelScope.launch {
            container.outputs.state.collect { outputs ->
                _state.update {
                    it.copy(outputs = outputs, effectPreset = outputs.profile().preset.id, effectStrength = outputs.profile().strength)
                }
            }
        }
        restoreSession()
        viewModelScope.launch {
            val tracks = withContext(Dispatchers.IO) { container.localAudio.tracks() }
            _state.update { it.copy(localTracks = tracks) }
        }
        // The service owns the player; mirror its state into the UI model.
        viewModelScope.launch {
            playback.error.collect { failure ->
                if (failure != null) recoverPlayback(failure)
            }
        }
        viewModelScope.launch {
            playback.state.collect { player ->
                if (resolvingPlayRequest || _state.value.playError != null) return@collect
                _state.update { previous ->
                    // The player is empty on a cold start, so its own events
                    // would wipe the restored bar a frame after it appeared.
                    val restored = previous.restoredSession && !playback.hasMedia()
                    previous.copy(
                        playingTitle = player.title ?: previous.playingTitle.takeIf { restored },
                        isPlaying = player.playing,
                        buffering = player.buffering,
                        audioInfo = player.audioInfo,
                        durationMs = when {
                            player.durationMs > 0 -> player.durationMs
                            player.active -> 0
                            else -> previous.durationMs
                        },
                    )
                }
                publishPosition()
                if (player.playing) {
                    if (startPending) {
                        startPending = false
                        val elapsed = android.os.SystemClock.elapsedRealtime() - _state.value.playRequestedAt
                        android.util.Log.d("XMProStart", "player isPlaying in ${elapsed}ms")
                    }
                    playbackRecovered()
                    startTicker()
                } else {
                    ticker?.cancel()
                }
            }
        }
        // The notification and Bluetooth controls live in the service, which owns
        // no queue: episode changes have to come back through the bridge.
        viewModelScope.launch {
            PlaybackQueueBridge.commands.collect { command ->
                when (command) {
                    PlaybackQueueBridge.Command.Next -> next()
                    PlaybackQueueBridge.Command.Previous -> previous()
                }
            }
        }
        // A track that runs to its end stops the player; roll on to the queue's
        // next episode instead of stopping silently. Collect both the in-process
        // service signal (reliable while locked) and the controller fallback.
        viewModelScope.launch { playback.ended.collect { mediaId -> onTrackEnded(mediaId) } }
        // A preloaded Media3 item can become current without another play request.
        viewModelScope.launch { playback.transitions.collect { transition -> onPlaybackTransition(transition) } }
        viewModelScope.launch { PlaybackQueueBridge.ended.collect { mediaId -> onTrackEnded(mediaId) } }
        viewModelScope.launch {
            container.downloads.tasks.collect { tasks ->
                _state.update {
                    it.copy(
                        downloads = tasks,
                        downloadedIds = tasks
                            .filter { task -> task.state == teikengstudio.xmpro.download.DownloadState.DONE }
                            .map { task -> task.id }
                            .toSet(),
                    )
                }
            }
        }
        viewModelScope.launch { autoClaimLoop() }
        refreshPositions()
        // Silent, at most twice a day: the shell turns a hit into a dialog.
        // Foregrounding asks again, so a warm process cannot skip a release.
        autoCheckUpdateSoon()
        if (initialAccounts.isNotEmpty()) syncProfiles()
    }

    // -------------------------------------------------------------------- home

    private var categorySeq = 0L
    private var novelSeq = 0L

    fun loadHome() {
        _state.update { it.copy(homeLoading = true, homeError = null) }
        viewModelScope.launch {
            try {
                val experience = withContext(Dispatchers.IO) {
                    container.resetConnections()
                    XmlyExperience(container.client(container.activeAccount))
                }
                val channels = withContext(Dispatchers.IO) { experience.channels() }
                if (channels.isEmpty()) throw XmlyException("invalid_home", "首页频道为空")
                val (visible, hidden) = splitChannels(channels)
                val currentChannel = _state.value.channelId
                val selected = if (currentChannel == teikengstudio.xmpro.model.RANKING_CHANNEL_ID) {
                    currentChannel
                } else {
                    currentChannel.takeIf { id -> visible.any { it.pageId == id } }
                        ?: visible.first().pageId
                }
                _state.update {
                    it.copy(channels = visible, hiddenChannels = hidden, channelId = selected)
                }
                if (selected == teikengstudio.xmpro.model.RANKING_CHANNEL_ID) {
                    loadRankings(experience, force = true)
                } else {
                    loadChannel(experience, selected, null)
                }
                loadCategoriesAndFirstPage(experience)
            } catch (error: Exception) {
                _state.update { it.copy(homeLoading = false, homeError = describe(error)) }
            }
        }
    }

    /**
     * Applies the stored order/hidden lists to the freshly fetched channels.
     * A channel the server dropped is simply ignored, and hiding everything is
     * treated as "show all" so the header can never end up empty.
     */
    private fun splitChannels(all: List<HomeChannel>): Pair<List<HomeChannel>, List<HomeChannel>> {
        val (order, hidden) = container.channelPreferences()
        val byId = all.associateBy { it.pageId }
        val ordered = order.mapNotNull { byId[it] } + all.filter { it.pageId !in order }
        val visible = ordered.filter { it.pageId !in hidden }
        if (visible.isEmpty()) return ordered to emptyList()
        return visible to ordered.filter { it.pageId in hidden }
    }

    private fun persistChannelLayout(visible: List<HomeChannel>, hidden: List<HomeChannel>) {
        runCatching {
            container.setChannelPreferences(
                order = (visible + hidden).map { it.pageId },
                hidden = hidden.map { it.pageId }.toSet(),
            )
        }
    }

    /** Moves a header channel by [delta] slots (-1 left, +1 right). */
    fun moveChannel(pageId: Int, delta: Int) {
        val current = _state.value
        val list = current.channels.toMutableList()
        val index = list.indexOfFirst { it.pageId == pageId }
        val target = index + delta
        if (index < 0 || target !in list.indices) return
        list.add(target, list.removeAt(index))
        persistChannelLayout(list, current.hiddenChannels)
        _state.update { it.copy(channels = list) }
    }

    /** Removes a channel from the header; the last one cannot be removed. */
    fun hideChannel(pageId: Int) {
        val current = _state.value
        if (current.channels.size <= 1) {
            _state.update { it.copy(message = "至少保留一个频道") }
            return
        }
        val channel = current.channels.firstOrNull { it.pageId == pageId } ?: return
        val visible = current.channels - channel
        val hidden = current.hiddenChannels + channel
        persistChannelLayout(visible, hidden)
        _state.update { it.copy(channels = visible, hiddenChannels = hidden) }
        if (current.channelId == pageId) selectChannel(visible.first().pageId)
    }

    fun showChannel(pageId: Int) {
        val current = _state.value
        val channel = current.hiddenChannels.firstOrNull { it.pageId == pageId } ?: return
        val hidden = current.hiddenChannels - channel
        val visible = current.channels + channel
        persistChannelLayout(visible, hidden)
        _state.update { it.copy(channels = visible, hiddenChannels = hidden) }
    }

    /** Drops the stored customisation and restores the server order. */
    fun resetChannels() {
        runCatching { container.setChannelPreferences(emptyList(), emptySet()) }
        loadHome()
    }

    fun selectChannel(pageId: Int) {
        if (_state.value.channelId == pageId) return
        if (pageId == teikengstudio.xmpro.model.RANKING_CHANNEL_ID) {
            _state.update {
                it.copy(
                    channelId = pageId,
                    homeLoading = false,
                    homeError = null,
                    tabs = emptyList(),
                    tabId = null,
                )
            }
            if (_state.value.rankings.isEmpty() || _state.value.rankingAlbums.isEmpty()) {
                viewModelScope.launch {
                    val experience = withContext(Dispatchers.IO) {
                        XmlyExperience(container.client(container.activeAccount))
                    }
                    loadRankings(experience, force = false)
                }
            }
            return
        }
        _state.update {
            it.copy(channelId = pageId, homeLoading = true, homeError = null, sections = emptyList(), tabId = null)
        }
        viewModelScope.launch {
            runCatching {
                val experience = withContext(Dispatchers.IO) {
                    XmlyExperience(container.client(container.activeAccount))
                }
                loadChannel(experience, pageId, null)
            }.onFailure { error ->
                _state.update { it.copy(homeLoading = false, homeError = describe(error)) }
            }
        }
    }

    private suspend fun loadRankings(experience: XmlyExperience, force: Boolean) {
        _state.update { it.copy(rankingLoading = true, rankingError = null, homeLoading = false) }
        try {
            val lists = if (!force && _state.value.rankings.isNotEmpty()) {
                _state.value.rankings
            } else {
                withContext(Dispatchers.IO) { experience.rankingLists() }
            }
            if (lists.isEmpty()) {
                _state.update { it.copy(rankingLoading = false, rankingError = "暂无可用榜单") }
                return
            }
            val selected = _state.value.selectedRankingKey
                ?.let { key -> lists.firstOrNull { it.key == key } }
                ?: lists.first()
            val page = withContext(Dispatchers.IO) {
                experience.rankingAlbums(selected, page = 1)
            }
            _state.update {
                it.copy(
                    rankings = lists,
                    selectedRankingKey = selected.key,
                    rankingAlbums = page.albums,
                    rankingAlbumStats = page.stats,
                    rankingTotal = page.total,
                    rankingPage = 1,
                    rankingHasMore = page.hasMore,
                    rankingLoading = false,
                    rankingLoadingMore = false,
                    rankingError = null,
                )
            }
        } catch (error: Exception) {
            _state.update {
                it.copy(
                    rankingLoading = false,
                    rankingLoadingMore = false,
                    rankingError = describe(error),
                )
            }
        }
    }

    fun selectRanking(key: String) {
        val current = _state.value
        val target = current.rankings.firstOrNull { it.key == key } ?: return
        if (current.selectedRankingKey == key && current.rankingAlbums.isNotEmpty()) return
        _state.update {
            it.copy(
                selectedRankingKey = key,
                rankingAlbums = emptyList(),
                rankingAlbumStats = emptyMap(),
                rankingTotal = 0,
                rankingPage = 0,
                rankingHasMore = false,
                rankingLoading = true,
                rankingLoadingMore = false,
                rankingError = null,
            )
        }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    XmlyExperience(container.client(container.activeAccount))
                        .rankingAlbums(target, page = 1)
                }
                if (_state.value.selectedRankingKey != key) return@launch
                _state.update {
                    it.copy(
                        rankingAlbums = page.albums,
                        rankingAlbumStats = page.stats,
                        rankingTotal = page.total,
                        rankingPage = 1,
                        rankingHasMore = page.hasMore,
                        rankingLoading = false,
                    )
                }
            } catch (error: Exception) {
                if (_state.value.selectedRankingKey != key) return@launch
                _state.update {
                    it.copy(rankingLoading = false, rankingError = describe(error))
                }
            }
        }
    }

    fun loadMoreRankingAlbums() {
        val current = _state.value
        if (current.rankingLoading || current.rankingLoadingMore || !current.rankingHasMore) return
        val key = current.selectedRankingKey ?: return
        val target = current.rankings.firstOrNull { it.key == key } ?: return
        val nextPage = current.rankingPage + 1
        _state.update { it.copy(rankingLoadingMore = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    XmlyExperience(container.client(container.activeAccount))
                        .rankingAlbums(target, page = nextPage)
                }
                if (_state.value.selectedRankingKey != key) return@launch
                _state.update { state ->
                    val existing = state.rankingAlbums.mapTo(mutableSetOf()) { it.id }
                    val merged = state.rankingAlbums + page.albums.filter { existing.add(it.id) }
                    state.copy(
                        rankingAlbums = merged,
                        rankingAlbumStats = state.rankingAlbumStats + page.stats,
                        rankingTotal = page.total.coerceAtLeast(merged.size),
                        rankingPage = nextPage,
                        rankingHasMore = page.hasMore,
                        rankingLoadingMore = false,
                    )
                }
            } catch (error: Exception) {
                if (_state.value.selectedRankingKey != key) return@launch
                _state.update {
                    it.copy(rankingLoadingMore = false, message = describe(error))
                }
            }
        }
    }

    fun selectTab(tabId: Int) {
        val pageId = _state.value.channelId
        if (pageId <= 0) return
        _state.update { it.copy(tabId = tabId, homeLoading = true, homeError = null) }
        viewModelScope.launch {
            runCatching {
                val experience = withContext(Dispatchers.IO) {
                    XmlyExperience(container.client(container.activeAccount))
                }
                loadChannel(experience, pageId, tabId)
            }.onFailure { error ->
                _state.update { it.copy(homeLoading = false, homeError = describe(error)) }
            }
        }
    }

    /** A channel with tabs loads its first tab, matching the original client. */
    private fun loadChannel(experience: XmlyExperience, pageId: Int, tabId: Int?) {
        viewModelScope.launch {
            try {
                var content = withContext(Dispatchers.IO) { experience.home(pageId, tabId) }
                var selectedTab = tabId
                if (tabId == null && content.tabs.isNotEmpty()) {
                    selectedTab = content.tabs.first().tabId
                    content = withContext(Dispatchers.IO) { experience.home(pageId, selectedTab) }
                }
                _state.update {
                    it.copy(
                        sections = content.sections,
                        tabs = if (tabId == null) content.tabs else content.tabs.ifEmpty { it.tabs },
                        tabId = selectedTab,
                        homeLoading = false,
                        homeError = null,
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(homeLoading = false, homeError = describe(error), sections = emptyList())
                }
            }
        }
    }

    private fun loadCategoriesAndFirstPage(experience: XmlyExperience) {
        viewModelScope.launch {
            val currentGroups = _state.value.categoryGroups
            val groups = if (currentGroups.isNotEmpty()) {
                currentGroups
            } else {
                runCatching { withContext(Dispatchers.IO) { experience.categories() } }
                    .getOrDefault(emptyList())
            }
            if (groups.isEmpty()) return@launch
            val allCats = groups.flatMap { it.categories }
            val (visibleCats, hiddenCats) = applyCategoryPreferences(allCats)
            val activeId = _state.value.selectedCategoryId.takeIf { id -> visibleCats.any { it.id == id } }
                ?: visibleCats.firstOrNull { it.id == 3 }?.id
                ?: visibleCats.first().id
            _state.update {
                it.copy(
                    categoryGroups = groups,
                    visibleCategories = visibleCats,
                    hiddenCategories = hiddenCats,
                    selectedCategoryId = activeId,
                )
            }
            fetchCategoryAlbums(
                categoryId = activeId,
                subcategory = _state.value.selectedSubcategory,
                sort = _state.value.categorySort,
                page = 1,
                append = false,
            )
        }
    }

    fun selectCategory(categoryId: Int) {
        if (categoryId <= 0) return
        val current = _state.value
        // If user picks a currently hidden category from the all-categories sheet, restore it automatically.
        if (current.hiddenCategories.any { it.id == categoryId }) {
            showCategory(categoryId)
        }
        if (_state.value.selectedCategoryId == categoryId && _state.value.selectedSubcategory == null && _state.value.categoryAlbums.isNotEmpty()) {
            return
        }
        _state.update {
            it.copy(
                selectedCategoryId = categoryId,
                selectedSubcategory = null,
                categoryAlbums = emptyList(),
                categoryAlbumStats = emptyMap(),
                categoryPage = 0,
                categoryHasMore = false,
                categoryLoading = true,
                categoryLoadingMore = false,
            )
        }
        fetchCategoryAlbums(
            categoryId = categoryId,
            subcategory = null,
            sort = _state.value.categorySort,
            page = 1,
            append = false,
        )
    }

    private fun applyCategoryPreferences(
        all: List<teikengstudio.xmpro.model.HomeCategory>,
    ): Pair<List<teikengstudio.xmpro.model.HomeCategory>, List<teikengstudio.xmpro.model.HomeCategory>> {
        if (all.isEmpty()) return emptyList<teikengstudio.xmpro.model.HomeCategory>() to emptyList()
        val (savedOrder, savedHidden) = runCatching { container.categoryPreferences() }
            .getOrDefault(emptyList<Int>() to emptySet())
        val byId = all.associateBy { it.id }
        val hidden = all.filter { it.id in savedHidden }
        val hiddenIds = hidden.mapTo(mutableSetOf()) { it.id }
        val orderedVisible = buildList {
            for (id in savedOrder) {
                val item = byId[id]
                if (item != null && id !in hiddenIds) add(item)
            }
            val added = mapTo(mutableSetOf()) { it.id }
            for (item in all) {
                if (item.id !in hiddenIds && item.id !in added) add(item)
            }
        }
        return if (orderedVisible.isNotEmpty()) {
            orderedVisible to hidden
        } else {
            all to emptyList()
        }
    }

    private fun persistCategoryLayout(
        visible: List<teikengstudio.xmpro.model.HomeCategory>,
        hidden: List<teikengstudio.xmpro.model.HomeCategory>,
    ) {
        runCatching {
            container.setCategoryPreferences(
                visible.map { it.id },
                hidden.mapTo(mutableSetOf()) { it.id },
            )
        }
    }

    fun moveCategory(categoryId: Int, delta: Int) {
        val current = _state.value
        val list = current.visibleCategories.toMutableList()
        val index = list.indexOfFirst { it.id == categoryId }
        val target = index + delta
        if (index < 0 || target !in list.indices) return
        list.add(target, list.removeAt(index))
        persistCategoryLayout(list, current.hiddenCategories)
        _state.update { it.copy(visibleCategories = list) }
    }

    fun hideCategory(categoryId: Int) {
        val current = _state.value
        if (current.visibleCategories.size <= 1) {
            _state.update { it.copy(message = "至少保留一个分类") }
            return
        }
        val item = current.visibleCategories.firstOrNull { it.id == categoryId } ?: return
        val visible = current.visibleCategories - item
        val hidden = current.hiddenCategories + item
        persistCategoryLayout(visible, hidden)
        _state.update { it.copy(visibleCategories = visible, hiddenCategories = hidden) }
        if (current.selectedCategoryId == categoryId) {
            selectCategory(visible.first().id)
        }
    }

    fun showCategory(categoryId: Int) {
        val current = _state.value
        val item = current.hiddenCategories.firstOrNull { it.id == categoryId } ?: return
        val hidden = current.hiddenCategories - item
        val visible = current.visibleCategories + item
        persistCategoryLayout(visible, hidden)
        _state.update { it.copy(visibleCategories = visible, hiddenCategories = hidden) }
    }

    fun resetCategories() {
        runCatching { container.setCategoryPreferences(emptyList(), emptySet()) }
        val all = _state.value.categoryGroups.flatMap { it.categories }
        _state.update { it.copy(visibleCategories = all, hiddenCategories = emptyList()) }
    }

    fun selectSubcategory(subcategory: String?) {
        if (_state.value.selectedSubcategory == subcategory && _state.value.categoryAlbums.isNotEmpty()) return
        val categoryId = _state.value.selectedCategoryId
        _state.update {
            it.copy(
                selectedSubcategory = subcategory,
                categoryAlbums = emptyList(),
                categoryAlbumStats = emptyMap(),
                categoryPage = 0,
                categoryHasMore = false,
                categoryLoading = true,
                categoryLoadingMore = false,
            )
        }
        fetchCategoryAlbums(
            categoryId = categoryId,
            subcategory = subcategory,
            sort = _state.value.categorySort,
            page = 1,
            append = false,
        )
    }

    fun selectCategorySort(sort: Int) {
        if (_state.value.categorySort == sort) return
        val current = _state.value
        _state.update {
            it.copy(
                categorySort = sort,
                categoryAlbums = emptyList(),
                categoryAlbumStats = emptyMap(),
                categoryPage = 0,
                categoryHasMore = false,
                categoryLoading = true,
                categoryLoadingMore = false,
            )
        }
        fetchCategoryAlbums(
            categoryId = current.selectedCategoryId,
            subcategory = current.selectedSubcategory,
            sort = sort,
            page = 1,
            append = false,
        )
    }

    fun loadMoreCategoryAlbums() {
        val current = _state.value
        if (current.categoryLoading || current.categoryLoadingMore || !current.categoryHasMore) return
        if (current.selectedCategoryId <= 0) return
        _state.update { it.copy(categoryLoadingMore = true) }
        fetchCategoryAlbums(
            categoryId = current.selectedCategoryId,
            subcategory = current.selectedSubcategory,
            sort = current.categorySort,
            page = current.categoryPage + 1,
            append = true,
        )
    }

    fun selectNovelSubcategory(subcategory: String?) {
        if (_state.value.novelSubcategory == subcategory && (subcategory == null || _state.value.novelAlbums.isNotEmpty())) {
            return
        }
        if (subcategory == null) {
            ++novelSeq
            _state.update {
                it.copy(
                    novelSubcategory = null,
                    novelLoading = false,
                    novelLoadingMore = false,
                )
            }
            return
        }
        _state.update {
            it.copy(
                novelSubcategory = subcategory,
                novelAlbums = emptyList(),
                novelAlbumStats = emptyMap(),
                novelPage = 0,
                novelHasMore = false,
                novelLoading = true,
                novelLoadingMore = false,
            )
        }
        fetchNovelAlbums(subcategory = subcategory, sort = _state.value.novelSort, page = 1, append = false)
    }

    fun selectNovelSort(sort: Int) {
        val current = _state.value
        if (current.novelSort == sort) return
        _state.update {
            it.copy(
                novelSort = sort,
                novelAlbums = emptyList(),
                novelAlbumStats = emptyMap(),
                novelPage = 0,
                novelHasMore = false,
                novelLoading = current.novelSubcategory != null,
                novelLoadingMore = false,
            )
        }
        val sub = current.novelSubcategory ?: return
        fetchNovelAlbums(subcategory = sub, sort = sort, page = 1, append = false)
    }

    fun loadMoreNovelAlbums() {
        val current = _state.value
        val sub = current.novelSubcategory ?: return
        if (current.novelLoading || current.novelLoadingMore || !current.novelHasMore) return
        _state.update { it.copy(novelLoadingMore = true) }
        fetchNovelAlbums(subcategory = sub, sort = current.novelSort, page = current.novelPage + 1, append = true)
    }

    private fun fetchNovelAlbums(
        subcategory: String,
        sort: Int,
        page: Int,
        append: Boolean,
    ) {
        val seq = ++novelSeq
        if (!append) _state.update { it.copy(novelLoading = true) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val experience = XmlyExperience(container.client(container.activeAccount))
                    experience.categoryAlbums(
                        categoryId = 3,
                        subcategory = subcategory,
                        sort = sort,
                        page = page,
                        pageSize = 20,
                    )
                }
                if (seq != novelSeq) return@launch
                _state.update { current ->
                    val mergedAlbums = if (append) {
                        val existing = current.novelAlbums.mapTo(mutableSetOf()) { it.id }
                        current.novelAlbums + result.albums.filter { existing.add(it.id) }
                    } else {
                        result.albums
                    }
                    val mergedStats = if (append) {
                        current.novelAlbumStats + result.stats
                    } else {
                        result.stats
                    }
                    current.copy(
                        novelAlbums = mergedAlbums,
                        novelAlbumStats = mergedStats,
                        novelPage = page,
                        novelHasMore = result.hasMore,
                        novelLoading = false,
                        novelLoadingMore = false,
                    )
                }
            } catch (error: Exception) {
                if (seq != novelSeq) return@launch
                _state.update {
                    it.copy(
                        novelLoading = false,
                        novelLoadingMore = false,
                        novelHasMore = if (append) false else it.novelHasMore,
                        homeError = if (!append) describe(error) else it.homeError,
                    )
                }
            }
        }
    }

    private fun fetchCategoryAlbums(
        categoryId: Int,
        subcategory: String?,
        sort: Int,
        page: Int,
        append: Boolean,
    ) {
        val seq = ++categorySeq
        if (!append) {
            _state.update { it.copy(categoryLoading = true) }
        }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val experience = XmlyExperience(container.client(container.activeAccount))
                    experience.categoryAlbums(
                        categoryId = categoryId,
                        subcategory = subcategory,
                        sort = sort,
                        page = page,
                        pageSize = 20,
                    )
                }
                if (seq != categorySeq) return@launch
                _state.update { current ->
                    val mergedAlbums = if (append) {
                        val existing = current.categoryAlbums.mapTo(mutableSetOf()) { it.id }
                        current.categoryAlbums + result.albums.filter { existing.add(it.id) }
                    } else {
                        result.albums
                    }
                    val mergedStats = if (append) {
                        current.categoryAlbumStats + result.stats
                    } else {
                        result.stats
                    }
                    current.copy(
                        categoryAlbums = mergedAlbums,
                        categoryAlbumStats = mergedStats,
                        categoryPage = page,
                        categoryHasMore = result.hasMore,
                        categoryLoading = false,
                        categoryLoadingMore = false,
                    )
                }
            } catch (error: Exception) {
                if (seq != categorySeq) return@launch
                _state.update {
                    it.copy(
                        categoryLoading = false,
                        categoryLoadingMore = false,
                        categoryHasMore = if (append) false else it.categoryHasMore,
                        homeError = if (!append) describe(error) else it.homeError,
                    )
                }
            }
        }
    }

    // ------------------------------------------------------------------ search

    fun search(query: String, kind: String = _state.value.searchKind) {
        if (query.isBlank()) return
        _state.update {
            it.copy(
                query = query,
                searchKind = kind,
                searching = true,
                searchError = null,
                album = null,
                tracks = emptyList(),
                albums = emptyList(),
                searchPage = 0,
                searchTotal = 0,
                searchMore = false,
                searchLoadingMore = false,
            )
        }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    container.client(container.activeAccount).search(query, kind = kind)
                }
                _state.update {
                    it.copy(
                        searching = false,
                        tracks = page.tracks,
                        albums = page.albums,
                        searchPage = page.page,
                        searchTotal = page.total,
                        searchMore = hasAnotherPage(page, page.tracks.size + page.albums.size),
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(searching = false, searchError = describe(error)) }
            }
        }
    }

    /**
     * Appends the next result page.
     *
     * The search endpoint always answered with a single page of 20 rows, so the
     * list simply stopped even when thousands of matches existed. A failure here
     * stays silent: the rows already on screen remain usable and the footer just
     * stops offering more.
     */
    fun searchMore() {
        val snapshot = _state.value
        if (snapshot.query.isBlank() || snapshot.searching || snapshot.searchLoadingMore) return
        if (!snapshot.searchMore) return
        val kind = snapshot.searchKind
        val next = snapshot.searchPage + 1
        _state.update { it.copy(searchLoadingMore = true) }
        viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.IO) {
                    container.client(container.activeAccount)
                        .search(snapshot.query, kind = kind, page = next)
                }
                _state.update { state ->
                    // A keyword typed meanwhile must not be polluted by the page
                    // that was already in flight.
                    if (state.query != snapshot.query || state.searchKind != kind) {
                        state.copy(searchLoadingMore = false)
                    } else {
                        val tracks = (state.tracks + page.tracks).distinctBy { it.id }
                        val albums = (state.albums + page.albums).distinctBy { it.id }
                        val arrived = page.tracks.size + page.albums.size
                        state.copy(
                            tracks = tracks,
                            albums = albums,
                            searchPage = next,
                            searchTotal = page.total,
                            searchLoadingMore = false,
                            searchMore = arrived > 0 && hasAnotherPage(page, tracks.size + albums.size),
                        )
                    }
                }
            } catch (error: Exception) {
                _state.update { it.copy(searchLoadingMore = false, searchMore = false) }
            }
        }
    }

    /** An empty page or an unknown total ends the list. */
    private fun hasAnotherPage(page: SearchPage, loaded: Int): Boolean {
        if (loaded == 0) return false
        if (page.total > 0) return loaded < page.total
        return page.tracks.size + page.albums.size >= page.pageSize
    }

    fun clearSearch() = _state.update {
        it.copy(
            query = "",
            tracks = emptyList(),
            albums = emptyList(),
            searchError = null,
            searchPage = 0,
            searchTotal = 0,
            searchMore = false,
            searchLoadingMore = false,
        )
    }

    fun openAlbum(albumId: String) {
        _state.update { it.copy(album = null, albumLoading = true, albumError = null) }
        viewModelScope.launch {
            try {
                val client = container.client(container.activeAccount)
                val (page, resume) = coroutineScope {
                    val detail = async(Dispatchers.IO) { client.album(albumId) }
                    // One extra lookup beside the album fetch; it only decides how
                    // the big play button is labelled, so a failure stays harmless.
                    val where = async(Dispatchers.IO) {
                        runCatching {
                            XmlyHistory(client).newest().firstOrNull {
                                it.track.albumKey == xmlyIdentifier(albumId)
                            }
                        }.getOrNull()
                    }
                    detail.await() to where.await()
                }
                _state.update { it.copy(album = page, albumLoading = false, albumResume = resume) }
            } catch (error: Exception) {
                _state.update { it.copy(albumLoading = false, albumError = describe(error)) }
            }
        }
    }

    fun closeAlbum() = _state.update {
        it.copy(
            album = null,
            albumError = null,
            albumLoading = false,
            albumRangeStart = null,
            albumRangeEnd = null,
            albumRangeBusy = false,
            albumResume = null,
        )
    }

    /**
     * Limits the episode list to `[start]..[end]` and loads whatever album pages
     * that window needs. Long serials run to thousands of episodes while the
     * album endpoint pages 200 at a time, so jumping to 900..1000 has to fetch.
     */
    fun setAlbumRange(start: Int?, end: Int?) {
        val page = _state.value.album ?: return
        if (start == null || end == null) {
            _state.update { it.copy(albumRangeStart = null, albumRangeEnd = null) }
            return
        }
        val total = maxOf(page.total, page.tracks.size)
        val from = start.coerceIn(1, total)
        val to = end.coerceIn(from, total)
        if (page.tracks.size >= to) {
            _state.update { it.copy(albumRangeStart = from, albumRangeEnd = to) }
            return
        }
        _state.update { it.copy(albumRangeStart = from, albumRangeEnd = to, albumRangeBusy = true) }
        viewModelScope.launch {
            try {
                val size = teikengstudio.xmpro.model.XMLY_ALBUM_PAGE_SIZE
                val firstPage = (page.tracks.size / size) + 1
                val lastPage = (to + size - 1) / size
                val merged = withContext(Dispatchers.IO) {
                    val client = container.client(container.activeAccount)
                    var tracks = page.tracks
                    for (index in firstPage..lastPage) {
                        val next = client.album(page.album.id, page = index)
                        tracks = (tracks + next.tracks).distinctBy { track -> track.id }
                    }
                    tracks.sortedBy { track -> track.orderNo ?: Int.MAX_VALUE }
                }
                _state.update { current ->
                    val existing = current.album ?: return@update current
                    current.copy(
                        album = teikengstudio.xmpro.model.AlbumPage(
                            album = existing.album,
                            tracks = merged,
                            page = existing.page,
                            pageSize = existing.pageSize,
                            total = existing.total,
                        ),
                        albumRangeBusy = false,
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(albumRangeBusy = false, message = describe(error)) }
            }
        }
    }

    // ------------------------------------------------------------------ player

    fun play(track: Track, resumePositionMs: Long = 0) = playQueue(listOf(track), 0, resumePositionMs)

    // Start the chosen episode immediately. Enrich its queue after playback starts.
    fun playInAlbum(track: Track, resumePositionMs: Long = 0) {
        if (track.isLocal) {
            playLocal(track, resumePositionMs)
            return
        }
        val known = _state.value.queueAll
        val index = known.indexOfFirst { it.id == track.id }
        if (index >= 0) playQueue(known, index, resumePositionMs) else play(track, resumePositionMs)
    }

    fun playLocal(track: Track, resumeMs: Long = 0) {
        val queue = _state.value.localTracks.filter { it.album == track.album }
        val index = queue.indexOfFirst { it.id == track.id }
        if (index < 0) {
            _state.update { it.copy(message = "找不到音频, 请重新导入") }
            return
        }
        playQueue(queue, index, resumeMs.takeIf { it > 0 } ?: container.localAudio.position(track))
    }

    fun importAudio(files: List<android.net.Uri>) {
        if (files.isEmpty() || _state.value.importingAudio) return
        _state.update { it.copy(importingAudio = true) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { container.localAudio.importFiles(files) }
            val tracks = withContext(Dispatchers.IO) { container.localAudio.tracks() }
            _state.update { it.copy(importingAudio = false, localTracks = tracks, message = result) }
        }
    }

    fun removeLocal(track: Track) {
        if (!track.isLocal || _state.value.importingAudio) return
        if (_state.value.playing?.id == track.id) stopPlayback()
        val result = container.localAudio.remove(track)
        if (!result) {
            _state.update { it.copy(message = "移除失败") }
            return
        }
        val current = _state.value
        val queue = current.queue.filterNot { it.id == track.id }
        val index = queue.indexOfFirst { it.id == current.playing?.id }
        _state.update {
            it.copy(
                localTracks = it.localTracks - track,
                queue = queue, queueAll = it.queueAll.filterNot { item -> item.id == track.id },
                queueIndex = if (index >= 0) index else it.queueIndex.coerceAtMost(queue.lastIndex).coerceAtLeast(0),
            )
        }
        publishQueue()
        schedulePreloadNext()
        if (current.playing?.isLocal == true) persistSession(_position.value)
    }

    /**
     * Pulls the whole album into the play list.
     *
     * Playing one episode used to leave the queue holding only the page it came
     * from, so a 1500-episode serial offered a hundred entries. Every entry
     * point now ends up here: the album is paged in the background, three pages
     * at a time, and each arrival widens the list around the playing episode.
     */
    private fun ensureFullAlbumQueue(albumId: String) {
        if (albumId.isEmpty()) return
        val current = _state.value
        if (queueAlbumId == albumId && extendQueueJob?.isActive == true) return
        if (queueAlbumId == albumId && queueAlbumTotal > 0 && current.queueAll.size >= queueAlbumTotal) return
        extendQueueJob?.cancel()
        queueAlbumId = albumId
        queueAlbumTotal = 0
        extendQueueJob = viewModelScope.launch {
            _state.update { it.copy(queueLoading = true) }
            try {
                val client = container.client(container.activeAccount)
                val first = withContext(Dispatchers.IO) { client.album(albumId, page = 1) }
                if (queueAlbumId != albumId) return@launch
                val pageSize = first.pageSize.coerceAtLeast(1)
                val total = first.total
                val pages = ((total + pageSize - 1) / pageSize).coerceAtMost(MAX_ALBUM_PAGES)
                val loaded = sortedMapOf(1 to first.tracks)
                // Prioritise neighbours of a deep history/search result, even for a very long book.
                val anchor = current.queue.getOrNull(current.queueIndex)
                val hint = anchor?.let { it.orderNo ?: it.episode ?: episodeHint(it.title) }
                val preferred = hint?.takeIf { it > 0 }?.let { (it - 1) / pageSize + 1 }
                if (preferred != null && preferred in 2..pages && current.queue.size == 1) {
                    val near = runCatching { withContext(Dispatchers.IO) { client.album(albumId, page = preferred) } }
                        .getOrNull()
                    if (near != null) {
                        loaded[preferred] = near.tracks
                        extendQueue(albumId, near.tracks)
                    }
                }
                mergePages(loaded).takeIf { it.isNotEmpty() }?.let { extendQueue(albumId, it) }
                if (pages > 1) {
                    for (batch in (2..pages).filterNot { it in loaded }.chunked(QUEUE_PAGE_FETCH)) {
                        val results = batch.map { index ->
                            index to runCatching {
                                withContext(Dispatchers.IO) { client.album(albumId, page = index) }
                            }.getOrNull()
                        }
                        for ((index, data) in results) {
                            if (data != null) loaded[index] = data.tracks
                        }
                        val merged = mergePages(loaded)
                        if (merged.isNotEmpty()) extendQueue(albumId, merged)
                    }
                }
                queueAlbumTotal = total
            } catch (_: Exception) {
                // Paging can fail on a flaky network; the episodes that did
                // arrive stay, and the next play retries the missing ones.
            } finally {
                _state.update { it.copy(queueLoading = false) }
            }
        }
    }

    /** Flattens the loaded pages in order, dropping episodes seen twice. */
    private fun mergePages(pages: Map<Int, List<Track>>): List<Track> {
        val seen = HashSet<String>()
        val out = ArrayList<Track>()
        for (page in pages.keys.sorted()) {
            for (track in pages.getValue(page)) {
                if (seen.add(track.id)) out += track
            }
        }
        return out
    }

    /** Swaps in a longer album list without touching playback. */
    private fun extendQueue(albumId: String, tracks: List<Track>) {
        val current = _state.value
        val anchorId = current.queue.getOrNull(current.queueIndex)?.id ?: current.playing?.id ?: return
        val belongs = (current.queueAll + current.queue).any { it.albumKey == albumId }
        if (!belongs) return
        val index = tracks.indexOfFirst { it.id == anchorId }
        if (index < 0) return
        val from = current.queueFrom
        val to = current.queueTo
        val window = if (from != null && to != null) {
            tracks.filter { track ->
                val order = track.orderNo ?: (tracks.indexOf(track) + 1)
                order in from..to
            }
        } else {
            tracks
        }
        if (window.isEmpty()) return
        val windowIndex = window.indexOfFirst { it.id == anchorId }.coerceAtLeast(0)
        android.util.Log.i("XMProQueue", "extendQueue apply: all=${tracks.size} window=${window.size} idx=$windowIndex anchor=$anchorId")
        _state.update {
            it.copy(queueAll = tracks, queue = window, queueIndex = windowIndex)
        }
        publishQueue()
        val ready = preloadedNext
        if (ready == null || windowIndex != current.queueIndex || window.getOrNull(ready.queueIndex)?.id != ready.track.id ||
            current.playbackMode == PlaybackMode.RepeatAll && window.size != current.queue.size
        ) schedulePreloadNext()
    }

    /** Plays [track] inside [queue] so next/previous walk the same list. */
    fun playQueue(queue: List<Track>, index: Int, resumePositionMs: Long = 0, verifyCloud: Boolean = false) {
        val track = queue.getOrNull(index) ?: return
        val requestedAt = android.os.SystemClock.elapsedRealtime()
        startPending = true
        val previous = _state.value
        val account = container.activeAccount
        val verify = verifyCloud && account != null && !track.isLocal && !track.isRadio
        val localPlace = previous.albumPositions[track.albumKey]?.firstOrNull { it.track.id == track.id }
            ?.takeIf { account == previous.account }
        val deviceMs = localPlace?.let { (it.positionSeconds * 1000).toLong() } ?: resumePositionMs
        val keepFull = previous.queueAll.isNotEmpty() && (queue === previous.queue || queue === previous.queueAll)
        val keepRange = keepFull && queue === previous.queue
        if (!keepFull) {
            val sameAlbum = previous.playing?.albumKey?.isNotEmpty() == true &&
                previous.playing.albumKey == track.albumKey
            if (!sameAlbum) extendQueueJob?.cancel()
        }
        android.util.Log.i("XMProQueue", "playQueue in=${queue.size} idx=$index keepFull=$keepFull keepRange=$keepRange prevAll=${previous.queueAll.size} prevQueue=${previous.queue.size}")
        lastPlayStartedAt = System.currentTimeMillis()
        outroSkippedTrackId = null
        // Report the outgoing track before the player swaps media.
        playJob?.cancel()
        if (sessionTrack != null && (sessionTrack?.id != track.id || verify)) syncProgress()
        sessionTrack = null
        resolvingPlayRequest = true
        ticker?.cancel()
        invalidatePreload(clearPlayer = false)
        if (playback.hasMedia()) playback.stop()
        _position.value = resumePositionMs
        _state.update {
            it.copy(
                playing = track, playingTitle = track.title, isPlaying = false, playRequestedAt = requestedAt,
                playingQuality = "", audioInfo = "", preparing = true, buffering = false,
                checkingCloud = verify, cloudConflict = false, deviceResumeMs = deviceMs,
                playError = null, restoredSession = false, durationMs = (track.duration * 1000).toLong(),
            )
        }
        _state.update {
            if (keepFull) {
                it.copy(
                    message = null,
                    queue = queue,
                    queueFrom = if (keepRange) it.queueFrom else null,
                    queueTo = if (keepRange) it.queueTo else null,
                    queueIndex = index,
                )
            } else {
                it.copy(
                    message = null,
                    queue = queue,
                    queueAll = queue,
                    queueFrom = null,
                    queueTo = null,
                    queueIndex = index,
                )
            }
        }
        val request = ++playRequest
        playJob = viewModelScope.launch {
            try {
                val quality = _state.value.quality
                val cloudRead = if (verify) async(Dispatchers.IO) {
                    runCatching {
                        val history = XmlyHistory(container.client(account))
                        cloud.resume(account, track, localPlace, { account == container.activeAccount }) {
                            history.progress(track.albumKey, track.number)
                        }
                    }
                } else null
                val smartTrim = previous.skipTrimEnabled &&
                    previous.skipTrimMode == teikengstudio.xmpro.player.SmartSkip.MODE_SMART
                val source = async(Dispatchers.IO) { runCatching { resolveEpisode(track, index, quality, account) } }
                val recommendation = if (smartTrim && track.albumKey.isNotEmpty()) {
                    async { ensureSkipSegment(track.albumKey) }
                } else null
                val checked = cloudRead?.await()
                if (request != playRequest) return@launch
                if (verify && account != container.activeAccount) {
                    stopPlayback()
                    return@launch
                }
                if (checked?.isFailure == true) {
                    source.cancel()
                    recommendation?.cancel()
                    resolvingPlayRequest = false
                    PlaybackQueueBridge.notifyTransitionFinished()
                    _position.value = deviceMs
                    _state.update {
                        it.copy(preparing = false, checkingCloud = false, cloudConflict = true, playError = "云端进度尚未确认")
                    }
                    return@launch
                }
                val resumeMs = checked?.getOrNull() ?: resumePositionMs
                val prepared = source.await().getOrThrow()
                val played = prepared.track
                // A newer tap already won; drop this result instead of overriding it.
                if (request != playRequest) return@launch
                val albumKey = played.albumKey.ifEmpty { track.albumKey }
                val segment = if (prepared.quality == "本地文件") skipSegmentCache[albumKey]
                    else recommendation?.await() ?: skipSegmentCache[albumKey]
                if (request != playRequest) return@launch
                applyRecommendedSkipState(albumKey, segment)
                val startAt = if (track.isLive) androidx.media3.common.C.TIME_UNSET else if (resumeMs > 0) {
                    resumeMs
                } else {
                    if (track.isRadio) 0L else introSeekMs(played.duration, albumKey)
                }
                if (!track.isLocal && !track.isRadio && account != container.activeAccount) {
                    stopPlayback()
                    return@launch
                }
                val ready = prepared.copy(startPositionMs = startAt)
                playback.setVolume(_state.value.playVolume)
                playback.setSpeed(if (track.isLive) 1f else _state.value.speed)
                playback.start(
                    url = ready.url,
                    title = ready.track.title,
                    artist = listOfNotNull(
                        ready.track.album.takeIf { it.isNotEmpty() },
                        ready.track.artist.takeIf { it.isNotEmpty() },
                    ).joinToString(" · "),
                    artworkUrl = ready.track.coverUrl,
                    mediaId = ready.track.id,
                    durationMs = ready.durationMs,
                    startPositionMs = ready.startPositionMs,
                ) {
                    if (request != playRequest) return@start
                    resolvingPlayRequest = false
                    _position.value = startAt.coerceAtLeast(0L)
                    sessionTrack = ready.track
                    sessionStartedAt = System.currentTimeMillis()
                    sessionIdentity = ready.accountIdentity
                    _state.update {
                        it.copy(
                            playing = ready.track,
                            playingQuality = ready.quality, playingTitle = ready.track.title,
                            durationMs = ready.durationMs,
                            preparing = false, checkingCloud = false, restoredSession = false,
                        )
                    }
                    if (!played.isLocal && !played.isRadio) prefetchDanmaku(played.number)
                    publishQueue()
                    persistSession(startAt)
                    // Whatever the entry point was, the play list becomes the
                    // whole album from here on.
                    played.albumKey.takeIf { it.isNotEmpty() }?.let { ensureFullAlbumQueue(it) }
                    // Record the switch immediately: leaving the app straight
                    // after picking another episode must still move the cloud
                    // history, and the exit write may not survive the process.
                    if (!verify) syncProgress(startAt)
                    schedulePreloadNext()
                }
            } catch (error: Exception) {
                if (request == playRequest) {
                    resolvingPlayRequest = false
                    PlaybackQueueBridge.notifyTransitionFinished()
                    _state.update { state ->
                        state.copy(preparing = false, checkingCloud = false, playError = describe(error), message = describe(error))
                    }
                }
            }
        }
    }

    /** Resolves one playable source without mutating UI or player state. */
    private suspend fun resolveEpisode(
        track: Track,
        index: Int,
        quality: String,
        account: String?,
    ): PreparedEpisode {
        if (track.isRadio) {
            val schedule = radio.schedule(requireNotNull(track.stationId))
            return PreparedEpisode(
                index, track, schedule.url(track), if (track.isLive) "电台直播" else "电台回听",
                null, (track.duration * 1000).toLong(),
            )
        }
        // A downloaded episode plays from disk: no resolution round trip, no
        // signed URL to expire, and it works with no network at all.
        val local = container.localAudio.fileFor(track) ?: container.downloads.localFile(track.id)
        val played: Track
        val url: String
        val label: String
        if (local != null) {
            played = track
            url = local.toURI().toString()
            label = "本地文件"
        } else {
            val resolved = resolveTrackWithRetry(track.number, quality, account)
            played = resolved.track
            url = resolved.url
            label = resolved.actualQuality
        }
        // The resolve payload does not always carry the length, but the
        // catalogue entry does; the notification needs it to show a total.
        val durationSeconds = played.duration.takeIf { it > 0 } ?: track.duration
        return PreparedEpisode(
            queueIndex = index,
            track = played,
            url = url,
            quality = label,
            accountIdentity = account,
            durationMs = (durationSeconds * 1000).toLong(),
        )
    }

    /**
     * Retries transient network errors when resolving an episode URL so a brief
     * radio wake-up stall while the screen is locked does not abort playback.
     */
    private suspend fun resolveTrackWithRetry(
        trackNumber: String,
        quality: String,
        account: String?,
    ): teikengstudio.xmpro.model.ResolvedAudio {
        var lastError: Exception? = null
        val delays = longArrayOf(0L, 1_000L, 2_500L)
        for (waitMs in delays) {
            if (waitMs > 0) delay(waitMs)
            try {
                return withContext(Dispatchers.IO) {
                    container.client(account).resolve(trackNumber, quality)
                }
            } catch (error: Exception) {
                lastError = error
                if (error !is java.io.IOException) throw error
            }
        }
        throw lastError ?: java.io.IOException("resolve failed")
    }

    /** Plays the currently opened album from [track]'s position. */
    /**
     * Restricts the play queue to one slice of episodes.
     *
     * The queue keeps the slice it was built from, so a second pick still works
     * after the first one narrowed it. Playback stays on the same episode when it
     * falls inside the new slice, otherwise it starts at the slice's first item.
     */
    fun setQueueRange(start: Int?, end: Int?) {
        val current = _state.value
        val full = current.queueAll.ifEmpty { current.queue }
        if (full.isEmpty()) return
        if (start == null || end == null) {
            val index = full.indexOfFirst { it.id == current.playing?.id }.coerceAtLeast(0)
            _state.update { it.copy(queueAll = full, queue = full, queueIndex = index, queueFrom = null, queueTo = null) }
            publishQueue()
            schedulePreloadNext()
            return
        }
        val window = full.filter { track ->
            val order = track.orderNo ?: (full.indexOf(track) + 1)
            order in start..end
        }
        if (window.isEmpty()) return
        val index = window.indexOfFirst { it.id == current.playing?.id }.coerceAtLeast(0)
        _state.update {
            it.copy(queueAll = full, queue = window, queueIndex = index, queueFrom = start, queueTo = end)
        }
        publishQueue()
        schedulePreloadNext()
    }

    fun playAlbum(track: Track) {
        val tracks = _state.value.albumTracks().ifEmpty { listOf(track) }
        playQueue(tracks, tracks.indexOf(track).coerceAtLeast(0))
    }

    /**
     * Starts the album where it was left off.
     *
     * The remembered episode is often outside the loaded page, so the containing
     * page is fetched when the visible list does not hold it.
     */
    fun playAlbumFrom(track: Track, resumePositionMs: Long = 0) {
        val tracks = _state.value.albumTracks()
        val index = tracks.indexOfFirst { it.id == track.id }
        if (index >= 0) playQueue(tracks, index, resumePositionMs, verifyCloud = true)
        else resumeCloud(track, resumePositionMs)
    }

    fun resumeCloud(track: Track, positionMs: Long) {
        playQueue(listOf(track), 0, positionMs, verifyCloud = true)
    }

    fun resumeFromDevice() {
        val current = _state.value
        if (current.cloudConflict) playQueue(current.queue, current.queueIndex, current.deviceResumeMs)
    }

    /** Plays the "listening updates" feed from [track]'s position. */
    fun playUpdates(track: Track) {
        val tracks = _state.value.updates.map { it.track }
        val index = tracks.indexOfFirst { it.id == track.id }
        // The feed can drop an episode between the tap and the play; playing
        // the album around it is far better than ignoring the tap.
        if (index < 0) playInAlbum(track) else playQueue(tracks, index)
    }

    /**
     * Resolves the authoritative queue and index to step from.
     *
     * Anchoring on [UiState.playing] prevents stale indices or a browsed range
     * slice (that does not contain the playing episode) from jumping far ahead.
     */
    private fun activeQueueAndIndex(current: UiState): Pair<List<Track>, Int> {
        val playingId = current.playing?.id
        if (!resolvingPlayRequest && playingId != null) {
            val inSlice = current.queue.indexOfFirst { it.id == playingId }
            if (inSlice >= 0) return current.queue to inSlice
            val inFull = current.queueAll.indexOfFirst { it.id == playingId }
            if (inFull >= 0) return current.queueAll to inFull
        }
        return current.queue to current.queueIndex
    }

    fun next() {
        val current = _state.value
        if (current.playing?.isRadio == true) return
        val (list, base) = activeQueueAndIndex(current)
        val index = preloadedNext?.queueIndex?.takeIf { list === current.queue }
            ?: nextPlaybackIndex(current.playbackMode, base, list.size, false, Random.nextInt())
        if (index == null) {
            PlaybackQueueBridge.notifyTransitionFinished()
            _state.update { it.copy(message = "没有下一集") }
            return
        }
        if (list === current.queue) advanceToIndex(index) else playQueue(list, index)
    }

    /**
     * Steps to the previous episode.
     *
     * This used to rewind the current episode when it had been playing for more
     * than five seconds, which made the previous button in the app, on the lock
     * screen and in the ColorOS media card look broken: it never moved back a
     * book chapter. Rewinding is what the -10s button is for.
     */
    fun previous() {
        val current = _state.value
        if (current.playing?.isRadio == true) return
        val (list, base) = activeQueueAndIndex(current)
        val index = previousPlaybackIndex(current.playbackMode, base, list.size, Random.nextInt())
        if (index == null) {
            playback.seekTo(0)
            PlaybackQueueBridge.notifyTransitionFinished()
            return
        }
        playQueue(list, index)
    }

    fun skipBy(deltaMs: Long) {
        playback.skipBy(deltaMs)
        publishPosition()
    }

    /** Mirrors the queue into the service so notification buttons know the bounds. */
    private fun publishQueue() {
        val current = _state.value
        val (list, index) = activeQueueAndIndex(current)
        PlaybackQueueBridge.publish(
            PlaybackQueueBridge.Snapshot(
                index = index,
                size = list.size,
                tracks = list,
                playingId = current.playing?.id,
                mode = if (current.playing?.isRadio == true) PlaybackMode.CurrentOnly else current.playbackMode,
                sleepAtTrackEnd = current.sleepAtTrackEnd,
            ),
        )
    }

    /** Cancels stale resolution and removes the queued Media3 successor. */
    private fun invalidatePreload(clearPlayer: Boolean = true) {
        preloadRequest++
        preloadJob?.cancel()
        preloadJob = null
        preloadedNext = null
        if (clearPlayer) playback.clearPreloadedNext(_state.value.playing?.id)
    }

    /** Drops an outdated successor, then starts a replacement when near the end. */
    private fun schedulePreloadNext() {
        invalidatePreload()
        ensurePreloadNext()
    }

    /** Resolves and queues exactly one successor for gapless list playback. */
    private fun ensurePreloadNext() {
        if (preloadedNext != null || preloadJob?.isActive == true) return
        val current = _state.value
        val playing = current.playing ?: return
        if (playing.isRadio) return
        if (resolvingPlayRequest || current.restoredSession || current.sleepAtTrackEnd || !playback.hasMedia()) return
        if (current.queue.getOrNull(current.queueIndex)?.id != playing.id) return
        val remaining = current.durationMs - playback.currentPosition()
        // Signed media URLs can expire during a long audiobook. Resolve near the
        // tail instead of at the beginning; unknown and short durations start now.
        if (current.durationMs > 0 && remaining > NEXT_PRELOAD_LEAD_MS) return
        val mode = current.playbackMode
        val targetIndex = nextPlaybackIndex(
            mode = mode,
            currentIndex = current.queueIndex,
            queueSize = current.queue.size,
            automatic = true,
            randomDraw = Random.nextInt(),
        ) ?: return
        // Repeating the current source needs no second URL or MediaItem.
        if (targetIndex == current.queueIndex) return
        val target = current.queue.getOrNull(targetIndex) ?: return
        val request = preloadRequest
        val currentId = playing.id
        val quality = current.quality
        val account = container.activeAccount
        preloadJob = viewModelScope.launch {
            val prepared = runCatching {
                withContext(Dispatchers.IO) {
                    resolveEpisode(target, targetIndex, quality, account)
                }
            }.getOrNull() ?: return@launch
            val latest = _state.value
            if (request != preloadRequest || latest.playing?.id != currentId) return@launch
            if (latest.queueIndex != current.queueIndex || latest.playbackMode != mode) return@launch
            if (latest.queue.getOrNull(targetIndex)?.id != target.id) return@launch
            val ready = prepared.copy(startPositionMs = introSeekMs(prepared.track.duration, prepared.track.albumKey))
            preloadedNext = ready
            playback.preloadNext(
                currentMediaId = currentId,
                url = ready.url,
                title = ready.track.title,
                artist = listOfNotNull(
                    ready.track.album.takeIf { it.isNotEmpty() },
                    ready.track.artist.takeIf { it.isNotEmpty() },
                ).joinToString(" · "),
                artworkUrl = ready.track.coverUrl,
                mediaId = ready.track.id,
                durationMs = ready.durationMs,
            )
        }
    }

    /** Uses the prepared MediaItem when available, with normal resolution as fallback. */
    private fun advanceToIndex(index: Int) {
        val current = _state.value
        if (index == current.queueIndex) {
            repeatCurrentSession()
            return
        }
        val prepared = preloadedNext
        lastAdvanceAt = System.currentTimeMillis()
        if (prepared?.queueIndex == index && playback.advanceToPreloaded(prepared.track.id)) return
        playQueue(current.queue, index)
    }

    private fun repeatCurrentSession() {
        val current = _state.value
        val track = current.playing ?: return
        syncProgress()
        outroSkippedTrackId = null
        val startAt = introSeekMs(track.duration, track.albumKey)
        playback.repeatCurrent(startAt)
        sessionStartedAt = System.currentTimeMillis()
        lastPlayStartedAt = sessionStartedAt
        lastAdvanceAt = sessionStartedAt
        _position.value = startAt
        _state.update { it.copy(isPlaying = true) }
    }

    /** Commits the app-owned queue state after Media3 switches to a prepared item. */
    private fun onPlaybackTransition(transition: PlaybackTransition) {
        val current = _state.value
        val prepared = preloadedNext ?: return
        if (current.playing?.id != transition.fromMediaId) return
        if (prepared.track.id != transition.toMediaId) return
        if (current.queue.getOrNull(prepared.queueIndex)?.id != prepared.track.id) return
        syncProgress(transition.fromPositionMs)
        preloadRequest++
        preloadJob = null
        preloadedNext = null
        if (prepared.startPositionMs > 0) playback.seekTo(prepared.startPositionMs)
        outroSkippedTrackId = null
        sessionTrack = prepared.track
        sessionStartedAt = System.currentTimeMillis()
        sessionIdentity = prepared.accountIdentity
        lastPlayStartedAt = sessionStartedAt
        _position.value = prepared.startPositionMs
        _state.update {
            it.copy(
                playing = prepared.track,
                playingQuality = prepared.quality, playingTitle = prepared.track.title, playRequestedAt = 0L,
                queueIndex = prepared.queueIndex,
                durationMs = prepared.durationMs,
                message = null,
            )
        }
        publishQueue()
        persistSession(prepared.startPositionMs)
        prefetchDanmaku(prepared.track.number)
        syncProgress(prepared.startPositionMs)
        schedulePreloadNext()
    }

    private var lastAdvanceAt = 0L

    /** When the last play request was issued, to ignore the outgoing item's ENDED. */
    private var lastPlayStartedAt = 0L

    /**
     * Rolls onto the next episode when one finishes on its own.
     *
     * The trim ticker advances at the tail as well, so the first caller wins and
     * the other one is dropped instead of skipping an episode.
     */
    private fun onTrackEnded(mediaId: String?) {
        val current = _state.value
        if (current.queue.isEmpty() && current.queueAll.isEmpty()) return
        if (resolvingPlayRequest || current.playError != null) return
        val now = System.currentTimeMillis()
        // Swapping media makes the player report ENDED for the item that is
        // leaving; rolling on then would jump straight past the episode the user
        // just picked.
        if (mediaId != null && current.playing != null && mediaId != current.playing?.id) return
        if (mediaId == null && now - lastPlayStartedAt < 1500L) return
        if (now - lastAdvanceAt < 250L) return
        lastAdvanceAt = now
        if (current.sleepAtTrackEnd) {
            PlaybackQueueBridge.notifyTransitionFinished()
            pauseForSleep("本集播完, 已停止播放")
            return
        }
        val (list, base) = activeQueueAndIndex(current)
        val target = if (current.playing?.isRadio == true) null else {
            preloadedNext?.queueIndex?.takeIf { list === current.queue }
                ?: nextPlaybackIndex(current.playbackMode, base, list.size, true, Random.nextInt())
        }
        when {
            target == null -> {
                syncProgress()
                invalidatePreload()
                playback.pause()
                persistSession(0)
                PlaybackQueueBridge.notifyTransitionFinished()
                _state.update { it.copy(isPlaying = false) }
            }
            target == base -> repeatCurrentSession()
            list === current.queue -> advanceToIndex(target)
            else -> playQueue(list, target)
        }
    }

    fun setDanmakuEnabled(enabled: Boolean) {
        container.setDanmakuEnabled(enabled)
        _state.update { it.copy(danmakuEnabled = enabled) }
        if (enabled) {
            val number = _state.value.playing?.number.orEmpty()
            if (number.isNotEmpty() && _state.value.danmakuTrackNumber != number) {
                prefetchDanmaku(number)
            }
        } else {
            danmakuJob?.cancel()
            danmakuJob = null
        }
    }

    private fun prefetchDanmaku(number: String) {
        if (number.startsWith("radio:") || number.startsWith("local:") || number.isEmpty() || !_state.value.danmakuEnabled) return
        danmakuCache[number]?.let { cached ->
            _state.update { it.copy(danmakuComments = cached, danmakuTrackNumber = number) }
            return
        }
        danmakuJob?.cancel()
        _state.update {
            if (it.danmakuTrackNumber == number) it
            else it.copy(danmakuComments = emptyList(), danmakuTrackNumber = number)
        }
        val identity = container.activeAccount
        danmakuJob = viewModelScope.launch {
            val fetched = runCatching {
                withContext(Dispatchers.IO) {
                    container.client(identity).trackComments(number, page = 1, pageSize = 30)
                }
            }.getOrNull() ?: return@launch
            cacheDanmaku(number, fetched.comments)
            _state.update { state ->
                if (state.playing?.number == number) {
                    state.copy(danmakuComments = fetched.comments, danmakuTrackNumber = number)
                } else {
                    state
                }
            }
        }
    }

    private fun cacheDanmaku(number: String, list: List<teikengstudio.xmpro.model.Comment>) {
        if (number.isEmpty()) return
        danmakuCache.remove(number)
        danmakuCache[number] = list
        while (danmakuCache.size > 30) {
            val oldest = danmakuCache.keys.firstOrNull() ?: break
            danmakuCache.remove(oldest)
        }
    }

    // ------------------------------------------------------------------ comments

    /** Opens the comment sheet for whatever is playing (defaults to track scope). */
    fun openComments() {
        val track = _state.value.playing ?: return
        _state.update {
            it.copy(
                commentsOpen = true,
                commentsScope = "track",
                commentsAlbumId = track.albumKey.ifEmpty { null },
                comments = emptyList(),
                commentsPage = 0,
                commentsTotal = 0,
                commentsHasMore = false,
                commentsError = null,
            )
        }
        loadComments(track.number, 1)
    }

    /** Opens the album-level ("全书") comment sheet for [albumId]. */
    fun openAlbumComments(albumId: String) {
        val clean = albumId.trim()
        if (clean.isEmpty()) return
        _state.update {
            it.copy(
                commentsOpen = true,
                commentsScope = "album",
                commentsAlbumId = clean,
                comments = emptyList(),
                commentsPage = 0,
                commentsTotal = 0,
                commentsHasMore = false,
                commentsError = null,
            )
        }
        loadAlbumComments(clean, 1, _state.value.commentsHot)
    }

    fun setCommentsScope(scope: String) {
        val normalized = if (scope == "album") "album" else "track"
        val current = _state.value
        if (current.commentsScope == normalized && current.comments.isNotEmpty()) return
        if (normalized == "album") {
            val albumId = current.commentsAlbumId
                ?: current.playing?.albumKey?.takeIf { it.isNotEmpty() }
                ?: current.album?.album?.id
                ?: return
            _state.update {
                it.copy(
                    commentsScope = "album",
                    commentsAlbumId = albumId,
                    comments = emptyList(),
                    commentsPage = 0,
                    commentsTotal = 0,
                    commentsHasMore = false,
                    commentsError = null,
                )
            }
            loadAlbumComments(albumId, 1, current.commentsHot)
        } else {
            val track = current.playing ?: return
            _state.update {
                it.copy(
                    commentsScope = "track",
                    comments = emptyList(),
                    commentsPage = 0,
                    commentsTotal = 0,
                    commentsHasMore = false,
                    commentsError = null,
                )
            }
            loadComments(track.number, 1)
        }
    }

    fun setCommentsHot(hot: Boolean) {
        val current = _state.value
        if (current.commentsHot == hot && current.comments.isNotEmpty()) return
        val albumId = current.commentsAlbumId
            ?: current.album?.album?.id
            ?: current.playing?.albumKey?.takeIf { it.isNotEmpty() }
            ?: return
        _state.update {
            it.copy(
                commentsHot = hot,
                comments = emptyList(),
                commentsPage = 0,
                commentsTotal = 0,
                commentsHasMore = false,
                commentsError = null,
            )
        }
        loadAlbumComments(albumId, 1, hot)
    }

    fun closeComments() { _state.update { it.copy(commentsOpen = false) } }

    fun loadMoreComments() {
        val current = _state.value
        if (current.commentsLoading || !current.commentsHasMore) return
        if (current.commentsScope == "album") {
            val albumId = current.commentsAlbumId ?: return
            loadAlbumComments(albumId, current.commentsPage + 1, current.commentsHot)
        } else {
            val track = current.playing ?: return
            loadComments(track.number, current.commentsPage + 1)
        }
    }

    fun retryComments() {
        val current = _state.value
        if (current.commentsScope == "album") {
            val albumId = current.commentsAlbumId ?: return
            loadAlbumComments(albumId, 1, current.commentsHot)
        } else {
            val track = current.playing ?: return
            loadComments(track.number, 1)
        }
    }

    private fun loadAlbumComments(albumId: String, page: Int, hot: Boolean) {
        val identity = container.activeAccount
        _state.update { it.copy(commentsLoading = true, commentsError = null) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    container.client(identity).albumComments(albumId, page = page, hot = hot)
                }
                _state.update { state ->
                    if (state.commentsScope != "album" || state.commentsAlbumId != albumId || state.commentsHot != hot) {
                        return@update state
                    }
                    state.copy(
                        comments = if (page <= 1) result.comments else state.comments + result.comments,
                        commentsPage = result.page,
                        commentsTotal = result.total,
                        commentsHasMore = result.hasMore,
                        commentsLoading = false,
                        commentsError = null,
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(commentsLoading = false, commentsError = describe(error))
                }
            }
        }
    }

    private fun loadComments(number: String, page: Int) {
        val identity = container.activeAccount
        _state.update { it.copy(commentsLoading = true, commentsError = null) }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    container.client(identity).trackComments(number, page)
                }
                if (page <= 1) cacheDanmaku(number, result.comments)
                _state.update { state ->
                    val syncDanmaku = page <= 1 && state.playing?.number == number
                    state.copy(
                        comments = if (page <= 1) result.comments else state.comments + result.comments,
                        commentsPage = result.page,
                        commentsTotal = result.total,
                        commentsHasMore = result.hasMore,
                        commentsLoading = false,
                        commentsError = null,
                        danmakuComments = if (syncDanmaku) result.comments else state.danmakuComments,
                        danmakuTrackNumber = if (syncDanmaku) number else state.danmakuTrackNumber,
                    )
                }
            } catch (error: Exception) {
                _state.update {
                    it.copy(commentsLoading = false, commentsError = describe(error))
                }
            }
        }
    }

    /** Applies a speed picked in the player sheet and remembers it. */
    fun setSpeed(speed: Float) {
        val value = normalizeSpeed(speed)
        playback.setSpeed(value)
        container.setPlaySpeed(value)
        _state.update { it.copy(speed = value) }
    }

    fun setEffect(output: OutputKind, setting: EffectState) {
        container.outputs.save(output, setting)
    }

    /**
     * Writes the current progress before the app leaves the foreground.
     *
     * The cloud history was only written on pause, on a track change and by the
     * 60 second ticker, so closing the app during the first minute of an episode
     * recorded nothing at all.
     */
    fun onAppBackgrounded() {
        if (sessionTrack == null || !_state.value.isPlaying) return
        syncProgress()
        persistSession()
    }

    /**
     * Reloads only the cloud history.
     *
     * The history tab shows what other episodes and albums were just played, so
     * it has to be re-read when the tab opens or the app returns; the full
     * listening refresh would also re-download subscriptions and favourites.
     */
    fun refreshHistory() {
        if (!_state.value.signedIn) return
        val identity = container.activeAccount ?: return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { XmlyHistory(container.client(identity)).records() } }
                .onSuccess { records -> _state.update { it.copy(history = records) } }
        }
    }

    /** Reloads the cloud history after the app returns to the foreground. */
    fun onAppForegrounded() {
        viewModelScope.launch(Dispatchers.IO) { container.resetConnections() }
        refreshHistory()
        autoCheckUpdateSoon()
    }

    /**
     * Runs the silent update check when the throttle allows it.
     *
     * The check used to live in `init` only, so an app that stayed in memory
     * never asked again and the user had to check by hand.
     */
    private fun autoCheckUpdateSoon() {
        if (!UpdateCheck.due(container.autoCheckUpdate(), container.updateCheckedAt(), System.currentTimeMillis())) {
            return
        }
        viewModelScope.launch {
            delay(2_000)
            // Re-read: a manual check may have finished during the wait.
            if (!UpdateCheck.due(container.autoCheckUpdate(), container.updateCheckedAt(), System.currentTimeMillis())) {
                return@launch
            }
            checkUpdate(silent = true)
        }
    }

    // ------------------------------------------------------------------ offline

    fun downloadTracks(tracks: List<Track>, quality: String? = null) {
        if (tracks.isEmpty()) return
        val known = _state.value.downloads.map { it.id }.toSet()
        val added = tracks.count { it.id !in known }
        // Album page rows carry no album title; take it from the open album.
        val open = _state.value.album?.album
        val named = tracks.map { track ->
            if (track.album.isNotEmpty() || open == null || open.title.isEmpty() || track.albumKey != open.id) {
                track
            } else {
                Track(
                    rawId = track.number,
                    title = track.title,
                    artist = track.artist,
                    album = open.title,
                    albumId = track.albumKey,
                    duration = track.duration,
                    orderNo = track.orderNo,
                    episode = track.episode,
                    isPaid = track.isPaid,
                    isAuthorized = track.isAuthorized,
                    coverUrl = track.coverUrl,
                    intro = track.intro,
                    raw = track.raw,
                )
            }
        }
        container.downloads.enqueue(named, quality)
        _state.update {
            it.copy(
                message = if (added > 0) "已加入 $added 个下载任务" else "这些剧集已在下载列表",
            )
        }
    }

    fun pauseDownload(id: String) = container.downloads.pause(id)

    fun resumeDownload(id: String) = container.downloads.resume(id)

    fun removeDownload(id: String) = container.downloads.remove(id)

    fun pauseDownloads(ids: List<String>) = container.downloads.pause(ids)

    fun resumeDownloads(ids: List<String>) = container.downloads.resume(ids)

    fun removeDownloads(ids: List<String>) = container.downloads.remove(ids)

    fun clearFinishedDownloads() {
        container.downloads.clearFinished()
        _state.update { it.copy(message = "已清理完成的下载") }
    }

    fun clearAllDownloads() {
        container.downloads.clearAll()
        _state.update { it.copy(message = "已清空所有下载") }
    }

    /**
     * Deletes rows from the cloud history.
     *
     * The service accepts one record per call, so they go out in order and the
     * list only drops the rows the service confirmed; on failure the rest stay
     * visible instead of pretending they are gone.
     */
    fun deleteHistory(records: List<HistoryRecord>) {
        if (records.isEmpty()) return
        val identity = container.activeAccount ?: return
        viewModelScope.launch {
            val removed = mutableSetOf<String>()
            var failure: String? = null
            withContext(Dispatchers.IO) {
                val history = XmlyHistory(container.client(identity))
                for (record in records) {
                    try {
                        history.delete(record)
                        removed += record.track.id
                    } catch (error: Exception) {
                        failure = describe(error)
                        break
                    }
                }
            }
            _state.update { current ->
                current.copy(
                    history = current.history.filterNot { it.track.id in removed },
                    message = failure ?: "已删除 ${removed.size} 条历史记录",
                )
            }
        }
    }

    /**
     * Sleep timer by minutes; null cancels it.
     *
     * The deadline is stored and compared by the position ticker instead of
     * being a sleeping coroutine: a delayed job is postponed by doze and would
     * fire long after the user expects it.
     */
    fun setSleepTimer(minutes: Int?) {
        if (minutes == null) {
            cancelSleepTimer()
            return
        }
        val deadline = System.currentTimeMillis() + minutes * 60_000L
        _state.update {
            it.copy(
                sleepAtMillis = deadline,
                sleepAtTrackEnd = false,
                message = "${minutes} 分钟后停止播放",
            )
        }
        publishQueue()
        ensurePreloadNext()
    }

    /** Stops after the current episode instead of at a fixed time. */
    fun setSleepAtTrackEnd() {
        _state.update {
            it.copy(sleepAtMillis = null, sleepAtTrackEnd = true, message = "本集播完后停止播放")
        }
        invalidatePreload()
        publishQueue()
    }

    fun cancelSleepTimer() {
        _state.update {
            if (it.sleepAtMillis == null && !it.sleepAtTrackEnd) {
                it
            } else {
                it.copy(sleepAtMillis = null, sleepAtTrackEnd = false, message = "已关闭定时")
            }
        }
        publishQueue()
        ensurePreloadNext()
    }

    /** Applies an expired sleep timer: true when playback was stopped. */
    private fun sleepTimerExpired(current: UiState): Boolean {
        val deadline = current.sleepAtMillis ?: return false
        if (System.currentTimeMillis() < deadline) return false
        pauseForSleep("定时关闭已触发")
        return true
    }

    /**
     * Pauses instead of tearing the player down.
     *
     * Stopping would clear the current episode, so the user would come back to
     * "尚未选择声音" and have to find the book again; pausing keeps the bar,
     * the queue and the position where they left off.
     */
    private fun pauseForSleep(message: String) {
        playback.pause()
        if (sessionTrack != null) {
            syncProgress()
            persistSession()
            sessionStartedAt = System.currentTimeMillis()
        }
        _state.update {
            it.copy(
                isPlaying = false,
                restoredSession = false,
                sleepAtMillis = null,
                sleepAtTrackEnd = false,
                message = message,
            )
        }
        publishQueue()
        ticker?.cancel()
    }

    /**
     * Re-resolves the stream and resumes where it stopped.
     *
     * Half of the "it paused by itself" reports are a stream that stopped
     * answering: the signed URL had expired, or the connection dropped while
     * the screen was off. Re-resolving is what the user's own tap would do, so
     * it happens automatically; two failures in a row are reported instead of
     * retrying for ever.
     */
    private fun recoverPlayback(failure: teikengstudio.xmpro.player.PlaybackController.Failure) {
        val current = _state.value
        val track = current.playing
        if (track == null) {
            _state.update { it.copy(message = failure.message) }
            return
        }
        if (recoverTrack != track.id) {
            recoverTrack = track.id
            recoverAttempts = 0
        }
        if (track.isLocal || recoverAttempts >= MAX_PLAYBACK_RECOVERIES) {
            _state.update { it.copy(playError = failure.message, buffering = false, isPlaying = false) }
            return
        }
        recoverAttempts++
        _state.update { it.copy(message = "播放中断，正在恢复…") }
        val resumeAt = failure.positionMs
        // A short pause first: a socket that dropped for a second is back by
        // then, and re-resolving immediately would just fail again and use up
        // the budget.
        viewModelScope.launch {
            delay(RECOVERY_DELAY_MS)
            val latest = _state.value
            if (latest.playRequestedAt != current.playRequestedAt) return@launch
            // The user may have moved on while this was waiting.
            if (latest.playing?.id != track.id || latest.isPlaying) return@launch
            val index = latest.queue.indexOfFirst { it.id == track.id }
            if (index >= 0) {
                playQueue(latest.queue, index, resumeAt)
            } else {
                play(track, resumeAt)
            }
        }
    }

    /** Clears the recovery budget once playback is healthy again. */
    private fun playbackRecovered() {
        recoverTrack = null
        recoverAttempts = 0
    }

    /** Adds or removes the playing track from favourites. */
    fun toggleFavoriteOfPlaying() {
        val track = _state.value.playing ?: return
        setFavorite(track, track.id !in _state.value.favoriteIds)
    }

    fun togglePlayback() {
        if (resolvingPlayRequest) return
        if (_state.value.playError != null) {
            playQueue(_state.value.queue, _state.value.queueIndex, _position.value, _state.value.cloudConflict)
            return
        }
        val current = _state.value
        val restored = current.playing
        // Nothing is loaded right after a cold start, so the first tap has to
        // resolve the episode again instead of toggling an empty player.
        if (restored != null && !playback.hasMedia()) {
            val at = _position.value.takeIf { it > 0 }
                ?: runCatching { container.playSession()?.positionMs }.getOrNull()
                ?: 0L
            val index = current.queue.indexOfFirst { it.id == restored.id }
            if (index >= 0) playQueue(current.queue, index, at) else play(restored, at)
            return
        }
        val wasPlaying = current.isPlaying
        if (!wasPlaying && restored?.isLive == true) {
            play(restored)
            return
        }
        playback.toggle()
        if (wasPlaying) {
            // Pausing ends one listening interval; resuming starts a new one.
            syncProgress()
            persistSession()
            sessionStartedAt = System.currentTimeMillis()
        }
    }

    fun seekTo(positionMs: Long) {
        playback.seekTo(positionMs)
        persistSession(positionMs)
        // The ticker is cancelled while paused, so the bar would freeze otherwise.
        publishPosition()
    }

    /**
     * Rebuilds the bar from the snapshot the previous run left behind.
     *
     * Nothing is loaded and nothing plays; the bar and the player page simply
     * show the episode that was interrupted, with its progress, so carrying on
     * is one tap instead of finding the book again.
     */
    private fun restoreSession() {
        val session = runCatching { container.playSession() }.getOrNull() ?: return
        // Whatever this process already has beats a snapshot from last time.
        if (_state.value.playing != null) return
        _state.update {
            it.copy(
                playing = session.track,
                playingTitle = session.track.title.ifEmpty { session.track.album },
                playingQuality = session.quality,
                queue = session.queue,
                queueAll = session.queue,
                queueIndex = session.index,
                durationMs = (session.track.duration * 1000).toLong().coerceAtLeast(0),
                restoredSession = true,
            )
        }
        _position.value = session.positionMs
        publishQueue()
        prefetchDanmaku(session.track.number)
    }

    /** Writes the snapshot the next launch restores the bar from. */
    private fun persistSession(positionMs: Long = playback.currentPosition()) {
        val current = _state.value
        val track = current.playing ?: return
        if (track.isRadio || current.queue.isEmpty() || current.preparing || current.playError != null) return
        if (track.isLocal) container.localAudio.remember(track, positionMs)
        runCatching {
            container.savePlaySession(
                teikengstudio.xmpro.data.PlaySession(
                    track = track,
                    queue = current.queue,
                    index = current.queueIndex.coerceIn(0, current.queue.lastIndex),
                    positionMs = positionMs.coerceAtLeast(0),
                    quality = current.playingQuality,
                ),
            )
        }
    }

    /** Current position snapshot for the progress bar. */
    private fun publishPosition() {
        if (!playback.hasMedia() && _state.value.restoredSession) return
        val position = playback.currentPosition()
        if (position != _position.value) _position.value = position
    }

    fun stopPlayback() {
        lastAdvanceAt = 0L
        resolvingPlayRequest = false
        outroSkippedTrackId = null
        startPending = false
        // Cancel any in-flight resolve so stopping cannot be undone by a late reply.
        playRequest++
        playJob?.cancel()
        invalidatePreload(clearPlayer = false)
        syncProgress()
        sessionTrack = null
        sessionStartedAt = 0
        sessionIdentity = null
        playback.stop()
        ticker?.cancel()
        extendQueueJob?.cancel()
        queueAlbumId = null
        queueAlbumTotal = 0
        _position.value = 0L
        runCatching { container.savePlaySession(null) }
        _state.update {
            it.copy(
                playing = null, playingTitle = null, isPlaying = false, playRequestedAt = 0L,
                preparing = false, checkingCloud = false, cloudConflict = false,
                buffering = false, playError = null, audioInfo = "",
                queue = emptyList(), queueAll = emptyList(), queueIndex = 0,
                restoredSession = false,
                queueLoading = false,
                danmakuComments = emptyList(),
                danmakuTrackNumber = "",
            )
        }
        PlaybackQueueBridge.publish(PlaybackQueueBridge.Snapshot(index = 0, size = 0))
        PlaybackQueueBridge.notifyTransitionFinished()
    }

    // ---------------------------------------------------------------- settings

    fun setQuality(quality: String) {
        runCatching { container.setPlaybackQuality(quality) }
        _state.update { it.copy(quality = quality) }
        if (_state.value.playing != null) schedulePreloadNext()
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        runCatching { container.setPlaybackMode(mode) }
        _state.update { it.copy(playbackMode = mode) }
        publishQueue()
        if (_state.value.playing != null) schedulePreloadNext()
    }

    fun setSkipTrim(
        enabled: Boolean = _state.value.skipTrimEnabled,
        intro: Int = _state.value.introSkipSeconds,
        outro: Int = _state.value.outroSkipSeconds,
        mode: String = _state.value.skipTrimMode,
    ) {
        val head = intro.coerceIn(0, teikengstudio.xmpro.data.MAX_SKIP_SECONDS)
        val tail = outro.coerceIn(0, teikengstudio.xmpro.data.MAX_SKIP_SECONDS)
        val trimmed = mode.ifEmpty { teikengstudio.xmpro.player.SmartSkip.MODE_SMART }
        runCatching { container.setSkipTrim(enabled, head, tail, trimmed) }
        val activeAlbum = _state.value.playing?.albumKey.orEmpty()
        val hasOfficial = activeAlbum.isNotEmpty() && skipSegmentCache[activeAlbum]?.hasAnySkip == true
        teikengstudio.xmpro.player.SmartSkip.setMode(trimmed)
        // When official recommended timestamps exist for this album, use exact
        // seek/advance rather than silence chopping.
        teikengstudio.xmpro.player.SmartSkip.setEnabled(enabled && !hasOfficial)
        _state.update {
            it.copy(
                skipTrimEnabled = enabled,
                skipTrimMode = trimmed,
                introSkipSeconds = head,
                outroSkipSeconds = tail,
            )
        }
        if (enabled && trimmed == teikengstudio.xmpro.player.SmartSkip.MODE_SMART && activeAlbum.isNotEmpty() && !hasOfficial) {
            viewModelScope.launch {
                val seg = ensureSkipSegment(activeAlbum)
                applyRecommendedSkipState(activeAlbum, seg)
            }
        }
    }

    fun setUpdateMirror(mirror: String) {
        runCatching { container.setUpdateMirror(mirror) }
        _state.update { it.copy(updateMirror = mirror, updateResult = null, updateUrl = null) }
    }

    /** Probes the project's GitHub releases for a newer build. */
    /**
     * Looks for a newer release.
     *
     * @param silent automatic check on start-up: no busy indicator, and a
     * failure stays invisible instead of reporting a network problem.
     */
    fun checkUpdate(silent: Boolean = false) {
        if (updateCheckInFlight) return
        updateCheckInFlight = true
        if (!silent) _state.update { it.copy(updateChecking = true, updateResult = null, updateUrl = null) }
        val mirror = _state.value.updateMirror
        val current = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
        }.getOrDefault("0")
        viewModelScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) { teikengstudio.xmpro.updater.Updater.latest(current, mirror) }
            }
            val release = outcome.getOrNull()
            // A network failure must not burn the window, otherwise one bad
            // launch hides every later release for half a day.
            if (outcome.isSuccess) container.setUpdateCheckedAt(System.currentTimeMillis())
            _state.update {
                it.copy(
                    updateChecking = false,
                    updateResult = when {
                        release != null -> {
                            val suffix = if (release.notes.isBlank()) "" else "\n\n" + release.notes
                            "发现新版本 ${release.tag}" + suffix
                        }

                        outcome.isSuccess -> "已是最新版本"
                        // A silent check never reports its own failure.
                        silent -> it.updateResult
                        else -> outcome.exceptionOrNull()?.message ?: "检查失败"
                    },
                    updateUrl = release?.apkUrl ?: release?.pageUrl,
                    updateProgress = -1,
                    updateReady = false,
                    updatePrompt = release != null && release.tag != suppressedUpdateTag,
                    updatePromptTag = release?.tag,
                    updateNotes = release?.notes?.takeIf { it.isNotBlank() },
                )
            }
            pendingRelease = release
            pendingFile = null
            updateCheckInFlight = false
        }
    }

    fun clearUpdateResult() = _state.update {
        it.copy(updateResult = null, updateUrl = null, updateProgress = -1, updateReady = false)
    }

    private var pendingRelease: teikengstudio.xmpro.updater.Updater.Release? = null
    private var pendingFile: java.io.File? = null

    /**
     * Downloads the new APK in-app and verifies its SHA-256 against the release's
     * SHA256SUMS before the installer ever sees it.
     */
    /**
     * Turns the start-up probe on or off.
     *
     * Re-enabling clears the throttle so the next launch checks right away
     * instead of waiting out the previous window.
     */
    fun setAutoCheckUpdate(enabled: Boolean) {
        container.setAutoCheckUpdate(enabled)
        if (enabled) {
            // Switching back on is a request to look now, not in twelve hours.
            container.setUpdateCheckedAt(0L)
            autoCheckUpdateSoon()
        }
        _state.update {
            it.copy(
                autoCheckUpdate = enabled,
                message = if (enabled) "已开启自动检查更新" else "已关闭自动检查更新",
            )
        }
    }

    fun dismissUpdatePrompt() {
        suppressedUpdateTag = _state.value.updatePromptTag
        _state.update { it.copy(updatePrompt = false, updatePromptTag = null) }
    }

    /**
     * Reorders the 听书 chips.
     *
     * The order is persisted immediately: the sheet is a live editor, so there
     * is no separate "save" step the user could close without applying.
     */
    fun setListeningTabOrder(order: List<String>) {
        val normalized = ListeningTabs.normalize(order)
        container.setListeningTabOrder(normalized)
        _state.update { it.copy(listeningTabOrder = normalized) }
    }

    fun downloadUpdate() {
        val release = pendingRelease ?: return
        if (_state.value.updateProgress >= 0) return
        _state.update { it.copy(updateProgress = 0, updateReady = false) }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                teikengstudio.xmpro.updater.Updater.download(
                    context = context,
                    release = release,
                    mirror = container.updateMirror(),
                ) { percent ->
                    _state.update { state ->
                        if (state.updateProgress == percent) state else state.copy(updateProgress = percent)
                    }
                }
            }
            when (outcome) {
                is teikengstudio.xmpro.updater.Updater.Download.Done -> {
                    pendingFile = outcome.file
                    _state.update {
                        it.copy(
                            updateReady = true,
                            updateProgress = 100,
                            updateResult = if (outcome.verified) {
                                "已下载并通过 SHA-256 校验，点「安装」继续。"
                            } else {
                                "已下载，但该版本没有提供校验值，无法确认文件完整。"
                            },
                        )
                    }
                }

                is teikengstudio.xmpro.updater.Updater.Download.Failed -> {
                    _state.update { it.copy(updateProgress = -1, updateResult = outcome.message) }
                }
            }
        }
    }

    /** Hands the verified file to the system installer. */
    fun installUpdate() {
        val file = pendingFile ?: return
        val opened = runCatching {
            teikengstudio.xmpro.updater.Updater.install(context, file)
        }.getOrElse { failure ->
            _state.update { it.copy(updateResult = "无法启动安装：" + (failure.message ?: "未知错误")) }
            return
        }
        if (!opened) {
            _state.update {
                it.copy(updateResult = "请在系统设置里允许 XMPro 安装应用，然后回来再点一次「安装」。")
            }
        }
    }

    fun openLink(url: String) = teikengstudio.xmpro.updater.Updater.open(context, url)

    /**
     * Copies the account's login cookie so it can be pasted into another device.
     *
     * Marked sensitive so the system does not preview the token on screen.
     */
    fun copyCookie(identity: String) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) { container.exportCookie(identity) }
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                    as android.content.ClipboardManager
                val clip = android.content.ClipData.newPlainText("XMPro 登录信息", text).apply {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        description.extras = android.os.PersistableBundle().apply {
                            putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                        }
                    }
                }
                clipboard.setPrimaryClip(clip)
                _state.update {
                    it.copy(message = "已复制登录信息，可粘贴到其他设备的 Cookie 导入")
                }
            } catch (error: Exception) {
                _state.update { it.copy(message = describe(error)) }
            }
        }
    }

    /** Applies the volume immediately and remembers it for the next track. */
    fun setVolume(volume: Float) {
        val level = volume.coerceIn(0f, 1f)
        runCatching { container.setPlayVolume(level) }
        playback.setVolume(level)
        _state.update { it.copy(playVolume = level) }
    }

    fun setDynamicColor(enabled: Boolean) {
        runCatching { container.setDynamicColor(enabled) }
        _state.update { it.copy(dynamicColor = enabled) }
    }

    // -------------------------------------------------------------------- user

    /** Opens an anchor homepage; needs no session. */
    fun openUser(uid: String) {
        if (uid.isEmpty()) return
        _state.update { it.copy(userPage = null, userLoading = true, userError = null) }
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    XmlyExperience(container.client(container.activeAccount)).userPage(uid)
                }
            }
            _state.update {
                it.copy(
                    userPage = result.getOrNull(),
                    userLoading = false,
                    userError = result.exceptionOrNull()?.let { error -> describe(error) },
                )
            }
        }
    }

    fun closeUser() {
        _state.update { it.copy(userPage = null, userLoading = false, userError = null) }
    }

    // ------------------------------------------------------------------ social

    /** Opens the 我的 sheet for [kind] and fetches its list. */
    fun openSocial(kind: String) {
        _state.update {
            it.copy(socialKind = kind, socialUsers = emptyList(), socialLoading = kind == "following" || kind == "fans")
        }
        if (kind != "following" && kind != "fans") return
        val uid = _state.value.accounts.firstOrNull { it.active }?.uid
            ?: _state.value.accounts.firstOrNull { it.primary }?.uid
            ?: return
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val experience = XmlyExperience(container.client(container.activeAccount))
                    if (kind == "following") experience.following(uid) else experience.fans(uid)
                }
            }
            _state.update {
                it.copy(
                    socialUsers = result.getOrDefault(emptyList()),
                    socialLoading = false,
                    message = result.exceptionOrNull()?.let { error -> describe(error) },
                )
            }
        }
    }

    fun closeSocial() {
        _state.update { it.copy(socialKind = null, socialUsers = emptyList(), socialLoading = false) }
    }

    // ------------------------------------------------------------------ backup

    fun exportBackup(uri: android.net.Uri, includeCredentials: Boolean) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    teikengstudio.xmpro.data.BackupManager(container)
                        .export(context.contentResolver, uri, includeCredentials)
                }
            }
            _state.update {
                it.copy(
                    message = result.fold(
                        onSuccess = { bytes -> "已导出备份（${bytes / 1024} KB）" },
                        onFailure = { error -> "导出失败：${describe(error)}" },
                    ),
                )
            }
        }
    }

    fun importBackup(uri: android.net.Uri) {
        viewModelScope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    teikengstudio.xmpro.data.BackupManager(container)
                        .import(context.contentResolver, uri)
                }
            }
            result.onSuccess {
                refreshAccounts()
                refreshBookmarks()
                refreshListening()
            }
            _state.update {
                it.copy(
                    accounts = container.accounts(),
                    message = result.fold(
                        onSuccess = { value -> "已恢复备份（${value.accounts} 个账号）" },
                        onFailure = { error -> "恢复失败：${describe(error)}" },
                    ),
                    seedColor = container.seedColor(),
                    quality = container.playbackQuality(),
                    playVolume = container.playVolume(),
                    playbackMode = container.playbackMode(),
                    updateMirror = container.updateMirror(),
                    skipTrimEnabled = container.skipTrimEnabled(),
                    skipTrimMode = container.skipTrimMode(),
                    introSkipSeconds = container.introSkipSeconds(),
                    outroSkipSeconds = container.outroSkipSeconds(),
                    danmakuEnabled = container.danmakuEnabled(),
                )
            }
        }
    }

    fun setSeedColor(argb: Int) {
        runCatching { container.setSeedColor(argb) }
        _state.update { it.copy(seedColor = argb) }
    }

    /**
     * Pushes the current position of [sessionTrack] to the cloud history.
     * Called on pause, track change, and from the ticker, so a killed process
     * loses at most one interval of progress.
     */
    /** Re-reads the locally remembered album positions. */
    private fun refreshPositions() {
        val grouped = runCatching {
            container.positions()
                .mapNotNull { teikengstudio.xmpro.model.PlayPosition.fromJson(it) }
                .groupBy { it.albumKey }
                .mapValues { (_, rows) -> rows.sortedByDescending { it.at } }
        }.getOrDefault(emptyMap())
        _state.update { it.copy(albumPositions = grouped) }
    }

    private fun syncProgress(positionOverrideMs: Long? = null) {
        val track = sessionTrack ?: return
        if (track.isRadio) return
        if (track.isLocal) {
            container.localAudio.remember(track, positionOverrideMs ?: playback.currentPosition())
            return
        }
        val started = sessionStartedAt
        if (started <= 0) return
        val position = (positionOverrideMs ?: playback.currentPosition()).coerceAtLeast(0) / 1000.0
        val endedAt = System.currentTimeMillis()
        val identity = sessionIdentity ?: return
        if (identity != container.activeAccount || track.albumKey.isEmpty()) return
        // Written before the network call so a failed sync still keeps the place
        // reachable from this device.
        runCatching { container.rememberPosition(track, position) }
        refreshPositions()
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val history = XmlyHistory(container.client(identity))
                    cloud.write(
                        identity, track, position.toLong(), endedAt,
                        active = { container.activeAccount == identity },
                        send = { history.sync(track, position, started.coerceAtLeast(1), endedAt) },
                        read = { history.newest().firstOrNull { it.track.id == track.id } },
                    )
                }
            }.onSuccess { result ->
                if (identity != container.activeAccount) return@onSuccess
                if (result == teikengstudio.xmpro.api.SyncResult.Newer) refreshHistory()
                if (result == teikengstudio.xmpro.api.SyncResult.Unconfirmed && _state.value.playing?.id == track.id && !_state.value.isPlaying) {
                    _state.update { it.copy(message = "本机进度已保存, 云端暂未确认") }
                }
            }.onFailure { error ->
                // A missing or expired login is the one failure the user can act
                // on; anything else stays silent so playback is never interrupted.
                val code = (error as? XmlyException)?.code
                if (code in setOf("auth_required", "login_required", "login_expired")) {
                    _state.update {
                        it.copy(message = "登录信息已失效，播放进度未同步")
                    }
                }
            }
        }
    }

    /**
     * Where the configured intro trim lands, or 0 when it is off.
     *
     * [trackSeconds] is the catalogue duration, which is known before playback
     * starts; the running player has no duration yet at that point.
     */
    private suspend fun ensureSkipSegment(albumId: String): AlbumSkipSegment? {
        if (albumId.isEmpty()) return null
        skipSegmentCache[albumId]?.let { return it }
        if (albumId in skipSegmentMissing) return null
        val fetched = runCatching {
            withContext(Dispatchers.IO) {
                container.client(container.activeAccount).skipSegment(albumId)
            }
        }.getOrNull()
        if (fetched != null && fetched.hasAnySkip) {
            skipSegmentCache[albumId] = fetched
            return fetched
        }
        if (fetched != null) {
            skipSegmentMissing.add(albumId)
        }
        return null
    }

    private fun applyRecommendedSkipState(albumId: String, segment: AlbumSkipSegment?) {
        val hasOfficial = segment?.hasAnySkip == true
        val current = _state.value
        if (current.skipTrimEnabled && current.skipTrimMode == teikengstudio.xmpro.player.SmartSkip.MODE_SMART) {
            teikengstudio.xmpro.player.SmartSkip.setEnabled(!hasOfficial)
        }
        _state.update {
            it.copy(
                recommendedAlbumId = albumId,
                recommendedIntroSeconds = if (hasOfficial) (segment!!.effectiveHeadMs / 1000) else null,
                recommendedOutroSeconds = if (hasOfficial) (segment!!.effectiveTailMs / 1000) else null,
            )
        }
    }

    private fun introSeekMs(trackSeconds: Double, albumId: String = _state.value.playing?.albumKey.orEmpty()): Long {
        val current = _state.value
        if (!current.skipTrimEnabled) return 0L
        val introMs = when (current.skipTrimMode) {
            teikengstudio.xmpro.player.SmartSkip.MODE_MANUAL -> current.introSkipSeconds * 1000L
            else -> skipSegmentCache[albumId]?.effectiveHeadMs?.toLong() ?: 0L
        }
        if (introMs <= 0L) return 0L
        val basis = if (trackSeconds > 1) (trackSeconds * 1000).toLong() else current.durationMs
        return if (basis > 0) introMs.coerceAtMost((basis - 2000L).coerceAtLeast(0L)) else introMs
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = viewModelScope.launch {
            var sinceSync = 0
            while (isActive) {
                val position = playback.currentPosition()
                if (position != _position.value) _position.value = position
                val current = _state.value
                if (sleepTimerExpired(current)) return@launch
                val duration = current.durationMs
                ensurePreloadNext()
                val outro = if (current.playing?.isRadio == true || !current.skipTrimEnabled) {
                    0L
                } else if (current.skipTrimMode == teikengstudio.xmpro.player.SmartSkip.MODE_MANUAL) {
                    current.outroSkipSeconds * 1000L
                } else {
                    val albumKey = current.playing?.albumKey.orEmpty()
                    skipSegmentCache[albumKey]?.effectiveTailMs?.toLong() ?: 0L
                }
                val playingId = current.playing?.id
                val now = System.currentTimeMillis()
                if (
                    outro > 0 &&
                    duration > outro + 2000L &&
                    position >= duration - outro &&
                    !resolvingPlayRequest &&
                    playingId != null &&
                    playingId != outroSkippedTrackId &&
                    now - lastPlayStartedAt >= 1500L &&
                    now - lastAdvanceAt >= 2000L
                ) {
                    // Skip the credits by rolling to the next episode once per track.
                    outroSkippedTrackId = playingId
                    onTrackEnded(playingId)
                }
                sinceSync += 500
                if (sinceSync >= (if (current.playing?.isLocal == true) 5_000 else 60_000)) {
                    sinceSync = 0
                    syncProgress()
                    persistSession(position)
                }
                delay(500)
            }
        }
    }

    // ------------------------------------------------- listening / subscriptions

    fun refreshListening() {
        if (!_state.value.signedIn) {
            _state.update { it.copy(subscriptions = emptyList(), updates = emptyList(), history = emptyList(), favorites = emptyList()) }
            return
        }
        // What is already on screen decides how loudly a failure is reported.
        val before = _state.value
        _state.update { it.copy(listeningLoading = true, listeningError = null) }
        viewModelScope.launch {
            val identity = container.activeAccount
            if (identity == null) {
                // Without this the spinner stays up for ever on a half-signed-in state.
                _state.update { it.copy(listeningLoading = false, listeningError = "登录信息已失效") }
                return@launch
            }
            val experience = XmlyExperience(container.client(identity))
            val historyClient = XmlyHistory(container.client(identity))
            // The four sections are independent, so they share one round trip
            // window instead of queueing behind each other.
            val (subscriptions, updates, records, favorites) = coroutineScope {
                val subs = async(Dispatchers.IO) { runCatching { experience.subscriptions(1) } }
                val feed = async(Dispatchers.IO) { runCatching { experience.updates() } }
                val history = async(Dispatchers.IO) { runCatching { historyClient.records() } }
                val favs = async(Dispatchers.IO) { runCatching { experience.favorites(1) } }
                ListeningLoad(subs.await(), feed.await(), history.await(), favs.await())
            }
            // Naming the section makes a failure actionable instead of a bare
            // "首页数据无效" over a screen that mostly loaded.
            // A shelf that already has rows keeps them when only the refresh
            // failed, so the red banner is reserved for a section that would
            // otherwise be empty. The transient service error (ret=-1) was
            // painting a scary bar over perfectly usable cached lists.
            val cached = mapOf(
                "订阅" to before.subscriptions.isNotEmpty(),
                "更新" to before.updates.isNotEmpty(),
                "历史" to before.history.isNotEmpty(),
                "收藏" to before.favorites.isNotEmpty(),
            )
            val failed = listOf(
                "订阅" to subscriptions,
                "更新" to updates,
                "历史" to records,
                "收藏" to favorites,
            ).filter { it.second.isFailure }
            val failure = failed.firstOrNull { cached[it.first] != true }
                ?.let { (label, result) -> "${label}加载失败：${describe(result.exceptionOrNull()!!)}" }
            val kept = if (failure == null && failed.isNotEmpty()) {
                failed.joinToString("、") { it.first } + "刷新失败，显示的是上次结果"
            } else {
                null
            }
            _state.update { state ->
                state.copy(
                    subscriptions = subscriptions.getOrNull()?.items ?: state.subscriptions,
                    moreSubscriptions = subscriptions.getOrNull()?.hasMore ?: state.moreSubscriptions,
                    subscriptionPage = if (subscriptions.isSuccess) 1 else state.subscriptionPage,
                    updates = updates.getOrNull()?.items ?: state.updates,
                    moreUpdates = updates.getOrNull()?.hasMore ?: state.moreUpdates,
                    nextTimeline = updates.getOrNull()?.nextTimeline ?: state.nextTimeline,
                    history = records.getOrNull() ?: state.history,
                    favorites = favorites.getOrNull()?.items ?: state.favorites,
                    moreFavorites = favorites.getOrNull()?.hasMore ?: state.moreFavorites,
                    favoritePage = if (favorites.isSuccess) 1 else state.favoritePage,
                    favoriteIds = favorites.getOrNull()?.items?.map { track -> track.id }?.toSet()
                        ?: state.favoriteIds,
                    listeningLoading = false,
                    listeningError = failure,
                    message = kept ?: state.message,
                )
            }
            fillSubscriptionTotals()
        }
    }

    /**
     * Fills in the episode counts the subscription feed never returns.
     *
     * Each album costs one light detail request, four at a time, and only for
     * albums still missing a count, so the shelf asks once and remembers.
     */
    fun fillSubscriptionTotals() {
        val snapshot = _state.value
        val identity = container.activeAccount ?: return
        val missing = snapshot.subscriptions
            .map { it.album }
            .filter { it.total <= 0 && it.id !in snapshot.subscriptionTotals }
            .map { it.id }
            .distinct()
            .take(MAX_SUBSCRIPTION_TOTALS)
        if (missing.isEmpty()) return
        viewModelScope.launch {
            val found = LinkedHashMap<String, Int>()
            withContext(Dispatchers.IO) {
                val client = container.client(identity)
                for (chunk in missing.chunked(4)) {
                    chunk.map { id ->
                        async {
                            id to runCatching { client.albumTrackCount(id) }.getOrDefault(0)
                        }
                    }.awaitAll().forEach { (id, count) -> if (count > 0) found[id] = count }
                }
            }
            if (found.isNotEmpty()) {
                _state.update { it.copy(subscriptionTotals = it.subscriptionTotals + found) }
            }
        }
    }

    fun loadMoreSubscriptions() {
        val current = _state.value
        if (!current.moreSubscriptions || current.listeningLoading) return
        val page = current.subscriptionPage + 1
        viewModelScope.launch {
            runCatching {
                val identity = container.activeAccount ?: throw XmlyException("login_required", "请先登录")
                withContext(Dispatchers.IO) { XmlyExperience(container.client(identity)).subscriptions(page) }
            }.onSuccess { result ->
                _state.update {
                    it.copy(
                        subscriptions = it.subscriptions + result.items.filterNot { item ->
                            it.subscriptions.any { known -> known.album.id == item.album.id }
                        },
                        moreSubscriptions = result.hasMore,
                        subscriptionPage = page,
                    )
                }
            }.onFailure { error -> _state.update { it.copy(message = describe(error)) } }
        }
    }

    fun loadMoreUpdates() {
        val current = _state.value
        val before = current.nextTimeline ?: return
        if (!current.moreUpdates || current.listeningLoading) return
        viewModelScope.launch {
            runCatching {
                val identity = container.activeAccount ?: throw XmlyException("login_required", "请先登录")
                withContext(Dispatchers.IO) { XmlyExperience(container.client(identity)).updates(before = before) }
            }.onSuccess { result ->
                _state.update {
                    it.copy(
                        updates = it.updates + result.items.filterNot { item ->
                            it.updates.any { known -> known.track.id == item.track.id }
                        },
                        moreUpdates = result.hasMore,
                        nextTimeline = result.nextTimeline,
                    )
                }
            }.onFailure { error -> _state.update { it.copy(message = describe(error)) } }
        }
    }

    fun loadMoreFavorites() {
        val current = _state.value
        if (!current.moreFavorites || current.listeningLoading) return
        val page = current.favoritePage + 1
        viewModelScope.launch {
            runCatching {
                val identity = container.activeAccount ?: throw XmlyException("login_required", "请先登录")
                withContext(Dispatchers.IO) { XmlyExperience(container.client(identity)).favorites(page) }
            }.onSuccess { result ->
                _state.update {
                    it.copy(
                        favorites = it.favorites + result.items.filterNot { track ->
                            it.favorites.any { known -> known.id == track.id }
                        },
                        favoriteIds = it.favoriteIds + result.items.map { track -> track.id },
                        moreFavorites = result.hasMore,
                        favoritePage = page,
                    )
                }
            }.onFailure { error -> _state.update { it.copy(message = describe(error)) } }
        }
    }

    fun setFavorite(track: Track, favorite: Boolean) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val identity = container.activeAccount ?: throw XmlyException("login_required", "请先登录")
                    XmlyExperience(container.client(identity)).setFavorite(track, favorite)
                }
                _state.update {
                    it.copy(
                        favorites = if (favorite) it.favorites + track else it.favorites.filterNot { row -> row.id == track.id },
                        favoriteIds = if (favorite) it.favoriteIds + track.id else it.favoriteIds - track.id,
                        message = if (favorite) "已收藏" else "已取消收藏",
                    )
                }
            } catch (error: Exception) {
                _state.update { it.copy(message = describe(error)) }
            }
        }
    }

    fun setSubscribed(albumId: String, subscribed: Boolean) {
        val openPage = _state.value.album?.takeIf { it.album.id == albumId }
        val open = openPage?.album
        val anchorUid = (open?.raw?.get("uid")
            ?: open?.raw?.get("anchorUid")
            ?: openPage?.tracks?.firstOrNull()?.raw?.get("uid"))
            ?.toString()
            ?.substringBefore('.')
            ?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) && it != "0" }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val identity = container.activeAccount ?: throw XmlyException("login_required", "请先登录")
                    XmlyExperience(container.client(identity)).setSubscribed(albumId, subscribed, anchorUid)
                }
                // Subscribing used to leave the list untouched, so the album page
                // kept reading "not subscribed" until the whole app reloaded.
                _state.update { state ->
                    val rows = if (subscribed) {
                        if (state.subscriptions.any { it.album.id == albumId }) {
                            state.subscriptions
                        } else {
                            listOf(
                                SubscriptionItem(
                                    album = open ?: Album(rawId = albumId),
                                    latestTitle = "",
                                    unreadCount = 0,
                                    updatedAt = System.currentTimeMillis(),
                                ),
                            ) + state.subscriptions
                        }
                    } else {
                        state.subscriptions.filterNot { it.album.id == albumId }
                    }
                    state.copy(
                        subscriptions = rows,
                        message = if (subscribed) "已订阅" else "已取消订阅",
                    )
                }
                refreshSubscriptions(if (subscribed) open else null)
            } catch (error: Exception) {
                _state.update { it.copy(message = describe(error)) }
            }
        }
    }

    /**
     * Re-reads the first subscription page so the optimistic row is replaced.
     *
     * [keep] survives the merge: a new subscription can fall outside the first
     * page, and dropping it there would flip the album back to "not subscribed".
     */
    private suspend fun refreshSubscriptions(keep: Album? = null) {
        val identity = container.activeAccount ?: return
        runCatching {
            withContext(Dispatchers.IO) { XmlyExperience(container.client(identity)).subscriptions(1) }
        }.onSuccess { page ->
            val items = if (keep != null && page.items.none { it.album.id == keep.id }) {
                listOf(SubscriptionItem(keep, "", 0, System.currentTimeMillis())) + page.items
            } else {
                page.items
            }
            _state.update {
                it.copy(subscriptions = items, moreSubscriptions = page.hasMore, subscriptionPage = 1)
            }
        }
    }

    // ---------------------------------------------------------------- bookmarks

    fun refreshBookmarks() = _state.update { it.copy(bookmarks = container.bookmarks()) }

    /** Saves the current playback position as a bookmark. */
    fun saveBookmark() {
        val track = _state.value.playing ?: return
        val position = playback.currentPosition()
        runCatching {
            val list = container.addBookmark(track, position)
            _state.update { it.copy(bookmarks = list, message = "已保存书签") }
        }.onFailure { error -> _state.update { it.copy(message = describe(error)) } }
    }

    fun removeBookmark(trackId: String) {
        runCatching {
            val list = container.removeBookmark(trackId)
            _state.update { it.copy(bookmarks = list, message = "已删除书签") }
        }.onFailure { error -> _state.update { it.copy(message = describe(error)) } }
    }

    // ----------------------------------------------------------------- account

    fun signIn(raw: String) {
        viewModelScope.launch {
            try {
                val identity = withContext(Dispatchers.IO) { container.signIn(raw) }
                _state.update {
                    it.copy(
                        signedIn = true,
                        account = identity,
                        accounts = container.accounts(),
                        autoClaim = container.autoClaim(),
                        message = "已导入账号",
                    )
                }
                refreshListening()
                loadHome()
            } catch (error: Exception) {
                _state.update { it.copy(message = describe(error)) }
            }
        }
    }

    fun signOut() {
        val identity = _state.value.account
        container.signOut(identity)
        _state.update {
            it.copy(
                signedIn = false,
                account = null,
                accounts = container.accounts(),
                subscriptions = emptyList(),
                updates = emptyList(),
                history = emptyList(),
                favorites = emptyList(),
                message = "已退出账号",
            )
        }
    }

    /** Pulls nickname/avatar for every stored account; silent unless manual. */
    fun syncProfiles(manual: Boolean = false) {
        viewModelScope.launch {
            val accounts = container.accounts()
            var failure: String? = null
            for (account in accounts) {
                runCatching { withContext(Dispatchers.IO) { container.refreshProfile(account.identity) } }
                    .onFailure { failure = it.message }
            }
            val refreshed = container.accounts()
            val named = refreshed.any { it.nickname.isNotEmpty() }
            _state.update {
                it.copy(
                    accounts = refreshed,
                    message = when {
                        !manual -> it.message
                        named -> "已同步账号资料"
                        else -> failure ?: "该账号没有可同步的公开资料"
                    },
                )
            }
        }
    }

    fun renameAccount(identity: String, nickname: String) {
        runCatching { container.renameAccount(identity, nickname) }
            .onSuccess { _state.update { it.copy(accounts = container.accounts(), message = "已更新账号名") } }
            .onFailure { error -> _state.update { it.copy(message = describe(error)) } }
    }

    fun refreshAccounts() {
        val list = container.accounts()
        _state.update {
            it.copy(
                accounts = list,
                autoClaim = container.autoClaim(),
                signedIn = list.isNotEmpty(),
                account = container.activeAccount ?: list.firstOrNull()?.identity,
            )
        }
    }

    fun setPrimaryAccount(identity: String) = accountAction({ container.setPrimaryAccount(identity) }, "已设为主账号")

    /**
     * Switches the account in use and reloads everything that belongs to it.
     *
     * The previous account's lists are cleared first, otherwise its subscriptions
     * and favourites stay on screen until each request happens to come back.
     */
    fun switchAccount(identity: String) {
        if (identity == _state.value.account) return
        if (_state.value.checkingCloud || _state.value.cloudConflict) stopPlayback()
        invalidatePreload()
        viewModelScope.launch {
            _state.update { it.copy(accountBusy = true) }
            try {
                withContext(Dispatchers.IO) { container.switchAccount(identity) }
                _state.update {
                    it.copy(
                        signedIn = true,
                        account = identity,
                        accounts = container.accounts(),
                        subscriptions = emptyList(),
                        moreSubscriptions = false,
                        subscriptionPage = 0,
                        updates = emptyList(),
                        moreUpdates = false,
                        nextTimeline = null,
                        history = emptyList(),
                        favorites = emptyList(),
                        moreFavorites = false,
                        favoritePage = 0,
                        favoriteIds = emptySet(),
                        bookmarks = container.bookmarks(),
                        message = "已切换账号",
                    )
                }
                refreshPositions()
                refreshListening()
                loadHome()
            } catch (error: Exception) {
                _state.update { it.copy(message = describe(error)) }
            } finally {
                _state.update { it.copy(accountBusy = false) }
            }
        }
    }

    fun removeAccount(identity: String) = accountAction({ container.removeAccount(identity) }, "已移除账号") {
        _state.update {
            it.copy(signedIn = container.isSignedIn(container.activeAccount), account = container.activeAccount)
        }
    }

    fun queryQuota(identity: String) = accountAction({
        container.refreshQuota(identity)
    }, "听时已更新")

    fun claimOnce(identity: String) = accountAction({
        container.claimOnce(identity)
    }, "已发送领取请求")

    fun resumeRewards(identity: String) = accountAction({
        container.resumeRewards(identity)
    }, "已恢复自动领取")

    fun setAutoClaim(enabled: Boolean) = accountAction({
        container.setAutoClaim(enabled)
    }, if (enabled) "已开启自动领取" else "已关闭自动领取")

    private fun accountAction(block: () -> Unit, success: String, after: () -> Unit = {}) {
        viewModelScope.launch {
            _state.update { it.copy(accountBusy = true) }
            try {
                withContext(Dispatchers.IO) { block() }
                after()
                _state.update {
                    it.copy(accounts = container.accounts(), autoClaim = container.autoClaim(), message = success)
                }
            } catch (error: Exception) {
                _state.update { it.copy(message = describe(error), accounts = container.accounts()) }
            } finally {
                _state.update { it.copy(accountBusy = false) }
            }
        }
    }

    // ------------------------------------------------------------- sms sign-in

    fun geetestConfig(): Map<String, Any> = login.config()

    /** Sends one SMS off the main thread; [onResult] gets the challenge or an error. */
    fun sendSms(
        mobile: String,
        geetest: Map<String, String>,
        onResult: (challenge: String?, error: String?) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val challenge = withContext(Dispatchers.IO) { login.sendSms(mobile, geetest) }
                onResult(challenge, null)
            } catch (error: Exception) {
                onResult(null, describe(error))
            }
        }
    }

    /** Verifies the code and commits the account; the dialog shows the result. */
    fun verifySms(
        challengeId: String,
        code: String,
        makePrimary: Boolean,
        onResult: (error: String?) -> Unit,
    ) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { login.verifySms(challengeId, code) }
                val identity = withContext(Dispatchers.IO) { container.signIn(result, makePrimary) }
                val credentials = result.credentials
                _state.update {
                    it.copy(
                        signedIn = true,
                        account = identity,
                        accounts = container.accounts(),
                        autoClaim = container.autoClaim(),
                        message = "已登录 " + result.nickname.ifEmpty { "账号 ${credentials.uid}" },
                    )
                }
                refreshListening()
                loadHome()
                syncProfiles()
                onResult(null)
            } catch (error: Exception) {
                onResult(describe(error))
            }
        }
    }

    fun cancelSmsLogin() = login.clear()

    // ---------------------------------------------------------------- settings

    fun themeMode(): String = container.themeMode()

    fun setThemeMode(mode: String) = container.setThemeMode(mode)

    fun oledBlack(): Boolean = container.oledBlack()

    fun setOledBlack(enabled: Boolean) = container.setOledBlack(enabled)

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** Background claim pass; runs on start and then every few minutes. */
    private suspend fun autoClaimLoop() {
        while (true) {
            if (container.autoClaim()) {
                val identity = container.activeAccount
                if (identity != null) {
                    runCatching { withContext(Dispatchers.IO) { container.refreshRewards(identity) } }
                    _state.update { it.copy(accounts = container.accounts()) }
                }
            }
            delay(5 * 60 * 1000L)
        }
    }

    companion object {
        /** Upper bound on catalogue pages a single queue extension may read. */
        private const val MAX_ALBUM_PAGES = 60
        /** Counts are one request per album, so a shelf refresh fills a page at most. */
        private const val MAX_SUBSCRIPTION_TOTALS = 30
        /** Covers an expired URL plus a couple of dropped sockets. */
        private const val MAX_PLAYBACK_RECOVERIES = 3
        private const val RECOVERY_DELAY_MS = 2_000L

        /** Pages fetched per round when growing the queue. */
        private const val QUEUE_PAGE_FETCH = 3

        /** Resolve and attach the next item during the final two audio minutes. */
        private const val NEXT_PRELOAD_LEAD_MS = 120_000L
    }

    override fun onCleared() {
        ticker?.cancel()
        preloadJob?.cancel()
        login.clear()
        super.onCleared()
    }

    private fun describe(error: Throwable): String =
        if (error is XmlyException) error.message else (error.message ?: "操作失败")
}
