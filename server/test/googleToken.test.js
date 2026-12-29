import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createGoogleTokenVerifier, TokenVerificationError } from '../src/googleToken.js';

// NOTE: these tests only cover local validation paths that do not require network access
// (missing/blank token, malformed token). Signature/claim verification is exercised end to
// end against Google's JWKS with a real ID token, which needs a Google account.
const verifier = createGoogleTokenVerifier({ audience: 'test-client-id.apps.googleusercontent.com' });

test('blank token is rejected with 400', async () => {
  for (const value of ['', '   ', null, undefined, 123]) {
    await assert.rejects(
      () => verifier(value),
      (error) => error instanceof TokenVerificationError && error.code === 400
    );
  }
});

test('malformed token is rejected with 401', async () => {
  await assert.rejects(
    () => verifier('not-a-jwt'),
    (error) => error instanceof TokenVerificationError && error.code === 401
  );
});

test('verifier requires an audience', () => {
  assert.throws(() => createGoogleTokenVerifier({ audience: '' }));
});
