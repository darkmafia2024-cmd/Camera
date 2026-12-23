package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.camera.OnlineAiSuggestion
import com.example.processing.ImageProcessingEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "OnlineAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Optional Online AI cloud-based scene analysis and photography coach powered by Firebase AI Logic.
 * Only invoked when the user has explicitly enabled Online AI and given consent.
 * Never fakes AI results — propagates real errors transparently.
 */
class OnlineAiEngine {

    private val suggestionSchema = Schema.obj(
        properties = mapOf(
            "sceneTitle" to Schema.string(description = "Short 2-4 word scene description"),
            "lightingAssessment" to Schema.string(description = "Concise lighting and dynamic range evaluation"),
            "recommendedMode" to Schema.string(description = "Best camera mode: PHOTO, PORTRAIT, NIGHT, PRO, or PANORAMA"),
            "recommendedStyle" to Schema.string(description = "Best processing style: Hybrid Auto, Pixel Natural, iPhone Natural, Cinematic, Vibrant, or Portrait Natural"),
            "compositionTips" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 crisp, actionable photography tips tailored to this exact frame"
            ),
            "proSettingsHint" to Schema.string(description = "Brief suggested EV, ISO, or shutter speed hint")
        )
    )

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = suggestionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        // gemini-4-hydrogen requires ThinkingLevel.LOW (MINIMAL returns HTTP 400).
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzePhotoForSuggestions(bitmap: Bitmap): Result<OnlineAiSuggestion> {
        // Resize cleanly so inline media is compact (< 300KB, well under 20MB limit)
        val scaled = ImageProcessingEngine.downscaleIfNeeded(bitmap, 896)
        return try {
            val promptContent = content {
                image(scaled)
                text(
                    "Act as a computational photographer analyzing this smartphone camera image. " +
                        "Evaluate exposure, dynamic range, white balance, subject framing, and noise. " +
                        "Give practical, concise shooting and processing advice tailored specifically to this image."
                )
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Online AI returned an empty response."))
            }

            val json = JSONObject(jsonString)
            val tipsArray = json.optJSONArray("compositionTips")
            val tips = buildList {
                if (tipsArray != null) {
                    for (i in 0 until tipsArray.length()) {
                        add(tipsArray.getString(i))
                    }
                }
            }

            Result.success(
                OnlineAiSuggestion(
                    sceneTitle = json.optString("sceneTitle", "Scene Analysis"),
                    lightingAssessment = json.optString("lightingAssessment", ""),
                    recommendedMode = json.optString("recommendedMode", "PHOTO"),
                    recommendedStyle = json.optString("recommendedStyle", "Hybrid Auto"),
                    compositionTips = tips,
                    proSettingsHint = json.optString("proSettingsHint", "")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Online AI timed out after fallback", e)
            Result.failure(IllegalStateException("Online AI analysis timed out. Check your connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Online AI analysis failed", e)
            Result.failure(e)
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }
}
