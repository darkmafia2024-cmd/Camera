package com.example.ai

import android.graphics.RectF
import android.util.Log
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.example.camera.FaceOverlayBox
import com.example.camera.OfflineSceneAnalysis
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * 100% On-device Offline AI analysis engine:
 * - Real ML Kit Face Detection for live focus & Portrait framing
 * - Real Y-plane luminance histogram & dynamic range evaluation
 * - Scene classification (Low Light / Night, HDR Backlit, Portrait, Bright Daylight, Balanced)
 * - Automatic EV compensation recommendations
 */
class OfflineAiEngine {

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.10f)
            .build()
        FaceDetection.getClient(options)
    }

    private val isProcessing = AtomicBoolean(false)
    private var lastProcessedMs = 0L

    @OptIn(ExperimentalGetImage::class)
    fun analyzeFrame(
        imageProxy: ImageProxy,
        isFrontCamera: Boolean,
        onResult: (OfflineSceneAnalysis, List<FaceOverlayBox>) -> Unit
    ) {
        val now = System.currentTimeMillis()
        // Throttle analysis to ~5 FPS so Redmi 10 stays cool and preview stays silky 60fps
        if (now - lastProcessedMs < 200L || !isProcessing.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        lastProcessedMs = now

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            isProcessing.set(false)
            imageProxy.close()
            return
        }

        // Compute fast Y-plane luminance histogram directly from ImageProxy
        val histResult = runCatching { computeYPlaneStats(imageProxy) }
            .getOrElse { HistogramStats(0.5f, 0.5f, 0f, 0f, List(24) { 0f }) }

        val rotationDeg = imageProxy.imageInfo.rotationDegrees
        val rotatedW = if (rotationDeg == 90 || rotationDeg == 270) imageProxy.height else imageProxy.width
        val rotatedH = if (rotationDeg == 90 || rotationDeg == 270) imageProxy.width else imageProxy.height

        val inputImage = InputImage.fromMediaImage(mediaImage, rotationDeg)
        faceDetector.process(inputImage)
            .addOnSuccessListener { faces ->
                val boxes = faces.map { face ->
                    val b = face.boundingBox
                    var left = (b.left.toFloat() / rotatedW).coerceIn(0f, 1f)
                    val top = (b.top.toFloat() / rotatedH).coerceIn(0f, 1f)
                    var right = (b.right.toFloat() / rotatedW).coerceIn(0f, 1f)
                    val bottom = (b.bottom.toFloat() / rotatedH).coerceIn(0f, 1f)
                    if (isFrontCamera) {
                        val tmpLeft = 1f - right
                        val tmpRight = 1f - left
                        left = tmpLeft
                        right = tmpRight
                    }
                    FaceOverlayBox(
                        normalizedRect = RectF(left, top, right, bottom),
                        trackingId = face.trackingId
                    )
                }

                val isLowLight = histResult.avgLum < 0.23f
                val isHighContrastHdr = histResult.darkFraction > 0.22f && histResult.brightFraction > 0.14f
                val faceCount = boxes.size

                val sceneLabel = when {
                    faceCount > 0 && isLowLight -> "Low-Light Portrait"
                    faceCount > 0 -> "Portrait"
                    isLowLight -> "Night Scene"
                    isHighContrastHdr -> "High Contrast HDR"
                    histResult.avgLum > 0.72f -> "Bright Daylight"
                    else -> "Balanced"
                }

                val suggestedEv = when {
                    histResult.avgLum < 0.18f -> 2
                    histResult.avgLum < 0.28f -> 1
                    histResult.avgLum > 0.78f -> -2
                    histResult.avgLum > 0.68f -> -1
                    else -> 0
                }

                val tip = when {
                    faceCount > 0 && isLowLight -> "Hold steady — Portrait Night boost ready"
                    faceCount > 0 -> "$faceCount face${if (faceCount > 1) "s" else ""} locked"
                    isLowLight -> "Switch to NIGHT for multi-frame capture"
                    isHighContrastHdr -> "Auto HDR+ active for highlights & shadows"
                    histResult.avgLum > 0.76f -> "Highlights bright — lowering EV helps"
                    else -> "Optimal exposure detected"
                }

                onResult(
                    OfflineSceneAnalysis(
                        sceneLabel = sceneLabel,
                        averageLuminance = histResult.avgLum,
                        dynamicRangeSpread = histResult.spread,
                        suggestedEvDelta = suggestedEv,
                        isLowLight = isLowLight,
                        isHighContrastHdr = isHighContrastHdr,
                        faceCount = faceCount,
                        histogramBins = histResult.bins,
                        tip = tip
                    ),
                    boxes
                )
            }
            .addOnFailureListener {
                Log.w(TAG, "Face detection skipped for frame", it)
            }
            .addOnCompleteListener {
                isProcessing.set(false)
                imageProxy.close()
            }
    }

    private data class HistogramStats(
        val avgLum: Float,
        val spread: Float,
        val darkFraction: Float,
        val brightFraction: Float,
        val bins: List<Float>
    )

    private fun computeYPlaneStats(imageProxy: ImageProxy): HistogramStats {
        val plane = imageProxy.planes[0]
        val buffer = plane.buffer
        buffer.rewind()
        val binCount = 24
        val hist = IntArray(binCount)
        var sum = 0L
        var dark = 0
        var bright = 0
        var samples = 0
        val step = 16 // Fast strided sampling for negligible CPU cost
        val limit = buffer.remaining()
        var idx = 0
        while (idx < limit) {
            val y = buffer.get(idx).toInt() and 0xFF
            sum += y
            if (y < 48) dark++
            if (y > 215) bright++
            val bin = (y * (binCount - 1) / 255).coerceIn(0, binCount - 1)
            hist[bin]++
            samples++
            idx += step
        }
        val safeSamples = samples.coerceAtLeast(1)
        val avg = (sum.toFloat() / (safeSamples * 255f)).coerceIn(0f, 1f)
        val darkFrac = dark.toFloat() / safeSamples
        val brightFrac = bright.toFloat() / safeSamples
        val maxBin = (hist.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
        return HistogramStats(
            avgLum = avg,
            spread = (darkFrac + brightFrac).coerceIn(0f, 1f),
            darkFraction = darkFrac,
            brightFraction = brightFrac,
            bins = hist.map { (it / maxBin).coerceIn(0f, 1f) }
        )
    }

    fun close() {
        runCatching { faceDetector.close() }
    }

    companion object {
        private const val TAG = "OfflineAiEngine"
    }
}
