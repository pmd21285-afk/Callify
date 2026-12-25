package com.example.data

import org.webrtc.JavaI420Buffer
import org.webrtc.VideoFrame
import org.webrtc.VideoProcessor
import org.webrtc.VideoSink
import java.nio.ByteBuffer

enum class LiveCameraFilter(val id: String, val label: String) {
    ORIGINAL("original", "Original"),
    NATURAL_BEAUTY("beauty", "Beauty"),
    SMOOTH_SKIN("smooth", "Smooth"),
    WARM("warm", "Warm"),
    COOL("cool", "Cool")
}

data class CameraFilterState(
    val enabled: Boolean = false,
    val filter: LiveCameraFilter = LiveCameraFilter.ORIGINAL,
    val brightness: Float = 0f // -0.35f .. +0.35f
)

/**
 * Real-time CPU I420 YUV frame processor for WebRTC video calls.
 *
 * Works identically on Front & Back cameras and applies effects BEFORE encoding so both
 * the local preview and remote peer see the exact filtered video stream (zero paid SDKs).
 * Passes frames straight through untouched with zero CPU overhead when disabled / Original.
 */
class WebRtcVideoFilterProcessor : VideoProcessor {

    @Volatile
    private var sink: VideoSink? = null

    @Volatile
    var filterState: CameraFilterState = CameraFilterState()

    override fun setSink(sink: VideoSink?) {
        this.sink = sink
    }

    override fun onCapturerStarted(success: Boolean) {}

    override fun onCapturerStopped() {}

    override fun onFrameCaptured(frame: VideoFrame) {
        val target = sink ?: return
        val cfg = filterState
        val isNoOp = !cfg.enabled ||
            (cfg.filter == LiveCameraFilter.ORIGINAL && kotlin.math.abs(cfg.brightness) < 0.02f)

        if (isNoOp) {
            target.onFrame(frame)
            return
        }

        val i420 = try {
            frame.buffer.toI420()
        } catch (_: Exception) {
            null
        }
        if (i420 == null) {
            target.onFrame(frame)
            return
        }

        try {
            val out = applyI420Filter(i420, cfg.filter, cfg.brightness)
            val filteredFrame = VideoFrame(out, frame.rotation, frame.timestampNs)
            target.onFrame(filteredFrame)
            filteredFrame.release()
        } catch (_: Exception) {
            target.onFrame(frame)
        } finally {
            i420.release()
        }
    }

    private fun applyI420Filter(
        src: VideoFrame.I420Buffer,
        filter: LiveCameraFilter,
        brightness: Float
    ): JavaI420Buffer {
        val w = src.width
        val h = src.height
        val dst = JavaI420Buffer.allocate(w, h)

        val brightOffset = (brightness.coerceIn(-0.4f, 0.4f) * 65f).toInt()
        val lumaLift = when (filter) {
            LiveCameraFilter.NATURAL_BEAUTY -> 10 + brightOffset
            LiveCameraFilter.SMOOTH_SKIN -> 6 + brightOffset
            LiveCameraFilter.WARM -> 4 + brightOffset
            LiveCameraFilter.COOL -> 2 + brightOffset
            LiveCameraFilter.ORIGINAL -> brightOffset
        }

        // 1. Copy & process Y (luma) plane
        val srcY = src.dataY
        val dstY = dst.dataY
        val srcYStride = src.strideY
        val dstYStride = dst.strideY

        if (filter == LiveCameraFilter.SMOOTH_SKIN || filter == LiveCameraFilter.NATURAL_BEAUTY) {
            // Fast 3-tap horizontal smoothing blend for natural soft-skin look without lag
            val blendWeight = if (filter == LiveCameraFilter.SMOOTH_SKIN) 2 else 1
            val rowTmp = IntArray(w)
            for (row in 0 until h) {
                val sBase = row * srcYStride
                val dBase = row * dstYStride
                for (col in 0 until w) {
                    rowTmp[col] = srcY.get(sBase + col).toInt() and 0xFF
                }
                for (col in 0 until w) {
                    val c = rowTmp[col]
                    val smooth = if (col > 0 && col < w - 1) {
                        val l = rowTmp[col - 1]
                        val r = rowTmp[col + 1]
                        // Edge-preserving: only smooth gentle skin gradients, keep crisp hair/eyes
                        if (kotlin.math.abs(l - c) < 26 && kotlin.math.abs(r - c) < 26) {
                            ((c * 2) + ((l + r) / 2) * blendWeight) / (2 + blendWeight)
                        } else {
                            c
                        }
                    } else {
                        c
                    }
                    // Subtle S-curve glow for Natural Beauty
                    val finalY = if (filter == LiveCameraFilter.NATURAL_BEAUTY && smooth in 60..210) {
                        smooth + 4 + lumaLift
                    } else {
                        smooth + lumaLift
                    }
                    dstY.put(dBase + col, finalY.coerceIn(0, 255).toByte())
                }
            }
        } else {
            for (row in 0 until h) {
                val sBase = row * srcYStride
                val dBase = row * dstYStride
                for (col in 0 until w) {
                    val yVal = (srcY.get(sBase + col).toInt() and 0xFF) + lumaLift
                    dstY.put(dBase + col, yVal.coerceIn(0, 255).toByte())
                }
            }
        }

        // 2. Process U (Cb) & V (Cr) chroma planes for color tone presets
        val uShift = when (filter) {
            LiveCameraFilter.WARM -> -10
            LiveCameraFilter.COOL -> 11
            LiveCameraFilter.NATURAL_BEAUTY -> -2
            LiveCameraFilter.SMOOTH_SKIN -> -1
            LiveCameraFilter.ORIGINAL -> 0
        }
        val vShift = when (filter) {
            LiveCameraFilter.WARM -> 12
            LiveCameraFilter.COOL -> -10
            LiveCameraFilter.NATURAL_BEAUTY -> 6
            LiveCameraFilter.SMOOTH_SKIN -> 3
            LiveCameraFilter.ORIGINAL -> 0
        }

        val cw = (w + 1) / 2
        val ch = (h + 1) / 2
        processChromaPlane(src.dataU, src.strideU, dst.dataU, dst.strideU, cw, ch, uShift)
        processChromaPlane(src.dataV, src.strideV, dst.dataV, dst.strideV, cw, ch, vShift)

        return dst
    }

