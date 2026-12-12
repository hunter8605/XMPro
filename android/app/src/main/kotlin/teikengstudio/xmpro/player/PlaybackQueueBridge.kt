package teikengstudio.xmpro.player

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import teikengstudio.xmpro.model.Track

/**
 * Connects the media session with the app's play queue.
 *
 * The service only keeps a resolved current/next window because every episode
 * must pass through the account-bound client before it can play. The complete
 * queue and playback mode stay in the view model, so notification and Bluetooth
 * requests come back through this process bridge.
 */
object PlaybackQueueBridge {

    enum class Command { Next, Previous }

    data class Snapshot(
        val index: Int,
        val size: Int,
        val tracks: List<Track> = emptyList(),
        val playingId: String? = null,
        val mode: PlaybackMode = PlaybackMode.Sequential,
        val sleepAtTrackEnd: Boolean = false,
    ) {
        val hasPrevious: Boolean get() = previousPlaybackIndex(mode, index, size) != null
        val hasNext: Boolean get() = nextPlaybackIndex(mode, index, size, false) != null
        fun target(base: Int, delta: Int, automatic: Boolean, draw: Int): Int? = when {
            automatic && sleepAtTrackEnd -> null
            delta < 0 -> previousPlaybackIndex(mode, base, size, draw)
            else -> nextPlaybackIndex(mode, base, size, automatic, draw)
        }
    }

    private val _commands = MutableSharedFlow<Command>(extraBufferCapacity = 8)
    val commands: SharedFlow<Command> = _commands.asSharedFlow()

    /**
     * In-process track-end signal emitted directly by [PlaybackService].
     *
     * Going straight from the foreground service avoids waiting on Binder IPC
     * through MediaController when the screen is off.
     */
    private val _ended = MutableSharedFlow<String?>(extraBufferCapacity = 4)
    val ended: SharedFlow<String?> = _ended.asSharedFlow()

    /** Signals the service to release transition locks when advancing stops or fails. */
    private val _transitionFinished = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val transitionFinished: SharedFlow<Unit> = _transitionFinished.asSharedFlow()

    private val _queue = MutableStateFlow(Snapshot(index = 0, size = 0))
    val queue: StateFlow<Snapshot> = _queue.asStateFlow()

    fun hasCommandCollector(): Boolean = _commands.subscriptionCount.value > 0

    fun hasEndedCollector(): Boolean = _ended.subscriptionCount.value > 0

    fun publish(snapshot: Snapshot) {
        _queue.value = snapshot
    }

    fun request(command: Command) {
        _commands.tryEmit(command)
    }

    fun notifyEnded(mediaId: String?) {
        _ended.tryEmit(mediaId)
    }

    fun notifyTransitionFinished() {
        _transitionFinished.tryEmit(Unit)
    }
}
