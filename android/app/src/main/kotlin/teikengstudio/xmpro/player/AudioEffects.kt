package teikengstudio.xmpro.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Sound presets modeled after Ximalaya's full official HiSound lineup.
 *
 * Existing ids (`off`, `vocal`, `bass`, `surround`, `cinema`, `vinyl`, `loudness`)
 * remain stable for persisted settings compatibility.
 */
enum class EffectPreset(val id: String, val label: String, val subtitle: String) {
    Off("off", "关闭", "原声直出，不做额外音效处理"),
    Sleep("sleep", "助眠音效", "柔和低频与暖色滤波，睡前听书更放松"),
    Cinema("cinema", "剧院混响", "提升空间感，让声音更空灵、立体"),
    Denoise("denoise", "智能降噪", "在保护人声前提下，压低底噪与嘶声"),
    Valley("valley", "山谷混响", "空旷开阔、深远悠长的山谷回响"),
    Surround("surround", "环绕立体声", "拓宽立体声宽度与纵深，享受沉浸感"),
    Vocal("vocal", "清澈人声", "人声更突出明亮，感染力十足"),
    FastPace("fast_pace", "快节奏", "智能去除音频中的停顿静音，节奏更紧凑"),
    Restore("restore", "智能修复", "谐波激励补全丢失高频，增强音质通透度"),
    Live("live", "现场环绕", "基于空间环境模拟技术，体验临场音效"),
    Loudness("loudness", "音量均衡", "实时平衡一段声音中的音量高低"),
    PureVocal("pure_vocal", "人声独享", "压低背景音乐与侧声道噪音，还原纯人声"),
    Bass("bass", "超重低音", "更浑厚深沉、富有弹性的低音下潜"),
    Suspense("suspense", "恐怖悬疑", "深沉低频与冷峻回响，营造惊悚氛围"),
    Lyrical("lyrical", "深沉抒情", "模拟安静空间，感受克制温暖的人文倾诉"),
    AlphaWave("alpha_wave", "α脑波", "10Hz 双耳节拍轻柔助眠，建议佩戴耳机使用"),
    Gallery("gallery", "艺术馆", "清亮开阔的展厅声场，层次分明"),
    Cafe("cafe", "咖啡馆", "置身慵懒温暖的咖啡馆，放松听故事"),
    Library("library", "图书馆", "安静克制的近耳人声，让听书更专注"),
    Vinyl("vinyl", "黑胶", "模拟复古黑胶播放，暖声与细微质感"),
    Tape("tape", "磁带", "经典磁带中频染色与轻柔磁头气息"),
    ;

    companion object {
        fun of(id: String?): EffectPreset = entries.firstOrNull { it.id == id } ?: Off
    }
}

/** One effect setting pair, shared between the settings screen and the service. */
data class EffectState(val preset: EffectPreset = EffectPreset.Off, val strength: Int = 50)

/**
 * Settings bridge between the UI and the software DSP processor in [PlaybackService].
 */
object EffectBus {
    private val _state = MutableStateFlow(EffectState())
    val state: StateFlow<EffectState> = _state.asStateFlow()

    /** Shared PCM DSP processor wired into Media3's AudioSink. */
    val dsp: HiSoundAudioProcessor = HiSoundAudioProcessor()

    fun publish(preset: EffectPreset, strength: Int) {
        val next = EffectState(preset, strength.coerceIn(0, 100))
        _state.value = next
        dsp.updateState(next)
        SmartSkip.setForceSilenceSkip(preset == EffectPreset.FastPace && next.strength > 0)
    }
}

/**
 * Applies [EffectState] to the software DSP processor.
 */
class AudioEffects {
    fun apply(@Suppress("UNUSED_PARAMETER") sessionId: Int, state: EffectState) {
        EffectBus.dsp.updateState(state)
        SmartSkip.setForceSilenceSkip(state.preset == EffectPreset.FastPace && state.strength > 0)
    }

    fun release() {
        EffectBus.dsp.updateState(EffectState(EffectPreset.Off, 0))
        SmartSkip.setForceSilenceSkip(false)
    }
}
