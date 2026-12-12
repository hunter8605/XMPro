package teikengstudio.xmpro.player

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlaybackUi(
    val title: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val audioInfo: String = "",
    val positionMs: Long = 0,
    val durationMs: Long = 0,
) {
    val active: Boolean get() = title != null
}

internal fun audioLabel(mime: String?, rate: Int, channels: Int, bitrate: Int): String {
    val codec = when (mime) {
        "audio/mp4a-latm" -> "AAC"
        "audio/mpeg" -> "MP3"
        "audio/raw" -> "PCM"
        else -> mime?.substringAfter('/')?.uppercase()
    }
    return listOfNotNull(
        codec,
        rate.takeIf { it > 0 }?.let { "${it / 1000.0} kHz" },
        channels.takeIf { it > 0 }?.let { "$it 声道" },
        bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" },
    ).joinToString(" · ")
}

/** A queued Media3 item became current without a second network resolution. */
data class PlaybackTransition(
    val fromMediaId: String,
    val fromPositionMs: Long,
    val toMediaId: String,
)

/**
 * Thin client of [PlaybackService]. The service owns the player, so navigation,
 * backgrounding and process-level recreation never interrupt audio.
 */
class PlaybackController(private val context: Context) {
    private val _state = MutableStateFlow(PlaybackUi())
    val state: StateFlow<PlaybackUi> = _state.asStateFlow()

    /** A player failure with where playback was when it happened. */
    class Failure(val message: String, val positionMs: Long)

    /** Last player failure; surfaced to the UI instead of failing silently. */
    private val _error = MutableStateFlow<Failure?>(null)
    val error: StateFlow<Failure?> = _error.asStateFlow()

    /**
     * Emits the media id of the item that ran to its end.
     *
     * The id matters: swapping media items makes the player report ENDED for the
     * outgoing item, and advancing on that would skip the episode just chosen.
     */
    private val _ended = MutableSharedFlow<String?>(extraBufferCapacity = 4)
    val ended: SharedFlow<String?> = _ended.asSharedFlow()

    private val _transitions = MutableSharedFlow<PlaybackTransition>(extraBufferCapacity = 4)
    val transitions: SharedFlow<PlaybackTransition> = _transitions.asSharedFlow()

