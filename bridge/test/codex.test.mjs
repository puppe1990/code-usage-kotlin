import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import { collect, parseLine, readAccount } from '../codex.mjs'
import { NotFoundError } from '../errors.mjs'
import { summarize } from '../window.mjs'

const FIXTURES = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures', 'codex')
const SINCE = Date.UTC(2026, 7, 17, 0, 0, 0)

const TURN = `{"timestamp":"2026-09-17T12:05:00.000Z","type":"event_msg","payload":{"type":"token_count","info":{"total_token_usage":{"input_tokens":900,"cached_input_tokens":800,"output_tokens":60,"reasoning_output_tokens":40,"total_tokens":960},"last_token_usage":{"input_tokens":1000,"cached_input_tokens":800,"cache_write_input_tokens":100,"output_tokens":100,"reasoning_output_tokens":40,"total_tokens":1100}},"rate_limits":{"primary":{"used_percent":12.5,"window_minutes":300,"resets_at":1789650000},"secondary":{"used_percent":3.2,"window_minutes":10080,"resets_at":1790600000},"credits":{"has_credits":false,"unlimited":false,"balance":null},"plan_type":"plus"}}}`

test('parses the turn tokens and the limits snapshot', () => {
  const event = parseLine(TURN)

  assert.equal(event.timestampMs, Date.UTC(2026, 8, 17, 12, 5, 0))
  assert.deepEqual(event.tokens, {
    input: 100,
    output: 60,
    cacheRead: 800,
    cacheWrite: 100,
    reasoning: 40,
  })
  assert.equal(
    event.tokens.input +
      event.tokens.output +
      event.tokens.cacheRead +
      event.tokens.cacheWrite +
      event.tokens.reasoning,
    1100,
  )
  assert.equal(event.limits.plan, 'plus')
  assert.deepEqual(event.limits.primary, {
    percentUsed: 12.5,
    windowMinutes: 300,
    resetsAtMs: 1789650000 * 1000,
  })
  assert.equal(event.limits.secondary.windowMinutes, 10080)
  assert.equal(event.limits.monthly, undefined)
})

test('reads the monthly credit cap from individual_limit', () => {
  const event = parseLine(
    '{"timestamp":"2026-09-17T12:05:00Z","type":"event_msg","payload":{"type":"token_count","rate_limits":{"primary":{"used_percent":12.5,"window_minutes":300,"resets_at":1789650000},"secondary":{"used_percent":3.2,"window_minutes":10080,"resets_at":1790600000},"individual_limit":{"limit":"100","used":"12","remaining_percent":88,"resets_at":1792000000},"plan_type":"plus"}}}',
  )

  assert.deepEqual(event.limits.monthly, {
    percentUsed: 12,
    windowMinutes: 43200,
    resetsAtMs: 1792000000 * 1000,
  })
})

test('ignores lines that are not token_count events', () => {
  assert.equal(
    parseLine('{"timestamp":"2026-09-17T12:00:00Z","type":"session_meta","payload":{"id":"x"}}'),
    null,
  )
  assert.equal(
    parseLine(
      '{"timestamp":"2026-09-17T12:00:01Z","type":"response_item","payload":{"type":"message"}}',
    ),
    null,
  )
  assert.equal(
    parseLine(
      '{"timestamp":"2026-09-17T12:00:02Z","type":"event_msg","payload":{"type":"agent_message"}}',
    ),
    null,
  )
  assert.equal(parseLine('{"type":"event_msg","payload":{"type":"token_count"}}'), null)
  assert.equal(parseLine('not json at all'), null)
})

test('drops a snapshot without windows and a turn without usage', () => {
  const event = parseLine(
    '{"timestamp":"2026-09-17T12:50:00.000Z","type":"event_msg","payload":{"type":"token_count","rate_limits":{"primary":null,"secondary":null,"credits":{"has_credits":true,"unlimited":false,"balance":"12.50"},"plan_type":"plus"}}}',
  )

  assert.equal(event.limits, null)
  assert.equal(
    event.tokens.input +
      event.tokens.output +
      event.tokens.cacheRead +
      event.tokens.cacheWrite +
      event.tokens.reasoning,
    0,
  )
})

test('collects the turns inside the window', () => {
  const data = collect(FIXTURES, SINCE)
  const now = new Date(2026, 8, 17, 15, 0, 0).getTime()
  const windows = summarize(data.records, now)

  assert.equal(data.records.length, 3)
  assert.equal(windows.today.records, 2)
  assert.equal(
    windows.today.tokens.input +
      windows.today.tokens.output +
      windows.today.tokens.cacheRead +
      windows.today.tokens.cacheWrite +
      windows.today.tokens.reasoning,
    3300,
  )
  assert.equal(windows.last7d.records, 2)
  assert.equal(windows.last30d.records, 3)
  assert.equal(windows.last30d.costUsd, 0)
})

test('counts the turn delta and not the session total', () => {
  const data = collect(FIXTURES, SINCE)
  const totals = data.records.map(
    (record) =>
      record.tokens.input +
      record.tokens.output +
      record.tokens.cacheRead +
      record.tokens.cacheWrite +
      record.tokens.reasoning,
  )

  assert.ok(totals.includes(2200))
  assert.ok(!totals.includes(3300))
})

test('keeps the newest usable limits snapshot', () => {
  const data = collect(FIXTURES, SINCE)

  assert.equal(data.limits.fetchedAtMs, Date.UTC(2026, 8, 17, 12, 45, 0))
  assert.equal(data.limits.plan, 'plus')
  assert.equal(data.limits.primary.percentUsed, 18)
  assert.equal(data.limits.secondary.percentUsed, 4.6)
  assert.equal(data.limits.monthly.percentUsed, 12)
})

test('reads the limits of the newest session even outside the window', () => {
  const future = Date.UTC(2027, 0, 1)
  const data = collect(FIXTURES, future)

  assert.equal(data.records.length, 0)
  assert.equal(data.limits.primary.percentUsed, 18)
})

test('reads the login from the id token', () => {
  const auth = path.join(FIXTURES, 'auth.json')

  assert.equal(readAccount(auth), 'puppeicaropuppe@gmail.com')
  assert.equal(readAccount(path.join(FIXTURES, 'missing.json')), undefined)

  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-codex-auth-'))
  const broken = path.join(dir, 'auth.json')
  fs.writeFileSync(broken, '{"tokens":{"id_token":"a.b.c"}}')
  assert.equal(readAccount(broken), undefined)
})

test('missing sessions report not found', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-codex-'))
  assert.throws(
    () => collect(dir, SINCE),
    (error) => error instanceof NotFoundError && error.path.endsWith('sessions'),
  )
})
