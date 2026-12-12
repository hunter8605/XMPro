package teikengstudio.xmpro.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

class HiSoundAudioProcessorTest {

    private fun stereoSine(freqHz: Double, amplitude: Double = 0.25, frames: Int = 4096, sr: Int = 44100): ShortArray {
        val out = ShortArray(frames * 2)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sr) * amplitude * 32767.0).toInt().toShort()
            out[i * 2] = s
            out[i * 2 + 1] = s
        }
        return out
    }

    private fun rms(samples: ShortArray, skipFrames: Int = 1024): Double {
        var sum = 0.0
        var count = 0
        for (i in (skipFrames * 2) until samples.size) {
            val v = samples[i] / 32768.0
            sum += v * v
            count++
        }
        return sqrt(sum / count.coerceAtLeast(1))
    }

    @Test
    fun `Bass preset boosts low frequencies significantly`() {
        val input = stereoSine(80.0, amplitude = 0.2)
        val dsp = HiSoundAudioProcessor()
        dsp.updateState(EffectState(EffectPreset.Bass, 80))
        val out = dsp.processSamplesForTest(input)
        assertTrue(rms(out) > rms(input) * 1.6, "Expected Bass preset to strongly boost 80Hz")
    }

    @Test
    fun `Vocal preset lifts presence range and trims low rumble`() {
        val lowIn = stereoSine(70.0, amplitude = 0.25)
        val midIn = stereoSine(2600.0, amplitude = 0.20)
        val dsp = HiSoundAudioProcessor()
        dsp.updateState(EffectState(EffectPreset.Vocal, 80))
        val lowOut = dsp.processSamplesForTest(lowIn)
        val midOut = dsp.processSamplesForTest(midIn)
        assertTrue(rms(lowOut) < rms(lowIn) * 0.85, "Expected Vocal preset to trim 70Hz rumble")
        assertTrue(rms(midOut) > rms(midIn) * 1.5, "Expected Vocal preset to lift 2.6kHz presence")
    }

    @Test
    fun `Surround preset creates stereo separation from centered signal`() {
        val input = stereoSine(600.0, amplitude = 0.25)
        val dsp = HiSoundAudioProcessor()
        dsp.updateState(EffectState(EffectPreset.Surround, 70))
        val out = dsp.processSamplesForTest(input)
        var maxDiff = 0
        for (i in 1024 until out.size / 2) {
            val diff = abs(out[i * 2].toInt() - out[i * 2 + 1].toInt())
            if (diff > maxDiff) maxDiff = diff
        }
        assertTrue(maxDiff > 500, "Expected Surround preset to generate stereo L/R spatial difference")
    }

    @Test
    fun `Vinyl preset softens harsh high frequencies`() {
        val highIn = stereoSine(7500.0, amplitude = 0.25)
        val dsp = HiSoundAudioProcessor()
        dsp.updateState(EffectState(EffectPreset.Vinyl, 80))
        val highOut = dsp.processSamplesForTest(highIn)
        assertTrue(rms(highOut) < rms(highIn) * 0.75, "Expected Vinyl preset to roll off 7.5kHz highs")
    }

    @Test
    fun `Loudness preset lifts quiet speech cleanly`() {
        val quietIn = stereoSine(1000.0, amplitude = 0.05, frames = 8192)
        val dsp = HiSoundAudioProcessor()
        dsp.updateState(EffectState(EffectPreset.Loudness, 80))
        val out = dsp.processSamplesForTest(quietIn)
        assertTrue(rms(out, skipFrames = 4096) > rms(quietIn, skipFrames = 4096) * 1.5, "Expected Loudness to boost quiet signal")
    }

    @Test
    fun `every official preset runs cleanly on stereo and mono without silence or crash`() {
        val stereo = stereoSine(440.0, amplitude = 0.25, frames = 2048)
        val mono = ShortArray(2048) { i -> stereo[i * 2] }
        for (preset in EffectPreset.entries) {
            if (preset == EffectPreset.Off) continue
            val dsp = HiSoundAudioProcessor()
            dsp.updateState(EffectState(preset, 70))
            val outStereo = dsp.processSamplesForTest(stereo, channels = 2)
            assertTrue(rms(outStereo, skipFrames = 256) > 0.02, "Stereo output too quiet for ${preset.id}")
            val outMono = dsp.processSamplesForTest(mono, channels = 1)
            assertTrue(outMono.any { it != 0.toShort() }, "Mono output silent for ${preset.id}")
        }
    }
}