    private fun processChromaPlane(
        src: ByteBuffer,
        srcStride: Int,
        dst: ByteBuffer,
        dstStride: Int,
        cw: Int,
        ch: Int,
        shift: Int
    ) {
        if (shift == 0) {
            for (row in 0 until ch) {
                val sBase = row * srcStride
                val dBase = row * dstStride
                for (col in 0 until cw) {
                    dst.put(dBase + col, src.get(sBase + col))
                }
            }
        } else {
            for (row in 0 until ch) {
                val sBase = row * srcStride
                val dBase = row * dstStride
                for (col in 0 until cw) {
                    val v = (src.get(sBase + col).toInt() and 0xFF) + shift
                    dst.put(dBase + col, v.coerceIn(16, 240).toByte())
                }
            }
        }
    }
}

/**
 * Pure Kotlin helper for mapping WebRTC stats (RTT + packet loss) to network quality
 * and adaptive video encoder limits. Easily unit-testable without native libwebrtc.
 */
enum class CallNetworkQuality(val label: String) {
    GOOD("Good"),
    FAIR("Fair"),
    POOR("Poor"),
    UNKNOWN("Connecting")
}

data class CallNetworkStats(
    val quality: CallNetworkQuality = CallNetworkQuality.UNKNOWN,
    val rttMs: Int = 0,
    val packetLossPct: Int = 0,
    val targetMaxBitrateBps: Int = 900_000,
    val targetMaxFps: Int = 24
)

object AdaptiveCallQualityAdvisor {
    fun evaluate(rttMs: Int, packetLossPct: Int): CallNetworkStats {
        val safeRtt = rttMs.coerceAtLeast(0)
        val safeLoss = packetLossPct.coerceIn(0, 100)
        return when {
            safeLoss >= 10 || safeRtt >= 450 -> CallNetworkStats(
                quality = CallNetworkQuality.POOR,
                rttMs = safeRtt,
                packetLossPct = safeLoss,
                targetMaxBitrateBps = 220_000,
                targetMaxFps = 12
            )
            safeLoss >= 4 || safeRtt >= 220 -> CallNetworkStats(
                quality = CallNetworkQuality.FAIR,
                rttMs = safeRtt,
                packetLossPct = safeLoss,
                targetMaxBitrateBps = 500_000,
                targetMaxFps = 18
            )
            else -> CallNetworkStats(
                quality = CallNetworkQuality.GOOD,
                rttMs = safeRtt,
                packetLossPct = safeLoss,
                targetMaxBitrateBps = 1_100_000,
                targetMaxFps = 24
            )
        }
    }
}
