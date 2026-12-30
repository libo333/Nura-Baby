package com.nurababy.app.data.sync

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * OkHttp client for the sync endpoints (development doc 11.3 / 17.4).
 *
 * Every call carries `Authorization: Bearer <sessionToken>`. HTTP status is always 200; success
 * is decided by `code` in the envelope, and `code = 401` is reported as [SyncResult.Unauthorized]
 * so the caller can ask the user to sign in again. Nothing throws into the caller.
 */
class SyncApi(
    private val baseUrl: String,
    private val client: OkHttpClient = defaultClient()
) {
    val isConfigured: Boolean get() = baseUrl.isNotBlank()

    suspend fun push(sessionToken: String, request: SyncPushRequest): SyncResult<SyncPushResponse> {
        if (!isConfigured) return SyncResult.Failed(REASON_NOT_CONFIGURED)
        if (sessionToken.isBlank()) return SyncResult.Unauthorized

        val body = SyncJson.encodePushRequest(request).toRequestBody(JSON_MEDIA_TYPE)
        val httpRequest = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$PUSH_PATH")
            .header("Authorization", "Bearer $sessionToken")
            .post(body)
            .build()
        return execute(httpRequest) { text -> SyncJson.decodePushResponse(text) }
    }

    suspend fun pull(sessionToken: String, since: Long): SyncResult<SyncPullResponse> {
        if (!isConfigured) return SyncResult.Failed(REASON_NOT_CONFIGURED)
        if (sessionToken.isBlank()) return SyncResult.Unauthorized

        val httpRequest = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$PULL_PATH?since=$since")
            .header("Authorization", "Bearer $sessionToken")
            .get()
            .build()
        return execute(httpRequest) { text -> SyncJson.decodePullResponse(text) }
    }

    private fun <T> execute(request: Request, decode: (String) -> T?): SyncResult<T> {
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val code = ENVELOPE_CODE.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
                when (code) {
                    0 -> decode(text)?.let { SyncResult.Success(it) }
                        ?: SyncResult.Failed(REASON_BAD_RESPONSE)
                    401 -> SyncResult.Unauthorized
                    null -> SyncResult.Failed(REASON_BAD_RESPONSE)
                    else -> SyncResult.Failed("code_$code")
                }
            }
        } catch (error: IOException) {
            SyncResult.Failed(REASON_NETWORK)
        }
    }

    companion object {
        const val PUSH_PATH = "/api/sync/push"
        const val PULL_PATH = "/api/sync/pull"
        const val REASON_NOT_CONFIGURED = "not_configured"
        const val REASON_NETWORK = "network_error"
        const val REASON_BAD_RESPONSE = "bad_response"

        private const val TIMEOUT_SECONDS = 15L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ENVELOPE_CODE = Regex("\"code\"\\s*:\\s*(-?\\d+)")

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
