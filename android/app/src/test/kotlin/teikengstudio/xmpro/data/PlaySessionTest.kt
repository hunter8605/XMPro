package teikengstudio.xmpro.data

import org.json.JSONObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import teikengstudio.xmpro.model.Track

class PlaySessionTest {
    private fun track(number: Int, album: Int = 100) = Track(
        rawId = number.toString(),
        title = "第 $number 集",
        artist = "主播",
        album = "青山",
        albumId = album.toString(),
        duration = 1800.0,
        orderNo = number,
        coverUrl = "https://img/x.jpg",
    )

    @Test
    fun `round trip keeps the episode the position and the queue`() {
        val episode = track(7)
        val session = PlaySession(
            track = episode,
            queue = listOf(track(6), episode, track(8)),
            index = 1,
            positionMs = 96_500,
            quality = "m4a_64",
        )

        val restored = PlaySession.fromJson(JSONObject(session.toJson().toString()))

        assertNotNull(restored)
        assertEquals(episode.id, restored!!.track.id)
        assertEquals(episode.title, restored.track.title)
        assertEquals(episode.albumKey, restored.track.albumKey)
        assertEquals(96_500L, restored.positionMs)
        assertEquals("m4a_64", restored.quality)
        assertEquals(1, restored.index)
        assertEquals(listOf("xmly:6", "xmly:7", "xmly:8"), restored.queue.map { it.id })
    }

    @Test
    fun `an empty stored object restores nothing`() {
        assertNull(PlaySession.fromJson(null))
        assertNull(PlaySession.fromJson(JSONObject()))
    }

    @Test
    fun `a queue that lost the episode still restores it`() {
        val stored = PlaySession(
            track = track(7),
            queue = listOf(track(7)),
            index = 0,
            positionMs = 1000,
            quality = "auto",
        ).toJson()
        // Simulate a queue that was written without the current row.
        stored.put("queue", org.json.JSONArray())

        val restored = PlaySession.fromJson(stored)

        assertNotNull(restored)
        assertEquals("xmly:7", restored!!.track.id)
        assertEquals(1, restored.queue.size)
    }

    @Test
    fun `a long book stores a window around the current episode`() {
        val queue = (1..2000).map { track(it) }
        val centre = 1000

        val restored = PlaySession.fromJson(
            JSONObject(
                PlaySession(queue[centre], queue, centre, 500, "auto").toJson().toString(),
            ),
        )

        assertNotNull(restored)
        // The window is bounded, and the current episode is inside it.
        assertTrue(restored!!.queue.size <= PlaySession.SESSION_WINDOW * 2 + 1)
        assertEquals("xmly:${centre + 1}", restored.track.id)
        assertEquals(restored.track.id, restored.queue[restored.index].id)
    }

    @Test
    fun `the window follows the current episode to the end of a book`() {
        val queue = (1..200).map { track(it) }
        val window = PlaySession.window(queue, 199)

        assertEquals("xmly:200", window.last().id)
        assertEquals(PlaySession.SESSION_WINDOW + 1, window.size)
    }
}
