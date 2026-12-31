import { DatabaseSync } from 'node:sqlite';

/**
 * Append-only credit ledger plus the subscription rows that drive the daily grant
 * (development doc 10.6).
 *
 * Every mutation is a ledger row keyed by `ref_id`, so re-running a grant or a consumption is
 * idempotent: the unique (uid, ref_id) pair makes the second attempt a no-op. The balance is
 * always derived from the ledger, never stored separately.
 */
export class CreditStore {
  /** @param {string} path SQLite file path, or ':memory:' for tests */
  constructor(path) {
    this.db = new DatabaseSync(path);
    this.db.exec('PRAGMA journal_mode = WAL');
    this.db.exec('PRAGMA busy_timeout = 5000');
    this.migrate();
  }

  migrate() {
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS credit_ledger (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        uid TEXT NOT NULL,
        delta INTEGER NOT NULL,
        reason TEXT NOT NULL,
        ref_id TEXT NOT NULL,
        created_at INTEGER NOT NULL,
        UNIQUE(uid, ref_id)
      );
      CREATE INDEX IF NOT EXISTS idx_ledger_uid ON credit_ledger(uid);

      CREATE TABLE IF NOT EXISTS subscription (
        uid TEXT PRIMARY KEY,
        plan TEXT NOT NULL,
        daily_credits INTEGER NOT NULL,
        started_at INTEGER NOT NULL,
        expires_at INTEGER NOT NULL,
        last_grant_date TEXT
      );
    `);
  }

  /** Current balance for [uid]: the sum of every ledger entry. */
  balance(uid) {
    const row = this.db
      .prepare('SELECT COALESCE(SUM(delta), 0) AS total FROM credit_ledger WHERE uid = ?')
      .get(uid);
    return Number(row.total);
  }

  /**
   * Appends one ledger row. Returns `{ applied, balance }`; a repeated (uid, ref_id) is ignored
   * so callers can retry safely.
   */
  apply(uid, delta, reason, refId, now = Date.now()) {
    const result = this.db
      .prepare(
        `INSERT OR IGNORE INTO credit_ledger (uid, delta, reason, ref_id, created_at)
         VALUES (?, ?, ?, ?, ?)`
      )
      .run(uid, delta, reason, refId, now);
    return { applied: Number(result.changes) > 0, balance: this.balance(uid) };
  }

  /** Welcome gift: 3 free AI answers (6 credits at 2 credits per answer), granted once per uid. */
  grantWelcome(uid, credits = 6) {
    return this.apply(uid, credits, 'welcome', `welcome:${uid}`);
  }

  /** Records (or replaces) an active subscription for [uid]. */
  setSubscription(uid, { plan, dailyCredits, startedAt, expiresAt }) {
    this.db
      .prepare(
        `INSERT INTO subscription (uid, plan, daily_credits, started_at, expires_at, last_grant_date)
         VALUES (?, ?, ?, ?, ?, NULL)
         ON CONFLICT(uid) DO UPDATE SET
           plan = excluded.plan,
           daily_credits = excluded.daily_credits,
           started_at = excluded.started_at,
           expires_at = excluded.expires_at`
      )
      .run(uid, plan, dailyCredits, startedAt, expiresAt);
  }

  subscriptionFor(uid) {
    return this.db.prepare('SELECT * FROM subscription WHERE uid = ?').get(uid) ?? null;
  }

  /**
   * Grants the daily credits for every day the subscription is active up to [now]
   * (development doc 10.6.3).
   *
   * - The subscription start day and the expiry day both count.
   * - `ref_id = daily:<uid>:<date>` makes each day's grant idempotent, so a late run simply
   *   catches up the missed days.
   * - `last_grant_date` keeps the common case (no missed day) to a single row check, which is
   *   what the lazy top-up on AI requests relies on.
   *
   * @returns {{ grantedDays: number, balance: number }}
   */
  grantDaily(uid, now = Date.now()) {
    const sub = this.subscriptionFor(uid);
    if (!sub) return { grantedDays: 0, balance: this.balance(uid) };

    const lastDay = utcDay(Math.min(now, Number(sub.expires_at)));
    if (Number(sub.started_at) > now) return { grantedDays: 0, balance: this.balance(uid) };

    const firstDay = utcDay(Number(sub.started_at));
    const from = sub.last_grant_date && sub.last_grant_date >= firstDay
      ? nextDay(sub.last_grant_date)
      : firstDay;

    let grantedDays = 0;
    for (let day = from; day <= lastDay; day = nextDay(day)) {
      const result = this.apply(uid, Number(sub.daily_credits), 'daily_grant', `daily:${uid}:${day}`, now);
      if (result.applied) grantedDays += 1;
    }

    if (lastDay >= (sub.last_grant_date ?? '')) {
      this.db.prepare('UPDATE subscription SET last_grant_date = ? WHERE uid = ?').run(lastDay, uid);
    }
    return { grantedDays, balance: this.balance(uid) };
  }

  /**
   * Spends [credits] for an AI answer. Idempotent through `ref_id = <requestId>`: the same
   * request never charges twice. Returns `{ ok: false, balance }` when the balance is too low.
   */
  consume(uid, credits, reason, refId, now = Date.now()) {
    if (credits <= 0) return { ok: false, balance: this.balance(uid) };
    const existing = this.db
      .prepare('SELECT delta FROM credit_ledger WHERE uid = ? AND ref_id = ?')
      .get(uid, refId);
    if (existing) {
      // Already charged for this request id: report success without a second deduction.
      return { ok: true, balance: this.balance(uid), alreadyCharged: true };
    }
    if (this.balance(uid) < credits) return { ok: false, balance: this.balance(uid) };
    const result = this.apply(uid, -credits, reason, refId, now);
    return { ok: result.applied || true, balance: result.balance };
  }

  close() {
    this.db.close();
  }
}

/** UTC calendar day key (`YYYY-MM-DD`) for a millisecond timestamp. */
function utcDay(timestamp) {
  return new Date(timestamp).toISOString().slice(0, 10);
}

function nextDay(day) {
  const date = new Date(`${day}T00:00:00.000Z`);
  date.setUTCDate(date.getUTCDate() + 1);
  return date.toISOString().slice(0, 10);
}
