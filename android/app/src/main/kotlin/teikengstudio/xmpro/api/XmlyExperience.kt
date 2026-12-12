package teikengstudio.xmpro.api

import org.json.JSONArray
import org.json.JSONObject
import teikengstudio.xmpro.model.Album
import teikengstudio.xmpro.model.CategoryAlbumPage
import teikengstudio.xmpro.model.FavoritePage
import teikengstudio.xmpro.model.HomeAlbumStats
import teikengstudio.xmpro.model.HomeCategory
import teikengstudio.xmpro.model.HomeCategoryGroup
import teikengstudio.xmpro.model.HomeChannel
import teikengstudio.xmpro.model.HomeContent
import teikengstudio.xmpro.model.HomeSection
import teikengstudio.xmpro.model.HomeSubcategory
import teikengstudio.xmpro.model.HomeTab
import teikengstudio.xmpro.model.RankingListInfo
import teikengstudio.xmpro.model.cdnUrl
import teikengstudio.xmpro.model.SocialCounts
import teikengstudio.xmpro.model.SocialUser
import teikengstudio.xmpro.model.SubscriptionItem
import teikengstudio.xmpro.model.SubscriptionPage
import teikengstudio.xmpro.model.Track
import teikengstudio.xmpro.model.UpdateItem
import teikengstudio.xmpro.model.UpdatePage
import teikengstudio.xmpro.model.XmlyException
import teikengstudio.xmpro.model.coverUrl
import teikengstudio.xmpro.model.publicRaw
import teikengstudio.xmpro.model.xmlyIdentifier

/**
 * Lite-client home and library surfaces (channels, module feeds, subscriptions,
 * favourites, updates).
 *
 * Home endpoints are public; once an account is imported the same calls carry
 * its cookie so the returned feed is personalised.
 */
class XmlyExperience(private val client: XmlyClient) {
    private val invalid = XmlyException("invalid_home", "首页数据无效", definitive = true)

    fun channels(): List<HomeChannel> {
        val data = get("/lite-mobile/index/v1/subPages/${stamp()}", mapOf(
            "latestTheaterViewTimestamp" to "0",
            "theaterDefaultMark" to "0",
        ))
        val seen = mutableSetOf<Int>()
        return rows(data.opt("subPages")).mapNotNull { row ->
            val id = integer(row.opt("pageId")) ?: throw invalid
            val title = text(row.opt("title")).trim()
            if (id <= 0 || title.isEmpty() || !seen.add(id)) throw invalid
            HomeChannel(id, title)
        }
    }

    fun home(pageId: Int, tabId: Int? = null): HomeContent {
        if (pageId <= 0) throw XmlyException("invalid_page", "频道无效", definitive = true)
        val query = linkedMapOf("pageId" to pageId.toString())
        tabId?.let { query["tabId"] = it.toString() }
        val data = get("/lite-mobile/index/v1/modules/${stamp()}", query)
        val modules = data.optJSONObject("modules")?.opt("list") ?: throw invalid
        val sections = mutableListOf<HomeSection>()
        val tabs = mutableListOf<HomeTab>()
        val tabIds = mutableSetOf<Int>()
        for (rawModule in rows(modules)) {
            when (rawModule.opt("moduleCode")) {
                "pageTab" -> for (rawTab in rows(rawModule.opt("list"))) {
                    val id = integer(rawTab.opt("tabId")) ?: throw invalid
                    val title = text(rawTab.opt("title")).trim()
                    if (id <= 0 || title.isEmpty() || !tabIds.add(id)) throw invalid
                    tabs += HomeTab(id, title)
                }

                "rankingLists" -> {
                    val rankings = rows(rawModule.opt("list"))
                        .sortedByDescending { it.opt("isDefault") == true }
                    for (rawRanking in rankings) {
                        val rows = rows(rawRanking.opt("list"))
                        if (rows.isNotEmpty()) {
                            sections += section(text(rawRanking.opt("rankingListName")), rows, ranking = true)
                        }
                    }
                }

                "feedStream" -> {
                    val albums = mutableListOf<JSONObject>()
                    for (rawItem in rows(rawModule.opt("list"))) {
                        if (rawItem.opt("itemType") != "ALBUM") continue
                        albums += rawItem.optJSONObject("item") ?: throw invalid
                    }
                    if (albums.isNotEmpty()) sections += section(text(rawModule.opt("title")), albums)
                }

                "contentPool" -> {
                    val rows = rows(rawModule.opt("list"))
                    if (rows.isNotEmpty()) sections += section(text(rawModule.opt("title")), rows)
                }
            }
        }
        return HomeContent(sections, tabs)
    }

