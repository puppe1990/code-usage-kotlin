import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { DatabaseSync } from 'node:sqlite'
import test from 'node:test'
import { collect, parseMessageData } from '../opencode.mjs'
import { FailedError, NotFoundError } from '../errors.mjs'
import { summarize } from '../window.mjs'

const TS = Date.UTC(2026, 8, 17, 12, 0, 0)
const SINCE = Date.UTC(2026, 7, 17, 0, 0, 0)

function fixtureDb() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-oc-'))
  const dbPath = path.join(dir, 'opencode.db')
  const db = new DatabaseSync(dbPath)
  db.exec(`CREATE TABLE message (
    id text PRIMARY KEY,
    session_id text NOT NULL,
    time_created integer NOT NULL,
    time_updated integer NOT NULL,
    data text NOT NULL
  )`)
  const insert = db.prepare(
    'INSERT INTO message (id, session_id, time_created, time_updated, data) VALUES (?, ?, ?, ?, ?)',
  )
  const rows = [
    [
      'msg_today',
      '2026-09-17T12:00:00Z',
      '{"role":"assistant","cost":0.12,"tokens":{"input":1000,"output":100,"reasoning":20,"cache":{"read":500,"write":0}}}',
    ],
    [
      'msg_week',
      '2026-09-07T12:00:00Z',
      '{"role":"assistant","cost":0.25,"tokens":{"input":2000,"output":200,"reasoning":0,"cache":{"read":0,"write":0}}}',
    ],
    [
      'msg_user',
      '2026-09-17T12:30:00Z',
      '{"role":"user","tokens":{"input":10,"output":0,"reasoning":0,"cache":{"read":0,"write":0}}}',
    ],
    [
      'msg_no_cost',
      '2026-09-17T13:00:00Z',
      '{"role":"assistant","tokens":{"input":300,"output":30,"reasoning":0,"cache":{"read":0,"write":0}}}',
    ],
    [
      'msg_old',
      '2026-08-08T12:00:00Z',
      '{"role":"assistant","cost":9.99,"tokens":{"input":9000,"output":900,"reasoning":0,"cache":{"read":0,"write":0}}}',
    ],
    ['msg_broken', '2026-09-17T14:00:00Z', 'not json'],
  ]
  for (const [id, iso, data] of rows) {
    const ms = Date.parse(iso)
    insert.run(id, 'ses_test', ms, ms, data)
  }
  db.close()
  return dbPath
}

test('parses assistant message payload', () => {
  const record = parseMessageData(
    TS,
    '{"role":"assistant","cost":0.12,"tokens":{"input":1000,"output":100,"reasoning":20,"cache":{"read":500,"write":5}}}',
  )

  assert.equal(record.timestampMs, TS)
  assert.equal(record.costUsd, 0.12)
  assert.deepEqual(record.tokens, {
    input: 1000,
    output: 100,
    reasoning: 20,
    cacheRead: 500,
    cacheWrite: 5,
  })
})

test('ignores user messages, missing tokens and broken json', () => {
  assert.equal(parseMessageData(TS, '{"role":"user"}'), null)
  assert.equal(parseMessageData(TS, '{"role":"assistant"}'), null)
  assert.equal(parseMessageData(TS, 'not json'), null)
})

test('aggregates messages from the fixture database', () => {
  const db = fixtureDb()
  const records = collect(db, SINCE)
  const now = new Date(2026, 8, 17, 15, 0, 0).getTime()
  const windows = summarize(records, now)

  assert.equal(records.length, 3)
  assert.ok(Math.abs(windows.today.costUsd - 0.12) < 1e-9)
  assert.equal(windows.today.records, 2)
  assert.equal(windows.today.tokens.input, 1300)
  assert.equal(windows.today.tokens.output, 130)
  assert.equal(windows.today.tokens.reasoning, 20)
  assert.equal(windows.today.tokens.cacheRead, 500)
  assert.equal(windows.last7d.records, 2)
  assert.ok(Math.abs(windows.last30d.costUsd - 0.37) < 1e-9)
  assert.equal(windows.last30d.records, 3)
})

test('opens the database read only', () => {
  const db = fixtureDb()
  fs.chmodSync(db, 0o444)

  assert.equal(collect(db, SINCE).length, 3)
})

test('missing database reports not found', () => {
  const missing = path.join(os.tmpdir(), 'code-usage-missing', 'nope.db')
  assert.throws(
    () => collect(missing, SINCE),
    (error) => error instanceof NotFoundError && error.path === missing,
  )
})

test('database without the message table reports the schema error', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-oc-empty-'))
  const dbPath = path.join(dir, 'opencode.db')
  const db = new DatabaseSync(dbPath)
  db.close()

  assert.throws(
    () => collect(dbPath, SINCE),
    (error) =>
      error instanceof FailedError && error.message.startsWith('opencode.db: no such table'),
  )
})
