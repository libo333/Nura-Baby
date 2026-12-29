import { createRemoteJWKSet, jwtVerify } from 'jose';

/** Google's public keys for ID token signature verification (dev doc 8.4.2 step 1). */
const GOOGLE_JWKS_URL = 'https://www.googleapis.com/oauth2/v3/certs';
const GOOGLE_ISSUERS = ['accounts.google.com', 'https://accounts.google.com'];

/**
 * Verification failure that maps to a documented response code (dev doc 8.4.4).
 * `code` is the business code returned to the client, not an HTTP status.
 */
export class TokenVerificationError extends Error {
  constructor(code, message) {
    super(message);
    this.name = 'TokenVerificationError';
    this.code = code;
  }
}

/**
 * Builds a verifier for Google ID tokens. The JWKS is fetched lazily and cached by `jose`,
 * refreshed according to the cache headers Google sends.
 *
 * @param {{ audience: string, allowedAudiences?: string[], clockToleranceSeconds?: number }} options
 */
export function createGoogleTokenVerifier(options) {
  const audiences = new Set(
    [options.audience, ...(options.allowedAudiences ?? [])].filter(
      (value) => typeof value === 'string' && value.trim() !== ''
    )
  );
  if (audiences.size === 0) {
    throw new Error('GOOGLE_WEB_CLIENT_ID is required to verify Google ID tokens');
  }
  const jwks = createRemoteJWKSet(new URL(GOOGLE_JWKS_URL));
  const clockTolerance = options.clockToleranceSeconds ?? 60;

  /**
   * Verifies a Google ID token and returns the claims that are safe to use.
   * Throws [TokenVerificationError] with code 400 or 401 on any failure.
   *
   * @param {string} idToken
   * @returns {Promise<{ uid: string, email: string | null, name: string | null }>}
   */
  return async function verifyGoogleIdToken(idToken) {
    if (typeof idToken !== 'string' || idToken.trim() === '') {
      throw new TokenVerificationError(400, 'idToken is required');
    }

    let payload;
    try {
      const result = await jwtVerify(idToken, jwks, {
        issuer: GOOGLE_ISSUERS,
        clockTolerance,
      });
      payload = result.payload;
    } catch (error) {
      throw new TokenVerificationError(401, describeVerificationError(error));
    }

    // `jose` checks the signature, `iss` and `exp`; the audience is checked here so the
    // failure can be reported precisely.
    const aud = payload.aud;
    const audList = Array.isArray(aud) ? aud : [aud];
    if (!audList.some((value) => audiences.has(value))) {
      throw new TokenVerificationError(401, 'audience mismatch');
    }

    const sub = payload.sub;
    if (typeof sub !== 'string' || sub.trim() === '') {
      throw new TokenVerificationError(401, 'token has no subject');
    }

    return {
      uid: sub,
      email: typeof payload.email === 'string' ? payload.email : null,
      name: typeof payload.name === 'string' ? payload.name : null,
    };
  };
}

function describeVerificationError(error) {
  const code = error?.code;
  if (code === 'ERR_JWT_EXPIRED') return 'token expired';
  if (code === 'ERR_JWT_CLAIM_VALIDATION_FAILED') return 'token claim invalid';
  if (code === 'ERR_JWKS_TIMEOUT') return 'google jwks timeout';
  if (code === 'ERR_JWKS_NO_MATCHING_KEY') return 'token signing key not found';
  if (code === 'ERR_JWS_SIGNATURE_VERIFICATION_FAILED') return 'bad token signature';
  return 'invalid id token';
}
