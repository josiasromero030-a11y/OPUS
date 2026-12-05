package app.podium.player.service

import java.util.concurrent.atomic.AtomicBoolean

/** A lease belongs to the visible Vintage instrument, independent of the modern visualizer. */
internal object VintageSpectrumListeners {
    @Volatile var epoch = 0L
        private set
    @Volatile var active = false
        private set
    private var listeners = 0

    @Synchronized
    fun listen(): AutoCloseable {
        if (listeners++ == 0) {
            epoch++
            active = true
        }
        val closed = AtomicBoolean()
        return AutoCloseable { if (closed.compareAndSet(false, true)) release() }
    }

    @Synchronized
    private fun release() {
        if (--listeners == 0) active = false
    }
}

/** One analyzer per sink, fed with the real channels and renderer timestamps before playback FX. */
internal class VintageSpectrumTap {
    private val spectrum = PcmSpectrum()
    @Volatile private var capturedEpoch = -1L
    @Volatile var continuity: Any = Any()
        private set
    private var rate = 0
    private var originUs = 0L
    private var frames = 0L

    fun clear() {
        capturedEpoch = -1L
        spectrum.forget()
        frames = 0
        continuity = Any()
    }

    fun offer(startUs: Long, sampleRate: Int, channels: Int, framesInBuffer: Int, sample: (Int) -> Float) {
        val epoch = VintageSpectrumListeners.epoch
        if (capturedEpoch != epoch || rate != sampleRate ||
            kotlin.math.abs(startUs - (originUs + frames * 1_000_000L / sampleRate)) > 3_000L
        ) {
            clear()
            originUs = startUs
            rate = sampleRate
            spectrum.configure(rate)
            capturedEpoch = epoch
        }
        var index = 0
        repeat(framesInBuffer) {
            var left = 0f
            var right = 0f
            for (channel in 0 until channels) {
                if (channel % 2 == 0) left += sample(index++) else right += sample(index++)
            }
            left /= (channels + 1) / 2
            if (channels > 1) right /= channels / 2 else right = left
            spectrum.accept(left, right, originUs, frames++)
        }
    }

    fun read(positionMs: Long, out: FloatArray): Boolean {
        val epoch = capturedEpoch
        return VintageSpectrumListeners.active && epoch == VintageSpectrumListeners.epoch &&
            spectrum.read(positionMs, out) && epoch == capturedEpoch && epoch == VintageSpectrumListeners.epoch
    }
}
