import { test } from 'node:test';
import assert from 'node:assert/strict';
import { CreditStore } from '../src/creditStore.js';

const DAY = 24 * 60 * 60 * 1000;
const day = (iso) => Date.parse(`${iso}T00:00:00.000Z`);

function store() {
  return new CreditStore(':memory:');
}

test('welcome gift grants once per uid', () => {
  const s = store();
  const first = s.grantWelcome('uid-1');
  assert.equal(first.applied, true);
  assert.equal(first.balance, 6);
  const second = s.grantWelcome('uid-1');
  assert.equal(second.applied, false);
  assert.equal(second.balance, 6);
  s.close();
});

test('balance is the sum of the ledger', () => {
  const s = store();
  s.apply('uid-1', 10, 'manual', 'r1');
  s.apply('uid-1', -4, 'manual', 'r2');
  assert.equal(s.balance('uid-1'), 6);
  assert.equal(s.balance('uid-2'), 0);
  s.close();
});

test('repeated ref_id is ignored', () => {
  const s = store();
  assert.equal(s.apply('uid-1', 5, 'x', 'same').applied, true);
  assert.equal(s.apply('uid-1', 5, 'x', 'same').applied, false);
  assert.equal(s.balance('uid-1'), 5);
  s.close();
});

test('consume charges once per request id', () => {
  const s = store();
  s.apply('uid-1', 10, 'manual', 'seed');
  const first = s.consume('uid-1', 2, 'ai_answer', 'ai:req-1');
  assert.equal(first.ok, true);
  assert.equal(first.balance, 8);

  const again = s.consume('uid-1', 2, 'ai_answer', 'ai:req-1');
  assert.equal(again.ok, true);
  assert.equal(again.alreadyCharged, true);
  assert.equal(again.balance, 8);
  s.close();
});

test('consume fails when the balance is too low', () => {
  const s = store();
  s.apply('uid-1', 1, 'manual', 'seed');
  const result = s.consume('uid-1', 2, 'ai_answer', 'ai:req-2');
  assert.equal(result.ok, false);
  assert.equal(result.balance, 1);
  s.close();
});

test('daily grant covers the subscription start day and expiry day', () => {
  const s = store();
  s.setSubscription('uid-1', {
    plan: 'week',
    dailyCredits: 40,
    startedAt: day('2026-01-01'),
    expiresAt: day('2026-01-07') + DAY - 1,
  });

  // Mid-subscription: days 1..3 granted (start day included).
  const mid = s.grantDaily('uid-1', day('2026-01-03') + 1000);
  assert.equal(mid.grantedDays, 3);
  assert.equal(mid.balance, 120);

  // After expiry: the expiry day still counts, so 7 days total.
  const end = s.grantDaily('uid-1', day('2026-02-01'));
  assert.equal(end.grantedDays, 4);
  assert.equal(end.balance, 280);
  s.close();
});

test('daily grant is idempotent and catches up missed days', () => {
  const s = store();
  s.setSubscription('uid-1', {
    plan: 'month',
    dailyCredits: 50,
    startedAt: day('2026-01-01'),
    expiresAt: day('2026-01-31') + DAY - 1,
  });

  const first = s.grantDaily('uid-1', day('2026-01-02') + 1000);
  assert.equal(first.grantedDays, 2);
  const repeat = s.grantDaily('uid-1', day('2026-01-02') + 5000);
  assert.equal(repeat.grantedDays, 0);

  // Simulate a missed scheduled run: jump three days ahead.
  const catchUp = s.grantDaily('uid-1', day('2026-01-05') + 1000);
  assert.equal(catchUp.grantedDays, 3);
  assert.equal(catchUp.balance, 250);
  s.close();
});

test('no subscription means no daily grant', () => {
  const s = store();
  assert.deepEqual(s.grantDaily('uid-1', day('2026-01-01')), { grantedDays: 0, balance: 0 });
  s.close();
});

test('subscription starting in the future grants nothing', () => {
  const s = store();
  s.setSubscription('uid-1', {
    plan: 'week',
    dailyCredits: 40,
    startedAt: day('2026-02-01'),
    expiresAt: day('2026-02-07'),
  });
  assert.equal(s.grantDaily('uid-1', day('2026-01-01')).grantedDays, 0);
  s.close();
});
