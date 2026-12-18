import assert from 'node:assert/strict'
import test from 'node:test'
import { faker } from '@faker-js/faker'
import { DAY_MS, startOfDay, summarize } from '../window.mjs'
import { emptyTokens } from '../window.mjs'

function record(timestampMs, costUsd, input) {
  return { timestampMs, tokens: { ...emptyTokens(), input }, costUsd }
}

test('today starts at local midnight', () => {
  const now = new Date(2026, 8, 17, 15, 0, 0).getTime()
  const start = new Date(startOfDay(now))

  assert.equal(start.getHours(), 0)
  assert.equal(start.getMinutes(), 0)
  assert.equal(start.getDate(), 17)
})

test('buckets records into today, 7 days and 30 days', () => {
  faker.seed(20260917)
  const now = new Date(2026, 8, 17, 15, 0, 0).getTime()
  const todayStart = startOfDay(now)
  const records = [
    record(
      todayStart + 3_600_000,
      faker.number.float({ min: 0.05, max: 0.2, fractionDigits: 2 }),
      100,
    ),
    record(todayStart - DAY_MS + 3_600_000, 0.2, 200),
    record(todayStart - 10 * DAY_MS + 3_600_000, 0.4, 400),
    record(todayStart - 35 * DAY_MS, 5, 5000),
  ]

  const windows = summarize(records, now)

  assert.equal(windows.today.records, 1)
  assert.equal(windows.today.tokens.input, 100)
  assert.equal(windows.last7d.records, 2)
  assert.equal(windows.last7d.tokens.input, 300)
  assert.equal(windows.last30d.records, 3)
  assert.equal(windows.last30d.tokens.input, 700)
  assert.ok(Math.abs(windows.last30d.costUsd - (records[0].costUsd + 0.2 + 0.4)) < 1e-9)
})

test('empty records produce zeroed windows', () => {
  const windows = summarize([], new Date(2026, 8, 17, 15, 0, 0).getTime())

  assert.deepEqual(windows, {
    today: { costUsd: 0, tokens: emptyTokens(), records: 0 },
    last7d: { costUsd: 0, tokens: emptyTokens(), records: 0 },
    last30d: { costUsd: 0, tokens: emptyTokens(), records: 0 },
  })
})
