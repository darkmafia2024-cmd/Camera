package com.example.processing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import com.example.camera.ProcessingStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

enum class CropAspect(val label: String, val ratio: Float?) {
    ORIGINAL("Original", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    THREE_FOUR("3:4", 3f / 4f),
    SIXTEEN_NINE("16:9", 16f / 9f),
    NINE_SIXTEEN("9:16", 9f / 16f)
}

enum class EditorFilterPreset(val label: String, val style: ProcessingStyle?) {
    NONE("Original", null),
    HYBRID("Hybrid", ProcessingStyle.HYBRID_AUTO),
    PIXEL("Pixel", ProcessingStyle.PIXEL_NATURAL),
    IPHONE("iPhone", ProcessingStyle.IPHONE_NATURAL),
    CINEMATIC("Cinema", ProcessingStyle.CINEMATIC),
    VIBRANT("Vibrant", ProcessingStyle.VIBRANT),
    PORTRAIT("Portrait", ProcessingStyle.PORTRAIT_NATURAL)
}

data class PhotoEditParams(
    val brightness: Float = 0f,      // -1f..1f
    val contrast: Float = 0f,        // -1f..1f
    val saturation: Float = 0f,      // -1f..1f
    val temperature: Float = 0f,     // -1f (cool)..1f (warm)
    val tint: Float = 0f,            // -1f (green)..1f (magenta)
    val sharpness: Float = 0f,       // 0f..1f
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val portraitBlur: Float = 0f,    // 0f..1f
    val rotationDegrees: Int = 0,    // 0, 90, 180, 270
    val cropAspect: CropAspect = CropAspect.ORIGINAL,
    val filterPreset: EditorFilterPreset = EditorFilterPreset.NONE
) {
    fun isIdentity(): Boolean =
        abs(brightness) < 0.005f &&
            abs(contrast) < 0.005f &&
            abs(saturation) < 0.005f &&
            abs(temperature) < 0.005f &&
            abs(tint) < 0.005f &&
            sharpness < 0.005f &&
            abs(highlights) < 0.005f &&
            abs(shadows) < 0.005f &&
            portraitBlur < 0.005f &&
            rotationDegrees % 360 == 0 &&
            cropAspect == CropAspect.ORIGINAL &&
            filterPreset == EditorFilterPreset.NONE
}

class PhotoEditorEngine(
    private val imageProcessor: ImageProcessingEngine = ImageProcessingEngine()
) {

    suspend fun render(source: Bitmap, params: PhotoEditParams): Bitmap =
        withContext(Dispatchers.Default) {
            var current = source.copy(Bitmap.Config.ARGB_8888, true)

            // 1. Rotate
            val rot = ((params.rotationDegrees % 360) + 360) % 360
            if (rot != 0) {
                val m = Matrix().apply { postRotate(rot.toFloat()) }
                val rotated = Bitmap.createBitmap(current, 0, 0, current.width, current.height, m, true)
                if (rotated !== current) current.recycle()
                current = rotated
            }

            // 2. Crop aspect ratio
            params.cropAspect.ratio?.let { targetRatio ->
                val cropped = ImageProcessingEngine.cropToAspect(current, targetRatio)
                if (cropped !== current) {
                    current.recycle()
                    current = cropped
                }
            }

            // 3. Filter preset
            params.filterPreset.style?.let { style ->
                val styled = imageProcessor.applyHybridPipeline(current, style)
                if (styled !== current) {
                    current.recycle()
                    current = styled
                }
            }

            // 4. Portrait bokeh blur (real ML Kit person segmentation)
            if (params.portraitBlur > 0.02f) {
                val (blurred, applied) = imageProcessor.applyPortraitBokeh(current, params.portraitBlur)
                if (applied && blurred !== current) {
                    current.recycle()
                    current = blurred
                }
            }

            // 5. Pixel-level color/tone adjustments
            val width = current.width
            val height = current.height
            val row = IntArray(width)
            val bShift = params.brightness * 0.28f
            val contrastFactor = 1f + params.contrast * 0.55f
            val satFactor = (1f + params.saturation * 0.75f).coerceAtLeast(0f)
            val tempShift = params.temperature * 0.14f
            val tintShift = params.tint * 0.10f

            for (y in 0 until height) {
                current.getPixels(row, 0, width, 0, y, width, 1)
                for (x in 0 until width) {
                    val p = row[x]
                    var r = ((p shr 16) and 0xFF) / 255f
                    var g = ((p shr 8) and 0xFF) / 255f
                    var b = (p and 0xFF) / 255f

                    // Brightness
                    r = (r + bShift).coerceIn(0f, 1f)
                    g = (g + bShift).coerceIn(0f, 1f)
                    b = (b + bShift).coerceIn(0f, 1f)

                    // Highlights & Shadows
                    val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val shadowMask = ((0.5f - lum) / 0.5f).coerceIn(0f, 1f)
                    val highlightMask = ((lum - 0.5f) / 0.5f).coerceIn(0f, 1f)
                    val toneShift = params.shadows * 0.26f * shadowMask * shadowMask +
                        params.highlights * 0.26f * highlightMask * highlightMask
                    r = (r + toneShift).coerceIn(0f, 1f)
                    g = (g + toneShift).coerceIn(0f, 1f)
                    b = (b + toneShift).coerceIn(0f, 1f)

                    // Temperature (cool <-> warm) & Tint (green <-> magenta)
                    r = (r + tempShift + tintShift * 0.4f).coerceIn(0f, 1f)
                    g = (g - tintShift * 0.6f).coerceIn(0f, 1f)
                    b = (b - tempShift + tintShift * 0.4f).coerceIn(0f, 1f)

                    // Contrast
                    r = (((r - 0.5f) * contrastFactor) + 0.5f).coerceIn(0f, 1f)
                    g = (((g - 0.5f) * contrastFactor) + 0.5f).coerceIn(0f, 1f)
                    b = (((b - 0.5f) * contrastFactor) + 0.5f).coerceIn(0f, 1f)

                    // Saturation
                    val outLum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    r = (outLum + (r - outLum) * satFactor).coerceIn(0f, 1f)
                    g = (outLum + (g - outLum) * satFactor).coerceIn(0f, 1f)
                    b = (outLum + (b - outLum) * satFactor).coerceIn(0f, 1f)

                    row[x] = Color.argb(
                        255,
                        (r * 255f).roundToInt().coerceIn(0, 255),
                        (g * 255f).roundToInt().coerceIn(0, 255),
                        (b * 255f).roundToInt().coerceIn(0, 255)
                    )
                }
                current.setPixels(row, 0, width, 0, y, width, 1)
            }

            // 6. Sharpness unsharp mask
            if (params.sharpness > 0.02f) {
                val sharp = imageProcessor.applyUnsharpMask(current, params.sharpness * 0.85f)
                current.recycle()
                current = sharp
            }

            current
        }

    /**
     * Computes genuine on-device AI auto-enhancement parameters from the photo's histogram & color cast.
     */
    suspend fun computeAutoEnhance(source: Bitmap): PhotoEditParams =
        withContext(Dispatchers.Default) {
            val sample = ImageProcessingEngine.downscaleIfNeeded(source, 200)
            val w = sample.width
            val h = sample.height
            val row = IntArray(w)
            var sumR = 0.0
            var sumG = 0.0
            var sumB = 0.0
            var sumLum = 0.0
            var darkCount = 0
            var brightCount = 0
            val total = (w * h).coerceAtLeast(1)

            for (y in 0 until h) {
                sample.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) {
                    val p = row[x]
                    val r = ((p shr 16) and 0xFF) / 255.0
                    val g = ((p shr 8) and 0xFF) / 255.0
                    val b = (p and 0xFF) / 255.0
                    val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
                    sumR += r
                    sumG += g
                    sumB += b
                    sumLum += lum
                    if (lum < 0.20) darkCount++
                    if (lum > 0.85) brightCount++
                }
            }
            if (sample !== source) sample.recycle()

            val avgLum = (sumLum / total).toFloat()
            val avgR = (sumR / total).toFloat()
            val avgB = (sumB / total).toFloat()
            val darkFraction = darkCount.toFloat() / total
            val brightFraction = brightCount.toFloat() / total

            val targetLum = 0.48f
            val brightnessAdj = ((targetLum - avgLum) * 0.65f).coerceIn(-0.30f, 0.35f)
            val shadowsAdj = (darkFraction * 0.55f).coerceIn(0f, 0.45f)
            val highlightsAdj = -(brightFraction * 0.55f).coerceIn(0f, 0.40f)
            val wbDelta = ((avgB - avgR) * 0.5f).coerceIn(-0.22f, 0.22f)

            PhotoEditParams(
                brightness = brightnessAdj,
                contrast = 0.14f,
                saturation = 0.12f,
                temperature = wbDelta,
                sharpness = 0.18f,
                highlights = highlightsAdj,
                shadows = shadowsAdj,
                filterPreset = EditorFilterPreset.HYBRID
            )
        }
}
