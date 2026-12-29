import { test } from 'node:test';
import assert from 'node:assert/strict';
import { SessionStore, safeEqual } from '../src/sessions.js';

test('creates and reads a session, keeping only a hash', () => {
  const store = new SessionStore(60_000, () => 1_000);
  const { sessionToken, expiresAt } = store.create('uid-1', 'Baby');

  assert.equal(typeof sessionToken, 'string');
  assert.ok(sessionToken.length >= 32);
  assert.equal(expiresAt, 61_000);
  assert.equal(store.sessions.has(sessionToken), false, 'raw token must not be a key');

  const session = store.get(sessionToken);
  assert.equal(session.uid, 'uid-1');
  assert.equal(session.displayName, 'Baby');
});

test('expired session is not returned', () => {
  let now = 1_000;
  const store = new SessionStore(60_000, () => now);
  const { sessionToken } = store.create('uid-1', null);
  now = 61_000;
  assert.equal(store.get(sessionToken), null);
  assert.equal(store.size, 0);
});

test('delete revokes a session', () => {
  const store = new SessionStore(60_000, () => 1_000);
  const { sessionToken } = store.create('uid-1', null);
  assert.equal(store.delete(sessionToken), true);
  assert.equal(store.get(sessionToken), null);
  assert.equal(store.delete(sessionToken), false);
});

test('unknown token returns null', () => {
  const store = new SessionStore(60_000, () => 1_000);
  assert.equal(store.get('nope'), null);
  assert.equal(store.get(''), null);
});

test('safeEqual compares strings without leaking length', () => {
  assert.equal(safeEqual('secret', 'secret'), true);
  assert.equal(safeEqual('secret', 'secre'), false);
  assert.equal(safeEqual('', ''), true);
});
