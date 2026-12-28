package com.nurababy.app.analytics

import com.nurababy.app.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Thin OkHttp transport for the track endpoint: 3 second timeouts, returns the business `code`
 * from the response body, or null on any network failure. Called from a background dispatcher.
 */
class OkHttpAnalyticsTransport(
    private val trackKey: String = BuildConfig.STATS_TRACK_KEY
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    suspend fun send(payload: AnalyticsPayload): Int? {
        val body = payload.toJson().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("X-Track-Key", trackKey)
            .post(body)
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                parseResponseCode(response.body?.string().orEmpty())
            }
        } catch (error: IOException) {
            null
        }
    }

    private companion object {
        const val ENDPOINT = "https://appdata.sharkai.club/api/track"
        const val TIMEOUT_SECONDS = 3L
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
