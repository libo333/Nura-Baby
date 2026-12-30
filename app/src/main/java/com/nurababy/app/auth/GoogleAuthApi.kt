package com.nurababy.app.auth

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Contract for exchanging a Google ID token for a backend session (development doc 8.4).
 *
 * The business backend does not exist yet, so [baseUrl] is empty in this build and the client
 * keeps working with the local Google account only. Once the backend is available, set
 * `auth.base.url` in `local.properties` (or `NURA_AUTH_BASE_URL`) and implement [GoogleAuthApi]
 * against the documented contract:
 *
 * ```
 * POST {baseUrl}/api/auth/google
 * { "idToken": "<Google ID token JWT>" }
 * -> { "code": 0, "msg": "ok", "data": { "uid": "...", "sessionToken": "...", "expiresAt": 0 } }
 * ```
 *
 * The backend must verify the token signature against Google's JWKS, check `aud` equals this
 * app's Web client id, `iss` is `accounts.google.com`, `exp` is not expired, then use `sub` as
 * `uid`. The client never trusts the token or the uid it carries for authorization.
 */
interface GoogleAuthApi {
    /** True when a backend base URL was configured for this build. */
    val isConfigured: Boolean

    suspend fun exchange(idToken: String): AuthExchangeResult
}

sealed interface AuthExchangeResult {
    data class Success(val uid: String, val sessionToken: String, val expiresAt: Long?) :
        AuthExchangeResult
    data object Unavailable : AuthExchangeResult
    data class Failed(val reason: String) : AuthExchangeResult
}

/**
 * OkHttp implementation of [GoogleAuthApi] (development doc 8.4.1).
 *
 * Calls `POST {baseUrl}/api/auth/google` with the Google ID token and maps the fixed response
 * envelope `{ code, msg, data }` to [AuthExchangeResult]. HTTP status is always 200; success is
 * decided by `code` only. A network failure returns [AuthExchangeResult.Failed] and never
 * throws, so sign-in keeps working locally when the backend is unreachable.
 */
class OkHttpGoogleAuthApi(
    private val baseUrl: String,
    private val client: OkHttpClient = defaultClient()
) : GoogleAuthApi {

    override val isConfigured: Boolean get() = baseUrl.isNotBlank()

    override suspend fun exchange(idToken: String): AuthExchangeResult {
        if (!isConfigured) return AuthExchangeResult.Unavailable
        if (idToken.isBlank()) return AuthExchangeResult.Failed(REASON_MISSING_TOKEN)

        val body = """{"idToken":"${escapeJsonValue(idToken)}"}"""
            .toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$EXCHANGE_PATH")
            .post(body)
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                parseExchangeResponse(response.body?.string().orEmpty())
            }
        } catch (error: IOException) {
            AuthExchangeResult.Failed(REASON_NETWORK)
        }
    }

    companion object {
        const val EXCHANGE_PATH = "/api/auth/google"
        const val REASON_MISSING_TOKEN = "missing_id_token"
        const val REASON_NETWORK = "network_error"
        const val REASON_BAD_RESPONSE = "bad_response"

        private const val TIMEOUT_SECONDS = 10L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

        /** Escapes a value for embedding inside a JSON string literal. */
        internal fun escapeJsonValue(value: String): String = buildString {
            value.forEach { ch ->
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
                }
            }
        }
    }
}

/**
 * Parses the exchange response envelope. Only `code == 0` with a non-blank `sessionToken` and
 * `uid` counts as success; every other value is a [AuthExchangeResult.Failed].
 */
internal fun parseExchangeResponse(body: String): AuthExchangeResult {
    val code = Regex("\"code\"\\s*:\\s*(-?\\d+)").find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
        ?: return AuthExchangeResult.Failed(OkHttpGoogleAuthApi.REASON_BAD_RESPONSE)
    if (code != 0) {
        val msg = Regex("\"msg\"\\s*:\\s*\"([^\"]*)\"").find(body)?.groupValues?.getOrNull(1)
        return AuthExchangeResult.Failed(msg?.takeIf { it.isNotBlank() } ?: "code_$code")
    }
    val uid = jsonStringField(body, "uid")
    val sessionToken = jsonStringField(body, "sessionToken")
    if (uid.isNullOrBlank() || sessionToken.isNullOrBlank()) {
        return AuthExchangeResult.Failed(OkHttpGoogleAuthApi.REASON_BAD_RESPONSE)
    }
    val expiresAt = Regex("\"expiresAt\"\\s*:\\s*(\\d+)").find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
    return AuthExchangeResult.Success(uid = uid, sessionToken = sessionToken, expiresAt = expiresAt)
}

/** Extracts a JSON string field; returns null when the field is missing or not a string. */
private fun jsonStringField(json: String, name: String): String? =
    Regex("\"$name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.getOrNull(1)
        ?.replace("\\\"", "\"")
        ?.replace("\\\\", "\\")

/**
 * Placeholder implementation used while the business backend does not exist: every exchange
 * reports [AuthExchangeResult.Unavailable] so the app falls back to the local Google account.
 */
class UnconfiguredGoogleAuthApi : GoogleAuthApi {
    override val isConfigured: Boolean = false

    override suspend fun exchange(idToken: String): AuthExchangeResult =
        AuthExchangeResult.Unavailable
}