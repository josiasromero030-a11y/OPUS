package app.podium.player.service

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/** A lease belongs to the visible Vintage instrument, independent of the modern visualizer. */
internal object VintageSpectrumListeners {
    @Volatile var active = false
        private set
    private var listeners = 0

    @Synchronized
    fun listen(): AutoCloseable {
        listeners++
        active = true
        val closed = AtomicBoolean()
        return AutoCloseable { if (closed.compareAndSet(false, true)) release() }
    }

    @Synchronized
    private fun release() {
        if (--listeners == 0) active = false
    }
}

/**
 * The sink can already have seconds of PCM queued when the instrument opens or starts playing.
 * Keep a bounded copy of that PCM per sink, including before a listener arrives. Only the Spectrum
 * reader decodes and transforms the window under the playback clock. The audio thread copies bytes.
 */
internal class VintageSpectrumTap {
    enum class Encoding(val bytes: Int) {
        PCM16(2), PCM24(3), PCM32(4), FLOAT(4);

        fun sample(buffer: ByteBuffer, offset: Int): Float = when (this) {
            PCM16 -> buffer.getShort(offset) / 32768f
            PCM24 -> ((buffer.get(offset).toInt() and 0xff) or
                ((buffer.get(offset + 1).toInt() and 0xff) shl 8) or
                (buffer.get(offset + 2).toInt() shl 16)) / 8388608f
            PCM32 -> buffer.getInt(offset) / 2147483648f
            FLOAT -> buffer.getFloat(offset)
        }
    }

    private val lock = Any()
    @Volatile var continuity: Any = Any()
        private set
    private var rate = 0
    private var channels = 0
    private var encoding = Encoding.PCM16
    private var order = ByteOrder.LITTLE_ENDIAN
    private var originUs = 0L
    private var frames = 0L
    private var pcm = ByteArray(0)

    // Reader-only scratch. A flush can invalidate the copied window while the FFT is running.
    private val spectrum by lazy { PcmSpectrum() }
    private var spectrumRate = 0
    private var window = ByteBuffer.allocate(0)

    fun clear() = synchronized(lock) { reset() }

    private fun reset() {
        frames = 0
        continuity = Any()
    }

    fun offer(startUs: Long, sampleRate: Int, channelCount: Int, format: Encoding, buffer: ByteBuffer) {
        val frameBytes = channelCount * format.bytes
        val frameCount = buffer.remaining() / frameBytes
        if (frameCount == 0) return
        val input = buffer.duplicate()
        synchronized(lock) {
            if (rate != sampleRate || channels != channelCount || encoding != format || order != buffer.order()) {
                rate = sampleRate
                channels = channelCount
                encoding = format
                order = buffer.order()
                val capacity = minOf(rate * 6, MaxBytes / frameBytes).coerceAtLeast(PcmSpectrum.Window)
                pcm = ByteArray(capacity * frameBytes)
                reset()
            }
            if (frames == 0L || abs(startUs - (originUs + frames * 1_000_000L / rate)) > 3_000L) {
                if (frames != 0L) reset()
                originUs = startUs
            }
            val bytes = minOf(frameCount * frameBytes, pcm.size)
            val discarded = frameCount * frameBytes - bytes
            input.position(input.position() + discarded)
            val offset = ((frames * frameBytes + discarded) % pcm.size).toInt()
            val first = minOf(bytes, pcm.size - offset)
            input.get(pcm, offset, first)
            input.get(pcm, 0, bytes - first)
            frames += frameCount
        }
    }

    fun read(positionMs: Long, out: FloatArray): Boolean {
        if (!VintageSpectrumListeners.active) return false
        val sampleRate: Int
        val channelCount: Int
        val format: Encoding
        val generation: Any
        val windowStart: Long
        synchronized(lock) {
            if (rate == 0 || frames < PcmSpectrum.Window) return false
            val positionUs = positionMs * 1000L - originUs
            if (positionUs < 0L) return false
            val frame = positionUs * rate / 1_000_000L
            windowStart = frame / PcmSpectrum.Window * PcmSpectrum.Window
            val frameBytes = channels * encoding.bytes
            val oldest = (frames - pcm.size / frameBytes).coerceAtLeast(0L)
            if (windowStart < oldest || windowStart + PcmSpectrum.Window > frames) return false
            val length = PcmSpectrum.Window * frameBytes
            if (window.capacity() != length) window = ByteBuffer.allocate(length)
            window.order(order)
            val offset = (windowStart * frameBytes % pcm.size).toInt()
            val first = minOf(length, pcm.size - offset)
            pcm.copyInto(window.array(), 0, offset, offset + first)
            pcm.copyInto(window.array(), first, 0, length - first)
            sampleRate = rate
            channelCount = channels
            format = encoding
            generation = continuity
        }

        if (spectrumRate != sampleRate) {
            spectrum.configure(sampleRate)
            spectrumRate = sampleRate
        }
        spectrum.forget()
        var offset = 0
        repeat(PcmSpectrum.Window) { frame ->
            var left = 0f
            var right = 0f
            repeat(channelCount) { channel ->
                val value = format.sample(window, offset)
                if (channel % 2 == 0) left += value else right += value
                offset += format.bytes
            }
            left /= (channelCount + 1) / 2
            if (channelCount > 1) right /= channelCount / 2 else right = left
            spectrum.accept(left, right, 0L, frame.toLong())
        }
        return spectrum.read(0, out) && generation === continuity && VintageSpectrumListeners.active
    }

    private companion object {
        const val MaxBytes = 3 * 1024 * 1024
    }
}
