package teikengstudio.xmpro.player

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import teikengstudio.xmpro.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackQueueBridgeTest {

    @Test
    fun `first item cannot go back`() {
        val snapshot = PlaybackQueueBridge.Snapshot(index = 0, size = 5)
        assertFalse(snapshot.hasPrevious)
        assertTrue(snapshot.hasNext)
    }

    @Test
    fun `last item cannot go forward`() {
        val snapshot = PlaybackQueueBridge.Snapshot(index = 4, size = 5)
        assertTrue(snapshot.hasPrevious)
        assertFalse(snapshot.hasNext)
    }

    @Test
    fun `a middle item can go both ways`() {
        val snapshot = PlaybackQueueBridge.Snapshot(index = 2, size = 5)
        assertTrue(snapshot.hasPrevious)
        assertTrue(snapshot.hasNext)
    }

    @Test
    fun `an empty queue has nowhere to go`() {
        val snapshot = PlaybackQueueBridge.Snapshot(index = 0, size = 0)
        assertFalse(snapshot.hasPrevious)
        assertFalse(snapshot.hasNext)
    }

    @Test
    fun `a single item queue offers neither direction`() {
        val snapshot = PlaybackQueueBridge.Snapshot(index = 0, size = 1)
        assertFalse(snapshot.hasPrevious)
        assertFalse(snapshot.hasNext)
    }

    @Test
    fun `published snapshots are readable by the service`() {
        val tracks = listOf(
            Track(rawId = "1", title = "Ep 1"),
            Track(rawId = "2", title = "Ep 2"),
        )
        PlaybackQueueBridge.publish(
            PlaybackQueueBridge.Snapshot(
                index = 0,
                size = tracks.size,
                tracks = tracks,
                playingId = tracks[0].id,
            ),
        )
        assertEquals(0, PlaybackQueueBridge.queue.value.index)
        assertEquals(2, PlaybackQueueBridge.queue.value.size)
        assertEquals(tracks, PlaybackQueueBridge.queue.value.tracks)
        assertEquals(tracks[0].id, PlaybackQueueBridge.queue.value.playingId)
    }

    @Test
    fun `collector presence reflects active subscribers`() = runBlocking {
        withTimeout(5_000) {
            assertFalse(PlaybackQueueBridge.hasCommandCollector())
            assertFalse(PlaybackQueueBridge.hasEndedCollector())

            val cmdJob = launch(start = CoroutineStart.UNDISPATCHED) {
                PlaybackQueueBridge.commands.collect { }
            }
            val endJob = launch(start = CoroutineStart.UNDISPATCHED) {
                PlaybackQueueBridge.ended.collect { }
            }
            assertTrue(PlaybackQueueBridge.hasCommandCollector())
            assertTrue(PlaybackQueueBridge.hasEndedCollector())

            cmdJob.cancel()
            endJob.cancel()
            cmdJob.join()
            endJob.join()
            assertFalse(PlaybackQueueBridge.hasCommandCollector())
            assertFalse(PlaybackQueueBridge.hasEndedCollector())
        }
    }

    @Test
    fun `transitionFinished signal is delivered to subscribers`() = runBlocking {
        withTimeout(5_000) {
            var signaled = 0
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                PlaybackQueueBridge.transitionFinished.first()
                signaled++
            }
            PlaybackQueueBridge.notifyTransitionFinished()
            yield()
            job.join()
            assertEquals(1, signaled)
        }
    }
}
