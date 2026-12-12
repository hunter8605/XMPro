package teikengstudio.xmpro.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Software PCM DSP processor modeled after Ximalaya's HiSound audio pipeline:
 * multi-band biquad EQ, HiBass, Mid/Side vocal isolation & stereo widener,
 * Haas spatializer, tunable 4-line FDN reverb, adaptive noise gate, high-band
 * harmonic exciter, RMS dynamic compressor, binaural alpha wave, and subtle
 * analog textures (vinyl / tape / cafe).
 */
class HiSoundAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var desiredState: EffectState = EffectState()

    private var appliedPreset: EffectPreset = EffectPreset.Off
    private var appliedStrength: Int = -1
    private var sampleRate: Int = 44100
    private var channelCount: Int = 2

    // Up to 4 cascaded biquad filters per channel (L=0, R=1).
    private val filters = Array(4) { BiquadFilter() }
    private var activeFilterCount = 0

    // Dedicated high-pass filter for harmonic exciter (智能修复).
    private val exciterHpf = BiquadFilter()

    // Stereo Haas / decorrelation short delay (~11ms).
    private var haasBuf = FloatArray(1)
    private var haasPos = 0

    // 4-line Feedback Delay Network (FDN) reverb with adjustable active length (room vs valley).
    private var revBuf0 = FloatArray(1)
    private var revBuf1 = FloatArray(1)
    private var revBuf2 = FloatArray(1)
    private var revBuf3 = FloatArray(1)
    private var revLen0 = 1
    private var revLen1 = 1
    private var revLen2 = 1
    private var revLen3 = 1
    private var revIdx0 = 0
    private var revIdx1 = 0
    private var revIdx2 = 0
    private var revIdx3 = 0
    private var revLp0 = 0f
    private var revLp1 = 0f
    private var revLp2 = 0f
    private var revLp3 = 0f

    // Real-time RMS envelope follower (Loudness) & fast noise-gate envelope (Denoise).
    private var rmsSq = 0.01f
    private var currentGain = 1f
    private var gateEnv = 0.05f
    private var gateGain = 1f

    // Binaural 10Hz alpha wave oscillators (200Hz L / 210Hz R).
    private var alphaPhaseL = 0.0
    private var alphaPhaseR = 0.0

    // Fast deterministic xorshift32 PRNG + brown-noise state for analog ambience.
    private var rngState = 0x12345678
    private var brownState = 0f

    // Preset DSP parameters.
    private var stereoWidth = 1f
    private var haasMix = 0f
    private var reverbWet = 0f
    private var reverbDecay = 0.45f
    private var reverbDamp = 0.28f
    private var reverbScale = 0.55f
    private var warmthDrive = 0f
    private var makeupGain = 1f
    private var loudnessAmount = 0f
    private var denoiseAmount = 0f
    private var exciterAmount = 0f
    private var alphaWaveMix = 0f
    private var vinylCrackle = 0f
    private var tapeHiss = 0f
    private var cafeNoise = 0f

    fun updateState(state: EffectState) {
        desiredState = state
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        channelCount = inputAudioFormat.channelCount
        allocateDelayLines(sampleRate)
        appliedStrength = -1
        return inputAudioFormat
    }

    override fun onFlush() {
        resetDelayState()
    }

    override fun onReset() {
        resetDelayState()
        appliedStrength = -1
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val state = desiredState
        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.LITTLE_ENDIAN)

        if (state.preset == EffectPreset.Off || state.strength <= 0) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        if (state.preset != appliedPreset || state.strength != appliedStrength) {
            configurePreset(state.preset, state.strength)
        }

        val inOrder = inputBuffer.order()
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        processPcm16(inputBuffer, out, remaining)
        inputBuffer.order(inOrder)
        out.flip()
    }

    /** Exposed for unit tests to process raw 16-bit PCM frames directly. */
    internal fun processSamplesForTest(samples: ShortArray, sampleRateHz: Int = 44100, channels: Int = 2): ShortArray {
        sampleRate = sampleRateHz
        channelCount = channels
        allocateDelayLines(sampleRate)
        val state = desiredState
        configurePreset(state.preset, state.strength)
        val inBuf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) inBuf.putShort(s)
        inBuf.flip()
        val outBuf = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        processPcm16(inBuf, outBuf, samples.size * 2)
        outBuf.flip()
        val result = ShortArray(samples.size)
        for (i in result.indices) result[i] = outBuf.getShort()
        return result
    }

    private fun nextNoise(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = x
        return (x ushr 8) * (2f / 16777216f) - 1f
    }

    private fun processPcm16(input: ByteBuffer, output: ByteBuffer, byteCount: Int) {
        val frameBytes = channelCount * 2
        val frames = byteCount / frameBytes
        val scaleIn = 1f / 32768f
        val scaleOut = 32767f
        val filterCount = activeFilterCount
        val useDenoise = denoiseAmount > 0.001f
        val useExciter = exciterAmount > 0.001f
        val useSpatial = haasMix > 0.001f || abs(stereoWidth - 1f) > 0.001f
        val useReverb = reverbWet > 0.001f
        val useWarmth = warmthDrive > 0.001f
        val useLoudness = loudnessAmount > 0.001f
        val useAlpha = alphaWaveMix > 0.0001f
        val useTexture = vinylCrackle > 0.0001f || tapeHiss > 0.0001f || cafeNoise > 0.0001f
        val gain = makeupGain
        val hLen = haasBuf.size
        val r0Len = revLen0
        val r1Len = revLen1
        val r2Len = revLen2
        val r3Len = revLen3
        val decay = reverbDecay
        val dampKeep = 1f - reverbDamp
        val dampPrev = reverbDamp
        val wet = reverbWet
        val dry = 1f - wet * 0.35f
        val alphaStepL = 2.0 * PI * 200.0 / sampleRate
        val alphaStepR = 2.0 * PI * 210.0 / sampleRate

        for (f in 0 until frames) {
            var left: Float
            var right: Float
            if (channelCount == 2) {
                left = input.getShort() * scaleIn
                right = input.getShort() * scaleIn
            } else {
                val m = input.getShort() * scaleIn
                left = m
                right = m
            }

            // 1. Adaptive soft noise gate (智能降噪)
            if (useDenoise) {
                val peak = max(abs(left), abs(right))
                val eAlpha = if (peak > gateEnv) 0.04f else 0.0012f
                gateEnv += eAlpha * (peak - gateEnv)
                val threshold = 0.014f + 0.016f * denoiseAmount
                val target = if (gateEnv >= threshold) {
                    1f
                } else {
                    val ratio = (gateEnv / threshold).coerceIn(0f, 1f)
                    val floor = 1f - 0.85f * denoiseAmount
                    floor + (1f - floor) * ratio * ratio
                }
                val gAlpha = if (target > gateGain) 0.025f else 0.003f
                gateGain += gAlpha * (target - gateGain)
                left *= gateGain
                right *= gateGain
            }

            // 2. Cascaded Biquad EQ filters
            for (i in 0 until filterCount) {
                val bq = filters[i]
                left = bq.processLeft(left)
                right = if (channelCount == 2) bq.processRight(right) else left
            }

            // 3. High-frequency harmonic exciter (智能修复)
            if (useExciter) {
                val hiL = exciterHpf.processLeft(left)
                val harmL = tanh((hiL * 2.8f).toDouble()).toFloat() - hiL * 0.4f
                left += harmL * exciterAmount
                if (channelCount == 2) {
                    val hiR = exciterHpf.processRight(right)
                    val harmR = tanh((hiR * 2.8f).toDouble()).toFloat() - hiR * 0.4f
                    right += harmR * exciterAmount
                } else {
                    right = left
                }
            }

            // 4. Warmth / soft harmonic saturation (HiBass / Vinyl / Tape) with unity small-signal gain
            if (useWarmth) {
                val drv = 1f + warmthDrive
                val inv = 1f / drv
                left = tanh((left * drv).toDouble()).toFloat() * inv
                right = if (channelCount == 2) tanh((right * drv).toDouble()).toFloat() * inv else left
            }

            // 5. Mid/Side Stereo Widener or Vocal Isolation + Haas spatial tap
            if (useSpatial && channelCount == 2) {
                val mid = 0.5f * (left + right)
                val side = 0.5f * (left - right) * stereoWidth
                if (haasMix > 0.001f) {
                    val delayed = haasBuf[haasPos]
                    haasBuf[haasPos] = mid
                    haasPos++
                    if (haasPos >= hLen) haasPos = 0
                    left = mid + side + delayed * haasMix
                    right = mid - side - delayed * haasMix
                } else {
                    left = mid + side
                    right = mid - side
                }
            }

            // 6. Tunable 4-line FDN Reverb (Theater / Valley / Live / Suspense / Gallery)
            if (useReverb) {
                val monoIn = 0.5f * (left + right)
                val d0 = revBuf0[revIdx0]
                val d1 = revBuf1[revIdx1]
                val d2 = revBuf2[revIdx2]
                val d3 = revBuf3[revIdx3]

                revLp0 = d0 * dampKeep + revLp0 * dampPrev
                revLp1 = d1 * dampKeep + revLp1 * dampPrev
                revLp2 = d2 * dampKeep + revLp2 * dampPrev
                revLp3 = d3 * dampKeep + revLp3 * dampPrev

                val fb = 0.5f * decay
                val m0 = (revLp0 + revLp1 + revLp2 + revLp3) * fb
                val m1 = (revLp0 - revLp1 + revLp2 - revLp3) * fb
                val m2 = (revLp0 + revLp1 - revLp2 - revLp3) * fb
                val m3 = (revLp0 - revLp1 - revLp2 + revLp3) * fb

                revBuf0[revIdx0] = monoIn + m0
                revBuf1[revIdx1] = monoIn + m1
                revBuf2[revIdx2] = monoIn + m2
                revBuf3[revIdx3] = monoIn + m3

                revIdx0++; if (revIdx0 >= r0Len) revIdx0 = 0
                revIdx1++; if (revIdx1 >= r1Len) revIdx1 = 0
                revIdx2++; if (revIdx2 >= r2Len) revIdx2 = 0
                revIdx3++; if (revIdx3 >= r3Len) revIdx3 = 0

                val wetL = (d0 + d2) * 0.5f
                val wetR = (d1 + d3) * 0.5f
                left = left * dry + wetL * wet
                right = right * dry + wetR * wet
            }

            // 7. Real-time RMS Dynamic Range Compressor / Leveler (音量均衡)
            if (useLoudness) {
                val energy = 0.5f * (left * left + right * right)
                val alpha = if (energy > rmsSq) 0.004f else 0.0005f
                rmsSq += alpha * (energy - rmsSq)
                val rms = sqrt(rmsSq.coerceAtLeast(1e-6f))
                val targetRms = 0.22f
                val desired = if (rms > 0.008f) {
                    (targetRms / rms).coerceIn(0.65f, 1f + 2.4f * loudnessAmount)
                } else {
                    1f
                }
                val blended = 1f + (desired - 1f) * loudnessAmount
                val gAlpha = if (blended < currentGain) 0.012f else 0.0015f
                currentGain += gAlpha * (blended - currentGain)
                left *= currentGain
                right *= currentGain
            }

            // 8. Binaural 10Hz Alpha Brainwave carrier (α脑波)
            if (useAlpha) {
                val toneL = sin(alphaPhaseL).toFloat() * alphaWaveMix
                val toneR = sin(alphaPhaseR).toFloat() * alphaWaveMix
                alphaPhaseL += alphaStepL
                alphaPhaseR += alphaStepR
                if (alphaPhaseL > 2.0 * PI) alphaPhaseL -= 2.0 * PI
                if (alphaPhaseR > 2.0 * PI) alphaPhaseR -= 2.0 * PI
                left += toneL
                right += if (channelCount == 2) toneR else toneL
            }

            // 9. Subtle analog texture (黑胶 / 磁带 / 咖啡馆)
            if (useTexture) {
                val n = nextNoise()
                if (tapeHiss > 0.0001f) {
                    val hiss = n * tapeHiss
                    left += hiss
                    right += hiss
                }
                if (cafeNoise > 0.0001f) {
                    brownState = (brownState * 0.985f + n * 0.08f).coerceIn(-1f, 1f)
                    val bed = brownState * cafeNoise
                    left += bed
                    right += bed
                }
                if (vinylCrackle > 0.0001f && n > 0.9985f) {
                    val pop = (n - 0.9985f) * 180f * vinylCrackle
                    left += pop
                    right += pop * 0.7f
                }
            }

            // 10. Makeup gain + smooth soft-clip limiter
            left = softLimit(left * gain)
            if (channelCount == 2) {
                right = softLimit(right * gain)
                output.putShort((left * scaleOut).toInt().coerceIn(-32768, 32767).toShort())
                output.putShort((right * scaleOut).toInt().coerceIn(-32768, 32767).toShort())
            } else {
                output.putShort((left * scaleOut).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
    }

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= 0.88f) return x
        val excess = (ax - 0.88f) / 0.12f
        val compressed = 0.88f + 0.12f * tanh(excess.toDouble()).toFloat()
        return if (x >= 0f) compressed else -compressed
    }

    private fun configurePreset(preset: EffectPreset, strength: Int) {
        val prevPreset = appliedPreset
        appliedPreset = preset
        appliedStrength = strength
        val level = (strength.coerceIn(0, 100) / 100f)
        val fs = sampleRate.toDouble()

        activeFilterCount = 0
        stereoWidth = 1f
        haasMix = 0f
        reverbWet = 0f
        reverbDecay = 0.45f
        reverbDamp = 0.28f
        reverbScale = 0.55f
        warmthDrive = 0f
        makeupGain = 1f
        loudnessAmount = 0f
        denoiseAmount = 0f
        exciterAmount = 0f
        alphaWaveMix = 0f
        vinylCrackle = 0f
        tapeHiss = 0f
        cafeNoise = 0f

        when (preset) {
            EffectPreset.Off -> Unit

            EffectPreset.Sleep -> {
                // 助眠音效: soft warm low-mids, rolled-off sharp highs, gentle leveling
                filters[0].setLowShelf(fs, 160.0, 0.707, 4.0 * level)
                filters[1].setPeaking(fs, 2800.0, 0.9, -3.5 * level)
                filters[2].setHighShelf(fs, 4200.0, 0.707, -8.5 * level)
                activeFilterCount = 3
                loudnessAmount = 0.45f * level
                makeupGain = 1f - 0.06f * level
            }

            EffectPreset.Cinema -> {
                // 剧院混响: wide hall FDN reverb + clear dialogue + punchy bass
                filters[0].setLowShelf(fs, 90.0, 0.75, 6.0 * level)
                filters[1].setPeaking(fs, 2200.0, 1.2, 4.0 * level)
                filters[2].setHighShelf(fs, 7500.0, 0.707, 2.5 * level)
                activeFilterCount = 3
                stereoWidth = 1f + 0.95f * level
                haasMix = 0.18f * level
                reverbScale = 0.62f
                reverbWet = 0.36f * level
                reverbDecay = 0.58f
                reverbDamp = 0.30f
            }

            EffectPreset.Denoise -> {
                // 智能降噪: rumble HPF + hiss LPF + adaptive soft noise gate
                filters[0].setHighPass(fs, 95.0, 0.707)
                filters[1].setPeaking(fs, 2400.0, 1.0, 2.5 * level)
                filters[2].setLowPass(fs, 9500.0 - 2500.0 * level, 0.707)
                activeFilterCount = 3
                denoiseAmount = 0.95f * level
            }

            EffectPreset.Valley -> {
                // 山谷混响: long open-air FDN delay lines + deep airy tail
                filters[0].setHighPass(fs, 120.0, 0.707)
                filters[1].setHighShelf(fs, 5000.0, 0.707, 2.0 * level)
                activeFilterCount = 2
                stereoWidth = 1f + 1.1f * level
                reverbScale = 1.0f
                reverbWet = 0.48f * level
                reverbDecay = 0.74f
                reverbDamp = 0.18f
            }

            EffectPreset.Surround -> {
                // 环绕立体声: Mid/Side width + Haas decorrelation + subtle room
                filters[0].setLowShelf(fs, 110.0, 0.707, 3.0 * level)
                filters[1].setHighShelf(fs, 6500.0, 0.707, 3.2 * level)
                activeFilterCount = 2
                stereoWidth = 1f + 1.35f * level
                haasMix = 0.25f * level
                reverbScale = 0.48f
                reverbWet = 0.24f * level
                reverbDecay = 0.46f
                reverbDamp = 0.26f
            }

            EffectPreset.Vocal -> {
                // 清澈人声: remove boominess, lift vocal presence & articulation
                filters[0].setHighPass(fs, 110.0, 0.707)
                filters[1].setPeaking(fs, 280.0, 1.0, -4.5 * level)
                filters[2].setPeaking(fs, 2600.0, 1.1, 7.5 * level)
                filters[3].setHighShelf(fs, 5800.0, 0.707, 4.0 * level)
                activeFilterCount = 4
                loudnessAmount = 0.28f * level
                makeupGain = 1f + 0.18f * level
            }

            EffectPreset.FastPace -> {
                // 快节奏: silence skipping via SmartSkip + crisp voice focus
                filters[0].setHighPass(fs, 100.0, 0.707)
                filters[1].setPeaking(fs, 2500.0, 1.1, 4.0 * level)
                activeFilterCount = 2
                makeupGain = 1f + 0.08f * level
            }

            EffectPreset.Restore -> {
                // 智能修复: harmonic exciter + air shelf to restore compressed highs
                filters[0].setHighPass(fs, 65.0, 0.707)
                filters[1].setPeaking(fs, 3200.0, 0.9, 3.5 * level)
                filters[2].setHighShelf(fs, 6500.0, 0.707, 6.5 * level)
                activeFilterCount = 3
                exciterHpf.setHighPass(fs, 3200.0, 0.707)
                exciterAmount = 0.45f * level
                makeupGain = 1f + 0.08f * level
            }

            EffectPreset.Live -> {
                // 现场环绕: energetic concert space + punchy lows + bright reflections
                filters[0].setLowShelf(fs, 100.0, 0.707, 5.5 * level)
                filters[1].setPeaking(fs, 1800.0, 1.0, 3.0 * level)
                filters[2].setHighShelf(fs, 7000.0, 0.707, 4.0 * level)
                activeFilterCount = 3
                stereoWidth = 1f + 1.2f * level
                haasMix = 0.22f * level
                reverbScale = 0.72f
                reverbWet = 0.34f * level
                reverbDecay = 0.56f
                reverbDamp = 0.20f
            }

            EffectPreset.Loudness -> {
                // 音量均衡: real-time RMS compressor + gentle presence clarity
                filters[0].setHighPass(fs, 75.0, 0.707)
                filters[1].setPeaking(fs, 2400.0, 1.0, 2.5 * level)
                activeFilterCount = 2
                loudnessAmount = 0.95f * level
                makeupGain = 1f + 0.12f * level
            }

            EffectPreset.PureVocal -> {
                // 人声独享: isolate center channel (attenuate side BGM) + speech bandpass focus
                filters[0].setHighPass(fs, 170.0, 0.707)
                filters[1].setPeaking(fs, 2200.0, 0.9, 6.5 * level)
                filters[2].setLowPass(fs, 6800.0, 0.707)
                activeFilterCount = 3
                stereoWidth = 1f - 0.85f * level
                denoiseAmount = 0.35f * level
                makeupGain = 1f + 0.15f * level
            }

            EffectPreset.Bass -> {
                // 超重低音 (HiBass): deep low shelf + warm harmonic body
                filters[0].setLowShelf(fs, 85.0, 0.75, 11.5 * level)
                filters[1].setPeaking(fs, 165.0, 1.0, 4.5 * level)
                filters[2].setHighShelf(fs, 5000.0, 0.707, -2.5 * level)
                activeFilterCount = 3
                warmthDrive = 0.45f * level
                makeupGain = 1f - 0.08f * level
            }

            EffectPreset.Suspense -> {
                // 恐怖悬疑: dark sub-rumble + scooped mid + eerie long cold reverb
                filters[0].setLowShelf(fs, 85.0, 0.75, 8.0 * level)
                filters[1].setPeaking(fs, 550.0, 0.9, -4.0 * level)
                filters[2].setHighShelf(fs, 4800.0, 0.707, 4.5 * level)
                activeFilterCount = 3
                stereoWidth = 1f + 1.25f * level
                haasMix = 0.24f * level
                reverbScale = 0.88f
                reverbWet = 0.42f * level
                reverbDecay = 0.68f
                reverbDamp = 0.14f
            }

            EffectPreset.Lyrical -> {
                // 深沉抒情: intimate warm resonance + smooth presence for humanities/essays
                filters[0].setLowShelf(fs, 140.0, 0.707, 4.5 * level)
                filters[1].setPeaking(fs, 1600.0, 1.0, 2.5 * level)
                filters[2].setHighShelf(fs, 5500.0, 0.707, -3.5 * level)
                activeFilterCount = 3
                reverbScale = 0.42f
                reverbWet = 0.18f * level
                reverbDecay = 0.42f
                reverbDamp = 0.40f
                warmthDrive = 0.25f * level
            }

            EffectPreset.AlphaWave -> {
                // α脑波: soothing warm EQ + subtle 10Hz binaural beat (200Hz L / 210Hz R)
                filters[0].setLowShelf(fs, 150.0, 0.707, 3.0 * level)
                filters[1].setHighShelf(fs, 4500.0, 0.707, -5.5 * level)
                activeFilterCount = 2
                alphaWaveMix = 0.032f * level
                reverbScale = 0.45f
                reverbWet = 0.14f * level
                reverbDecay = 0.40f
            }

            EffectPreset.Gallery -> {
                // 艺术馆: bright reflective hall + airy clarity
                filters[0].setHighPass(fs, 90.0, 0.707)
                filters[1].setPeaking(fs, 3200.0, 1.0, 3.5 * level)
                filters[2].setHighShelf(fs, 7000.0, 0.707, 3.5 * level)
                activeFilterCount = 3
                stereoWidth = 1f + 0.85f * level
                reverbScale = 0.66f
                reverbWet = 0.30f * level
                reverbDecay = 0.54f
                reverbDamp = 0.15f
            }

            EffectPreset.Cafe -> {
                // 咖啡馆: cozy warm near-field room + gentle brown-noise cafe ambience
                filters[0].setLowShelf(fs, 160.0, 0.707, 3.8 * level)
                filters[1].setHighShelf(fs, 4500.0, 0.707, -3.5 * level)
                activeFilterCount = 2
                reverbScale = 0.36f
                reverbWet = 0.16f * level
                reverbDecay = 0.36f
                reverbDamp = 0.44f
                cafeNoise = 0.028f * level
            }

            EffectPreset.Library -> {
                // 图书馆: intimate quiet near-ear speech + ultra-soft paper/air hush
                filters[0].setHighPass(fs, 110.0, 0.707)
                filters[1].setPeaking(fs, 2000.0, 1.0, 3.0 * level)
                filters[2].setHighShelf(fs, 5000.0, 0.707, -4.0 * level)
                activeFilterCount = 3
                stereoWidth = 1f - 0.3f * level
                denoiseAmount = 0.4f * level
                cafeNoise = 0.012f * level
            }

            EffectPreset.Vinyl -> {
                // 黑胶: warm mid-lows, silky rolled-off highs, analog saturation + subtle crackle
                filters[0].setLowShelf(fs, 150.0, 0.707, 5.0 * level)
                filters[1].setHighShelf(fs, 3200.0, 0.707, -9.0 * level)
                activeFilterCount = 2
                warmthDrive = 0.65f * level
                vinylCrackle = 0.22f * level
                makeupGain = 1f + 0.06f * level
            }

            EffectPreset.Tape -> {
                // 磁带: classic cassette mid-band coloration + soft saturation + light tape hiss
                filters[0].setHighPass(fs, 130.0, 0.707)
                filters[1].setPeaking(fs, 1100.0, 0.85, 4.5 * level)
                filters[2].setLowPass(fs, 6200.0 - 1500.0 * level, 0.707)
                activeFilterCount = 3
                warmthDrive = 0.80f * level
                tapeHiss = 0.008f * level
                makeupGain = 1f + 0.08f * level
            }
        }

        updateReverbLengths()
        if (prevPreset != preset) {
            for (f in filters) f.resetState()
            exciterHpf.resetState()
        }
    }

    private fun updateReverbLengths() {
        val s = reverbScale.coerceIn(0.25f, 1.0f)
        revLen0 = (revBuf0.size * s).toInt().coerceIn(32, revBuf0.size)
        revLen1 = (revBuf1.size * s).toInt().coerceIn(48, revBuf1.size)
        revLen2 = (revBuf2.size * s).toInt().coerceIn(64, revBuf2.size)
        revLen3 = (revBuf3.size * s).toInt().coerceIn(80, revBuf3.size)
        if (revIdx0 >= revLen0) revIdx0 = 0
        if (revIdx1 >= revLen1) revIdx1 = 0
        if (revIdx2 >= revLen2) revIdx2 = 0
        if (revIdx3 >= revLen3) revIdx3 = 0
    }

    private fun allocateDelayLines(fs: Int) {
        haasBuf = FloatArray((fs * 0.011).toInt().coerceAtLeast(16))
        // Max FDN delay lengths up to ~48ms..107ms (supports spacious Valley reverb cleanly)
        revBuf0 = FloatArray((fs * 0.0487).toInt().coerceAtLeast(64))
        revBuf1 = FloatArray((fs * 0.0641).toInt().coerceAtLeast(80))
        revBuf2 = FloatArray((fs * 0.0829).toInt().coerceAtLeast(96))
        revBuf3 = FloatArray((fs * 0.1069).toInt().coerceAtLeast(120))
        updateReverbLengths()
        resetDelayState()
    }

    private fun resetDelayState() {
        for (f in filters) f.resetState()
        exciterHpf.resetState()
        haasBuf.fill(0f)
        haasPos = 0
        revBuf0.fill(0f)
        revBuf1.fill(0f)
        revBuf2.fill(0f)
        revBuf3.fill(0f)
        revIdx0 = 0
        revIdx1 = 0
        revIdx2 = 0
        revIdx3 = 0
        revLp0 = 0f
        revLp1 = 0f
        revLp2 = 0f
        revLp3 = 0f
        rmsSq = 0.01f
        currentGain = 1f
        gateEnv = 0.05f
        gateGain = 1f
        brownState = 0f
    }

    /** Direct Form II Transposed stereo biquad filter (Audio EQ Cookbook). */
    private class BiquadFilter {
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f

        private var zl1 = 0f
        private var zl2 = 0f
        private var zr1 = 0f
        private var zr2 = 0f

        fun resetState() {
            zl1 = 0f; zl2 = 0f
            zr1 = 0f; zr2 = 0f
        }

        fun processLeft(x: Float): Float {
            val y = b0 * x + zl1
            zl1 = b1 * x - a1 * y + zl2
            zl2 = b2 * x - a2 * y
            return y
        }

        fun processRight(x: Float): Float {
            val y = b0 * x + zr1
            zr1 = b1 * x - a1 * y + zr2
            zr2 = b2 * x - a2 * y
            return y
        }

        fun setHighPass(fs: Double, freq: Double, q: Double) {
            val w0 = 2.0 * PI * min(freq, fs * 0.45) / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            setNormalized(
                (1.0 + cosW) * 0.5,
                -(1.0 + cosW),
                (1.0 + cosW) * 0.5,
                1.0 + alpha,
                -2.0 * cosW,
                1.0 - alpha,
            )
        }

        fun setLowPass(fs: Double, freq: Double, q: Double) {
            val w0 = 2.0 * PI * min(freq, fs * 0.45) / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            setNormalized(
                (1.0 - cosW) * 0.5,
                1.0 - cosW,
                (1.0 - cosW) * 0.5,
                1.0 + alpha,
                -2.0 * cosW,
                1.0 - alpha,
            )
        }

        fun setPeaking(fs: Double, freq: Double, q: Double, gainDb: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * min(freq, fs * 0.45) / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            setNormalized(
                1.0 + alpha * a,
                -2.0 * cosW,
                1.0 - alpha * a,
                1.0 + alpha / a,
                -2.0 * cosW,
                1.0 - alpha / a,
            )
        }

        fun setLowShelf(fs: Double, freq: Double, q: Double, gainDb: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * min(freq, fs * 0.45) / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            setNormalized(
                a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha),
                2.0 * a * ((a - 1.0) - (a + 1.0) * cosW),
                a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha),
                (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha,
                -2.0 * ((a - 1.0) + (a + 1.0) * cosW),
                (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha,
            )
        }

        fun setHighShelf(fs: Double, freq: Double, q: Double, gainDb: Double) {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * min(freq, fs * 0.45) / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            setNormalized(
                a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha),
                -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW),
                a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha),
                (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha,
                2.0 * ((a - 1.0) - (a + 1.0) * cosW),
                (a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha,
            )
        }

        private fun setNormalized(nb0: Double, nb1: Double, nb2: Double, na0: Double, na1: Double, na2: Double) {
            val inv = 1.0 / max(abs(na0), 1e-12)
            b0 = (nb0 * inv).toFloat()
            b1 = (nb1 * inv).toFloat()
            b2 = (nb2 * inv).toFloat()
            a1 = (na1 * inv).toFloat()
            a2 = (na2 * inv).toFloat()
        }
    }
}
