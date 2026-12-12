package teikengstudio.xmpro.player

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import teikengstudio.xmpro.XmproApp
import teikengstudio.xmpro.data.PlaySession
import teikengstudio.xmpro.model.Track
import java.io.IOException

/**
 * Hosts the single ExoPlayer instance for the process so playback keeps running
 * in the background and keeps a MediaSession for notifications and lockscreen.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var forwardingPlayer: QueueForwardingPlayer? = null
    private var session: MediaSession? = null

    private val effects = AudioEffects()
    private val routes by lazy { RouteMonitor((application as XmproApp).container.outputs) }
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var audioSessionId = 0

    /**
     * Kept held across the gap between one episode ending and the next stream
     * starting to play so Doze / aggressive ROMs do not freeze the resolve call
     * while the screen is locked.
     */
    private var transitionWakeLock: PowerManager.WakeLock? = null
    private var transitionWifiLock: WifiManager.WifiLock? = null
    private var transitionTimeout: Job? = null
    private var fallbackAdvanceJob: Job? = null
    private var transitioning = false

    private val callback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS,
                )
                .setAvailablePlayerCommands(
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .add(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .build(),
                )
                .build()
    }

    /**
     * Exposes standard next/previous commands on the single-item ExoPlayer.
     *
     * Media3 builds the system media card, lockscreen controls, and ColorOS
     * Fluid Cloud from native Player commands; wrapping [addListener] ensures
     * `onAvailableCommandsChanged` broadcasts the augmented command set rather
     * than the raw single-item ExoPlayer commands.
     */
    private inner class QueueForwardingPlayer(delegate: ExoPlayer) : ForwardingPlayer(delegate) {
        private val wrappedListeners = LinkedHashMap<Player.Listener, Player.Listener>()

        override fun addListener(listener: Player.Listener) {
            val wrapped = DelegatingListener(listener)
            wrappedListeners[listener] = wrapped
            super.addListener(wrapped)
        }

        /**
         * Explicitly forwards every [Player.Listener] callback.
         *
         * Kotlin's `by listener` interface delegation does not forward Java 8
         * `default` methods on [Player.Listener], which would silently drop
         * playback/metadata/timeline updates.
         */
        @Suppress("DEPRECATION")
        private inner class DelegatingListener(
            private val target: Player.Listener,
        ) : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) =
                target.onEvents(this@QueueForwardingPlayer, events)

            override fun onTimelineChanged(timeline: Timeline, reason: Int) =
                target.onTimelineChanged(timeline, reason)

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) =
                target.onMediaItemTransition(mediaItem, reason)

            override fun onTracksChanged(tracks: Tracks) =
                target.onTracksChanged(tracks)

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) =
                target.onMediaMetadataChanged(mediaMetadata)

            override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) =
                target.onPlaylistMetadataChanged(mediaMetadata)

            override fun onIsLoadingChanged(isLoading: Boolean) =
                target.onIsLoadingChanged(isLoading)

            @Deprecated("Deprecated in Java")
            override fun onLoadingChanged(isLoading: Boolean) =
                target.onLoadingChanged(isLoading)

            override fun onAvailableCommandsChanged(availableCommands: Player.Commands) =
                target.onAvailableCommandsChanged(this@QueueForwardingPlayer.availableCommands)

            override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) =
                target.onTrackSelectionParametersChanged(parameters)

            @Deprecated("Deprecated in Java")
            override fun onPlayerStateChanged(playWhenReady: Boolean, playbackState: Int) =
                target.onPlayerStateChanged(playWhenReady, playbackState)

            override fun onPlaybackStateChanged(playbackState: Int) =
                target.onPlaybackStateChanged(playbackState)

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
                target.onPlayWhenReadyChanged(playWhenReady, reason)

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) =
                target.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)

            override fun onIsPlayingChanged(isPlaying: Boolean) =
                target.onIsPlayingChanged(isPlaying)

            override fun onRepeatModeChanged(repeatMode: Int) =
                target.onRepeatModeChanged(repeatMode)

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) =
                target.onShuffleModeEnabledChanged(shuffleModeEnabled)

            override fun onPlayerError(error: PlaybackException) =
                target.onPlayerError(error)

            override fun onPlayerErrorChanged(error: PlaybackException?) =
                target.onPlayerErrorChanged(error)

            @Deprecated("Deprecated in Java")
            override fun onPositionDiscontinuity(reason: Int) =
                target.onPositionDiscontinuity(reason)

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) = target.onPositionDiscontinuity(oldPosition, newPosition, reason)

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) =
                target.onPlaybackParametersChanged(playbackParameters)

            override fun onSeekBackIncrementChanged(seekBackIncrementMs: Long) =
                target.onSeekBackIncrementChanged(seekBackIncrementMs)

            override fun onSeekForwardIncrementChanged(seekForwardIncrementMs: Long) =
                target.onSeekForwardIncrementChanged(seekForwardIncrementMs)

            override fun onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs: Long) =
                target.onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs)

            override fun onAudioSessionIdChanged(audioSessionId: Int) =
                target.onAudioSessionIdChanged(audioSessionId)

            override fun onAudioAttributesChanged(audioAttributes: AudioAttributes) =
                target.onAudioAttributesChanged(audioAttributes)

            override fun onVolumeChanged(volume: Float) =
                target.onVolumeChanged(volume)

            override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) =
                target.onSkipSilenceEnabledChanged(skipSilenceEnabled)

            override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) =
                target.onDeviceInfoChanged(deviceInfo)

            override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) =
                target.onDeviceVolumeChanged(volume, muted)

            override fun onVideoSizeChanged(videoSize: VideoSize) =
                target.onVideoSizeChanged(videoSize)

            override fun onSurfaceSizeChanged(width: Int, height: Int) =
                target.onSurfaceSizeChanged(width, height)

            override fun onRenderedFirstFrame() =
                target.onRenderedFirstFrame()

            @Deprecated("Deprecated in Java")
            override fun onCues(cues: MutableList<Cue>) =
                target.onCues(cues)

            override fun onCues(cueGroup: CueGroup) =
                target.onCues(cueGroup)

            override fun onMetadata(metadata: Metadata) =
                target.onMetadata(metadata)
        }

        override fun removeListener(listener: Player.Listener) {
            val wrapped = wrappedListeners.remove(listener) ?: listener
            super.removeListener(wrapped)
        }

        fun notifyAvailableCommandsChanged() {
            val commands = availableCommands
            wrappedListeners.keys.toList().forEach { it.onAvailableCommandsChanged(commands) }
        }

        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands()
            if (mediaItemCount == 0 || currentMediaItem?.mediaId?.startsWith("radio:") == true) return base
            return base.buildUpon()
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            if (command in QUEUE_COMMANDS && currentMediaItem?.mediaId?.startsWith("radio:") == true) return false
            if (mediaItemCount > 0 && command in QUEUE_COMMANDS) return true
            return super.isCommandAvailable(command)
        }

        override fun hasNextMediaItem(): Boolean =
            mediaItemCount > 0 && PlaybackQueueBridge.queue.value.hasNext

        // The first episode has nowhere to go, and stepping back there restarts
        // it, so the button stays available instead of vanishing.
        override fun hasPreviousMediaItem(): Boolean = mediaItemCount > 0 && currentMediaItem?.mediaId?.startsWith("radio:") != true

        override fun seekToNext() = dispatchQueueCommand(PlaybackQueueBridge.Command.Next)

        override fun seekToNextMediaItem() = dispatchQueueCommand(PlaybackQueueBridge.Command.Next)


        override fun seekToPrevious() = dispatchQueueCommand(PlaybackQueueBridge.Command.Previous)

        override fun seekToPreviousMediaItem() = dispatchQueueCommand(PlaybackQueueBridge.Command.Previous)

    }

    private fun dispatchQueueCommand(command: PlaybackQueueBridge.Command) {
        Log.i("XMProQueue", "service command=$command hasCollector=${PlaybackQueueBridge.hasCommandCollector()}")
        beginTransition()
        if (PlaybackQueueBridge.hasCommandCollector()) {
            PlaybackQueueBridge.request(command)
        } else {
            val delta = if (command == PlaybackQueueBridge.Command.Next) 1 else -1
            advanceInService(delta = delta, fromAutoEnd = false)
        }
    }

    private fun beginTransition() {
        transitioning = true
        val lock = transitionWakeLock ?: run {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "xmpro:track_transition")
                ?.apply { setReferenceCounted(false) }
                ?.also { transitionWakeLock = it }
        }
        runCatching { lock?.acquire(TRANSITION_TIMEOUT_MS) }
        val wifiLock = transitionWifiLock ?: run {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wm?.createWifiLock(mode, "xmpro:track_transition_wifi")
                ?.apply { setReferenceCounted(false) }
                ?.also { transitionWifiLock = it }
        }
        runCatching {
            if (wifiLock?.isHeld != true) wifiLock?.acquire()
        }
        transitionTimeout?.cancel()
        transitionTimeout = serviceScope.launch {
            delay(TRANSITION_TIMEOUT_MS)
            endTransition()
        }
    }

    private fun endTransition() {
        transitioning = false
        transitionTimeout?.cancel()
        transitionTimeout = null
        runCatching {
            if (transitionWakeLock?.isHeld == true) transitionWakeLock?.release()
        }
        runCatching {
            if (transitionWifiLock?.isHeld == true) transitionWifiLock?.release()
        }
    }

    /**
     * Fallback queue advancer used when MainActivity / MainViewModel has been
     * cleared by the system while this foreground service is still playing.
     */
    private fun advanceInService(delta: Int, fromAutoEnd: Boolean) {
        val exo = player ?: run {
            endTransition()
            return
        }
        val app = application as? XmproApp ?: run {
            endTransition()
            return
        }
        val container = app.container
        val snapshot = PlaybackQueueBridge.queue.value
        val persisted = if (snapshot.tracks.isEmpty()) container.playSession() else null
        val tracks: List<Track> = snapshot.tracks.ifEmpty { persisted?.queue.orEmpty() }
        if (tracks.isEmpty()) {
            endTransition()
            return
        }
        val currentId = exo.currentMediaItem?.mediaId ?: snapshot.playingId ?: persisted?.track?.id
        if (currentId?.startsWith("radio:") == true) {
            endTransition()
            return
        }
        val baseIndex = currentId?.let { id -> tracks.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
            ?: snapshot.index.takeIf { it in tracks.indices }
            ?: persisted?.index?.takeIf { it in tracks.indices }
            ?: 0
        val queue = if (snapshot.tracks.isEmpty()) {
            snapshot.copy(size = tracks.size, mode = container.playbackMode())
        } else snapshot
        val targetIndex = queue.target(baseIndex, delta, fromAutoEnd, kotlin.random.Random.nextInt())
        if (delta < 0 && targetIndex == null) {
            exo.seekTo(0)
            exo.play()
            endTransition()
            return
        }
        if (targetIndex == null || targetIndex !in tracks.indices) {
            if (fromAutoEnd && queue.sleepAtTrackEnd) {
                PlaybackQueueBridge.publish(queue.copy(sleepAtTrackEnd = false))
            }
            endTransition()
            return
        }
        val targetTrack = tracks[targetIndex]
        if (targetTrack.isRadio) { endTransition(); return }
        fallbackAdvanceJob?.cancel()
        fallbackAdvanceJob = serviceScope.launch {
            try {
                val quality = container.playbackQuality()
                val local = container.localAudio.fileFor(targetTrack) ?: container.downloads.localFile(targetTrack.id)
                var url = local?.toURI()?.toString().orEmpty()
                var played = targetTrack
                var label = if (local != null) "本地文件" else ""
                if (local == null) {
                    val resolved = resolveWithRetry(container, targetTrack.number, quality)
                    url = resolved.url
                    played = resolved.track
                    label = resolved.actualQuality
                }
                val durationSeconds = played.duration.takeIf { it > 0 }
                    ?: targetTrack.duration.takeIf { it > 0 }
                    ?: 0.0
                val durationMs = (durationSeconds * 1000).toLong().coerceAtLeast(0L)
                val startAt = if (
                    container.skipTrimEnabled() &&
                    container.skipTrimMode() == SmartSkip.MODE_MANUAL &&
                    container.introSkipSeconds() > 0
                ) {
                    val introMs = container.introSkipSeconds() * 1000L
                    if (durationMs > 0) introMs.coerceAtMost((durationMs - 2000L).coerceAtLeast(0L)) else introMs
                } else {
                    0L
                }
                exo.volume = container.playVolume().coerceIn(0f, 1f)
                exo.setPlaybackSpeed(container.playSpeed().coerceIn(0.5f, 3f))
                exo.setMediaItem(
                    mediaItemFor(
                        url = url,
                        mediaId = played.id,
                        title = played.title,
                        artist = listOfNotNull(
                            played.album.takeIf { it.isNotEmpty() },
                            played.artist.takeIf { it.isNotEmpty() },
                        ).joinToString(" · "),
                        artworkUrl = played.coverUrl,
                        durationMs = durationMs,
                    ),
                    startAt,
                )
                exo.prepare()
                exo.play()
                PlaybackQueueBridge.publish(
                    PlaybackQueueBridge.Snapshot(
                        index = targetIndex,
                        size = tracks.size,
                        tracks = tracks,
                        playingId = played.id,
                        mode = queue.mode, sleepAtTrackEnd = queue.sleepAtTrackEnd,
                    ),
                )
                container.savePlaySession(
                    PlaySession(
                        track = played,
                        queue = tracks,
                        index = targetIndex,
                        positionMs = startAt,
                        quality = label,
                    ),
                )
                Log.i("XMProQueue", "service fallback played idx=$targetIndex id=${played.id} auto=$fromAutoEnd")
            } catch (error: Exception) {
                Log.w("XMProQueue", "service fallback failed idx=$targetIndex: ${error.message}")
                endTransition()
            }
        }
    }

    private suspend fun resolveWithRetry(
        container: teikengstudio.xmpro.data.AppContainer,
        trackNumber: String,
        quality: String,
    ): teikengstudio.xmpro.model.ResolvedAudio {
        var lastError: Exception? = null
        val delays = longArrayOf(0L, 1_000L, 2_500L)
        for (waitMs in delays) {
            if (waitMs > 0) delay(waitMs)
            try {
                return withContext(Dispatchers.IO) {
                    container.client(container.activeAccount).resolve(trackNumber, quality)
                }
            } catch (error: Exception) {
                lastError = error
                if (error !is IOException) throw error
            }
        }
        throw lastError ?: IOException("resolve failed")
    }

    override fun onCreate() {
        super.onCreate()
        val exo = ExoPlayer.Builder(this)
            .setRenderersFactory(SmartSkip.renderersFactory(this, routes))
            // Short initial buffer for speech, keep a larger margin after a stall.
            .setLoadControl(
                androidx.media3.exoplayer.DefaultLoadControl.Builder()
                    .setBufferDurationsMs(50_000, 50_000, 500, 5_000)
                    .build(),
            )
            .build()
            .apply {
                // Without a declared focus request the app played over every
                // other sound and never took part in the system's focus rules:
                // a call or a voice message left the stream in an undefined
                // state instead of pausing and resuming it.
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                        .build(),
                    /* handleAudioFocus = */ true,
                )
                // Long listens happen with the screen off; without this the
                // network radio is allowed to sleep mid-episode and the stream
                // simply stops where the buffer ran out.
                setWakeMode(C.WAKE_MODE_NETWORK)
                setHandleAudioBecomingNoisy(true)
            }
        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = routes.active(isPlaying)

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_ENDED -> {
                        val snapshot = PlaybackQueueBridge.queue.value
                        val hasCollector = PlaybackQueueBridge.hasEndedCollector()
                        Log.i("XMProQueue", "service STATE_ENDED hasNext=${snapshot.hasNext} hasCollector=$hasCollector id=${exo.currentMediaItem?.mediaId}")
                        if (snapshot.hasNext || !hasCollector) {
                            beginTransition()
                        }
                        if (hasCollector) {
                            PlaybackQueueBridge.notifyEnded(exo.currentMediaItem?.mediaId)
                        } else {
                            advanceInService(delta = 1, fromAutoEnd = true)
                        }
                    }

                    // The gap between two episodes is over once an item is
                    // ready, whether it is the new stream or the paused one.
                    Player.STATE_READY -> endTransition()

                    Player.STATE_IDLE -> endTransition()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                endTransition()
            }
        })
        // The session id only exists once an audio renderer is attached, and it
        // changes when the output device does; both cases re-apply the preset.
        exo.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, audioSessionId: Int) {
                this@PlaybackService.audioSessionId = audioSessionId
                effects.apply(audioSessionId, EffectBus.state.value)
            }
        })
        serviceScope.launch {
            EffectBus.state.collect { state -> effects.apply(audioSessionId, state) }
        }
        val wrapper = QueueForwardingPlayer(exo)
        player = exo
        forwardingPlayer = wrapper
        session = MediaSession.Builder(this, wrapper)
            .setCallback(callback)
            // The default loader already fetches https artwork, which is what the
            // notification and lock screen need.
            .build()
        serviceScope.launch {
            PlaybackQueueBridge.queue.collect {
                forwardingPlayer?.notifyAvailableCommandsChanged()
            }
        }
        serviceScope.launch {
            PlaybackQueueBridge.transitionFinished.collect {
                endTransition()
            }
        }
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        // Keep the service in foreground while resolving the next episode so
        // lockscreen battery/network policies do not freeze the transition.
        super.onUpdateNotification(session, startInForegroundRequired || transitioning)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val exo = player ?: return
        if ((!exo.playWhenReady && !transitioning) || exo.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        fallbackAdvanceJob?.cancel()
        fallbackAdvanceJob = null
        endTransition()
        serviceScope.cancel()
        routes.release()
        effects.release()
        session?.run {
            player.clearMediaItems()
            release()
        }
        session = null
        forwardingPlayer = null
        player?.release()
        player = null
        super.onDestroy()
    }

    private companion object {
        const val TRANSITION_TIMEOUT_MS = 30_000L
        val QUEUE_COMMANDS = setOf(
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        )
    }
}

/**
 * Builds the playing item, including the metadata the notification and lock
 * screen display. Without it only the stream URL was known and both surfaces
 * showed an empty title.
 */
internal fun mediaItemFor(
    url: String,
    mediaId: String,
    title: String,
    artist: String,
    artworkUrl: String?,
    durationMs: Long = 0L,
): MediaItem = MediaItem.Builder()
    .setMediaId(mediaId)
    .setUri(url)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist.ifBlank { null })
            // The catalogue length is known before playback starts; without it
            // the media card has no total to show until the player is prepared,
            // and on some launchers no time at all.
            .setDurationMs(durationMs.takeIf { it > 0 })
            .setArtworkUri(
                artworkUrl
                    ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?.let { android.net.Uri.parse(it) },
            )
            .build(),
    )
    .build()
