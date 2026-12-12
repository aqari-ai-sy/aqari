package com.aqari.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AqariApi {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(100, TimeUnit.SECONDS)
        .build()

    suspend fun get(path: String, token: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(BuildConfig.API_BASE_URL + path).get()
            // Always revalidate shared data (ads, agencies, sessions) against the
            // same backend used by the website instead of accepting stale caches.
            .header("Cache-Control", "no-cache")
            .header("Pragma", "no-cache")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        execute(builder.build())
    }

    suspend fun post(path: String, payload: JSONObject, token: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val builder = Request.Builder().url(BuildConfig.API_BASE_URL + path)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        execute(builder.build())
    }

    private fun execute(request: Request): JSONObject {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
            if (!response.isSuccessful) {
                error(json.optString("error").ifBlank { "تعذر الاتصال بالخادم (" + response.code + ")" })
            }
            return json
        }
    }

    fun obj(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply {
        pairs.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) }
    }

    fun history(lines: List<ChatLine>): JSONArray = JSONArray().apply {
        lines.takeLast(20).forEach { line ->
            put(JSONObject().put("role", if (line.fromUser) "user" else "assistant").put("text", line.text))
        }
    }
}
