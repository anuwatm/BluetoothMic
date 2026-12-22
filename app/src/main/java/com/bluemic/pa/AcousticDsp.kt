package com.bluemic.pa

import kotlin.math.*

/**
 * Experimental envelope-based echo/feedback suppressor.
 * Runs outside MicService lock with zero per-frame heap allocations.
 * Reference contains only accepted PCM writes (not acoustic playback).
 */
class AcousticDsp(private val rate: Int = 48000) {
    private val blockSamples = (rate / 100).coerceAtLeast(1) // 10 ms = 480 samples at 48 kHz
    private val historyBlocks = 200 // 2000 ms of 10 ms RMS envelope history
    private val corrWindow = 25 // 250 ms correlation window
    private val refEnv = FloatArray(historyBlocks)
    private val micEnv = FloatArray(historyBlocks)

    private var refSqSum = 0.0
    private var refCount = 0
    private var refBlocks = 0L

    private var micSqSum = 0.0
    private var micCount = 0
    private var micBlocks = 0L

    private var smoothEchoGain = 0f
    private var suppressGain = 1f
    private var gate = 1f
    private var protection = 1f
    private var correlatedMs = 0
    private var sustainedLoopMs = 0
    private var selectedDelay = 250

    var correlation = 0f; private set
    var delayMs = 250; private set
    var attenuation = 1f; private set
    var trip = false; private set

    fun reference(pcm: ShortArray, offset: Int, count: Int) {
        for (i in offset until offset + count) {
            val s = pcm[i].toDouble()
            refSqSum += s * s
            refCount++
            if (refCount >= blockSamples) {
                refEnv[(refBlocks % historyBlocks).toInt()] = sqrt(refSqSum / refCount).toFloat()
                refBlocks++
                refSqSum = 0.0
                refCount = 0
            }
        }
    }

    private fun refAt(blockIndex: Long): Float =
        if (blockIndex < 0 || blockIndex >= refBlocks || refBlocks - blockIndex > historyBlocks) 0f
        else refEnv[(blockIndex % historyBlocks).toInt()]

    private fun micAt(blockIndex: Long): Float =
        if (blockIndex < 0 || blockIndex >= micBlocks || micBlocks - blockIndex > historyBlocks) 0f
        else micEnv[(blockIndex % historyBlocks).toInt()]

