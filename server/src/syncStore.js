import { DatabaseSync } from 'node:sqlite';

/**
 * SQLite storage for cloud sync (development doc 11.3 / 17.4).
 *
 * One row per record, keyed by the client generated `id`; `uid` is the owning Google account so
 * one account never reads another account's rows (doc 8.4). `updatedAt` is the sync cursor and
 * also decides conflicts: the newer write wins.
 *
 * Tables follow the client Room schema (doc 6.1-6.3) with `uid` added for ownership.
 */
export class SyncStore {
  /** @param {string} path SQLite file path, or ':memory:' for tests */
  constructor(path) {
    this.db = new DatabaseSync(path);
    this.db.exec('PRAGMA journal_mode = WAL');
    this.db.exec('PRAGMA busy_timeout = 5000');
    this.migrate();
  }

  migrate() {
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS baby (
        id TEXT PRIMARY KEY,
        uid TEXT NOT NULL,
        name TEXT NOT NULL,
        birthDate TEXT NOT NULL,
        sex TEXT NOT NULL,
        profileImageUrl TEXT,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        deletedAt INTEGER
      );
      CREATE INDEX IF NOT EXISTS idx_baby_uid_updated ON baby(uid, updatedAt);

      CREATE TABLE IF NOT EXISTS sleep_record (
        id TEXT PRIMARY KEY,
        uid TEXT NOT NULL,
        babyId TEXT NOT NULL,
        type TEXT NOT NULL,
        startedAt INTEGER NOT NULL,
        endedAt INTEGER,
        source TEXT NOT NULL,
        note TEXT,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL
      );
      CREATE INDEX IF NOT EXISTS idx_sleep_uid_updated ON sleep_record(uid, updatedAt);

      CREATE TABLE IF NOT EXISTS care_record (
        id TEXT PRIMARY KEY,
        uid TEXT NOT NULL,
        babyId TEXT NOT NULL,
        type TEXT NOT NULL,
        startedAt INTEGER NOT NULL,
        endedAt INTEGER,
        value REAL,
        unit TEXT,
        note TEXT,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL
      );
      CREATE INDEX IF NOT EXISTS idx_care_uid_updated ON care_record(uid, updatedAt);
    `);
  }

  /**
   * Applies one incoming record. The newer `updatedAt` wins; an older write is reported as a
   * conflict so the client keeps the server version. Idempotent: pushing the same record twice
   * with the same `updatedAt` is applied once.
   *
   * @returns {{ id: string, status: 'applied' | 'conflict', updatedAt: number }}
   */
  upsert(table, uid, record) {
    const id = String(record.id ?? '');
    if (id === '') return { id: '', status: 'conflict', updatedAt: 0 };
    const incomingUpdatedAt = Number(record.updatedAt ?? 0);
    const existing = this.db.prepare(`SELECT uid, updatedAt FROM ${table} WHERE id = ?`).get(id);

    if (existing) {
      // Never let one account overwrite another account's row.
      if (existing.uid !== uid) {
        return { id, status: 'conflict', updatedAt: Number(existing.updatedAt) };
      }
      if (Number(existing.updatedAt) >= incomingUpdatedAt) {
        return { id, status: 'conflict', updatedAt: Number(existing.updatedAt) };
      }
    }

    const columns = COLUMNS[table];
    const values = columns.map((column) =>
      column === 'uid' ? uid : normalizeValue(column, record[column])
    );
    this.db.prepare(
      `INSERT INTO ${table} (${columns.join(', ')}) VALUES (${columns.map(() => '?').join(', ')})
       ON CONFLICT(id) DO UPDATE SET ${columns
         .filter((column) => column !== 'id' && column !== 'createdAt' && column !== 'uid')
         .map((column) => `${column} = excluded.${column}`)
         .join(', ')}`
    ).run(...values);
    return { id, status: 'applied', updatedAt: incomingUpdatedAt };
  }

  /** Batch upsert inside one transaction. */
  push(uid, { babies = [], sleepRecords = [], careRecords = [] }) {
    const results = { babies: [], sleepRecords: [], careRecords: [] };
    this.db.exec('BEGIN');
    try {
      for (const record of babies) results.babies.push(this.upsert('baby', uid, record));
      for (const record of sleepRecords) {
        results.sleepRecords.push(this.upsert('sleep_record', uid, record));
      }
      for (const record of careRecords) {
        results.careRecords.push(this.upsert('care_record', uid, record));
      }
      this.db.exec('COMMIT');
    } catch (error) {
      this.db.exec('ROLLBACK');
      throw error;
    }
    return results;
  }

  /** Incremental pull: rows for [uid] with `updatedAt` strictly greater than [since]. */
  pull(uid, since = 0) {
    const rows = (table) =>
      this.db
        .prepare(`SELECT * FROM ${table} WHERE uid = ? AND updatedAt > ? ORDER BY updatedAt ASC`)
        .all(uid, since)
        .map((row) => fromRow(table, row));
    return {
      babies: rows('baby'),
      sleepRecords: rows('sleep_record'),
      careRecords: rows('care_record'),
    };
  }

  /** Counts rows per table for [uid]; used by tests and diagnostics. */
  counts(uid) {
    const one = (table) =>
      Number(this.db.prepare(`SELECT COUNT(*) AS n FROM ${table} WHERE uid = ?`).get(uid).n);
    return {
      babies: one('baby'),
      sleepRecords: one('sleep_record'),
      careRecords: one('care_record'),
    };
  }

  close() {
    this.db.close();
  }
}

const COLUMNS = {
  baby: [
    'id', 'uid', 'name', 'birthDate', 'sex', 'profileImageUrl',
    'createdAt', 'updatedAt', 'deletedAt'
  ],
  sleep_record: [
    'id', 'uid', 'babyId', 'type', 'startedAt', 'endedAt',
    'source', 'note', 'isDeleted', 'createdAt', 'updatedAt'
  ],
  care_record: [
    'id', 'uid', 'babyId', 'type', 'startedAt', 'endedAt',
    'value', 'unit', 'note', 'isDeleted', 'createdAt', 'updatedAt'
  ],
};

function normalizeValue(column, value) {
  if (value === undefined) return null;
  if (column === 'isDeleted') return value ? 1 : 0;
  return value;
}

function fromRow(table, row) {
  const out = { ...row };
  if (table !== 'baby') out.isDeleted = Boolean(row.isDeleted);
  return out;
}
