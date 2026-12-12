package teikengstudio.xmpro.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OutputKind(val label: String) {
    Speaker("手机外放"), Wired("有线耳机"), FreeBuds4E("FreeBuds 4E"), Bluetooth("其他蓝牙"), Other("其他输出");

    companion object {
        fun identify(type: Int, name: String): OutputKind = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> Speaker
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET -> Wired
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST -> if (freeBuds.matches(name.trim())) FreeBuds4E else Bluetooth
            else -> Other
        }

        private val freeBuds = Regex("(?:huawei +)?freebuds +4e", RegexOption.IGNORE_CASE)
    }
}

data class OutputState(
    val active: OutputKind = OutputKind.Speaker,
    val confirmed: Boolean = false,
    val settings: Map<OutputKind, EffectState> = emptyMap(),
) {
    fun profile(output: OutputKind = active) = settings[output] ?: EffectState()
}

/** Only the route classification and effect settings are stored, never a device identifier. */
class OutputProfiles(context: Context, legacy: EffectState) {
    private val prefs = context.getSharedPreferences("audio_outputs", Context.MODE_PRIVATE)
    private val value = MutableStateFlow(
        OutputState(
            active = OutputKind.entries.firstOrNull { it.name == prefs.getString("last", null) } ?: OutputKind.Speaker,
            settings = OutputKind.entries.associateWith { output ->
                EffectState(
                    EffectPreset.of(prefs.getString(output.name, legacy.preset.id)),
                    prefs.getInt(output.name + "_level", legacy.strength).coerceIn(0, 100),
                )
            },
        ),
    )
    val state = value.asStateFlow()

    init { publish() }

    fun save(output: OutputKind, setting: EffectState) {
        val safe = setting.copy(strength = setting.strength.coerceIn(0, 100))
        prefs.edit().putString(output.name, safe.preset.id).putInt(output.name + "_level", safe.strength).apply()
        value.value = value.value.copy(settings = value.value.settings + (output to safe))
        if (output == value.value.active) publish()
    }

    fun report(output: OutputKind?) {
        val old = value.value
        if (output == null) {
            if (old.confirmed) value.value = old.copy(confirmed = false)
            return
        }
        if (old.active == output && old.confirmed) return
        value.value = old.copy(active = output, confirmed = true)
        prefs.edit().putString("last", output.name).apply()
        publish()
    }

    private fun publish() {
        val setting = value.value.profile()
        EffectBus.publish(setting.preset, setting.strength)
    }
}

/** Only trust the AudioTrack actually feeding this player's audio sink. */
internal class RouteMonitor(private val profiles: OutputProfiles) {
    private val handler = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null
    private var playing = false
    private var released = false
    private val listener = AudioRouting.OnRoutingChangedListener { source ->
        if (source === track) poll()
    }
    private val check = Runnable { poll() }

    fun attach(next: AudioTrack) {
        handler.post {
            if (!released) {
                track?.removeOnRoutingChangedListener(listener)
                track = next
                next.addOnRoutingChangedListener(listener, handler)
                poll()
            }
        }
    }

    fun active(value: Boolean) {
        playing = value
        poll()
    }

    private fun poll() {
        handler.removeCallbacks(check)
        val device = if (playing && !released) runCatching { track?.routedDevice }.getOrNull() else null
        profiles.report(device?.let { OutputKind.identify(it.type, it.productName?.toString().orEmpty()) })
        if (playing && !released) handler.postDelayed(check, 500L)
    }

    fun release() {
        released = true
        track?.removeOnRoutingChangedListener(listener)
        track = null
        active(false)
    }
}
