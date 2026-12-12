package teikengstudio.xmpro.api

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import teikengstudio.xmpro.model.HistoryRecord
import teikengstudio.xmpro.model.PlayPosition
import teikengstudio.xmpro.model.Track

internal enum class SyncResult { Verified, Newer, Unconfirmed, Skipped }

/** One lane per account and episode. Check the read model, never replay an uncertain write. */
internal class CloudProgress {
    private val lanes = Array(32) { Mutex() }
    private val observed = object : LinkedHashMap<Pair<String, String>, Pair<Long, Long>>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, Pair<Long, Long>>?) = size > 128
    }
    private fun lane(key: Pair<String, String>) = lanes[Math.floorMod(key.hashCode(), lanes.size)]

    suspend fun resume(
        account: String,
        track: Track,
        local: PlayPosition?,
        active: () -> Boolean,
        read: () -> HistoryRecord?,
    ): Long = lane(account to track.id).withLock {
        require(!track.isRadio && !track.isLocal)
        check(active())
        val latest = read()
        check(active())
        check(latest != null && latest.track.id == track.id && latest.track.albumKey == track.albumKey &&
            latest.positionKnown && latest.positionSeconds.isFinite() && latest.positionSeconds >= 0)
        val seconds = latest.positionSeconds.toLong()
        // A newer cloud observation can be a deliberate rewind on the other device.
        if (local != null && local.track.id == track.id && local.positionSeconds.toLong() != seconds) {
            check(latest.updatedAt >= local.at)
        }
        val duration = latest.track.duration.takeIf { it > 0 } ?: track.duration
        if (duration > 0 && seconds >= duration.toLong()) 0L else seconds * 1000L
    }

    suspend fun write(
        account: String,
        track: Track,
        seconds: Long,
        endedAt: Long,
        active: () -> Boolean,
        send: () -> Unit,
        read: () -> HistoryRecord?,
    ): SyncResult {
        if (track.isLocal || track.isRadio || track.albumKey.isEmpty()) return SyncResult.Skipped
        val key = account to track.id
        return lane(key).withLock {
            if (!active()) return@withLock SyncResult.Skipped
            val previous = synchronized(observed) { observed[key] }
            if (previous != null && (previous.second >= endedAt || previous.first == seconds)) {
                return@withLock SyncResult.Skipped
            }
            val before = read()
            if (!active()) return@withLock SyncResult.Skipped
            if (before != null && before.track.id == track.id && before.updatedAt > endedAt) {
                return@withLock SyncResult.Newer
            }
            synchronized(observed) { observed[key] = seconds to endedAt }
            try {
                send()
            } catch (e: java.util.concurrent.CancellationException) {
                throw e
            } catch (_: Exception) {
                // The server may already have accepted the write. Only GET is safe here.
            }
            for (wait in listOf(0L, 500L, 1500L)) {
                if (wait > 0) delay(wait)
                if (!active()) return@withLock SyncResult.Skipped
                val row = read() ?: continue
                if (row.track.id != track.id || !row.positionKnown) continue
                if (row.positionSeconds.toLong() == seconds) return@withLock SyncResult.Verified
                if (row.updatedAt > endedAt) return@withLock SyncResult.Newer
            }
            SyncResult.Unconfirmed
        }
    }
}
