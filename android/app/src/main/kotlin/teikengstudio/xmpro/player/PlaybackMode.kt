package teikengstudio.xmpro.player

/** Persisted queue order used by automatic and manual episode changes. */
enum class PlaybackMode(
    val id: String,
    val label: String,
    val description: String,
) {
    Sequential("sequential", "顺序播放", "按列表顺序播放, 到末尾后停止"),
    Reverse("reverse", "倒序播放", "按列表倒序播放, 到开头后停止"),
    Shuffle("shuffle", "随机播放", "随机选择下一集, 不连续重复当前集"),
    RepeatOne("repeat_one", "单曲循环", "当前音频播完后重新播放"),
    RepeatAll("repeat_all", "列表循环", "按列表顺序播放, 末尾回到开头"),
    CurrentOnly("current_only", "仅播当前", "当前音频播完后停止"),
    ;

    companion object {
        fun fromId(id: String?): PlaybackMode = entries.firstOrNull { it.id == id } ?: Sequential
    }
}

/** Next item in the active order. [randomDraw] makes shuffle deterministic in tests. */
internal fun nextPlaybackIndex(
    mode: PlaybackMode,
    currentIndex: Int,
    queueSize: Int,
    automatic: Boolean,
    randomDraw: Int = 0,
): Int? {
    if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
    if (automatic && mode == PlaybackMode.CurrentOnly) return null
    if (automatic && mode == PlaybackMode.RepeatOne) return currentIndex
    return when (mode) {
        PlaybackMode.Reverse -> (currentIndex - 1).takeIf { it >= 0 }
        PlaybackMode.Shuffle -> shuffledIndex(currentIndex, queueSize, randomDraw)
        PlaybackMode.RepeatAll -> (currentIndex + 1) % queueSize
        PlaybackMode.Sequential,
        PlaybackMode.RepeatOne,
        PlaybackMode.CurrentOnly,
        -> (currentIndex + 1).takeIf { it < queueSize }
    }
}

/** Previous button follows the selected list direction; shuffle selects another item. */
internal fun previousPlaybackIndex(
    mode: PlaybackMode,
    currentIndex: Int,
    queueSize: Int,
    randomDraw: Int = 0,
): Int? {
    if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
    return when (mode) {
        PlaybackMode.Reverse -> (currentIndex + 1).takeIf { it < queueSize }
        PlaybackMode.Shuffle -> shuffledIndex(currentIndex, queueSize, randomDraw)
        PlaybackMode.RepeatAll -> (currentIndex - 1 + queueSize) % queueSize
        PlaybackMode.Sequential,
        PlaybackMode.RepeatOne,
        PlaybackMode.CurrentOnly,
        -> (currentIndex - 1).takeIf { it >= 0 }
    }
}

private fun shuffledIndex(currentIndex: Int, queueSize: Int, randomDraw: Int): Int {
    if (queueSize == 1) return currentIndex
    val offset = Math.floorMod(randomDraw, queueSize - 1) + 1
    return (currentIndex + offset) % queueSize
}
