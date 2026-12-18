import assert from 'node:assert/strict'
import path from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import { faker } from '@faker-js/faker'
import { collect, parseLine } from '../commandcode.mjs'
import { NotFoundError } from '../errors.mjs'
import { summarize } from '../window.mjs'

const FIXTURES = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures', 'commandcode')

test('parses assistant usage lines', () => {
  faker.seed(101)
  const input = faker.number.int({ min: 100, max: 5000 })
  const output = faker.number.int({ min: 10, max: 500 })
  const line = JSON.stringify({
    type: 'message',
    id: 'm2',
    timestamp: '2026-09-17T12:00:30Z',
    message: { role: 'assistant', content: [] },
    usage: {
      inputTokens: input,
      outputTokens: output,
      cacheReadTokens: 50,
      cacheWriteTokens: 10,
      costUsd: 0.1,
    },
  })

  const record = parseLine(line)

  assert.equal(record.timestampMs, Date.UTC(2026, 8, 17, 12, 0, 30))
  assert.equal(record.costUsd, 0.1)
  assert.deepEqual(record.tokens, {
    input,
    output,
    cacheRead: 50,
    cacheWrite: 10,
    reasoning: 0,
  })
})

test('ignores non-assistant and malformed lines', () => {
  assert.equal(parseLine('{"type":"session","id":"s","timestamp":"2026-09-17T12:00:00Z"}'), null)
  assert.equal(
    parseLine(
      '{"type":"message","timestamp":"2026-09-17T12:00:00Z","message":{"role":"user"},"usage":{"costUsd":1}}',
    ),
    null,
  )
  assert.equal(
    parseLine(
      '{"type":"message","timestamp":"2026-09-17T12:00:00Z","message":{"role":"assistant"}}',
    ),
    null,
  )
  assert.equal(parseLine('not json at all'), null)
  assert.equal(
    parseLine(
      '{"type":"message","timestamp":"not-a-date","message":{"role":"assistant"},"usage":{"costUsd":9.99}}',
    ),
    null,
  )
})

test('tolerates missing usage fields', () => {
  const line =
    '{"type":"message","timestamp":"2026-09-17T12:00:00Z","message":{"role":"assistant"},"usage":{"costUsd":0.5}}'

  const record = parseLine(line)

  assert.deepEqual(record.tokens, {
    input: 0,
    output: 0,
    cacheRead: 0,
    cacheWrite: 0,
    reasoning: 0,
  })
  assert.equal(record.costUsd, 0.5)
})

test('collects every transcript and skips checkpoints', () => {
  const records = collect(FIXTURES)

  assert.equal(records.length, 5)
  assert.ok(records.every((record) => record.costUsd < 100))
})

test('summarizes fixture windows', () => {
  const records = collect(FIXTURES)
  const now = new Date(2026, 8, 17, 15, 0, 0).getTime()
  const windows = summarize(records, now)

  assert.ok(Math.abs(windows.today.costUsd - 0.3) < 1e-9)
  assert.equal(windows.today.records, 2)
  assert.equal(windows.today.tokens.input, 3000)
  assert.equal(windows.today.tokens.output, 300)
  assert.equal(windows.today.tokens.cacheRead, 150)
  assert.equal(windows.today.tokens.cacheWrite, 30)
  assert.ok(Math.abs(windows.last7d.costUsd - 0.35) < 1e-9)
  assert.equal(windows.last7d.records, 3)
  assert.ok(Math.abs(windows.last30d.costUsd - 1.35) < 1e-9)
  assert.equal(windows.last30d.records, 4)
})

test('missing root reports not found', () => {
  assert.throws(
    () => collect(path.join(FIXTURES, 'does-not-exist')),
    (error) => error instanceof NotFoundError && error.path.endsWith('does-not-exist'),
  )
})
