package com.nurababy.app.data.credit

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Client for the credit ledger and the AI assistant (development doc 10.6).
 *
 * Every call carries `Authorization: Bearer <sessionToken>`; HTTP status is always 200 and the
 * envelope `code` decides success. `code = 402` means "not enough credits" and is reported as
 * [CreditResult.InsufficientCredits] so the UI can show the upgrade prompt (doc 10.3).
 */
class CreditApi(
    private val baseUrl: String,
    private val client: OkHttpClient = defaultClient()
) {
    val isConfigured: Boolean get() = baseUrl.isNotBlank()

    /** Current credit balance; the server lazily grants the daily credits before answering. */
    suspend fun balance(sessionToken: String): CreditResult<Int> {
        if (!isConfigured) return CreditResult.Failed(REASON_NOT_CONFIGURED)
        if (sessionToken.isBlank()) return CreditResult.Unauthorized

        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$BALANCE_PATH")
            .header("Authorization", "Bearer $sessionToken")
            .get()
            .build()
        return execute(request) { text ->
            parseCredits(text)
        }
    }

    /** Sends one question to the AI assistant; the server charges 2 credits per answer. */
    suspend fun ask(sessionToken: String, requestId: String, question: String): CreditResult<AiAnswer> {
        if (!isConfigured) return CreditResult.Failed(REASON_NOT_CONFIGURED)
        if (sessionToken.isBlank()) return CreditResult.Unauthorized

        val body = """{"requestId":"${escape(requestId)}","question":"${escape(question)}"}"""
            .toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url("${baseUrl.trimEnd('/')}$ASK_PATH")
            .header("Authorization", "Bearer $sessionToken")
            .post(body)
            .build()
        return execute(request) { text ->
            parseAnswer(text)
        }
    }

    private fun <T> execute(request: Request, decode: (String) -> T?): CreditResult<T> {
        return try {
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val code = ENVELOPE_CODE.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
                when (code) {
                    0 -> decode(text)?.let { CreditResult.Success(it) }
                        ?: CreditResult.Failed(REASON_BAD_RESPONSE)
                    401 -> CreditResult.Unauthorized
                    402 -> CreditResult.InsufficientCredits(parseCredits(text) ?: 0)
                    null -> CreditResult.Failed(REASON_BAD_RESPONSE)
                    else -> CreditResult.Failed("code_$code")
                }
            }
        } catch (error: IOException) {
            CreditResult.Failed(REASON_NETWORK)
        }
    }

    companion object {
        const val BALANCE_PATH = "/api/credits/balance"
        const val ASK_PATH = "/api/ai/ask"
        const val REASON_NOT_CONFIGURED = "not_configured"
        const val REASON_NETWORK = "network_error"
        const val REASON_BAD_RESPONSE = "bad_response"
        /** Doc 10.6.4: baseline cost of one AI answer. */
        const val AI_ANSWER_COST = 2

        private const val TIMEOUT_SECONDS = 60L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val ENVELOPE_CODE = Regex("\"code\"\\s*:\\s*(-?\\d+)")
        private val CREDITS = Regex("\"credits\"\\s*:\\s*(-?\\d+)")
        private val ANSWER = Regex("\"answer\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

        internal fun parseCredits(text: String): Int? =
            CREDITS.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

        internal fun parseAnswer(text: String): AiAnswer? {
            val answer = ANSWER.find(text)?.groupValues?.getOrNull(1)?.let(::unescape) ?: return null
            val credits = parseCredits(text) ?: return null
            return AiAnswer(answer = answer, credits = credits)
        }

        internal fun escape(value: String): String = buildString {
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

        private fun unescape(value: String): String = value
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
    }
}

/** One AI answer plus the remaining balance reported by the server. */
data class AiAnswer(val answer: String, val credits: Int)

sealed interface CreditResult<out T> {
    data class Success<T>(val value: T) : CreditResult<T>
    data object Unauthorized : CreditResult<Nothing>
    data class InsufficientCredits(val credits: Int) : CreditResult<Nothing>
    data class Failed(val reason: String) : CreditResult<Nothing>
}
