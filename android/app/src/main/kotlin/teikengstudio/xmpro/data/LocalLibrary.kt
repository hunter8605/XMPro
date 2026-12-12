package teikengstudio.xmpro.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.DigestInputStream
import java.security.MessageDigest
import org.json.JSONObject
import teikengstudio.xmpro.model.Track

private val digits = Regex("[0-9]+")
internal fun localOrder(title: String) = digits.replace(title.lowercase()) { it.value.padStart(16, '0') }

/** App-owned copies, independent of account data, cloud history and download tasks. */
class LocalLibrary(private val context: Context) {
    private val folder = File(context.noBackupFilesDir, "local-audio")
    private val index = context.getSharedPreferences("local-library", Context.MODE_PRIVATE)
    private val positions = context.getSharedPreferences("local-positions", Context.MODE_PRIVATE)

    fun tracks(): List<Track> = index.all.values.mapNotNull { entry ->
        runCatching {
            PlaySession.trackFromJson(JSONObject(entry as String))?.takeIf { it.isLocal && fileFor(it) != null }
        }.getOrNull()
    }.sortedWith(compareBy({ it.album }, { it.orderNo ?: Int.MAX_VALUE }, { localOrder(it.title) }, { it.id }))

    fun fileFor(track: Track): File? {
        if (!track.isLocal) return null
        val file = File(folder, track.id.removePrefix("local:"))
        check(file.isFile) { "本地音频不可用, 请重新导入" }
        return file
    }

    fun position(track: Track): Long = positions.getLong(track.id, 0L)

    fun remember(track: Track, ms: Long) {
        if (!track.isLocal) return
        val end = (track.duration * 1000).toLong()
        val saved = if (ms >= end - 1500L) 0L else ms.coerceAtLeast(0)
        positions.edit().putLong(track.id, saved).apply()
    }

    fun remove(track: Track): Boolean {
        if (!track.isLocal) return false
        val file = File(folder, track.id.removePrefix("local:"))
        if (file.exists() && !file.delete()) return false
        index.edit().remove(track.id).apply()
        positions.edit().remove(track.id).apply()
        return true
    }

    fun importFiles(uris: List<Uri>): String {
        var added = 0
        var failed = 0
        for (uri in uris) {
            try {
                if (importOne(uri)) added++
            } catch (_: Exception) {
                failed++
            }
        }
        return "已导入 $added 首, 重复 ${uris.size - added - failed} 首, 失败 $failed 首"
    }

    private fun importOne(uri: Uri): Boolean {
        require(uri.scheme == "content")
        folder.mkdirs()
        val tmp = File.createTempFile("import-", ".part", folder)
        try {
            val resolver = context.contentResolver
            val sha = MessageDigest.getInstance("SHA-256")
            DigestInputStream(requireNotNull(resolver.openInputStream(uri)), sha).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
            val hash = sha.digest().joinToString("") { "%02x".format(it) }
            val target = File(folder, hash)
            val id = "local:$hash"
            if (target.isFile && index.contains(id)) return false
            val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }.orEmpty().substringBeforeLast('.')
            val meta = MediaMetadataRetriever()
            val track = try {
                meta.setDataSource(tmp.absolutePath)
                fun tag(key: Int) = meta.extractMetadata(key).orEmpty().trim()
                require(tag(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
                val duration = tag(MediaMetadataRetriever.METADATA_KEY_DURATION).toLong()
                require(duration > 0)
                Track(
                    rawId = id,
                    title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE).ifEmpty { name.ifEmpty { hash.take(8) } },
                    artist = tag(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                    album = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM).ifEmpty { "本地音频" },
                    duration = duration / 1000.0,
                    orderNo = tag(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER).substringBefore('/').toIntOrNull(),
                )
            } finally {
                meta.release()
            }
            if (!target.isFile) check(tmp.renameTo(target))
            check(index.edit().putString(id, PlaySession.trackToJson(track).toString()).commit())
            return true
        } finally {
            tmp.delete()
        }
    }
}
