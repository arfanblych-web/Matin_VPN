package com.matin.vpn

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiAnswer(
    val answer: String,
    val sources: List<String>,
    val reviewNotes: List<String>
)

object AiAssistantClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(100, TimeUnit.SECONDS)
        .build()

    suspend fun ask(baseUrl: String, apiKey: String, question: String): AiAnswer =
        withContext(Dispatchers.IO) {
            val endpoint = baseUrl.trim().trimEnd('/') + "/v1/ask"
            val payload = JSONObject().put("question", question).toString()
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url(endpoint)
                .header("X-API-Key", apiKey)
                .post(body)
                .build()

            http.newCall(request).execute().use { response ->
                val responseText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val detail = runCatching {
                        JSONObject(responseText).optString("detail")
                    }.getOrDefault("")
                    throw IllegalStateException(
                        detail.ifBlank { "خطای سرور (HTTP ${response.code})" }
                    )
                }
                val json = JSONObject(responseText)
                AiAnswer(
                    answer = json.optString("answer", "پاسخی دریافت نشد."),
                    sources = json.optJSONArray("sources")?.let { array ->
                        List(array.length()) { index -> array.optString(index) }
                    } ?: emptyList(),
                    reviewNotes = json.optJSONArray("review_notes")?.let { array ->
                        List(array.length()) { index -> array.optString(index) }
                    } ?: emptyList()
                )
            }
        }
}
