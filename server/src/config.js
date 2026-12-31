/**
 * Reads server configuration from environment variables. `.env` is loaded by the caller
 * (`node --env-file=.env src/server.js`) or by the process manager.
 */
export function loadConfig(env = process.env) {
  const googleWebClientId = (env.GOOGLE_WEB_CLIENT_ID ?? '').trim();
  if (googleWebClientId === '') {
    throw new Error('GOOGLE_WEB_CLIENT_ID is required (see .env.example)');
  }

  const allowedAudiences = (env.GOOGLE_ALLOWED_AUDIENCES ?? '')
    .split(',')
    .map((value) => value.trim())
    .filter((value) => value !== '');

  const port = parsePositiveInt(env.PORT, 8080, 'PORT');
  const sessionTtlHours = parsePositiveInt(env.SESSION_TTL_HOURS, 24, 'SESSION_TTL_HOURS');
  const syncDbPath = (env.SYNC_DB_PATH ?? '').trim() || './data/nura.db';
  const creditDbPath = (env.CREDIT_DB_PATH ?? '').trim() || syncDbPath;

  return {
    googleWebClientId,
    allowedAudiences,
    port,
    sessionTtlMs: sessionTtlHours * 60 * 60 * 1000,
    adminToken: (env.ADMIN_TOKEN ?? '').trim(),
    syncDbPath,
    creditDbPath,
  };
}

function parsePositiveInt(raw, fallback, name) {
  if (raw === undefined || raw === null || String(raw).trim() === '') return fallback;
  const value = Number(raw);
  if (!Number.isInteger(value) || value <= 0) {
    throw new Error(`${name} must be a positive integer`);
  }
  return value;
}
