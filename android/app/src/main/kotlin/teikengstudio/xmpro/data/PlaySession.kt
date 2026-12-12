package teikengstudio.xmpro.data

import org.json.JSONArray
import org.json.JSONObject
import teikengstudio.xmpro.model.Track

/**
 * The episode and position the app was left on.
 *
 * The player lives in a service and dies with the process, so a cold start used
 * to open with an empty bar even though the user was halfway through a book.
 * This snapshot is what the bar and the player page are rebuilt from; nothing
 * starts playing until the user asks for it.
 */
class PlaySession(
    val track: Track,
    val queue: List<Track>,
    val index: Int,
    val positionMs: Long,
    val quality: String,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("track", trackToJson(track))
        put("index", index.coerceAtLeast(0))
        put("position_ms", positionMs.coerceAtLeast(0))
        put("quality", quality)
        val items = JSONArray()
        // A queue row is small, but a 2000-episode book is not: keep a window
        // around the current episode so next/previous still have neighbours.
        for (item in window(queue, index)) items.put(trackToJson(item))
        put("queue", items)
    }

    companion object {
        /** Rows kept on both sides of the current episode. */
        const val SESSION_WINDOW = 40

        internal fun window(queue: List<Track>, index: Int): List<Track> {
            if (queue.size <= SESSION_WINDOW * 2 + 1) return queue
            val centre = index.coerceIn(0, queue.lastIndex)
            val from = (centre - SESSION_WINDOW).coerceAtLeast(0)
            val to = (centre + SESSION_WINDOW).coerceAtMost(queue.lastIndex)
            return queue.subList(from, to + 1)
        }

        internal fun trackToJson(track: Track): JSONObject = JSONObject().apply {
            put("number", track.number)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album)
            put("album_id", track.albumKey)
            put("duration", track.duration)
            put("order_no", track.orderNo ?: JSONObject.NULL)
            put("episode", track.episode ?: JSONObject.NULL)
            put("is_paid", track.isPaid ?: JSONObject.NULL)
            put("is_authorized", track.isAuthorized ?: JSONObject.NULL)
            put("cover_url", track.coverUrl ?: JSONObject.NULL)
        }

        internal fun trackFromJson(value: JSONObject): Track? {
            val number = value.optString("number")
            if (number.isEmpty()) return null
            return Track(
                rawId = number,
                title = value.optString("title"),
                artist = value.optString("artist"),
                album = value.optString("album"),
                albumId = value.optString("album_id"),
                duration = value.optDouble("duration", 0.0),
                orderNo = value.optInt("order_no", -1).takeIf { it >= 0 },
                episode = value.optInt("episode", -1).takeIf { it >= 0 },
                isPaid = value.optBooleanOrNull("is_paid"),
                isAuthorized = value.optBooleanOrNull("is_authorized"),
                coverUrl = if (value.isNull("cover_url")) null else value.optString("cover_url").takeIf { it.isNotBlank() },
            )
        }

        private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
            if (isNull(key) || !has(key)) null else optBoolean(key)

        fun fromJson(value: JSONObject?): PlaySession? {
            val track = value?.optJSONObject("track")?.let { trackFromJson(it) } ?: return null
            val rows = value.optJSONArray("queue")
            val queue = mutableListOf<Track>()
            if (rows != null) {
                for (index in 0 until rows.length()) {
                    val row = rows.optJSONObject(index) ?: continue
                    trackFromJson(row)?.let { queue += it }
                }
            }
            // A truncated or hand-edited queue must not lose the episode itself.
            if (queue.none { it.id == track.id }) {
                queue.add(0, track)
            }
            val index = value.optInt("index", 0).coerceIn(0, queue.lastIndex)
            return PlaySession(
                track = track,
                queue = queue,
                index = queue.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: index,
                positionMs = value.optLong("position_ms", 0L).coerceAtLeast(0L),
                quality = value.optString("quality").ifEmpty { "auto" },
            )
        }
    }
}
