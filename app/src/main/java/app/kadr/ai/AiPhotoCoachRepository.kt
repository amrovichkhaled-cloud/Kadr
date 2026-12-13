package app.kadr.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import app.kadr.imaging.PhotoPostProcessor
import app.kadr.model.AiCritique
import app.kadr.model.StudioRecipeSuggestion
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiPhotoCoach"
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
    "deadline exceeded"
)

class AiPhotoCoachRepository {

    private val critiqueSchema = Schema.obj(
        properties = mapOf(
            "overallScore" to Schema.integer(description = "Artistic & technical photography score from 1 to 10"),
            "headline" to Schema.string(description = "One concise headline summarizing the shot"),
            "strengths" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 specific strengths about framing, lighting, or subject"
            ),
            "improvements" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 actionable improvements for framing, angle, or exposure"
            ),
            "suggestedPrinciples" to Schema.array(
                items = Schema.string(),
                description = "1 to 2 composition principles or camera angles that fit this scene"
            ),
            "studioHint" to Schema.string(description = "Brief advice on how to enhance this photo in Studio"),
            "recipe" to Schema.obj(
                properties = mapOf(
                    "wb" to Schema.boolean(),
                    "defringe" to Schema.boolean(),
                    "harmony" to Schema.boolean(),
                    "clarity" to Schema.boolean(),
                    "lift" to Schema.boolean(),
                    "rolloff" to Schema.boolean()
                )
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = critiqueSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzePhoto(
        context: Context,
        uri: Uri,
        isEnglish: Boolean,
        onStreamChunk: (String) -> Unit
    ): AiCritique {
        val bmp = withContext(Dispatchers.IO) {
            PhotoPostProcessor.loadUpright(context, uri, 1024)
        } ?: throw IllegalStateException("Unable to decode photo for analysis.")

        try {
            withContext(Dispatchers.IO) {
                com.google.android.gms.tasks.Tasks.await(
                    com.google.firebase.appcheck.FirebaseAppCheck.getInstance().getAppCheckToken(true),
                    8,
                    java.util.concurrent.TimeUnit.SECONDS
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "App Check refresh warning: ${e.message}")
        }

        try {
            val langInstruction = if (isEnglish) {
                "Respond in clear, friendly everyday English that any phone photographer can easily apply."
            } else {
                "اكتب التحليل بلغة عربية بسيطة وسلسة ومفهومة لأي مستخدم عادي بدون تعقيد أو مصطلحات تقنية صعبة."
            }
            val prompt = content {
                image(bmp)
                text(
                    """
                    You are Kadr's expert photography coach. Analyze this photograph constructively in terms of composition, lighting, exposure, focus, and visual storytelling.
                    $langInstruction
                    For 'recipe', choose the ideal post-processing booleans for this image:
                    - wb: auto white balance correction
                    - defringe: remove chromatic aberration
                    - harmony: color harmony and skin-tone protection
                    - clarity: multi-scale local contrast and detail
                    - lift: lift deep shadows (helpful for dark/backlit shots)
                    - rolloff: highlight & saturation rolloff protection
                    """.trimIndent()
                )
            }

            val jsonText = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onStreamChunk(sb.toString())
                    }
                }
                sb.toString()
            }

            if (jsonText.isBlank()) {
                throw IllegalStateException("EMPTY_RESPONSE")
            }

            return parseCritique(jsonText)
        } finally {
            bmp.recycle()
        }
    }

    private fun parseCritique(rawJson: String): AiCritique {
        val obj = JSONObject(rawJson)
        val score = obj.optInt("overallScore", 7).coerceIn(1, 10)
        val headline = obj.optString("headline")
        val strengthsArr = obj.optJSONArray("strengths")
        val strengths = buildList {
            if (strengthsArr != null) {
                for (i in 0 until strengthsArr.length()) {
                    strengthsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val impArr = obj.optJSONArray("improvements")
        val improvements = buildList {
            if (impArr != null) {
                for (i in 0 until impArr.length()) {
                    impArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val prinArr = obj.optJSONArray("suggestedPrinciples")
        val principles = buildList {
            if (prinArr != null) {
                for (i in 0 until prinArr.length()) {
                    prinArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val studioHint = obj.optString("studioHint")
        val rObj = obj.optJSONObject("recipe")
        val recipe = if (rObj != null) {
            StudioRecipeSuggestion(
                wb = rObj.optBoolean("wb", true),
                defringe = rObj.optBoolean("defringe", true),
                harmony = rObj.optBoolean("harmony", true),
                clarity = rObj.optBoolean("clarity", true),
                lift = rObj.optBoolean("lift", true),
                rolloff = rObj.optBoolean("rolloff", true)
            )
        } else {
            StudioRecipeSuggestion()
        }
        return AiCritique(
            overallScore = score,
            headline = headline,
            strengths = strengths,
            improvements = improvements,
            suggestedPrinciples = principles,
            studioHint = studioHint,
            recipe = recipe
        )
    }
}
