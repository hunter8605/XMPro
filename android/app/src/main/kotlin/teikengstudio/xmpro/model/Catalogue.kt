package teikengstudio.xmpro.model

private val radioId = Regex("radio:[1-9][0-9]{0,15}(?::[0-9]{13})?")
private val localId = Regex("local:[0-9a-f]{64}")

/** Minimal track view; artwork/metadata caching arrives with the catalogue port. */
class Track(
    rawId: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    albumId: String = "",
    val duration: Double = 0.0,
    val orderNo: Int? = null,
    val episode: Int? = null,
    val isPaid: Boolean? = null,
    val isAuthorized: Boolean? = null,
    val coverUrl: String? = null,
    val intro: String = "",
    val raw: Map<String, Any?> = emptyMap(),
) {
    val isRadio = radioId.matches(rawId)
    val stationId = if (isRadio) rawId.substringAfter(':').substringBefore(':').toLong() else null
    val broadcastStart = if (isRadio) rawId.substringAfter(':').substringAfter(':', "").toLongOrNull() else null
    val isLive get() = isRadio && broadcastStart == null
    val isLocal: Boolean = localId.matches(rawId)
    val id: String = if (isLocal || isRadio) rawId else "xmly:${xmlyIdentifier(rawId)}"
    val albumKey: String = if (isLocal || isRadio || albumId.isEmpty()) "" else xmlyIdentifier(albumId)
    val number: String get() = if (isLocal || isRadio) id else id.substringAfter(':')

    fun toJson(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "title" to title,
        "artist" to artist,
        "album" to album,
        "album_id" to albumKey,
        "duration" to duration,
        "order_no" to orderNo,
        "episode" to episode,
        "is_paid" to isPaid,
        "is_authorized" to isAuthorized,
        "cover_url" to coverUrl,
        "intro" to intro,
        "raw" to raw,
    )
}

class Album(
    rawId: String,
    val title: String = "",
    val artist: String = "",
    val intro: String = "",
    val coverUrl: String? = null,
    val total: Int = 0,
    val raw: Map<String, Any?> = emptyMap(),
) {
    val id: String = xmlyIdentifier(rawId)
}

class AlbumPage(
    val album: Album,
    val tracks: List<Track>,
    val page: Int,
    val pageSize: Int,
    val total: Int,
)

class SearchPage(
    val tracks: List<Track> = emptyList(),
    val albums: List<Album> = emptyList(),
    val page: Int,
    val pageSize: Int,
    val total: Int,
    val kind: String,
)

/** Requests 200 items per album page, matching `xmlyAlbumPageSize`. */
const val XMLY_ALBUM_PAGE_SIZE = 200

/**
 * Episode number written into a title, e.g. "第2347集" in a history row.
 *
 * Only ever a hint for the catalogue lookup: the caller still verifies that the
 * page actually contains the episode.
 */
fun episodeHint(title: String): Int? =
    Regex("第\\s*(\\d{1,6})\\s*[集话回期]").find(title)?.groupValues?.get(1)?.toIntOrNull()
