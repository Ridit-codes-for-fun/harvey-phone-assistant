package com.harvey.assistant.ai

import com.harvey.assistant.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Minimal REST client for the Gemini API free tier (generativelanguage.googleapis.com).
 *
 * Honest notes:
 * - Requires a free API key from https://ai.google.dev -- this project does not and cannot
 *   embed one for you.
 * - The free tier has a requests-per-minute and requests-per-day cap set by Google that
 *   changes over time and by model; this client does not hardcode a number because any
 *   number baked in here would go stale. It surfaces HTTP 429 as a clear "rate limited"
 *   error instead of pretending the call succeeded.
 * - This is a synchronous-style blocking call wrapped for use from a background thread/
 *   coroutine dispatcher by the caller -- it does not manage threading itself.
 */
class GeminiClient(
    private val apiKey: String = BuildConfig.GEMINI_API_KEY,
    private val model: String = "gemini-2.0-flash",
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val history = mutableListOf<Pair<String, String>>() // role to text, role = "user"|"model"

    sealed class Result {
        data class Success(val text: String) : Result()
        data class Error(val message: String) : Result()
    }

    /** Blocking network call -- run off the main thread. */
    fun ask(prompt: String, systemInstruction: String = DEFAULT_SYSTEM_INSTRUCTION): Result {
        if (apiKey.isBlank()) {
            return Result.Error(
                "No Gemini API key configured. Add GEMINI_API_KEY to local.properties."
            )
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val contents = JSONArray()
        for ((role, text) in history.takeLast(MAX_HISTORY_TURNS * 2)) {
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", text)))
            )
        }
        contents.put(
            JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        )

        val body = JSONObject()
            .put("contents", contents)
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.7)
                    .put("maxOutputTokens", 256)
            )

        val request = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@use when (response.code) {
                        429 -> Result.Error("Gemini free-tier rate limit hit. Try again shortly.")
                        401, 403 -> Result.Error("Gemini API key rejected -- check it's valid and enabled.")
                        else -> Result.Error("Gemini request failed (HTTP ${response.code}): $bodyStr")
                    }
                }
                val text = parseText(bodyStr)
                if (text == null) {
                    Result.Error("Gemini returned no usable response")
                } else {
                    history.add("user" to prompt)
                    history.add("model" to text)
                    Result.Success(text)
                }
            }
        } catch (e: IOException) {
            Result.Error("Network error talking to Gemini: ${e.message}")
        }
    }

    fun clearHistory() = history.clear()

    private fun parseText(raw: String): String? = try {
        val json = JSONObject(raw)
        val candidates = json.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            sb.append(parts.getJSONObject(i).optString("text"))
        }
        sb.toString().trim().ifBlank { null }
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val MAX_HISTORY_TURNS = 6
        const val DEFAULT_SYSTEM_INSTRUCTION =
            "You are Harvey, a concise, warm personal voice assistant running on the user's " +
                    "phone. Keep replies short (1-3 sentences) since they are spoken aloud by " +
                    "text-to-speech -- no markdown, no lists, no emoji. If you don't know " +
                    "something current (news, scores, weather), say so plainly instead of " +
                    "guessing."
    }
}