    private var controller: MediaController? = null
    private var playbackStarted: (() -> Unit)? = null
    private var pending: ((MediaController) -> Unit)? = null
    private var observedMediaId: String? = null
    private var observedPositionMs: Long = 0
    private var observedDurationMs: Long = 0

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val httpCode = error.cause?.let { cause ->
                (cause as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
            }
            val where = (controller?.currentPosition ?: _state.value.positionMs).coerceAtLeast(0)
            _error.value = Failure(
                message = when {
                    httpCode != null -> "播放失败：服务端返回 HTTP $httpCode"
                    else -> "播放失败：${error.errorCodeName}"
                },
                positionMs = where,
            )
            _state.update { it.copy(playing = false) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                _ended.tryEmit(controller?.currentMediaItem?.mediaId)
            }
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            val from = observedMediaId
            val to = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
            if (from != null && to != null && from != to) {
                val position = if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    maxOf(observedPositionMs, observedDurationMs)
                } else {
                    observedPositionMs
                }
                _transitions.tryEmit(
                    PlaybackTransition(
                        fromMediaId = from,
                        fromPositionMs = position.coerceAtLeast(0),
                        toMediaId = to,
                    ),
                )
            }
            observedMediaId = to
            observedPositionMs = 0
            observedDurationMs = mediaItem?.mediaMetadata?.durationMs?.coerceAtLeast(0) ?: 0
        }

        override fun onEvents(player: Player, events: Player.Events) {
            val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0
            val mediaId = player.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }
            observedMediaId = mediaId ?: observedMediaId
            observedPositionMs = player.currentPosition.coerceAtLeast(0)
            observedDurationMs = duration
            val group = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            val format = group?.let { (0 until it.length).firstOrNull(it::isTrackSelected)?.let(it::getTrackFormat) }
            val info = format?.let { audioLabel(it.sampleMimeType, it.sampleRate, it.channelCount, it.bitrate) }.orEmpty()
            _state.update {
                it.copy(
                    title = player.currentMediaItem?.mediaMetadata?.title?.toString() ?: it.title,
                    playing = player.isPlaying,
                    buffering = player.playbackState == Player.STATE_BUFFERING,
                    audioInfo = info,
                    positionMs = observedPositionMs,
                    durationMs = duration,
                )
            }
        }
    }

    /** Connects once; safe to call from every Activity start. */
    fun connect() {
        val existing = controller
        if (existing != null && existing.isConnected) return
        if (existing != null) {
            existing.removeListener(listener)
            runCatching { existing.release() }
            controller = null
        }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            val mediaController = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = mediaController
            mediaController.addListener(listener)
            pending?.let {
                pending = null
                it(mediaController)
            }
        }, context.mainExecutor)
    }

    fun release() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    /**
     * [startPositionMs] is applied while the item is queued. Seeking right
     * after prepare() is dropped by ExoPlayer because the player is still
     * buffering, which left the intro trim silently ignored.
     */
    fun start(
        url: String,
        title: String,
        artist: String = "",
        artworkUrl: String? = null,
        mediaId: String = "",
        durationMs: Long = 0,
        startPositionMs: Long = 0,
        onStarted: () -> Unit,
    ) {
        playbackStarted = onStarted
        withController { media ->
            _error.value = null
            observedMediaId = mediaId.ifBlank { title }
            observedPositionMs = startPositionMs.coerceAtLeast(0)
            observedDurationMs = durationMs.coerceAtLeast(0)
            media.setMediaItem(
                mediaItemFor(
                    url = url,
                    mediaId = mediaId.ifBlank { title },
                    title = title,
                    artist = artist,
                    artworkUrl = artworkUrl,
                    durationMs = durationMs,
                ),
                if (startPositionMs == C.TIME_UNSET) C.TIME_UNSET else startPositionMs.coerceAtLeast(0),
            )
            media.prepare()
            media.play()
            _state.update {
                it.copy(
                    title = title,
                    playing = media.isPlaying,
                    buffering = !media.isPlaying, audioInfo = "",
                    positionMs = startPositionMs.coerceAtLeast(0),
                    durationMs = 0,
                )
            }
            playbackStarted?.invoke()
            playbackStarted = null
        }
    }

    /**
     * Keeps one resolved successor behind the current item. Media3 prepares the
     * concatenated source while the current episode is still playing.
     */
    fun preloadNext(
        currentMediaId: String,
        url: String,
        title: String,
        artist: String = "",
        artworkUrl: String? = null,
        mediaId: String,
        durationMs: Long = 0,
    ) = withController { media ->
        if (media.currentMediaItem?.mediaId != currentMediaId) return@withController
        var currentIndex = media.currentMediaItemIndex
        if (currentIndex < 0) return@withController
        // Retain at most one previous item, the current item and one successor.
        if (currentIndex > 1) {
            media.removeMediaItems(0, currentIndex - 1)
            currentIndex = 1
        }
        if (currentIndex + 1 < media.mediaItemCount) {
            media.removeMediaItems(currentIndex + 1, media.mediaItemCount)
        }
        media.addMediaItem(
            currentIndex + 1,
            mediaItemFor(
                url = url,
                mediaId = mediaId,
                title = title,
                artist = artist,
                artworkUrl = artworkUrl,
                durationMs = durationMs,
            ),
        )
    }

    /** Moves to the already prepared successor, if it still matches the queue. */
    fun advanceToPreloaded(expectedMediaId: String): Boolean {
        val media = controller ?: return false
        val nextIndex = media.currentMediaItemIndex + 1
        if (nextIndex !in 0 until media.mediaItemCount) return false
        if (media.getMediaItemAt(nextIndex).mediaId != expectedMediaId) return false
        media.seekToDefaultPosition(nextIndex)
        media.play()
        return true
    }

    /** Removes a successor when the mode or active queue changes. */
    fun clearPreloadedNext(currentMediaId: String?) = withController { media ->
        if (currentMediaId != null && media.currentMediaItem?.mediaId != currentMediaId) return@withController
        val currentIndex = media.currentMediaItemIndex
        if (currentIndex >= 0 && currentIndex + 1 < media.mediaItemCount) {
            media.removeMediaItems(currentIndex + 1, media.mediaItemCount)
        }
    }

    /** Replays the current item without resolving its signed URL again. */
    fun repeatCurrent(startPositionMs: Long = 0) = withController { media ->
        val index = media.currentMediaItemIndex
        if (index >= 0) {
            media.seekTo(index, startPositionMs.coerceAtLeast(0))
            media.play()
        }
    }

    /**
     * Play/pause from the UI or the notification.
     *
     * A finished item has to be rewound first: ExoPlayer ignores plain play()
     * at STATE_ENDED, which made the button look broken right after an episode
     * ran out.
     */
    /** False until the service is told to load something. */
    fun hasMedia(): Boolean = (controller?.mediaItemCount ?: 0) > 0

    fun pause() = withController { it.pause() }

    fun toggle() = withController { media ->
        if (media.isPlaying) {
            media.pause()
        } else {
            if (media.playbackState == Player.STATE_ENDED) media.seekTo(0)
            media.play()
        }
    }

    fun currentPosition(): Long = controller?.currentPosition ?: _state.value.positionMs

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }

    fun skipBy(deltaMs: Long) = withController { media ->
        val target = (media.currentPosition + deltaMs).coerceIn(0, maxOf(media.duration, 0))
        media.seekTo(target)
    }

    fun setSpeed(speed: Float) = withController { it.setPlaybackSpeed(speed) }

    /** App-level volume, independent of the device stream volume. */
    fun setVolume(volume: Float) = withController { it.volume = volume.coerceIn(0f, 1f) }

    fun stop() = withController {
        it.stop()
        it.clearMediaItems()
        observedMediaId = null
        observedPositionMs = 0
        observedDurationMs = 0
        _state.update { PlaybackUi() }
    }

    private inline fun withController(crossinline action: (MediaController) -> Unit) {
        val existing = controller
        if (existing != null && existing.isConnected) {
            action(existing)
            return
        }
        pending = { action(it) }
        connect()
    }
}