    private fun evaluateBlock(blockRms: Float, suppress: Boolean, protect: Boolean) {
        val currentIdx = micBlocks - 1
        var best = 0f
        var bestGain = 0f
        var bestDelay = selectedDelay

        if ((suppress || protect) && micBlocks >= corrWindow && refBlocks >= corrWindow) {
            val minLag = if (selectedManualDelay > 0) (selectedManualDelay / 10).coerceIn(5, 100) else 5
            val maxLag = if (selectedManualDelay > 0) minLag else 100

            // Compute mic window mean once
            var sumX = 0.0
            for (k in 0 until corrWindow) sumX += micAt(currentIdx - k).toDouble()
            val meanX = sumX / corrWindow
            var varX = 0.0
            for (k in 0 until corrWindow) {
                val dx = micAt(currentIdx - k).toDouble() - meanX
                varX += dx * dx
            }

            if (varX > 2500.0) {
                var lag = minLag
                while (lag <= maxLag) {
                    var sumY = 0.0
                    for (k in 0 until corrWindow) sumY += refAt(currentIdx - k - lag).toDouble()
                    val meanY = sumY / corrWindow
                    var cov = 0.0
                    var varY = 0.0
                    var xyRaw = 0.0
                    var yyRaw = 0.0
                    for (k in 0 until corrWindow) {
                        val x = micAt(currentIdx - k).toDouble()
                        val y = refAt(currentIdx - k - lag).toDouble()
                        val dx = x - meanX
                        val dy = y - meanY
                        cov += dx * dy
                        varY += dy * dy
                        xyRaw += x * y
                        yyRaw += y * y
                    }
                    if (varY > 1000.0 && cov > 0.0) {
                        val r = (cov / sqrt(varX * varY)).toFloat()
                        if (r > best) {
                            best = r
                            bestDelay = lag * 10
                            bestGain = if (yyRaw > 1.0) (xyRaw / yyRaw).toFloat().coerceIn(0f, 4f) else 0f
                        }
                    }
                    lag++
                }
            }
        }

        correlation = best
        delayMs = bestDelay

        val refDelayed = refAt(currentIdx - (bestDelay / 10).toLong())
        val echoDetected = best >= 0.72f && blockRms >= 150f && refDelayed >= 100f
        if (echoDetected) {
            if (selectedDelay != bestDelay) smoothEchoGain = bestGain
            else smoothEchoGain = 0.7f * smoothEchoGain + 0.3f * bestGain
            selectedDelay = bestDelay
            correlatedMs = (correlatedMs + 10).coerceAtMost(3000)
        } else {
            smoothEchoGain *= 0.9f
            correlatedMs = (correlatedMs - 20).coerceAtLeast(0)
        }

        // Sustained tonal howl / continuous loop guard (when steady tone has low envelope variance)
        if (protect && blockRms >= 3500f && refDelayed >= 1200f) {
            sustainedLoopMs = (sustainedLoopMs + 10).coerceAtMost(3000)
        } else {
            sustainedLoopMs = (sustainedLoopMs - 20).coerceAtLeast(0)
        }

        val loopActiveMs = max(correlatedMs, sustainedLoopMs)
        if (protect) {
            if (loopActiveMs >= 200) {
                protection = (protection - 0.03f).coerceAtLeast(0.15f)
            } else if (loopActiveMs == 0) {
                protection = (protection + 0.01f).coerceAtMost(1f)
            }
            if (loopActiveMs >= 2000 && protection <= 0.2f) trip = true
        } else {
            protection = 1f
        }

        // Envelope-based echo suppression with double-talk preservation
        val targetSuppress = if (suppress && echoDetected) {
            val estEcho = smoothEchoGain * refDelayed
            if (blockRms <= estEcho * 1.35f) 0.15f else 1f
        } else 1f
        val coeff = if (targetSuppress < suppressGain) 0.5f else 0.08f
        suppressGain += (targetSuppress - suppressGain) * coeff
        attenuation = (protection * suppressGain).coerceIn(0.05f, 1f)
    }

    private var selectedManualDelay = 0

    fun process(
        pcm: ShortArray,
        n: Int,
        suppress: Boolean,
        protect: Boolean,
        noiseGate: Boolean,
        manualDelay: Int
    ) {
        if (n <= 0) return
        selectedManualDelay = manualDelay
        val bypass = !suppress && !protect && !noiseGate

        if (bypass) {
            // Still advance mic envelope history without modifying PCM (bit-exact bypass)
            for (i in 0 until n) {
                val s = pcm[i].toDouble()
                micSqSum += s * s
                micCount++
                if (micCount >= blockSamples) {
                    micEnv[(micBlocks % historyBlocks).toInt()] = sqrt(micSqSum / micCount).toFloat()
                    micBlocks++
                    micSqSum = 0.0
                    micCount = 0
                }
            }
            correlation = 0f
            protection = 1f
            suppressGain = 1f
            gate = 1f
            attenuation = 1f
            return
        }

        var energy = 0.0
        for (i in 0 until n) {
            val s = pcm[i].toDouble()
            energy += s * s
            micSqSum += s * s
            micCount++
            if (micCount >= blockSamples) {
                val blockRms = sqrt(micSqSum / micCount).toFloat()
                micEnv[(micBlocks % historyBlocks).toInt()] = blockRms
                micBlocks++
                micSqSum = 0.0
                micCount = 0
                evaluateBlock(blockRms, suppress, protect)
            }
        }

        val targetGate = if (noiseGate && sqrt(energy / n) < 180.0) 0.15f else 1f
        val combined = protection * suppressGain
        for (i in 0 until n) {
            gate += (targetGate - gate) * if (targetGate > gate) 0.02f else 0.0003f
            val y = pcm[i] * gate * combined
            pcm[i] = y.toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    fun clear() {
        refEnv.fill(0f)
        micEnv.fill(0f)
        refSqSum = 0.0; refCount = 0; refBlocks = 0L
        micSqSum = 0.0; micCount = 0; micBlocks = 0L
        smoothEchoGain = 0f; suppressGain = 1f; gate = 1f; protection = 1f
        correlatedMs = 0; sustainedLoopMs = 0
        correlation = 0f; attenuation = 1f; trip = false
    }
}
