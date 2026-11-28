package teikengstudio.xmpro.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackModeTest {

    @Test
    fun `continuous mode advances when another item exists`() {
        assertTrue(shouldAdvanceQueue(stopAfterCurrent = false, currentIndex = 1, queueSize = 3))
    }

    @Test
    fun `only current mode never advances`() {
        assertFalse(shouldAdvanceQueue(stopAfterCurrent = true, currentIndex = 1, queueSize = 3))
    }

    @Test
    fun `last item stops in continuous mode`() {
        assertFalse(shouldAdvanceQueue(stopAfterCurrent = false, currentIndex = 2, queueSize = 3))
    }

    @Test
    fun `empty queue cannot advance`() {
        assertFalse(shouldAdvanceQueue(stopAfterCurrent = false, currentIndex = 0, queueSize = 0))
    }
}