    /** Full public category tree (groups -> categories -> subcategories). */
    fun categories(): List<HomeCategoryGroup> {
        val payload = client.request(
            "GET",
            XmlyHttp.SEARCH_ORIGIN,
            "/revision/category/allCategoryInfo",
            account = false,
        )
        val rawGroups = rows(payload.opt("data"))
        val groups = mutableListOf<HomeCategoryGroup>()
        val seenGroups = mutableSetOf<Int>()
        for (rawGroup in rawGroups) {
            val gid = integer(rawGroup.opt("id")) ?: continue
            val gname = text(rawGroup.opt("name")).trim()
            if (gid <= 0 || gname.isEmpty() || !seenGroups.add(gid)) continue
            val cats = mutableListOf<HomeCategory>()
            val seenCats = mutableSetOf<Int>()
            for (rawCat in rows(rawGroup.opt("categories"))) {
                val cid = integer(rawCat.opt("id")) ?: continue
                val cname = text(rawCat.opt("displayName")).trim()
                    .ifEmpty { text(rawCat.opt("name")).trim() }
                if (cid <= 0 || cname.isEmpty() || !seenCats.add(cid)) continue
                val subs = mutableListOf<HomeSubcategory>()
                val seenSubNames = mutableSetOf<String>()
                for (rawSub in rows(rawCat.opt("subcategories"))) {
                    val sid = integer(rawSub.opt("id")) ?: continue
                    val sname = text(rawSub.opt("displayValue")).trim()
                        .ifEmpty { text(rawSub.opt("name")).trim() }
                    if (sid <= 0 || sname.isEmpty() || !seenSubNames.add(sname)) continue
                    subs += HomeSubcategory(sid, sname)
                }
                cats += HomeCategory(cid, cname, subs)
            }
            if (cats.isNotEmpty()) {
                groups += HomeCategoryGroup(gid, gname, cats)
            }
        }
        return groups
    }

    /**
     * Paginated category album discovery feed (`sort`: 1 = 热门 / 最多播放, 2 = 最近更新).
     * Works without sign-in and yields thousands of albums per category.
     */
    fun categoryAlbums(
        categoryId: Int,
        subcategory: String? = null,
        sort: Int = 1,
        page: Int = 1,
        pageSize: Int = 20,
    ): CategoryAlbumPage {
        if (categoryId <= 0) throw XmlyException("invalid_category", "分类无效", definitive = true)
        paging(page, pageSize)
        val query = linkedMapOf(
            "pageNum" to page.toString(),
            "pageSize" to pageSize.toString(),
            "sort" to sort.toString(),
            "categoryId" to categoryId.toString(),
        )
        subcategory?.trim()?.takeIf { it.isNotEmpty() }?.let {
            query["metadataValues"] = it
        }
        val payload = client.request(
            "GET",
            XmlyHttp.SEARCH_ORIGIN,
            "/revision/category/v2/albums",
            query = query,
            account = false,
        )
        val data = payload.optJSONObject("data") ?: throw invalid
        val total = integer(data.opt("total")) ?: 0
        val albums = mutableListOf<Album>()
        val stats = linkedMapOf<String, HomeAlbumStats>()
        val seen = mutableSetOf<String>()
        for (row in rows(data.opt("albums"))) {
            val albumId = text(row.opt("albumId"))
            if (albumId.isEmpty()) continue
            val id = runCatching { xmlyIdentifier(albumId) }.getOrNull() ?: continue
            if (!seen.add(id)) continue
            val title = text(row.opt("albumTitle")).trim()
            if (title.isEmpty()) continue
            val artist = text(row.opt("albumUserNickName")).trim()
            val intro = text(row.opt("intro")).trim()
            val cover = cdnUrl(text(row.opt("albumCoverPath")).takeIf { it.isNotEmpty() })
            val trackCount = integer(row.opt("albumTrackCount")) ?: 0
            val plain = mapOf(
                "albumTitle" to title,
                "albumIntro" to intro,
                "nickname" to artist,
                "cover_url" to cover,
            ).toPlainMap()
            albums += Album(
                rawId = id,
                title = title,
                artist = artist,
                intro = intro,
                coverUrl = cover,
                total = trackCount,
                raw = publicRaw(plain),
            )
            stats[id] = HomeAlbumStats(
                playCount = long(row.opt("albumPlayCount")),
                finished = row.opt("isFinished") == true || integer(row.opt("isFinished")) == 2,
            )
        }
        val hasMore = albums.isNotEmpty() && (total <= 0 || page * pageSize < total) && page < 150
        return CategoryAlbumPage(
            albums = albums,
            stats = stats,
            total = total,
            hasMore = hasMore,
        )
    }

