package teikengstudio.xmpro.api

import org.json.JSONArray
import org.json.JSONObject
import teikengstudio.xmpro.model.Track
import java.util.Calendar
import java.util.TimeZone

data class RadioFilter(val id: Int = 0, val type: Int = 0, val name: String = "全部")
data class RadioFilters(val categories: List<RadioFilter>, val regions: List<RadioFilter>)
data class Station(val id: Long, val name: String, val program: String, val category: String, val cover: String?) {
    fun track(slot: Broadcast? = null) = Track(
        rawId = "radio:$id" + (slot?.let { ":${it.start}" } ?: ""),
        title = slot?.name ?: name, album = if (slot == null) program else name, coverUrl = cover,
        duration = if (slot == null) 0.0 else (slot.end - slot.start) / 1000.0,
    )
}
data class RadioPage(val items: List<Station>, val total: Int, val page: Int) {
    val more get() = page * 20 < total
}
data class Broadcast(val name: String, val time: String, val start: Long, val end: Long, val replay: String?)
data class RadioSchedule(val station: Station, val live: String?, val days: List<List<Broadcast>>) {
    fun url(track: Track): String {
        require(track.isRadio && track.stationId == station.id)
        val play = if (track.isLive) live else days.flatten().firstOrNull { it.start == track.broadcastStart }?.replay
        return play ?: error(if (track.isLive) "此电台暂无直播源" else "此节目暂无回听或已过期")
    }
}

private fun JSONArray?.rows(): List<JSONObject> = if (this == null) emptyList()
    else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key).trim()

internal fun radioStream(raw: String, station: Long, now: Long, interval: LongRange? = null): String? {
    if (station <= 0) return null
    val url = raw.replaceFirst(Regex("^http://"), "https://")
    val prefix = "https://live.ximalaya.com/radio-first-page-app/"
    val path = if (interval == null) "live" else "history"
    val args = if (interval == null) "" else {
        val start = interval.first
        val end = interval.last
        if (start <= 0 || end <= start || end > now || end - start > 86_400_000 || now - start >= 345_600_000) return null
        "&start=$start&end=$end"
    }
    return url.takeIf { listOf("64", "24").any { itRate ->
        url == "$prefix$path/$station/$itRate.m3u8?transcode=ts$args"
    } }
}

class RadioDirectory(private val http: XmlyHttp, private val origin: String = "https://mobile.ximalaya.com") {
    private fun fetch(path: String, vararg args: Pair<String, String>) =
        http.get(origin, "/radio-first-page-app/$path", mapOf("isHttps" to "true", *args)).getJSONObject("data")

    fun filters(): RadioFilters {
        val search = fetch("homePage/v2").getJSONArray("modules").rows().first { it.text("type") == "SEARCH" }
        val squares = search.optJSONArray("squares").rows()
        fun options(items: List<JSONObject>, region: Boolean): List<RadioFilter> {
            val result = items.mapNotNull {
                val id = it.optInt("id", -1)
                val type = if (region) it.optInt("type", -1) else 0
                val name = it.text("name")
                if (id >= 0 && type >= 0 && name.isNotEmpty()) RadioFilter(id, type, name) else null
            }
            return (listOf(RadioFilter()) + result).distinctBy { it.id to it.type }
        }
        val genres = search.optJSONArray("categories").rows() + squares.filter { it.optInt("type") == 0 }
        val places = squares.flatMap {
            when (it.optInt("type")) {
                1, 4 -> listOf(it)
                3 -> it.optJSONArray("provinces").rows()
                else -> emptyList()
            }
        }
        return RadioFilters(options(genres, false), options(places, true))
    }

    private fun station(row: JSONObject): Station {
        val id = row.getLong("id")
        val name = row.text("name")
        check(id > 0 && name.isNotBlank()) { "电台信息不完整" }
        val cover = row.text("coverLarge").replaceFirst(Regex("^http://"), "https://")
        return Station(id, name, row.text("programName"), row.text("categoryName"), cover.takeIf { it.startsWith("https://") })
    }

    fun page(category: RadioFilter, region: RadioFilter, page: Int): RadioPage {
        require(page in 1..250)
        val data = fetch(
            "search", "locationId" to region.id.toString(), "locationTypeId" to region.type.toString(),
            "categoryId" to category.id.toString(), "pageNum" to page.toString(), "pageSize" to "20",
        )
        val total = data.getInt("total")
        check(data.getInt("pageNum") == page && data.getInt("pageSize") == 20 && total in 0..5000) { "电台页码异常" }
        val rows = data.getJSONArray("radios").rows().map(::station)
        check(rows.size == (total - (page - 1) * 20).coerceIn(0, 20)) { "未能获取完整电台列表" }
        return RadioPage(rows, total, page)
    }

    fun schedule(id: Long): RadioSchedule = parseSchedule(id, fetch("radio/getPlayPageInfo", "radioId" to id.toString()), System.currentTimeMillis())

    internal fun parseSchedule(id: Long, data: JSONObject, now: Long): RadioSchedule {
        val radio = data.getJSONObject("radio")
        val station = station(radio)
        check(station.id == id) { "电台信息已变化, 请刷新" }
        fun source(urls: JSONObject?, bounds: LongRange? = null): String? =
            listOf("ts64", "ts24").firstNotNullOfOrNull { radioStream(urls?.text(it).orEmpty(), id, now, bounds) }
        val midnight = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai")).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val days = listOf("yesterdayPrograms", "todayPrograms", "tomorrowPrograms").mapIndexed { day, key ->
            val base = midnight + (day - 1) * 86_400_000L
            fun timestamp(clock: String): Long? {
                if (!clock.matches(Regex("([01][0-9]|2[0-3]):[0-5][0-9]"))) return null
                return base + (clock.take(2).toInt() * 60L + clock.takeLast(2).toInt()) * 60_000L
            }
            data.optJSONArray(key).rows().mapNotNull { raw ->
                val time = raw.text("startTime")
                val start = timestamp(time) ?: return@mapNotNull null
                val finish = timestamp(raw.text("endTime")) ?: return@mapNotNull null
                val end = if (finish <= start) finish + 86_400_000 else finish
                val replay = source(raw.optJSONObject("radioPlayUrlDTO"), start..end)
                Broadcast(raw.text("name").ifEmpty { station.name }, time, start, end, replay)
            }.distinctBy { it.start }.sortedBy { it.start }
        }
        return RadioSchedule(station, source(radio.optJSONObject("playUrl")), days)
    }
}
