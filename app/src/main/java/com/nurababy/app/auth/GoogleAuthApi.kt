package com.nurababy.app.auth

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
 * Placeholder implementation used while the business backend does not exist: every exchange
 * reports [AuthExchangeResult.Unavailable] so the app falls back to the local Google account.
 */
class UnconfiguredGoogleAuthApi : GoogleAuthApi {
    override val isConfigured: Boolean = false

    override suspend fun exchange(idToken: String): AuthExchangeResult =
        AuthExchangeResult.Unavailable
}