    /** Full list of official public album rankings (no sign-in required). */
    fun rankingLists(): List<RankingListInfo> {
        val payload = client.request(
            "GET",
            XmlyClient.MOBILE,
            "/mobile/discovery/v2/rankingList/group",
            query = mapOf(
                "channel" to "and-a1",
                "device" to "android",
                "includeActivity" to "true",
                "includeSpecial" to "true",
                "scale" to "2",
                "version" to "9.4.32",
            ),
            account = false,
        )
        val result = mutableListOf<RankingListInfo>()
        val seen = mutableSetOf<String>()
        for (group in rows(payload.opt("datas"))) {
            for (item in rows(group.opt("list"))) {
                if (text(item.opt("contentType")) != "album") continue
                val id = integer(item.opt("rankingListId")) ?: continue
                val key = text(item.opt("key")).trim()
                val title = text(item.opt("title")).trim()
                if (id <= 0 || key.isEmpty() || title.isEmpty() || !seen.add(key)) continue
                result += RankingListInfo(
                    id = id,
                    key = key,
                    title = title,
                    subtitle = text(item.opt("subtitle")).trim(),
                    coverUrl = cdnUrl(text(item.opt("coverPath")).takeIf { it.isNotEmpty() }),
                )
            }
        }
        return result
    }

    /** One page of ranked albums from an official ranking list (supports full Top 100+). */
    fun rankingAlbums(
        ranking: RankingListInfo,
        page: Int = 1,
        pageSize: Int = 20,
    ): CategoryAlbumPage {
        paging(page, pageSize)
        val payload = client.request(
            "GET",
            XmlyClient.MOBILE,
            "/mobile/discovery/v3/rankingList/album",
            query = mapOf(
                "device" to "android",
                "key" to ranking.key,
                "pageId" to page.toString(),
                "pageSize" to pageSize.toString(),
                "rankingListId" to ranking.id.toString(),
                "version" to "9.4.32",
                "target" to "main",
            ),
            account = false,
        )
        val total = integer(payload.opt("totalCount")) ?: 0
        val maxPage = integer(payload.opt("maxPageId")) ?: 0
        val albums = mutableListOf<Album>()
        val stats = linkedMapOf<String, HomeAlbumStats>()
        val seen = mutableSetOf<String>()
        for (row in rows(payload.opt("list"))) {
            val albumId = text(row.opt("albumId")).ifEmpty { text(row.opt("id")) }
            if (albumId.isEmpty()) continue
            val id = runCatching { xmlyIdentifier(albumId) }.getOrNull() ?: continue
            if (!seen.add(id)) continue
            val title = text(row.opt("title")).trim()
            if (title.isEmpty()) continue
            val artist = text(row.opt("nickname")).trim()
            val intro = text(row.opt("intro")).trim()
            val cover = cdnUrl(
                text(row.opt("coverMiddle"))
                    .ifEmpty { text(row.opt("albumCoverUrl290")) }
                    .ifEmpty { text(row.opt("coverSmall")) }
                    .takeIf { it.isNotEmpty() },
            )
            val trackCount = integer(row.opt("tracksCounts")) ?: integer(row.opt("tracks")) ?: 0
            val uid = long(row.opt("uid"))
            val plain = buildMap<String, Any?> {
                put("albumTitle", title)
                put("albumIntro", intro)
                put("nickname", artist)
                put("cover_url", cover)
                if (uid != null && uid > 0) put("uid", uid)
            }.toPlainMap()
            albums += Album(
                rawId = id,
                title = title,
                artist = artist,
                intro = intro,
                coverUrl = cover,
                total = trackCount,
                raw = publicRaw(plain),
            )
            stats[id] = HomeAlbumStats(
                score = text(row.opt("score")).toDoubleOrNull()?.takeIf { it > 0.0 },
                playCount = long(row.opt("playsCounts")),
                finished = integer(row.opt("isFinished")) == 2 || integer(row.opt("serialState")) == 2,
            )
        }
        val hasMore = albums.isNotEmpty() && when {
            maxPage > 0 -> page < maxPage
            total > 0 -> page * pageSize < total
            else -> albums.size >= pageSize
        }
        return CategoryAlbumPage(
            albums = albums,
            stats = stats,
            total = total.coerceAtLeast(albums.size),
            hasMore = hasMore,
        )
    }

    private fun section(title: String, rows: List<JSONObject>, ranking: Boolean = false): HomeSection {
        val albums = mutableListOf<Album>()
        val stats = linkedMapOf<String, HomeAlbumStats>()
        val ids = mutableSetOf<String>()
        for (row in rows) {
            val album = album(row)
            if (!ids.add(album.id)) continue
            albums += album
            val score = text(row.opt("albumScore")).toDoubleOrNull()
                ?.takeIf { it.isFinite() && it in 0.0..10.0 }
            stats[album.id] = HomeAlbumStats(
                score = score,
                playCount = long(row.opt("playCount")),
                subscribeCount = integer(row.opt("subscribeCount")),
                finished = row.opt("isFinished") == true,
            )
        }
        return HomeSection(
            title = title.ifEmpty { if (ranking) "排行榜" else "推荐专辑" },
            albums = albums,
            isRanking = ranking,
            stats = stats,
        )
    }

