package teikengstudio.xmpro.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PlaybackModeTest {

    @Test
    fun `sequential stops at the end`() {
        assertEquals(2, nextPlaybackIndex(PlaybackMode.Sequential, 1, 3, automatic = true))
        assertNull(nextPlaybackIndex(PlaybackMode.Sequential, 2, 3, automatic = true))
    }

    @Test
    fun `reverse walks toward the start`() {
        assertEquals(1, nextPlaybackIndex(PlaybackMode.Reverse, 2, 3, automatic = true))
        assertNull(nextPlaybackIndex(PlaybackMode.Reverse, 0, 3, automatic = true))
        assertEquals(2, previousPlaybackIndex(PlaybackMode.Reverse, 1, 3))
    }

    @Test
    fun `current only blocks automatic but keeps manual next`() {
        assertNull(nextPlaybackIndex(PlaybackMode.CurrentOnly, 1, 3, automatic = true))
        assertEquals(2, nextPlaybackIndex(PlaybackMode.CurrentOnly, 1, 3, automatic = false))
    }

    @Test
    fun `repeat one only repeats automatically`() {
        assertEquals(1, nextPlaybackIndex(PlaybackMode.RepeatOne, 1, 3, automatic = true))
        assertEquals(2, nextPlaybackIndex(PlaybackMode.RepeatOne, 1, 3, automatic = false))
    }

    @Test
    fun `repeat all wraps both directions`() {
        assertEquals(0, nextPlaybackIndex(PlaybackMode.RepeatAll, 2, 3, automatic = true))
        assertEquals(2, previousPlaybackIndex(PlaybackMode.RepeatAll, 0, 3))
    }

    @Test
    fun `shuffle never immediately repeats when list has alternatives`() {
        val next = nextPlaybackIndex(PlaybackMode.Shuffle, 1, 4, automatic = true, randomDraw = 0)
        assertEquals(2, next)
        assertFalse(next == 1)
    }

    @Test
    fun `single item shuffle stays on the only item`() {
        assertEquals(0, nextPlaybackIndex(PlaybackMode.Shuffle, 0, 1, automatic = true, randomDraw = 9))
    }

    @Test
    fun `empty queue cannot navigate`() {
        assertNull(nextPlaybackIndex(PlaybackMode.Sequential, 0, 0, automatic = true))
        assertNull(previousPlaybackIndex(PlaybackMode.Sequential, 0, 0))
    }
}
