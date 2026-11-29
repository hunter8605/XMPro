package teikengstudio.xmpro.player

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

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

    data class Snapshot(val index: Int, val size: Int) {
        val hasPrevious: Boolean get() = index > 0
        val hasNext: Boolean get() = index in 0 until size - 1
    }

    private val _commands = MutableSharedFlow<Command>(extraBufferCapacity = 8)
    val commands: SharedFlow<Command> = _commands.asSharedFlow()

    private val _queue = MutableStateFlow(Snapshot(index = 0, size = 0))
    val queue: StateFlow<Snapshot> = _queue.asStateFlow()

    fun publish(snapshot: Snapshot) {
        _queue.value = snapshot
    }

    fun request(command: Command) {
        _commands.tryEmit(command)
    }
}