    private fun album(row: JSONObject): Album {
        val albumId = text(row.opt("albumId"))
        if (albumId.isEmpty()) throw invalid
        val id = xmlyIdentifier(albumId)
        val map = mapOf(
            "albumTitle" to text(row.opt("albumTitle")),
            "albumIntro" to text(row.opt("albumIntro")),
            "nickname" to text(row.opt("nickname")),
            "coverLarge" to text(row.opt("coverLarge")),
            "coverMiddle" to text(row.opt("coverMiddle")),
            "coverSmall" to text(row.opt("coverSmall")),
        )
        val plain = map.toPlainMap()
        return Album(
            rawId = id,
            title = (plain["albumTitle"] ?: "").toString(),
            artist = (plain["nickname"] ?: "").toString(),
            intro = (plain["albumIntro"] ?: "").toString(),
            coverUrl = coverUrl(plain),
            total = integer(row.opt("trackCount")) ?: 0,
            raw = publicRaw(plain),
        )
    }

    private fun subscriptionAlbum(row: JSONObject): Album {
        val albumId = text(row.opt("albumId"))
        if (albumId.isEmpty()) throw invalid
        val map = mapOf(
            "albumTitle" to text(row.opt("albumTitle")),
            "albumIntro" to text(row.opt("albumIntro")),
            "nickname" to text(row.opt("nickname")),
            "coverLarge" to text(row.opt("coverLarge")),
            "coverMiddle" to text(row.opt("coverMiddle")),
            "coverSmall" to text(row.opt("coverSmall")),
            "cover_url" to text(row.opt("albumCover")),
        )
        val plain = map.toPlainMap()
        return Album(
            rawId = xmlyIdentifier(albumId),
            title = (plain["albumTitle"] ?: "").toString(),
            artist = (plain["nickname"] ?: "").toString(),
            intro = (plain["albumIntro"] ?: "").toString(),
            coverUrl = coverUrl(plain),
            total = integer(row.opt("trackCount")) ?: 0,
            raw = publicRaw(plain),
        )
    }

