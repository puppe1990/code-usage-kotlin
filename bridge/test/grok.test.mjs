import assert from 'node:assert/strict'
import path from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import { faker } from '@faker-js/faker'
import { collect, liveUserId, parseLine, readAccount } from '../grok.mjs'
import { NotFoundError } from '../errors.mjs'

const FIXTURES = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures', 'grok')
const LOG = path.join(FIXTURES, 'unified.jsonl')
const AUTH = path.join(FIXTURES, 'auth.json')
const SINCE = Date.UTC(2026, 7, 17, 0, 0, 0)

test('parses the last valid billing event', () => {
  const data = collect(LOG, SINCE, undefined)

  assert.equal(data.limits.creditUsagePercent, 46)
  assert.equal(data.limits.periodStartMs, Date.parse('2026-09-17T13:25:23.983555+00:00'))
  assert.equal(data.limits.periodEndMs, Date.parse('2026-09-24T13:25:23.983555+00:00'))
  assert.equal(data.limits.tier, 'SuperGrok Plus')
  assert.equal(data.limits.fetchedAtMs, Date.parse('2026-09-17T14:22:36.406+00:00'))
})

test('keeps the active account when the newest config omits the percentage', () => {
  const data = collect(path.join(FIXTURES, 'switched-account.jsonl'), SINCE, undefined)

  assert.equal(data.limits.creditUsagePercent, null)
  assert.equal(data.limits.tier, 'SuperGrok Plus')
  assert.equal(data.limits.fetchedAtMs, Date.parse('2026-09-18T12:43:06.588+00:00'))
  assert.equal(data.limits.periodStartMs, Date.parse('2026-09-18T12:30:51.769833+00:00'))
})

test('shows the limits of the live account only', () => {
  const pathSessions = path.join(FIXTURES, 'sessions.jsonl')
  const personal = collect(pathSessions, SINCE, 'user-personal')

  assert.equal(personal.limits.tier, 'SuperGrok')
  assert.equal(personal.limits.creditUsagePercent, null)
  assert.equal(personal.limits.fetchedAtMs, Date.parse('2026-09-25T16:28:41.525Z'))

  const work = collect(pathSessions, SINCE, 'user-work')
  assert.equal(work.limits.creditUsagePercent, 3)
  assert.equal(work.limits.fetchedAtMs, Date.parse('2026-09-25T13:00:45.249Z'))

  assert.equal(collect(pathSessions, SINCE, 'user-elsewhere').limits, null)
})

test('logs without a user id keep the newest line', () => {
  const data = collect(LOG, SINCE, 'user-anything')

  assert.equal(data.limits.fetchedAtMs, Date.parse('2026-09-17T14:22:36.406+00:00'))
})

test('parses inference records with cache split', () => {
  const data = collect(LOG, SINCE, undefined)

  assert.equal(data.records.length, 3)
  const totals = data.records.reduce(
    (acc, record) => ({
      input: acc.input + record.tokens.input,
      cacheRead: acc.cacheRead + record.tokens.cacheRead,
      output: acc.output + record.tokens.output,
    }),
    { input: 0, cacheRead: 0, output: 0 },
  )
  assert.deepEqual(totals, { input: 2000, cacheRead: 1500, output: 200 })
})

test('filters records older than since', () => {
  const data = collect(LOG, Date.UTC(2026, 8, 17, 0, 0, 0), undefined)

  assert.equal(data.records.length, 2)
})

test('reads the account email and live user id from auth', () => {
  faker.seed(77)
  assert.equal(readAccount(AUTH), 'new-fixture@example.com')
  assert.equal(liveUserId(AUTH), 'user-new-fixture')
  assert.equal(readAccount(path.join(FIXTURES, 'missing.json')), undefined)
  assert.equal(liveUserId(path.join(FIXTURES, 'missing.json')), undefined)
})

test('parses a single inference line and ignores other shapes', () => {
  const line = JSON.stringify({
    ts: '2026-09-17T12:00:00.000Z',
    pid: 42,
    msg: 'shell.turn.inference_done',
    ctx: { prompt_tokens: 100, cached_prompt_tokens: 40, completion_tokens: 5 },
  })

  const event = parseLine(line)

  assert.deepEqual(event.event.record.tokens, {
    input: 60,
    output: 5,
    cacheRead: 40,
    cacheWrite: 0,
    reasoning: 0,
  })
  assert.equal(parseLine('not json'), null)
  assert.equal(parseLine('{"ts":"2026-09-17T12:00:00Z","msg":"other"}'), null)
})

test('missing log reports not found', () => {
  assert.throws(
    () => collect(path.join(FIXTURES, 'missing.jsonl'), SINCE, undefined),
    NotFoundError,
  )
})
