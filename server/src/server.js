import { createServer } from 'node:http';
import { loadConfig } from './config.js';
import { createGoogleTokenVerifier, TokenVerificationError } from './googleToken.js';
import { SessionStore, safeEqual } from './sessions.js';
import { SyncStore } from './syncStore.js';
import { CreditStore } from './creditStore.js';

const MAX_BODY_BYTES = 16 * 1024;
const JSON_HEADERS = { 'Content-Type': 'application/json; charset=utf-8' };

/** Doc 10.6.4: one AI answer costs 2 credits (baseline tier for every subscription plan). */
const AI_ANSWER_COST = 2;

/**
 * Builds the HTTP server. Every response uses the fixed envelope
 * `{ code, msg, data }` and HTTP status 200 (dev doc 8.4.4), so success is decided by `code`.
 *
 * Routes:
 * - POST /api/auth/google  { idToken } -> { uid, sessionToken, expiresAt }
 * - GET  /api/auth/me      Authorization: Bearer <sessionToken> -> { uid, displayName }
 * - POST /api/auth/signout Authorization: Bearer <sessionToken> -> null
 * - POST /api/sync/push    Authorization: Bearer <sessionToken> { babies, sleepRecords, careRecords }
 * - GET  /api/sync/pull    Authorization: Bearer <sessionToken> ?since=<cursor>
 * - GET  /api/credits/balance Authorization: Bearer <sessionToken> -> { credits }
 * - POST /api/ai/ask       Authorization: Bearer <sessionToken> { requestId, question } -> { answer, credits }
 * - GET  /api/health       -> "up"
 * - GET  /api/sessions     (optional ADMIN_TOKEN) -> count
 */
export function createAuthServer({ config, verifier, sessions, syncStore, creditStore, aiResponder }) {
  const verifyGoogleIdToken = verifier ?? createGoogleTokenVerifier({
    audience: config.googleWebClientId,
    allowedAudiences: config.allowedAudiences,
  });
  const store = sessions ?? new SessionStore(config.sessionTtlMs);
  const sync = syncStore ?? new SyncStore(config.syncDbPath ?? ':memory:');
  const credits = creditStore ?? new CreditStore(config.creditDbPath ?? ':memory:');
  const ai = aiResponder ?? null;

  const server = createServer((req, res) => {
    handleRequest(req, res, {
      config, verifyGoogleIdToken, store, sync, credits, ai,
    }).catch((error) => {
      console.error('unhandled request error', error);
      send(res, 500, 'server error', null);
    });
  });

  return { server, store, sync, credits };
}