    private fun track(row: JSONObject): Track {
        val id = text(row.opt("trackId")).ifEmpty { text(row.opt("id")) }
        if (id.isEmpty()) throw invalid
        val albumId = text(row.opt("albumId")).ifEmpty { text(row.opt("album_id")) }
        val map = mapOf(
            "trackId" to id,
            "title" to text(row.opt("title")),
            "nickname" to text(row.opt("nickname")),
            "albumTitle" to text(row.opt("albumTitle")),
            "albumId" to albumId,
            "coverLarge" to text(row.opt("coverLarge")),
            "coverMiddle" to text(row.opt("coverMiddle")),
            "coverSmall" to text(row.opt("coverSmall")),
            "cover_url" to text(row.opt("cover")),
        ).toPlainMap()
        val duration = when (val raw = row.opt("duration")) {
            is Number -> raw.toDouble()
            is String -> raw.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
        return Track(
            rawId = id,
            title = (map["title"] ?: "").toString(),
            artist = (map["nickname"] ?: "").toString(),
            album = (map["albumTitle"] ?: "").toString(),
            albumId = albumId,
            duration = duration,
            isPaid = row.opt("isPaid") as? Boolean ?: row.opt("paid") as? Boolean,
            isAuthorized = row.opt("isAuthorized") as? Boolean ?: row.opt("authorized") as? Boolean,
            coverUrl = coverUrl(map),
            raw = publicRaw(map),
        )
    }

    /** Subscribed albums with unread counts, newest update first. */
    fun subscriptions(page: Int = 1, pageSize: Int = 30): SubscriptionPage {
        requireAccount()
        paging(page, pageSize)
        val data = get(
            "/fsubscribe-web/subscribe/comprehensive/rank/${stamp()}",
            mapOf("pageId" to page.toString(), "sign" to "2", "size" to pageSize.toString()),
        )
        val seen = mutableSetOf<String>()
        val rawRows = rows(data.opt("albumResults"))
        // One odd row must not cost the user the whole shelf: skip it and keep
        // the rest, the same way the album page tolerates messy metadata.
        val items = rawRows.take(pageSize).mapNotNull { row ->
            if (text(row.opt("albumId")).isEmpty()) return@mapNotNull null
            val album = subscriptionAlbum(row)
            // A repeated album would cost the user the whole shelf, so the
            // duplicate is dropped instead; pagination still advances.
            if (!seen.add(album.id)) return@mapNotNull null
            SubscriptionItem(
                album = album,
                latestTitle = text(row.opt("trackTitle")),
                unreadCount = integer(row.opt("unreadNum")) ?: 0,
                updatedAt = time(row.opt("lastUpdateAt") ?: 0),
            )
        }
        // "More pages" on an empty page is the service contradicting itself; treat
        // it as the end of the list instead of failing the whole screen.
        val hasMore = ((data.opt("hasMore") as? Boolean) ?: (items.size >= pageSize)) && items.isNotEmpty()
        return SubscriptionPage(items, hasMore)
    }

    /** Favourite tracks, newest first. */
    fun favorites(page: Int = 1, pageSize: Int = 30): FavoritePage {
        requireAccount()
        paging(page, pageSize)
        val data = get(
            "/lite-mobile/like/v1/user-likes",
            mapOf("pageId" to page.toString(), "pageSize" to pageSize.toString()),
        )
        val maxPage = integer(data.opt("maxPageId")) ?: 0
        val seen = mutableSetOf<String>()
        // The catalogue mixes sounds with other resource types and the paging
        // echo is not authoritative: skip what cannot be shown instead of
        // failing the whole tab over one odd row.
        val items = rows(data.opt("dataList")).take(pageSize).mapNotNull { row ->
            if (integer(row.opt("resourceType")) != 1) return@mapNotNull null
            if (text(row.opt("trackId")).ifEmpty { text(row.opt("id")) }.isEmpty()) return@mapNotNull null
            val track = track(row)
            if (track.albumKey.isEmpty()) return@mapNotNull null
            if (!seen.add(track.id)) {
                throw XmlyException("repeated_page", "收藏列表重复，请刷新后重试")
            }
            track
        }
        val hasMore = maxPage > 0 && page < maxPage && items.isNotEmpty()
        return FavoritePage(items, hasMore)
    }

    /** Newest episodes of subscribed albums; [before] pages backwards. */
    fun updates(before: Long? = null, pageSize: Int = 30): UpdatePage {
        requireAccount()
        paging(1, pageSize)
        if (before != null && (before <= 0 || before > 2115354119000L)) throw invalid
        val query = linkedMapOf("sign" to "2", "size" to pageSize.toString())
        before?.let { query["timeline"] = it.toString() }
        val data = get("/track-feed/v1/track-feed/dynamic/ts-${stamp()}", query)
        val seen = mutableSetOf<String>()
        var cursor: Long? = null
        val items = rows(data.opt("trackResults")).take(pageSize).mapNotNull { row ->
            if (text(row.opt("trackId")).ifEmpty { text(row.opt("id")) }.isEmpty()) return@mapNotNull null
            val timeline = long(row.opt("timeline")) ?: return@mapNotNull null
            val track = track(row)
            if (!seen.add(track.id)) {
                throw XmlyException("repeated_page", "更新列表重复，请刷新后重试")
            }
            // Timeline is the paging cursor; it only has to be present, the
            // service is free to return it out of order.
            cursor = timeline
            UpdateItem(track, long(row.opt("createdAt")) ?: timeline)
        }
        val hasMore = more(data)
        val next = cursor
        if (before != null && next != null && next >= before) {
            throw XmlyException("repeated_page", "暂时无法读取更早的更新，已保留当前列表")
        }
        // A feed with nothing new still reports hasMore, and a paging cursor the
        // service did not return cannot be followed: both simply end the list.
        return UpdatePage(items, hasMore && next != null && next > 0, next)
    }

    /**
     * Subscribes or unsubscribes an album.
     *
     * The mobile subscribe paths answer `ret=791` for every request, so the web
     * endpoint is used instead; it reports `ret=200` with a Chinese message and
     * is what the site's own button calls.
     *
     * Ximalaya's web subscribe endpoint also auto-follows the album's anchor on
     * the server side. When subscribing, we check whether the account already
     * followed that anchor beforehand; if not, we quietly cancel the unwanted
     * auto-follow afterwards without disturbing existing follows.
     */
    fun setSubscribed(albumId: String, subscribed: Boolean, anchorUid: String? = null) {
        requireAccount()
        val id = xmlyIdentifier(albumId)
        val myUid = client.context()["uid"]?.takeIf { it.isNotBlank() }
        val resolvedAnchor = if (subscribed) {
            anchorUid?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) }
                ?: resolveAlbumAnchorUid(id)
        } else {
            null
        }
        val wasFollowing: Boolean? = if (subscribed && resolvedAnchor != null && myUid != null && resolvedAnchor != myUid) {
            runCatching { following(myUid).any { it.uid == resolvedAnchor } }.getOrNull()
        } else {
            null
        }
        val path = if (subscribed) {
            "/revision/subscription/setSubscriptionAlbum"
        } else {
            "/revision/subscription/cancelSubscriptionAlbum"
        }
        val payload = client.request(
            "POST",
            XmlyClient.WEB,
            path,
            form = mapOf("albumId" to id),
            readOnly = false,
        )
        if (!accepted(payload.opt("ret"))) throw invalid
        if (subscribed && resolvedAnchor != null && wasFollowing == false) {
            runCatching { cancelFollow(resolvedAnchor) }
        }
    }

    /** Unfollows an anchor via the web endpoint. */
    fun cancelFollow(followingUid: String) {
        requireAccount()
        val uid = xmlyIdentifier(followingUid)
        val payload = client.request(
            "POST",
            XmlyClient.WEB,
            "/revision/follow/cancelFollow",
            form = mapOf("followingUid" to uid),
            readOnly = false,
        )
        if (!accepted(payload.opt("ret"))) throw invalid
    }

    private fun resolveAlbumAnchorUid(albumId: String): String? = runCatching {
        val page = client.album(albumId, page = 1, pageSize = 1)
        extractUid(page.album.raw)
            ?: page.tracks.firstOrNull()?.raw?.let(::extractUid)
    }.getOrNull()

    private fun extractUid(raw: Map<String, Any?>): String? {
        for (key in listOf("uid", "anchorUid", "albumUid")) {
            val value = raw[key] ?: continue
            val digits = when (value) {
                is Number -> value.toLong().takeIf { it > 0 }?.toString()
                is String -> value.trim().takeIf { it.isNotEmpty() && it.all(Char::isDigit) && it != "0" }
                else -> null
            }
            if (digits != null) return digits
        }
        return null
    }

    /** The web app answers 200; keep 0 working in case the mobile form returns. */
    private fun accepted(value: Any?): Boolean {
        val ret = integer(value)
        return ret == 200 || ret == 0
    }

    fun setFavorite(track: Track, favorite: Boolean) {
        requireAccount()
        val id = xmlyIdentifier(track.id)
        var album = track.albumKey
        if (album.isEmpty()) album = client.track(id).albumKey
        if (album.isEmpty()) throw XmlyException("missing_album", "缺少专辑标识", definitive = true)
        val payload = client.request(
            "POST",
            XmlyClient.MOBILE,
            if (favorite) "/lite-mobile/like/v1/like" else "/lite-mobile/like/v1/dislike",
            form = mapOf("resourceId" to id, "albumId" to album, "resourceType" to "1"),
            readOnly = false,
        )
        if (integer(payload.opt("ret")) != 0) throw invalid
    }

    /**
     * Signed-in profile (nickname, avatar); `/mobile-user/user/detail` requires
     * the account cookie, so this is only called for a stored account.
     */
    fun profile(): teikengstudio.xmpro.model.UserProfile {
        requireAccount()
        val uid = client.context()["uid"] ?: throw invalid
        val payload = profilePayload(uid)
        val counts = runCatching { socialCounts(uid) }.getOrNull()
        val nickname = findString(payload, setOf("nickname", "userName", "name", "nickName")) ?: ""
        val avatar = findString(payload, setOf("avatar", "avatarUrl", "logoPic", "smallLogo", "cover"))
        val mobile = findString(payload, setOf("mobile", "phone", "mobilePhone")) ?: ""
        if (nickname.isEmpty() && avatar == null && mobile.isEmpty()) {
            throw XmlyException("profile_unavailable", "账号资料不可用", definitive = true)
        }
        return teikengstudio.xmpro.model.UserProfile(
            uid = uid,
            nickname = nickname,
            avatarUrl = teikengstudio.xmpro.model.cdnUrl(avatar),
            intro = findString(payload, setOf("personalSignature", "intro", "description")) ?: "",
            followers = counts?.followers,
            following = counts?.following,
            subscriptions = counts?.subscriptions,
        )
    }

    /**
     * Public homepage of an anchor: counters, intro and the first page of the
     * albums they published. Works without a session, so it is also used for
     * anchors opened from the following / fans lists.
     */
    fun userPage(uid: String): teikengstudio.xmpro.model.UserPage {
        val payload = client.request(
            "GET",
            XmlyHttp.SEARCH_ORIGIN,
            "/revision/user",
            query = mapOf("uid" to uid),
        )
        val data = payload.optJSONObject("data") ?: throw invalid
        val albums = ArrayList<Album>()
        val pub = data.optJSONObject("pubPageInfo")
        val list = pub?.optJSONArray("pubInfoList")
        var nickname = ""
        var avatar: String? = null
        var intro = ""
        if (list != null) {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val id = item.optInt("id", 0)
                if (id <= 0) continue
                if (nickname.isEmpty()) nickname = item.optString("anchorNickName")
                if (avatar == null) avatar = teikengstudio.xmpro.model.cdnUrl(item.optString("coverPath"))
                albums.add(
                    Album(
                        rawId = id.toString(),
                        title = item.optString("title"),
                        artist = item.optString("anchorNickName"),
                        coverUrl = teikengstudio.xmpro.model.cdnUrl(item.optString("coverPath")),
                        total = maxOf(item.optInt("trackCount", 0), 0),
                        intro = item.optString("subTitle"),
                        raw = teikengstudio.xmpro.model.publicRaw(
                            mapOf(
                                "id" to id,
                                "title" to item.optString("title"),
                                "albumTitle" to item.optString("title"),
                                "intro" to item.optString("subTitle"),
                                "total" to item.optInt("trackCount", 0),
                                "isFinished" to item.optBoolean("isFinished"),
                                "isPaid" to item.optBoolean("isPaid"),
                            ),
                        ),
                    ),
                )
            }
        }
        if (nickname.isEmpty() || avatar == null || intro.isEmpty()) {
            // The list is empty for anchors without albums; fall back to the
            // followed account's own profile for those fields.
            val self = runCatching { profileOf(uid) }.getOrNull()
            if (self != null) {
                if (nickname.isEmpty()) nickname = self.nickname
                if (avatar == null) avatar = self.avatarUrl
                if (intro.isEmpty()) intro = self.intro
            }
        }
        return teikengstudio.xmpro.model.UserPage(
            uid = uid,
            nickname = nickname,
            avatarUrl = avatar,
            intro = intro,
            followers = data.optJSONObject("fansPageInfo")?.optInt("totalCount", 0) ?: 0,
            following = data.optJSONObject("followingPageInfo")?.optInt("totalCount", 0) ?: 0,
            albums = albums,
            totalAlbums = pub?.optInt("totalCount", 0) ?: 0,
        )
    }

    /** Minimal profile for anyone (no session needed). */
    private fun profileOf(uid: String): teikengstudio.xmpro.model.UserProfile {
        val payload = client.request(
            "GET",
            XmlyHttp.SEARCH_ORIGIN,
            "/revision/user",
            query = mapOf("uid" to uid, "includeProfile" to "1"),
        )
        val data = payload.optJSONObject("data") ?: throw invalid
        return teikengstudio.xmpro.model.UserProfile(
            uid = uid,
            nickname = findString(data, setOf("anchorNickName", "nickname", "userName")) ?: "",
            avatarUrl = teikengstudio.xmpro.model.cdnUrl(
                findString(data, setOf("coverPath", "avatar", "cover")),
            ),
            intro = findString(data, setOf("description", "intro")) ?: "",
        )
    }

    /** People this account follows (first page only). */
    fun following(uid: String): List<SocialUser> = socialList(uid, "followingPageInfo", "followInfoList")

    /** People following this account (first page only). */
    fun fans(uid: String): List<SocialUser> = socialList(uid, "fansPageInfo", "fansInfoList")

    private fun socialList(uid: String, pageKey: String, listKey: String): List<SocialUser> {
        val payload = client.request(
            "GET",
            XmlyHttp.SEARCH_ORIGIN,
            "/revision/user",
            query = mapOf("uid" to uid),
        )
        val list = payload.optJSONObject("data")
            ?.optJSONObject(pageKey)
            ?.optJSONArray(listKey) ?: return emptyList()
        val result = ArrayList<SocialUser>(list.length())
        for (index in 0 until list.length()) {
            val item = list.optJSONObject(index) ?: continue
            val id = item.optInt("uid", 0)
            if (id <= 0) continue
            result.add(
                SocialUser(
                    uid = id.toString(),
                    nickname = item.optString("anchorNickName").ifEmpty { item.optString("nickName") },
                    avatarUrl = teikengstudio.xmpro.model.cdnUrl(item.optString("coverPath")),
                    followers = item.optInt("followerCount", 0),
                    albums = item.optInt("albumCount", 0),
                    intro = item.optString("description"),
                ),
            )
        }
        return result
    }

    /**
     * Public counters for any uid: following / fans / subscriptions.
     * `revision/user` needs no session, so this also works for other people.
     */
    fun socialCounts(uid: String): SocialCounts {
        val payload = client.request(
            "GET",
            XmlyHttp.SEARCH_ORIGIN,
            "/revision/user",
            query = mapOf("uid" to uid),
        )
        val data = payload.optJSONObject("data") ?: throw invalid
        return SocialCounts(
            following = data.optJSONObject("followingPageInfo")?.optInt("totalCount", 0) ?: 0,
            followers = data.optJSONObject("fansPageInfo")?.optInt("totalCount", 0) ?: 0,
            subscriptions = data.optJSONObject("subscriptionPageInfo")?.optInt("totalCount", 0) ?: 0,
            albums = data.optJSONObject("pubPageInfo")?.optInt("totalCount", 0) ?: 0,
            tracks = data.optJSONObject("trackPageInfo")?.optInt("totalCount", 0) ?: 0,
        )
    }

    /**
     * Main-site endpoint first: the passport cookie is accepted by
     * `revision/my/getCurrentUserInfo`, while the mobile-user routes answer an
     * empty 404 for lite tokens.
     */
    private fun profilePayload(uid: String): JSONObject {
        val attempts = listOf<() -> JSONObject>(
            {
                client.request(
                    "GET",
                    XmlyHttp.SEARCH_ORIGIN,
                    "/revision/my/getCurrentUserInfo",
                )
            },
            {
                client.request(
                    "GET",
                    XmlyClient.MOBILE,
                    "/mobile-user/user/detail",
                    query = mapOf("uid" to uid, "device" to "android"),
                )
            },
        )
        var last: XmlyException? = null
        for (attempt in attempts) {
            try {
                val payload = attempt()
                if (payload.optJSONObject("data") != null || payload.has("uid")) return payload
            } catch (error: XmlyException) {
                last = error
            }
        }
        throw last ?: XmlyException("profile_unavailable", "账号资料不可用", definitive = true)
    }

    /** Breadth-first search for the first numeric counter under [keys]. */
    private fun findCount(root: JSONObject, keys: Set<String>): Int? {
        val queue = ArrayDeque<Any>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 3000) {
            visited++
            when (val node = queue.removeFirst()) {
                is JSONObject -> {
                    for (key in node.keys()) {
                        if (key in keys) {
                            val value = node.optInt(key, -1)
                            if (value >= 0) return value
                        }
                    }
                    for (key in node.keys()) {
                        when (val child = node.opt(key)) {
                            is JSONObject, is JSONArray -> queue.add(child)
                        }
                    }
                }

                is JSONArray -> for (index in 0 until node.length()) {
                    when (val child = node.opt(index)) {
                        is JSONObject, is JSONArray -> queue.add(child)
                    }
                }
            }
        }
        return null
    }

    /** Breadth-first search for the first non-blank string under [keys]. */
    private fun findString(root: JSONObject, keys: Set<String>): String? {
        val queue = ArrayDeque<Any>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 3000) {
            visited++
            when (val node = queue.removeFirst()) {
                is JSONObject -> {
                    for (key in node.keys()) {
                        if (key in keys) {
                            val value = node.opt(key) as? String
                            if (!value.isNullOrBlank()) return value
                        }
                    }
                    for (key in node.keys()) {
                        when (val child = node.opt(key)) {
                            is JSONObject, is JSONArray -> queue.add(child)
                        }
                    }
                }

                is JSONArray -> for (index in 0 until node.length()) {
                    when (val child = node.opt(index)) {
                        is JSONObject, is JSONArray -> queue.add(child)
                    }
                }
            }
        }
        return null
    }

    private fun get(path: String, query: Map<String, String>): JSONObject {
        val payload = if (client.credentials != null) {
            client.request("GET", client.mobile, path, query = query)
        } else {
            client.getMobile(path, query)
        }
        return payload.optJSONObject("data") ?: throw invalid
    }

    private fun requireAccount() {
        if (client.credentials == null) {
            throw XmlyException("login_required", "登录后使用订阅、收藏和更新", definitive = true)
        }
    }

    private fun paging(page: Int, size: Int) {
        if (page < 1 || page > 10000 || size < 1 || size > 50) {
            throw XmlyException("invalid_page", "页码范围为 1..10000，每页 1..50", definitive = true)
        }
    }

    private fun more(data: JSONObject): Boolean =
        (data.opt("hasMore") as? Boolean) ?: throw invalid

    private fun long(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }?.takeIf { it >= 0 && it <= 2115354119000L }

    private fun time(value: Any?): Long {
        val number = when (value) {
            is Number -> value.toLong()
            is String -> value.toLongOrNull()
            else -> null
        } ?: throw invalid
        if (number < 0 || number > 2115354119000L) throw invalid
        return number
    }

    private fun rows(value: Any?): List<JSONObject> {
        val array = when (value) {
            is JSONArray -> value
            is JSONObject -> value.optJSONArray("list") ?: return emptyList()
            else -> return emptyList()
        }
        if (array.length() > 500) throw invalid
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
    }

    private fun integer(value: Any?): Int? {
        val text = value?.toString() ?: return null
        val number = text.toLongOrNull() ?: return null
        return if (number in 0..Int.MAX_VALUE) number.toInt() else null
    }

    private fun text(value: Any?): String =
        if (value == null || value === JSONObject.NULL) "" else value.toString()

    private fun stamp(): Long = System.currentTimeMillis()
}

private fun Map<String, Any?>.toPlainMap(): Map<String, Any?> =
    entries.associate { (key, value) ->
        key to if (value == null || value === JSONObject.NULL) null else value
    }
