import { randomBytes, createHash, timingSafeEqual } from 'node:crypto';

/**
 * In-memory session store for the minimal backend. Sessions are opaque random tokens handed to
 * the client; only a hash of the token is kept so a leak of the store does not leak tokens.
 *
 * This is deliberately process-local: restarting the server drops all sessions. Replace with a
 * database/Redis when the real backend is built (dev doc 11.5).
 */
export class SessionStore {
  /**
   * @param {number} ttlMs session lifetime in milliseconds
   * @param {() => number} now injectable clock for tests
   */
  constructor(ttlMs, now = () => Date.now()) {
    this.ttlMs = ttlMs;
    this.now = now;
    /** @type {Map<string, { uid: string, displayName: string | null, createdAt: number, expiresAt: number }>} */
    this.sessions = new Map();
  }

  /**
   * Creates a session for [uid] and returns the raw token (only this call sees the raw token).
   *
   * @param {string} uid
   * @param {string | null} displayName
   */
  create(uid, displayName) {
    this.prune();
    const token = randomBytes(32).toString('base64url');
    const createdAt = this.now();
    const expiresAt = createdAt + this.ttlMs;
    this.sessions.set(hashToken(token), { uid, displayName, createdAt, expiresAt });
    return { sessionToken: token, expiresAt };
  }

  /** Returns the session for [token], or null when unknown or expired. */
  get(token) {
    if (typeof token !== 'string' || token === '') return null;
    const session = this.sessions.get(hashToken(token));
    if (!session) return null;
    if (session.expiresAt <= this.now()) {
      this.sessions.delete(hashToken(token));
      return null;
    }
    return session;
  }

  /** Revokes a single session. */
  delete(token) {
    if (typeof token !== 'string' || token === '') return false;
    return this.sessions.delete(hashToken(token));
  }

  /** Drops every expired session. */
  prune() {
    const current = this.now();
    for (const [key, session] of this.sessions) {
      if (session.expiresAt <= current) this.sessions.delete(key);
    }
  }

  get size() {
    this.prune();
    return this.sessions.size;
  }
}

function hashToken(token) {
  return createHash('sha256').update(token).digest('hex');
}

/** Constant-time comparison for optional admin tokens. */
export function safeEqual(a, b) {
  const left = Buffer.from(String(a));
  const right = Buffer.from(String(b));
  if (left.length !== right.length) return false;
  return timingSafeEqual(left, right);
}
