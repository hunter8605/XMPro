package teikengstudio.xmpro.player

import teikengstudio.xmpro.data.PlaySession
import teikengstudio.xmpro.data.localOrder
import teikengstudio.xmpro.model.Track
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IntegratedPlaybackTest {
    @Test
    fun localSessionKeepsItsOwnNamespace() {
        val id = "local:" + "a7".repeat(32)
        val track = Track(id, title = "第 2 集", albumId = "124")
        val session = PlaySession(track, listOf(track), 0, 3025L, "本地文件")
        val saved = requireNotNull(PlaySession.fromJson(session.toJson()))
        assertTrue(saved.track.isLocal)
        assertNull(saved.track.coverUrl)
        assertEquals("", saved.track.albumKey)
        assertEquals(id, saved.track.number)
        assertEquals(id, saved.queue.single().id)
        assertEquals(3025L, saved.positionMs)
        assertFalse(Track("123").isLocal)
        assertFalse(runCatching { Track("local:../bad").isLocal }.getOrDefault(false))
    }

    @Test
    fun localTitlesSortInEpisodeOrder() {
        assertTrue(localOrder("第2集") < localOrder("第10集"))
        assertTrue(localOrder("Book 02 - 9") < localOrder("book 2 - 11"))
    }

    @Test
    fun audioLabelsOmitUnknownFields() {
        assertEquals("AAC · 44.1 kHz · 2 声道 · 128 kbps", audioLabel("audio/mp4a-latm", 44100, 2, 128000))
        assertEquals("MP3", audioLabel("audio/mpeg", -1, 0, -1))
        assertEquals("", audioLabel(null, -1, -1, -1))
    }

    @Test
    fun serviceAndPlayerAgreeAtQueueBoundaries() {
        for (mode in PlaybackMode.entries) for (index in 0..2) {
            val snapshot = PlaybackQueueBridge.Snapshot(index, 3, mode = mode)
            assertEquals(nextPlaybackIndex(mode, index, 3, false) != null, snapshot.hasNext)
            assertEquals(previousPlaybackIndex(mode, index, 3) != null, snapshot.hasPrevious)
            assertEquals(nextPlaybackIndex(mode, index, 3, true, 7), snapshot.target(index, 1, true, 7))
            assertNull(snapshot.copy(sleepAtTrackEnd = true).target(index, 1, true, 7))
        }
    }
}
