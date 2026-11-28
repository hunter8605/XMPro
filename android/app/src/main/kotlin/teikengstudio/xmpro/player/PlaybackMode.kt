package teikengstudio.xmpro.player

/** Whether finishing the current item should move through the app-owned queue. */
internal fun shouldAdvanceQueue(
    stopAfterCurrent: Boolean,
    currentIndex: Int,
    queueSize: Int,
): Boolean = !stopAfterCurrent && currentIndex >= 0 && currentIndex < queueSize - 1
