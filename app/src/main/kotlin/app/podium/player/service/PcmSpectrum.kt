package app.podium.player.service

import app.podium.player.api.AudioPulse
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/** Position-stamped PCM spectrum. One complex FFT carries the two real channel groups. */
internal class PcmSpectrum {
    private val real = FloatArray(Window)
    private val imag = FloatArray(Window)
    private val hann = FloatArray(Window) { (.5 - .5 * cos(2 * PI * it / (Window - 1))).toFloat() }
    private val reordered = IntArray(Window) { Integer.reverse(it) ushr (32 - Bits) }
    private val cosine = FloatArray(Window / 2) { cos(2 * PI * it / Window).toFloat() }
    private val sine = FloatArray(Window / 2) { -sin(2 * PI * it / Window).toFloat() }
    private val bandOfBin = IntArray(Window / 2)
    private val starts = LongArray(History)
    private val bins = FloatArray(History * AudioPulse.SPECTRUM_BANDS)
    private var rate = 0
    private var inWindow = 0
    private var startUs = 0L
    @Volatile private var durationUs = 0L
    @Volatile private var written = 0L
    @Volatile private var generation = 0

    fun configure(rate: Int) {
        this.rate = rate
        durationUs = Window * 1_000_000L / rate
        val top = minOf(15_000.0, rate * .48)
        val range = ln(top / 45.0)
        for (k in bandOfBin.indices) {
            val hz = k.toDouble() * rate / Window
            bandOfBin[k] = if (k == 0 || hz > top) -1 else
                (AudioPulse.SPECTRUM_BANDS * ln(hz / 45.0) / range).toInt().coerceIn(0, AudioPulse.SPECTRUM_BANDS - 1)
        }
    }

    fun forget() {
        generation++
        written = 0
        inWindow = 0
    }

    fun stopWindow() {
        inWindow = 0
    }

    fun accept(left: Float, right: Float, offsetUs: Long, frame: Long) {
        if (inWindow == 0) startUs = offsetUs + frame * 1_000_000L / rate
        val i = reordered[inWindow]
        real[i] = left * hann[inWindow]
        imag[i] = right * hann[inWindow]
        if (++inWindow == Window) {
            transform()
            publish()
            inWindow = 0
        }
    }

    private fun transform() {
        var length = 2
        while (length <= Window) {
            val half = length / 2
            val step = Window / length
            for (start in 0 until Window step length) {
                for (j in 0 until half) {
                    val a = start + j
                    val b = a + half
                    val c = cosine[j * step]
                    val s = sine[j * step]
                    val r = real[b] * c - imag[b] * s
                    val m = real[b] * s + imag[b] * c
                    real[b] = real[a] - r
                    imag[b] = imag[a] - m
                    real[a] += r
                    imag[a] += m
                }
            }
            length *= 2
        }
    }

    private fun publish() {
        val count = written
        val slot = (count % History).toInt()
        val from = slot * AudioPulse.SPECTRUM_BANDS
        bins.fill(0f, from, from + AudioPulse.SPECTRUM_BANDS)
        for (k in 1 until bandOfBin.size) {
            val band = bandOfBin[k]
            if (band >= 0) {
                val mirror = Window - k
                val power = .25f * (real[k] * real[k] + imag[k] * imag[k] +
                    real[mirror] * real[mirror] + imag[mirror] * imag[mirror])
                bins[from + band] = maxOf(bins[from + band], power)
            }
        }
        for (i in from until from + AudioPulse.SPECTRUM_BANDS) {
            bins[i] = (sqrt(bins[i]) * (4f / Window)).coerceIn(0f, 1f)
        }
        starts[slot] = startUs
        written = count + 1
    }

    fun read(positionMs: Long, out: FloatArray): Boolean {
        val gen = generation
        val count = written
        if (count == 0L) return false
        val position = positionMs * 1000L
        var first = maxOf(0L, count - History + 1)
        var last = count - 1
        if (position < starts[(first % History).toInt()]) return false
        while (first < last) {
            val middle = (first + last + 1) ushr 1
            if (starts[(middle % History).toInt()] <= position) first = middle else last = middle - 1
        }
        val slot = (first % History).toInt()
        if (position >= starts[slot] + durationUs + 1_000L) return false
        val from = slot * AudioPulse.SPECTRUM_BANDS
        bins.copyInto(out, startIndex = from, endIndex = from + AudioPulse.SPECTRUM_BANDS)
        return gen == generation && written - first < History
    }

    private companion object {
        const val Bits = 10
        const val Window = 1 shl Bits
        const val History = 256
    }
}
