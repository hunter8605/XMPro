package teikengstudio.xmpro.api

import android.media.AudioDeviceInfo
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import teikengstudio.xmpro.model.HistoryRecord
import teikengstudio.xmpro.model.PlayPosition
import teikengstudio.xmpro.model.Track
import teikengstudio.xmpro.player.OutputKind
import kotlin.test.*

class RadioAndProgressTest {
    private val track = Track("100", albumId = "42", duration = 200.0)
    private val yesterday = 1797004800000L
    private val now = yesterday + 86_400_000L
    private val live = "https://live.ximalaya.com/radio-first-page-app/live/1011/64.m3u8?transcode=ts"
    private val replay = "https://live.ximalaya.com/radio-first-page-app/history/1011/64.m3u8?transcode=ts&start=1797004800000&end=1797030000000"

    @Test
    fun directoryUsesPublicFilterAndPageIds() {
        MockWebServer().use { server ->
            server.start()
            val api = RadioDirectory(XmlyHttp(), server.url("/").toString().removeSuffix("/"))
            server.enqueue(MockResponse().setBody("""{"ret":0,"data":{"modules":[{"type":"SEARCH","categories":[{"name":"音乐台","id":14}],"squares":[{"type":3,"provinces":[{"type":2,"id":55,"name":"广东"}]}]}]}}"""))
            val filters = api.filters()
            assertEquals(14, filters.categories.last().id)
            assertEquals("广东", filters.regions.last().name)
            server.takeRequest()
            server.enqueue(MockResponse().setBody("""{"ret":0,"data":{"pageNum":1,"pageSize":20,"total":1,"radios":[{"id":1011,"name":"音乐台"}]}}"""))
            val first = api.page(filters.categories.last(), filters.regions.last(), 1)
            assertFalse(first.more)
            assertTrue(first.items.single().track().isLive)
            val query = server.takeRequest().requestUrl!!
            assertEquals("55", query.queryParameter("locationId"))
            assertEquals("14", query.queryParameter("categoryId"))
            server.enqueue(MockResponse().setBody("""{"ret":0,"data":{"pageNum":2,"pageSize":20,"total":32,"radios":[]}}"""))
            assertFails { api.page(RadioFilter(), RadioFilter(), 1) }
        }
    }

    @Test
    fun radioSeparatesLivePastAndFuture() {
        val data = JSONObject("""{"radio":{"id":1011,"name":"Music","playUrl":{"ts64":"$live"}},"yesterdayPrograms":[{"name":"Replay","startTime":"00:00","endTime":"07:00","radioPlayUrlDTO":{"ts64":"$replay"}}],"todayPrograms":[{"name":"Midnight","startTime":"23:30","endTime":"00:30","radioPlayUrlDTO":{"ts64":"$replay"}}],"tomorrowPrograms":[]}""")
        val api = RadioDirectory(XmlyHttp())
        val schedule = api.parseSchedule(1011, data, now)
        val past = schedule.days.first().single()
        val overnight = schedule.days[1].single()
        assertEquals(yesterday, past.start)
        assertEquals(3_600_000L, overnight.end - overnight.start)
        assertNull(overnight.replay)
        val replayTrack = schedule.station.track(past)
        assertTrue(replayTrack.isRadio)
        assertFalse(replayTrack.isLive)
        assertEquals("", replayTrack.albumKey)
        assertEquals(replay, schedule.url(replayTrack))
        assertEquals(live, schedule.url(schedule.station.track()))
        assertFails { api.parseSchedule(1012, data, now) }
        assertFails { schedule.url(Track("radio:1012")) }
    }

    @Test
    fun rejectForeignOrExpiredRadioStreams() {
        assertNull(radioStream(live.replace("live.ximalaya.com", "example.net"), 1011, now))
        assertNull(radioStream(replay, 1012, now, yesterday..1797030000000L))
        assertNull(radioStream(replay, 1011, yesterday, yesterday..1797030000000L))
        assertNull(radioStream(replay, 1011, now + 5 * 86_400_000L, yesterday..1797030000000L))
        assertNull(radioStream(replay, 1011, now, yesterday..1797030000001L))
    }

    @Test
    fun routedDeviceProfileIsSpecific() {
        val bt = AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        assertEquals(OutputKind.FreeBuds4E, OutputKind.identify(bt, "HUAWEI FreeBuds 4E"))
        assertEquals(OutputKind.Bluetooth, OutputKind.identify(bt, "FreeBuds 4"))
        assertEquals(OutputKind.Bluetooth, OutputKind.identify(bt, ""))
        assertEquals(OutputKind.Speaker, OutputKind.identify(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "FreeBuds 4E"))
        assertEquals(OutputKind.Wired, OutputKind.identify(AudioDeviceInfo.TYPE_USB_HEADSET, ""))
    }

    @Test
    fun cloudAcceptsNewRewindsAndMatchingOldPositions() = runBlocking {
        val gate = CloudProgress()
        val local = PlayPosition(track, 120.0, 4000)
        suspend fun resume(s: Double, at: Long) = gate.resume("a", track, local, { true }) { HistoryRecord(track, s, at) }
        assertEquals(60000L, resume(60.0, 4500))
        assertEquals(120000L, resume(120.0, 2000))
        assertEquals(0L, resume(200.0, 4500))
        assertFails { resume(30.0, 2000) }
        Unit
    }

    @Test
    fun unknownPositionAndAccountChangeStopResume() = runBlocking {
        val gate = CloudProgress()
        var active = true
        assertFails { gate.resume("a", track, null, { true }) { null } }
        assertFails { gate.resume("a", track, null, { true }) { HistoryRecord(track, 0.0, 1, false) } }
        assertFails { gate.resume("a", track, null, { active }) { active = false; HistoryRecord(track, 90.0, 1) } }
        assertFails { gate.resume("a", track, null, { true }) { HistoryRecord(Track("101"), 1.0, 1) } }
        Unit
    }

    @Test
    fun readBackAfterLostReceiptWithoutResending() = runBlocking {
        val gate = CloudProgress()
        var sends = 0
        var reads = 0
        suspend fun submit() = gate.write("a", track, 50L, 5000L, { true }, {
            sends++
            throw java.io.IOException("no response")
        }) {
            reads++
            if (reads == 1) null else HistoryRecord(track, 50.0, 5000)
        }
        assertEquals(SyncResult.Verified, submit())
        assertEquals(SyncResult.Skipped, submit())
        assertEquals(1, sends)
        assertEquals(2, reads)
    }

    @Test
    fun radioLocalAndNewerCloudAvoidWrites() = runBlocking {
        val gate = CloudProgress()
        for (source in listOf(Track("radio:1011"), Track("local:" + "a".repeat(64)))) {
            assertEquals(SyncResult.Skipped, gate.write("a", source, 0, 1, { true }, { error("write") }, { error("read") }))
        }
        assertEquals(SyncResult.Newer, gate.write("a", track, 35, 900, { true }, { error("write") }) {
            HistoryRecord(track, 20.0, 1000)
        })
    }
}
