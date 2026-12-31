import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createAuthServer } from '../src/server.js';
import { TokenVerificationError } from '../src/googleToken.js';
import { SessionStore } from '../src/sessions.js';
import { SyncStore } from '../src/syncStore.js';
import { CreditStore } from '../src/creditStore.js';

const baseConfig = {
  googleWebClientId: 'test-client-id.apps.googleusercontent.com',
  allowedAudiences: [],
  port: 0,
  sessionTtlMs: 60_000,
  adminToken: 'admin-secret',
  syncDbPath: ':memory:',
};

async function withServer(run) {
  const verifier = async (idToken) => {
    if (typeof idToken !== 'string' || idToken.trim() === '') {
      throw new TokenVerificationError(400, 'idToken is required');
    }
    if (idToken === 'good-token') return { uid: 'uid-1', email: 'a@b.c', name: 'Baby' };
    if (idToken === 'expired-token') throw new TokenVerificationError(401, 'token expired');
    if (idToken === 'bad-aud') throw new TokenVerificationError(401, 'audience mismatch');
    throw new TokenVerificationError(401, 'invalid id token');
  };
  const sessions = new SessionStore(baseConfig.sessionTtlMs, () => 1_000);
  const syncStore = new SyncStore(':memory:');
  const creditStore = new CreditStore(':memory:');
  const aiResponder = async ({ question }) => `answer to: ${question}`;
  const { server } = createAuthServer({
    config: baseConfig,
    verifier,
    sessions,
    syncStore,
    creditStore,
    aiResponder,
  });
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
  const { port } = server.address();
  const base = `http://127.0.0.1:${port}`;
  try {
    await run({ base, sessions, syncStore, creditStore });
  } finally {
    await new Promise((resolve) => server.close(resolve));
    syncStore.close();
    creditStore.close();
  }
}

async function postJson(url, body, headers = {}) {
  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json; charset=utf-8', ...headers },
    body: typeof body === 'string' ? body : JSON.stringify(body),
  });
  assert.equal(response.status, 200, 'HTTP status is always 200');
  return response.json();
}

test('health reports up', async () => {
  await withServer(async ({ base }) => {
    const json = await (await fetch(`${base}/api/health`)).json();
    assert.deepEqual(json, { code: 0, msg: 'ok', data: 'up' });
  });
});

test('good token returns a session that works on /api/auth/me', async () => {
  await withServer(async ({ base }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    assert.equal(exchanged.code, 0);
    assert.equal(exchanged.data.uid, 'uid-1');
    assert.equal(typeof exchanged.data.sessionToken, 'string');
    assert.equal(exchanged.data.expiresAt, 61_000);

    const me = await (
      await fetch(`${base}/api/auth/me`, {
        headers: { Authorization: `Bearer ${exchanged.data.sessionToken}` },
      })
    ).json();
    assert.equal(me.code, 0);
    assert.equal(me.data.uid, 'uid-1');
    assert.equal(me.data.displayName, 'Baby');
  });
});

test('invalid tokens map to 401 and missing token to 400', async () => {
  await withServer(async ({ base }) => {
    const missing = await postJson(`${base}/api/auth/google`, {});
    assert.equal(missing.code, 400);

    const expired = await postJson(`${base}/api/auth/google`, { idToken: 'expired-token' });
    assert.equal(expired.code, 401);
    assert.equal(expired.msg, 'token expired');

    const badAud = await postJson(`${base}/api/auth/google`, { idToken: 'bad-aud' });
    assert.equal(badAud.code, 401);
    assert.equal(badAud.msg, 'audience mismatch');
  });
});

test('malformed body is rejected with 400', async () => {
  await withServer(async ({ base }) => {
    const json = await postJson(`${base}/api/auth/google`, 'not-json');
    assert.equal(json.code, 400);
  });
});

test('signout revokes the session', async () => {
  await withServer(async ({ base }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;

    const signout = await postJson(`${base}/api/auth/signout`, {}, { Authorization: `Bearer ${token}` });
    assert.equal(signout.code, 0);

    const me = await (
      await fetch(`${base}/api/auth/me`, { headers: { Authorization: `Bearer ${token}` } })
    ).json();
    assert.equal(me.code, 401);
  });
});

test('me without a bearer token is 401', async () => {
  await withServer(async ({ base }) => {
    const json = await (await fetch(`${base}/api/auth/me`)).json();
    assert.equal(json.code, 401);
  });
});

test('sessions endpoint requires the admin token', async () => {
  await withServer(async ({ base }) => {
    const denied = await (await fetch(`${base}/api/sessions`)).json();
    assert.equal(denied.code, 401);

    const allowed = await (
      await fetch(`${base}/api/sessions`, { headers: { Authorization: 'Bearer admin-secret' } })
    ).json();
    assert.equal(allowed.code, 0);
    assert.equal(allowed.data.count, 0);
  });
});

test('unknown route is 400 not found', async () => {
  await withServer(async ({ base }) => {
    const json = await (await fetch(`${base}/nope`)).json();
    assert.equal(json.code, 400);
  });
});

