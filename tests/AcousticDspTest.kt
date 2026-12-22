package com.bluemic.pa

import kotlin.math.*

fun main() {
    val rate = 48000
    val random = java.util.Random(42)

    // 1. Speech-like modulated bursts delayed by non-10ms-aligned 253 ms (12,144 samples), auto delay search
    val totalSamples = rate * 2 // 2 seconds
    val src = ShortArray(totalSamples) { i ->
        val t = i.toDouble() / rate
        // Alternating 150 ms speech-like burst + 100 ms quiet gap
        val env = if (((t * 1000.0) % 250.0) < 150.0) (0.3 + 0.7 * abs(sin(2.0 * PI * 3.5 * t))) else 0.02
        val carrier = (random.nextDouble() * 2.0 - 1.0) * 14000.0 * env
        carrier.toInt().coerceIn(-32768, 32767).toShort()
    }
    val delaySamples = 253 * rate / 1000 // 12,144 samples (253 ms, intentionally NOT a multiple of 10 ms)
    val dsp = AcousticDsp(rate)
    var echoBefore = 0.0
    var echoAfter = 0.0
    var pos = 0
    while (pos + 480 <= totalSamples) {
        val refChunk = src.copyOfRange(pos, pos + 480)
        // Mic receives delayed echo (0.5x) after 253 ms; before that, silence
        val micChunk = ShortArray(480) { j ->
            val idx = pos + j - delaySamples
            if (idx >= 0) (src[idx] * 0.5f).toInt().toShort() else 0
        }
        val measureWindow = pos >= rate // second half after correlation converges
        if (measureWindow) echoBefore += micChunk.sumOf { it.toDouble() * it.toDouble() }
        dsp.process(micChunk, 480, suppress = true, protect = false, noiseGate = false, manualDelay = 0)
        if (measureWindow) echoAfter += micChunk.sumOf { it.toDouble() * it.toDouble() }
        dsp.reference(refChunk, 0, 480)
        pos += 480
    }
    val reductionDb = 10.0 * log10((echoBefore + 1.0) / (echoAfter + 1.0))
    check(dsp.delayMs in 240..260) { "Expected auto delay near 250 ms, got ${dsp.delayMs} ms" }
    check(dsp.correlation >= 0.80f) { "Expected envelope correlation >= 0.80, got ${dsp.correlation}" }
    check(reductionDb >= 6.0) { "Expected echo reduction >= 6 dB, got $reductionDb dB" }
    check(!dsp.trip) { "Should not trip when protect=false" }

    // 2. Small non-blocking chunk test (96 samples/call, R4-03 regression) + sustained feedback trip
    val dspSmall = AcousticDsp(rate)
    val longSamples = rate * 4
    val loopSrc = ShortArray(longSamples) { i ->
        val t = i.toDouble() / rate
        val env = 0.25 + 0.75 * abs(sin(2.0 * PI * 4.0 * t))
        ((random.nextDouble() * 2.0 - 1.0) * 14000.0 * env).toInt().coerceIn(-32768, 32767).toShort()
    }
    var p2 = 0
    while (p2 + 96 <= longSamples && !dspSmall.trip) {
        val refChunk = loopSrc.copyOfRange(p2, p2 + 96)
        val micChunk = ShortArray(96) { j ->
            val idx = p2 + j - delaySamples
            if (idx >= 0) (loopSrc[idx] * 0.6f).toInt().toShort() else 0
        }
        dspSmall.process(micChunk, 96, suppress = false, protect = true, noiseGate = false, manualDelay = 0)
        dspSmall.reference(refChunk, 0, 96)
        p2 += 96
    }
    check(dspSmall.trip) { "Expected feedback protection trip on 96-sample chunks (attenuation=${dspSmall.attenuation})" }

    // 3. Bit-exact bypass check
    val bypass = AcousticDsp(rate)
    val y = shortArrayOf(-32768, 0, 32767)
    val copy = y.copyOf()
    bypass.process(y, 3, suppress = false, protect = false, noiseGate = false, manualDelay = 0)
    check(y.contentEquals(copy)) { "Bypass modified PCM samples" }

    println("PASS: non-aligned 253ms envelope echo (${String.format("%.1f", reductionDb)} dB, delay=${dsp.delayMs}ms, corr=${String.format("%.2f", dsp.correlation)}), 96-sample chunk trip, bit-exact bypass")
}
