package com.example.processing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.util.Log
import com.example.camera.ProcessingStyle
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Genuine computational photography pipeline implementing:
 * - Multi-frame Mertens-style HDR+ / Night Sight exposure fusion
 * - Edge-preserving spatial noise reduction
 * - Natural highlight recovery, shadow lift & skin-tone-aware color grading
 * - 6 calibrated Pixel + iPhone hybrid processing styles
 * - Real on-device ML Kit Selfie Segmentation Portrait bokeh blur
 * - Overlapping horizontal panorama strip blending
 */
class ImageProcessingEngine {

    private val segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(options)
    }

    /**
     * Merges multiple captured frames using exposure-well-exposedness Gaussian weighting
     * so highlights retain detail from darker frames and shadows gain SNR from brighter frames.
     */
    suspend fun mergeHdrFrames(
        frames: List<Bitmap>,
        isNightMode: Boolean = false
    ): Bitmap = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) error("No frames to merge")
        if (frames.size == 1) return@withContext frames.first()

        val base = frames.first()
        val width = base.width
        val height = base.height
        val count = width * height

        val sumR = FloatArray(count)
        val sumG = FloatArray(count)
        val sumB = FloatArray(count)
        val sumW = FloatArray(count)

        val rowPixels = IntArray(width)
        val targetMid = if (isNightMode) 0.44f else 0.50f
        val sigmaSq2 = if (isNightMode) 0.14f else 0.10f

        for (frameIdx in frames.indices) {
            val frame = if (frames[frameIdx].width == width && frames[frameIdx].height == height) {
                frames[frameIdx]
            } else {
                Bitmap.createScaledBitmap(frames[frameIdx], width, height, true)
            }

            for (y in 0 until height) {
                frame.getPixels(rowPixels, 0, width, 0, y, width, 1)
                val rowOffset = y * width
                for (x in 0 until width) {
                    val p = rowPixels[x]
                    val r = ((p shr 16) and 0xFF) / 255f
                    val g = ((p shr 8) and 0xFF) / 255f
                    val b = (p and 0xFF) / 255f

                    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val diff = lum - targetMid
                    // Well-exposedness Gaussian weight + subtle shadow boost for Night Sight
                    var weight = exp(-(diff * diff) / sigmaSq2) + 0.04f
                    if (isNightMode && lum > 0.03f && lum < 0.35f) {
                        weight *= 1.35f
                    }

                    val idx = rowOffset + x
                    sumR[idx] += r * weight
                    sumG[idx] += g * weight
                    sumB[idx] += b * weight
                    sumW[idx] += weight
                }
            }
            if (frame !== frames[frameIdx]) {
                frame.recycle()
            }
        }

        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val idx = rowOffset + x
                val invW = if (sumW[idx] > 0f) 1f / sumW[idx] else 1f
                val r = (sumR[idx] * invW).coerceIn(0f, 1f)
                val g = (sumG[idx] * invW).coerceIn(0f, 1f)
                val b = (sumB[idx] * invW).coerceIn(0f, 1f)
                rowPixels[x] = Color.argb(
                    255,
                    (r * 255f).roundToInt().coerceIn(0, 255),
                    (g * 255f).roundToInt().coerceIn(0, 255),
                    (b * 255f).roundToInt().coerceIn(0, 255)
                )
            }
            out.setPixels(rowPixels, 0, width, 0, y, width, 1)
        }
        out
    }

    /**
     * Applies the Pixel + iPhone hybrid processing pipeline tuned by selected style,
     * with optional low-light noise reduction and highlight/shadow balancing.
     */
    suspend fun applyHybridPipeline(
        source: Bitmap,
        style: ProcessingStyle,
        applyDenoise: Boolean = false,
        shadowLift: Float = 0f,
        highlightCompress: Float = 0f
    ): Bitmap = withContext(Dispatchers.Default) {
        val working = if (applyDenoise) {
            fastEdgePreservingDenoise(source, threshold = 22)
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val width = working.width
        val height = working.height
        val row = IntArray(width)

        val params = styleParams(style)
        val effectiveShadowLift = params.shadowLift + shadowLift
        val effectiveHighlightCompress = params.highlightCompress + highlightCompress

        for (y in 0 until height) {
            working.getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val p = row[x]
                var r = ((p shr 16) and 0xFF) / 255f
                var g = ((p shr 8) and 0xFF) / 255f
                var b = (p and 0xFF) / 255f

                // 1. White balance / temperature warmth tint
                r = (r * params.rGain).coerceIn(0f, 1f)
                g = (g * params.gGain).coerceIn(0f, 1f)
                b = (b * params.bGain).coerceIn(0f, 1f)

                // 2. Shadow lift & highlight roll-off (realistic HDR without halos)
                val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val shadowMask = ((0.55f - lum) / 0.55f).coerceIn(0f, 1f)
                val highlightMask = ((lum - 0.52f) / 0.48f).coerceIn(0f, 1f)
                val toneGain = 1f + effectiveShadowLift * shadowMask * shadowMask -
                    effectiveHighlightCompress * highlightMask * highlightMask

                r = (r * toneGain).coerceIn(0f, 1f)
                g = (g * toneGain).coerceIn(0f, 1f)
                b = (b * toneGain).coerceIn(0f, 1f)

                // 3. Soft S-curve contrast around neutral midpoint
                r = applyContrastCurve(r, params.contrast)
                g = applyContrastCurve(g, params.contrast)
                b = applyContrastCurve(b, params.contrast)

                // 4. Skin-tone-aware saturation boost
                val outLum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val isLikelySkin = r > g && g > b && (r - b) in 0.07f..0.48f && lum in 0.20f..0.88f
                val sat = if (isLikelySkin) {
                    1f + (params.saturation - 1f) * 0.45f
                } else {
                    params.saturation
                }
                r = (outLum + (r - outLum) * sat).coerceIn(0f, 1f)
                g = (outLum + (g - outLum) * sat).coerceIn(0f, 1f)
                b = (outLum + (b - outLum) * sat).coerceIn(0f, 1f)

                // 5. Cinematic subtle split-tone when requested
                if (style == ProcessingStyle.CINEMATIC) {
                    val sW = (1f - outLum).coerceIn(0f, 1f) * 0.035f
                    val hW = outLum.coerceIn(0f, 1f) * 0.03f
                    r = (r - sW * 0.6f + hW * 1.1f).coerceIn(0f, 1f)
                    g = (g + sW * 0.25f + hW * 0.2f).coerceIn(0f, 1f)
                    b = (b + sW * 0.9f - hW * 0.7f).coerceIn(0f, 1f)
                }

                row[x] = Color.argb(
                    255,
                    (r * 255f).roundToInt().coerceIn(0, 255),
                    (g * 255f).roundToInt().coerceIn(0, 255),
                    (b * 255f).roundToInt().coerceIn(0, 255)
                )
            }
            working.setPixels(row, 0, width, 0, y, width, 1)
        }

        // Subtle balanced sharpening (avoiding halos)
        val result = if (params.sharpenAmount > 0.02f) {
            val sharpened = applyUnsharpMask(working, params.sharpenAmount)
            working.recycle()
            sharpened
        } else {
            working
        }
        result
    }

    /**
     * Real on-device ML Kit Selfie Segmentation portrait bokeh blur.
     * Falls back cleanly to returning the unblurred original if no foreground subject is detected.
     */
    suspend fun applyPortraitBokeh(
        source: Bitmap,
        blurStrength: Float = 0.65f
    ): Pair<Bitmap, Boolean> = withContext(Dispatchers.Default) {
        if (blurStrength <= 0.02f) return@withContext (source to false)

        val maskData = runCatching { extractPersonMask(source) }
            .onFailure { Log.w(TAG, "Portrait segmentation unavailable", it) }
            .getOrNull() ?: return@withContext (source to false)

        val (maskBuffer, maskW, maskH) = maskData
        val width = source.width
        val height = source.height

        // Build blurred background using efficient downscale -> multi-pass box blur -> upscale
        val downScale = 4
        val smallW = (width / downScale).coerceAtLeast(16)
        val smallH = (height / downScale).coerceAtLeast(16)
        val downscaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val radius = (blurStrength * 9f).roundToInt().coerceIn(2, 12)
        val blurredSmall = boxBlur(downscaled, radius)
        if (blurredSmall !== downscaled) downscaled.recycle()
        val blurredFull = Bitmap.createScaledBitmap(blurredSmall, width, height, true)
        blurredSmall.recycle()

        // Blend sharp subject with blurred background via ML Kit confidence mask
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val srcRow = IntArray(width)
        val blurRow = IntArray(width)
        val outRow = IntArray(width)

        var foregroundPixels = 0
        maskBuffer.rewind()
        val floats = FloatArray(maskW * maskH)
        maskBuffer.asFloatBuffer().get(floats)

        for (y in 0 until height) {
            source.getPixels(srcRow, 0, width, 0, y, width, 1)
            blurredFull.getPixels(blurRow, 0, width, 0, y, width, 1)
            val my = (y * maskH / height).coerceIn(0, maskH - 1)
            val mRowOffset = my * maskW
            for (x in 0 until width) {
                val mx = (x * maskW / width).coerceIn(0, maskW - 1)
                val rawConf = floats[mRowOffset + mx]
                // Smooth feather transition around subject edges
                val alpha = ((rawConf - 0.32f) / 0.38f).coerceIn(0f, 1f)
                if (alpha > 0.6f) foregroundPixels++
                val inv = 1f - alpha

                val s = srcRow[x]
                val b = blurRow[x]
                val r = (((s shr 16) and 0xFF) * alpha + ((b shr 16) and 0xFF) * inv).roundToInt()
                val g = (((s shr 8) and 0xFF) * alpha + ((b shr 8) and 0xFF) * inv).roundToInt()
                val bl = ((s and 0xFF) * alpha + (b and 0xFF) * inv).roundToInt()
                outRow[x] = Color.argb(255, r.coerceIn(0, 255), g.coerceIn(0, 255), bl.coerceIn(0, 255))
            }
            out.setPixels(outRow, 0, width, 0, y, width, 1)
        }
        blurredFull.recycle()

        val hasMeaningfulSubject = foregroundPixels > (width * height * 0.03f)
        if (!hasMeaningfulSubject) {
            out.recycle()
            return@withContext (source to false)
        }
        out to true
    }

    /**
     * Stitches multiple captured horizontal panorama frames with smooth alpha feathering.
     */
    suspend fun stitchPanorama(frames: List<Bitmap>): Bitmap = withContext(Dispatchers.Default) {
        if (frames.isEmpty()) error("No panorama frames captured")
        if (frames.size == 1) return@withContext frames.first()

        val targetHeight = frames.minOf { it.height }.coerceAtMost(1440)
        val scaledFrames = frames.map { f ->
            val ratio = targetHeight.toFloat() / f.height.toFloat()
            val w = (f.width * ratio).roundToInt().coerceAtLeast(1)
            if (f.height == targetHeight) f else Bitmap.createScaledBitmap(f, w, targetHeight, true)
        }

        val overlapFraction = 0.28f
        var totalWidth = scaledFrames.first().width
        for (i in 1 until scaledFrames.size) {
            val overlapPx = (scaledFrames[i].width * overlapFraction).roundToInt()
            totalWidth += (scaledFrames[i].width - overlapPx).coerceAtLeast(1)
        }
        // Keep safe bitmap width on Redmi 10 RAM
        val maxPanoW = 4800
        val globalScale = if (totalWidth > maxPanoW) maxPanoW.toFloat() / totalWidth else 1f
        val outW = (totalWidth * globalScale).roundToInt().coerceAtLeast(1)
        val outH = (targetHeight * globalScale).roundToInt().coerceAtLeast(1)

        val result = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        var cursorX = 0f
        scaledFrames.forEachIndexed { idx, frame ->
            val drawW = frame.width * globalScale
            val drawH = frame.height * globalScale
            val overlapPx = drawW * overlapFraction

            if (idx == 0) {
                val matrix = Matrix().apply {
                    setScale(globalScale, globalScale)
                    postTranslate(0f, 0f)
                }
                canvas.drawBitmap(frame, matrix, paint)
                cursorX = drawW
            } else {
                val startX = (cursorX - overlapPx).coerceAtLeast(0f)
                val temp = Bitmap.createBitmap(
                    drawW.roundToInt().coerceAtLeast(1),
                    drawH.roundToInt().coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                val tCanvas = Canvas(temp)
                tCanvas.drawBitmap(
                    frame,
                    null,
                    android.graphics.RectF(0f, 0f, temp.width.toFloat(), temp.height.toFloat()),
                    paint
                )
                val maskPaint = Paint().apply {
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                    shader = LinearGradient(
                        0f, 0f, overlapPx.coerceAtLeast(1f), 0f,
                        Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP
                    )
                }
                tCanvas.drawRect(0f, 0f, temp.width.toFloat(), temp.height.toFloat(), maskPaint)
                canvas.drawBitmap(temp, startX, 0f, paint)
                temp.recycle()
                cursorX = startX + drawW
            }
        }

        scaledFrames.forEachIndexed { idx, f ->
            if (f !== frames[idx]) f.recycle()
        }
        result
    }

    private suspend fun extractPersonMask(bitmap: Bitmap): Triple<ByteBuffer, Int, Int>? =
        suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(bitmap, 0)
            segmenter.process(input)
                .addOnSuccessListener { mask ->
                    val dup = mask.buffer.duplicate()
                    cont.resume(Triple(dup, mask.width, mask.height))
                }
                .addOnFailureListener {
                    cont.resume(null)
                }
        }

    private fun fastEdgePreservingDenoise(source: Bitmap, threshold: Int): Bitmap {
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = src[idx]
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) {
                    dst[idx] = c
                    continue
                }
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF
                val cLum = (cr * 3 + cg * 6 + cb) / 10

                var sr = cr * 2
                var sg = cg * 2
                var sb = cb * 2
                var sw = 2

                val offsets = intArrayOf(-1, 1, -w, w)
                for (off in offsets) {
                    val np = src[idx + off]
                    val nr = (np shr 16) and 0xFF
                    val ng = (np shr 8) and 0xFF
                    val nb = np and 0xFF
                    val nLum = (nr * 3 + ng * 6 + nb) / 10
                    if (abs(nLum - cLum) < threshold) {
                        sr += nr
                        sg += ng
                        sb += nb
                        sw++
                    }
                }
                dst[idx] = Color.argb(255, sr / sw, sg / sw, sb / sw)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(dst, 0, w, 0, 0, w, h)
        return out
    }

    fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
        val w = source.width
        val h = source.height
        val blurred = boxBlur(source, 1)
        val srcRow = IntArray(w)
        val blurRow = IntArray(w)
        val outRow = IntArray(w)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        for (y in 0 until h) {
            source.getPixels(srcRow, 0, w, 0, y, w, 1)
            blurred.getPixels(blurRow, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                val s = srcRow[x]
                val b = blurRow[x]
                val sr = (s shr 16) and 0xFF
                val sg = (s shr 8) and 0xFF
                val sb = s and 0xFF
                val br = (b shr 16) and 0xFF
                val bg = (b shr 8) and 0xFF
                val bb = b and 0xFF
                outRow[x] = Color.argb(
                    255,
                    (sr + ((sr - br) * amount)).roundToInt().coerceIn(0, 255),
                    (sg + ((sg - bg) * amount)).roundToInt().coerceIn(0, 255),
                    (sb + ((sb - bb) * amount)).roundToInt().coerceIn(0, 255)
                )
            }
            out.setPixels(outRow, 0, w, 0, y, w, 1)
        }
        if (blurred !== source) blurred.recycle()
        return out
    }

    private fun boxBlur(source: Bitmap, radius: Int): Bitmap {
        if (radius <= 0) return source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val window = radius * 2 + 1

        // Horizontal pass
        for (y in 0 until h) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            val rowOff = y * w
            for (i in -radius..radius) {
                val px = pixels[rowOff + i.coerceIn(0, w - 1)]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                temp[rowOff + x] = Color.argb(255, rSum / window, gSum / window, bSum / window)
                val outX = (x - radius).coerceIn(0, w - 1)
                val inX = (x + radius + 1).coerceIn(0, w - 1)
                val pOut = pixels[rowOff + outX]
                val pIn = pixels[rowOff + inX]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (i in -radius..radius) {
                val px = temp[i.coerceIn(0, h - 1) * w + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until h) {
                pixels[y * w + x] = Color.argb(255, rSum / window, gSum / window, bSum / window)
                val outY = (y - radius).coerceIn(0, h - 1)
                val inY = (y + radius + 1).coerceIn(0, h - 1)
                val pOut = temp[outY * w + x]
                val pIn = temp[inY * w + x]
                rSum += ((pIn shr 16) and 0xFF) - ((pOut shr 16) and 0xFF)
                gSum += ((pIn shr 8) and 0xFF) - ((pOut shr 8) and 0xFF)
                bSum += (pIn and 0xFF) - (pOut and 0xFF)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyContrastCurve(v: Float, contrast: Float): Float {
        if (abs(contrast - 1f) < 0.01f) return v
        return (((v - 0.5f) * contrast) + 0.5f).coerceIn(0f, 1f)
    }

    private data class StyleParams(
        val rGain: Float,
        val gGain: Float,
        val bGain: Float,
        val contrast: Float,
        val saturation: Float,
        val shadowLift: Float,
        val highlightCompress: Float,
        val sharpenAmount: Float
    )

    private fun styleParams(style: ProcessingStyle): StyleParams = when (style) {
        ProcessingStyle.HYBRID_AUTO -> StyleParams(
            rGain = 1.02f, gGain = 1.00f, bGain = 0.99f,
            contrast = 1.08f, saturation = 1.06f,
            shadowLift = 0.14f, highlightCompress = 0.10f, sharpenAmount = 0.22f
        )
        ProcessingStyle.PIXEL_NATURAL -> StyleParams(
            rGain = 0.985f, gGain = 1.00f, bGain = 1.025f,
            contrast = 1.14f, saturation = 1.03f,
            shadowLift = 0.08f, highlightCompress = 0.14f, sharpenAmount = 0.28f
        )
        ProcessingStyle.IPHONE_NATURAL -> StyleParams(
            rGain = 1.035f, gGain = 1.01f, bGain = 0.965f,
            contrast = 1.04f, saturation = 1.05f,
            shadowLift = 0.18f, highlightCompress = 0.12f, sharpenAmount = 0.15f
        )
        ProcessingStyle.CINEMATIC -> StyleParams(
            rGain = 1.02f, gGain = 0.99f, bGain = 0.97f,
            contrast = 1.18f, saturation = 0.94f,
            shadowLift = 0.05f, highlightCompress = 0.16f, sharpenAmount = 0.18f
        )
        ProcessingStyle.VIBRANT -> StyleParams(
            rGain = 1.02f, gGain = 1.01f, bGain = 1.00f,
            contrast = 1.12f, saturation = 1.24f,
            shadowLift = 0.12f, highlightCompress = 0.08f, sharpenAmount = 0.24f
        )
        ProcessingStyle.PORTRAIT_NATURAL -> StyleParams(
            rGain = 1.03f, gGain = 1.005f, bGain = 0.975f,
            contrast = 1.03f, saturation = 1.02f,
            shadowLift = 0.16f, highlightCompress = 0.13f, sharpenAmount = 0.08f
        )
    }

    companion object {
        private const val TAG = "ImageProcessingEngine"

        fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
            val longest = max(bitmap.width, bitmap.height)
            if (longest <= maxDim) return bitmap
            val scale = maxDim.toFloat() / longest.toFloat()
            val nw = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
            val nh = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        }

        fun normalizeOrientation(bitmap: Bitmap, rotationDeg: Int, mirrorHorizontal: Boolean): Bitmap {
            if (rotationDeg == 0 && !mirrorHorizontal) return bitmap
            val matrix = Matrix().apply {
                if (rotationDeg != 0) postRotate(rotationDeg.toFloat())
                if (mirrorHorizontal) postScale(-1f, 1f)
            }
            val out = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (out !== bitmap) bitmap.recycle()
            return out
        }

        fun cropToAspect(bitmap: Bitmap, targetWidthOverHeight: Float): Bitmap {
            val w = bitmap.width
            val h = bitmap.height
            val currentRatio = w.toFloat() / h.toFloat()
            if (abs(currentRatio - targetWidthOverHeight) < 0.02f) return bitmap

            val cropW: Int
            val cropH: Int
            if (currentRatio > targetWidthOverHeight) {
                cropH = h
                cropW = (h * targetWidthOverHeight).roundToInt().coerceAtMost(w)
            } else {
                cropW = w
                cropH = (w / targetWidthOverHeight).roundToInt().coerceAtMost(h)
            }
            val startX = ((w - cropW) / 2).coerceAtLeast(0)
            val startY = ((h - cropH) / 2).coerceAtLeast(0)
            return Bitmap.createBitmap(bitmap, startX, startY, cropW, cropH)
        }

        fun computeLuminanceHistogram(bitmap: Bitmap, bins: Int = 32): List<Float> {
            val small = downscaleIfNeeded(bitmap, 160)
            val w = small.width
            val h = small.height
            val row = IntArray(w)
            val hist = IntArray(bins)
            for (y in 0 until h) {
                small.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val p = row[x]
                    val lum = (0.2126f * ((p shr 16) and 0xFF) +
                        0.7152f * ((p shr 8) and 0xFF) +
                        0.0722f * (p and 0xFF)) / 255f
                    val idx = (lum * (bins - 1)).roundToInt().coerceIn(0, bins - 1)
                    hist[idx]++
                }
            }
            if (small !== bitmap) small.recycle()
            val maxVal = (hist.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
            return hist.map { (it / maxVal).coerceIn(0f, 1f) }
        }
    }
}