test('sync push then pull round trip with a session', async () => {
  await withServer(async ({ base }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;

    const pushed = await postJson(
      `${base}/api/sync/push`,
      {
        babies: [{ id: 'b1', name: 'Mia', birthDate: '2026-01-01', sex: 'FEMALE', createdAt: 1, updatedAt: 1 }],
        sleepRecords: [{ id: 's1', babyId: 'b1', type: 'NAP', startedAt: 2, endedAt: 3, source: 'MANUAL', isDeleted: false, createdAt: 2, updatedAt: 2 }],
        careRecords: [],
      },
      { Authorization: `Bearer ${token}` }
    );
    assert.equal(pushed.code, 0);
    assert.equal(pushed.data.results.babies[0].status, 'applied');
    assert.equal(typeof pushed.data.serverTime, 'number');

    const pulled = await (
      await fetch(`${base}/api/sync/pull?since=0`, { headers: { Authorization: `Bearer ${token}` } })
    ).json();
    assert.equal(pulled.code, 0);
    assert.equal(pulled.data.babies.length, 1);
    assert.equal(pulled.data.sleepRecords.length, 1);
    assert.equal(typeof pulled.data.cursor, 'number');
  });
});

test('sync endpoints require a session', async () => {
  await withServer(async ({ base }) => {
    const push = await postJson(`${base}/api/sync/push`, { babies: [] });
    assert.equal(push.code, 401);

    const pull = await (await fetch(`${base}/api/sync/pull?since=0`)).json();
    assert.equal(pull.code, 401);
  });
});

test('sync pull rejects a negative cursor', async () => {
  await withServer(async ({ base }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;
    const pull = await (
      await fetch(`${base}/api/sync/pull?since=-5`, { headers: { Authorization: `Bearer ${token}` } })
    ).json();
    assert.equal(pull.code, 400);
  });
});

test('credit balance requires a session and returns the ledger sum', async () => {
  await withServer(async ({ base }) => {
    const denied = await (await fetch(`${base}/api/credits/balance`)).json();
    assert.equal(denied.code, 401);

    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;
    const balance = await (
      await fetch(`${base}/api/credits/balance`, { headers: { Authorization: `Bearer ${token}` } })
    ).json();
    assert.equal(balance.code, 0);
    assert.equal(balance.data.credits, 0);
  });
});

test('ai ask charges 2 credits and is idempotent per requestId', async () => {
  await withServer(async ({ base, creditStore }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;
    creditStore.apply('uid-1', 6, 'manual', 'seed');

    const first = await postJson(
      `${base}/api/ai/ask`,
      { requestId: 'req-1', question: 'Why does my baby wake at night?' },
      { Authorization: `Bearer ${token}` }
    );
    assert.equal(first.code, 0);
    assert.equal(first.data.answer, 'answer to: Why does my baby wake at night?');
    assert.equal(first.data.credits, 4);

    const again = await postJson(
      `${base}/api/ai/ask`,
      { requestId: 'req-1', question: 'Why does my baby wake at night?' },
      { Authorization: `Bearer ${token}` }
    );
    assert.equal(again.code, 0);
    assert.equal(again.data.credits, 4, 'same requestId must not charge twice');
  });
});

test('ai ask returns 402 when credits are insufficient', async () => {
  await withServer(async ({ base, creditStore }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;
    creditStore.apply('uid-1', 1, 'manual', 'seed');

    const result = await postJson(
      `${base}/api/ai/ask`,
      { requestId: 'req-2', question: 'hello' },
      { Authorization: `Bearer ${token}` }
    );
    assert.equal(result.code, 402);
    assert.equal(result.data.credits, 1);
  });
});

test('ai ask validates its body', async () => {
  await withServer(async ({ base }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;
    const missingQuestion = await postJson(
      `${base}/api/ai/ask`,
      { requestId: 'req-3' },
      { Authorization: `Bearer ${token}` }
    );
    assert.equal(missingQuestion.code, 400);

    const missingRequestId = await postJson(
      `${base}/api/ai/ask`,
      { question: 'hi' },
      { Authorization: `Bearer ${token}` }
    );
    assert.equal(missingRequestId.code, 400);
  });
});

test('ai ask requires a session', async () => {
  await withServer(async ({ base }) => {
    const result = await postJson(`${base}/api/ai/ask`, { requestId: 'r', question: 'q' });
    assert.equal(result.code, 401);
  });
});

test('balance endpoint lazily grants daily credits', async () => {
  await withServer(async ({ base, creditStore }) => {
    const exchanged = await postJson(`${base}/api/auth/google`, { idToken: 'good-token' });
    const token = exchanged.data.sessionToken;
    const now = Date.now();
    creditStore.setSubscription('uid-1', {
      plan: 'week',
      dailyCredits: 40,
      startedAt: now - 24 * 60 * 60 * 1000,
      expiresAt: now + 5 * 24 * 60 * 60 * 1000,
    });

    const balance = await (
      await fetch(`${base}/api/credits/balance`, { headers: { Authorization: `Bearer ${token}` } })
    ).json();
    assert.equal(balance.code, 0);
    assert.ok(balance.data.credits >= 80, 'two active days should be granted');
  });
});