async function handleRequest(req, res, context) {
  const url = new URL(req.url ?? '/', 'http://localhost');
  const path = url.pathname;
  const method = req.method ?? 'GET';

  if (method === 'GET' && path === '/api/health') {
    send(res, 0, 'ok', 'up');
    return;
  }

  if (method === 'POST' && path === '/api/auth/google') {
    const body = await readJsonBody(req);
    if (body === null) {
      send(res, 400, 'invalid json body', null);
      return;
    }
    const idToken = typeof body.idToken === 'string' ? body.idToken : '';
    try {
      const identity = await context.verifyGoogleIdToken(idToken);
      const { sessionToken, expiresAt } = context.store.create(identity.uid, identity.name);
      send(res, 0, 'ok', { uid: identity.uid, sessionToken, expiresAt });
    } catch (error) {
      if (error instanceof TokenVerificationError) {
        send(res, error.code, error.message, null);
      } else {
        console.error('auth exchange failed', error);
        send(res, 500, 'server error', null);
      }
    }
    return;
  }

  if (method === 'GET' && path === '/api/auth/me') {
    const session = context.store.get(bearerToken(req));
    if (!session) {
      send(res, 401, 'invalid or expired session', null);
      return;
    }
    send(res, 0, 'ok', { uid: session.uid, displayName: session.displayName });
    return;
  }

  if (method === 'POST' && path === '/api/auth/signout') {
    const token = bearerToken(req);
    const removed = context.store.delete(token);
    if (!removed) {
      send(res, 401, 'invalid or expired session', null);
      return;
    }
    send(res, 0, 'ok', null);
    return;
  }

  if (method === 'GET' && path === '/api/sessions') {
    if (!context.config.adminToken) {
      send(res, 401, 'not found', null);
      return;
    }
    if (!safeEqual(bearerToken(req), context.config.adminToken)) {
      send(res, 401, 'bad admin token', null);
      return;
    }
    send(res, 0, 'ok', { count: context.store.size });
    return;
  }

  if (method === 'POST' && path === '/api/sync/push') {
    const session = context.store.get(bearerToken(req));
    if (!session) {
      send(res, 401, 'invalid or expired session', null);
      return;
    }
    const body = await readJsonBody(req);
    if (body === null) {
      send(res, 400, 'invalid json body', null);
      return;
    }
    try {
      const results = context.sync.push(session.uid, body);
      send(res, 0, 'ok', { results, serverTime: Date.now() });
    } catch (error) {
      console.error('sync push failed', error);
      send(res, 500, 'server error', null);
    }
    return;
  }

  if (method === 'GET' && path === '/api/sync/pull') {
    const session = context.store.get(bearerToken(req));
    if (!session) {
      send(res, 401, 'invalid or expired session', null);
      return;
    }
    const sinceRaw = url.searchParams.get('since');
    const since = sinceRaw === null ? 0 : Number(sinceRaw);
    if (!Number.isFinite(since) || since < 0) {
      send(res, 400, 'since must be a non-negative number', null);
      return;
    }
    try {
      const rows = context.sync.pull(session.uid, since);
      send(res, 0, 'ok', { cursor: Date.now(), ...rows });
    } catch (error) {
      console.error('sync pull failed', error);
      send(res, 500, 'server error', null);
    }
    return;
  }

  if (method === 'GET' && path === '/api/credits/balance') {
    const session = context.store.get(bearerToken(req));
    if (!session) {
      send(res, 401, 'invalid or expired session', null);
      return;
    }
    // Doc 10.6.3: lazy top-up so a missed scheduled grant never leaves the user short.
    context.credits.grantDaily(session.uid);
    send(res, 0, 'ok', { credits: context.credits.balance(session.uid) });
    return;
  }

  if (method === 'POST' && path === '/api/ai/ask') {
    const session = context.store.get(bearerToken(req));
    if (!session) {
      send(res, 401, 'invalid or expired session', null);
      return;
    }
    const body = await readJsonBody(req);
    if (body === null) {
      send(res, 400, 'invalid json body', null);
      return;
    }
    const question = typeof body.question === 'string' ? body.question.trim() : '';
    const requestId = typeof body.requestId === 'string' ? body.requestId.trim() : '';
    if (question === '') {
      send(res, 400, 'question is required', null);
      return;
    }
    if (requestId === '') {
      send(res, 400, 'requestId is required', null);
      return;
    }
    // Doc 10.6.3: make sure today's credits were granted before checking the balance.
    context.credits.grantDaily(session.uid);
    const charged = context.credits.consume(
      session.uid,
      AI_ANSWER_COST,
      'ai_answer',
      `ai:${requestId}`
    );
    if (!charged.ok) {
      send(res, 402, 'not enough credits', { credits: charged.balance });
      return;
    }
    try {
      const answer = context.ai
        ? await context.ai({ uid: session.uid, question, requestId })
        : '';
      send(res, 0, 'ok', {
        answer: typeof answer === 'string' ? answer : '',
        credits: context.credits.balance(session.uid),
      });
    } catch (error) {
      console.error('ai answer failed', error);
      // The answer failed: give the credits back so the user is not charged for nothing.
      context.credits.apply(session.uid, AI_ANSWER_COST, 'ai_refund', `ai-refund:${requestId}`);
      send(res, 500, 'server error', null);
    }
    return;
  }

  send(res, 400, 'not found', null);
}

function bearerToken(req) {
  const header = req.headers.authorization ?? '';
  const match = /^Bearer\s+(.+)$/i.exec(header.trim());
  return match ? match[1].trim() : '';
}

/** Reads a JSON body up to [MAX_BODY_BYTES]; returns null when the body is not valid JSON. */
function readJsonBody(req) {
  return new Promise((resolve) => {
    const chunks = [];
    let size = 0;
    let tooLarge = false;
    req.on('data', (chunk) => {
      size += chunk.length;
      if (size > MAX_BODY_BYTES) {
        tooLarge = true;
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (tooLarge) {
        resolve(null);
        return;
      }
      try {
        const text = Buffer.concat(chunks).toString('utf8');
        resolve(text.trim() === '' ? {} : JSON.parse(text));
      } catch {
        resolve(null);
      }
    });
    req.on('error', () => resolve(null));
  });
}

function send(res, code, msg, data) {
  const body = JSON.stringify({ code, msg, data });
  res.writeHead(200, { ...JSON_HEADERS, 'Content-Length': Buffer.byteLength(body) });
  res.end(body);
}

// Start the server when this file is executed directly (`node src/server.js`).
const isMain = process.argv[1] && import.meta.url === new URL(`file://${process.argv[1]}`).href;
if (isMain) {
  const config = loadConfig();
  const { server, store, sync, credits } = createAuthServer({ config });
  server.listen(config.port, () => {
    console.log(`nura-baby-server listening on :${config.port}`);
    console.log(`accepted audience: ${config.googleWebClientId}`);
    console.log(`session ttl: ${config.sessionTtlMs / 3600000}h`);
    console.log(`sync db: ${config.syncDbPath}`);
    console.log(`credit db: ${config.creditDbPath}`);
  });
  const shutdown = () => {
    console.log(`shutting down, ${store.size} active session(s)`);
    server.close(() => {
      sync.close();
      credits.close();
      process.exit(0);
    });
    setTimeout(() => process.exit(0), 5000).unref();
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}
