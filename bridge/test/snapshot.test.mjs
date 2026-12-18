import assert from 'node:assert/strict'
import fs from 'node:fs'
import http from 'node:http'
import os from 'node:os'
import path from 'node:path'
import { DatabaseSync } from 'node:sqlite'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import { buildSnapshot } from '../snapshot.mjs'
import { forgetLimits as forgetCcLimits } from '../commandcode_api.mjs'
import { forgetLimits as forgetOcGoLimits } from '../opencode_go.mjs'

const FIXTURES = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures')

function fixture(...parts) {
  return fs.readFileSync(path.join(FIXTURES, ...parts), 'utf8')
}

function spawnServer(responses) {
  const queue = [...responses]
  const server = http.createServer((req, res) => {
    const next = queue.shift() ?? { status: 500, body: '{}' }
    res.writeHead(next.status, { 'content-type': 'application/json' })
    res.end(next.body)
  })
  return new Promise((resolve) => {
    server.listen(0, '127.0.0.1', () => {
      const { port } = server.address()
      resolve({
        base: `http://127.0.0.1:${port}`,
        close: () => new Promise((done) => server.close(done)),
      })
    })
  })
}

function fixtureDb() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-snapshot-'))
  const dbPath = path.join(dir, 'opencode.db')
  const db = new DatabaseSync(dbPath)
  db.exec(
    'CREATE TABLE message (id text PRIMARY KEY, session_id text, time_created integer, time_updated integer, data text)',
  )
  const insert = db.prepare(
    'INSERT INTO message (id, session_id, time_created, time_updated, data) VALUES (?, ?, ?, ?, ?)',
  )
  const rows = [
    [
      'm1',
      '2026-09-17T12:00:00Z',
      '{"role":"assistant","cost":0.12,"tokens":{"input":1000,"output":100,"reasoning":20,"cache":{"read":500,"write":0}}}',
    ],
    [
      'm2',
      '2026-09-17T13:00:00Z',
      '{"role":"assistant","tokens":{"input":300,"output":30,"reasoning":0,"cache":{"read":0,"write":0}}}',
    ],
  ]
  for (const [id, iso, data] of rows) {
    const ms = Date.parse(iso)
    insert.run(id, 'ses', ms, ms, data)
  }
  db.close()
  return dbPath
}

function setFixtureEnv({ ccBase, ocBase, dbPath }) {
  process.env.CODE_USAGE_CC_ROOT = path.join(FIXTURES, 'commandcode')
  process.env.CODE_USAGE_CC_AUTH = path.join(FIXTURES, 'commandcode-api', 'auth.json')
  process.env.CODE_USAGE_CC_API_BASE = ccBase
  process.env.CODE_USAGE_GROK_LOG = path.join(FIXTURES, 'grok', 'unified.jsonl')
  process.env.CODE_USAGE_GROK_AUTH = path.join(FIXTURES, 'grok', 'auth.json')
  process.env.CODE_USAGE_OPENCODE_DB = dbPath
  process.env.CODE_USAGE_OPENCODE_AUTH = path.join(FIXTURES, 'opencode-go', 'auth.json')
  process.env.CODE_USAGE_OPENCODE_GO_URL = ocBase
  process.env.CODE_USAGE_CODEX_HOME = path.join(FIXTURES, 'codex')
}

function clearEnv() {
  for (const key of Object.keys(process.env)) {
    if (key.startsWith('CODE_USAGE_')) delete process.env[key]
  }
}

test('builds the four provider cards and isolates failures', async () => {
  const ccServer = await spawnServer([
    { status: 200, body: fixture('commandcode-api', 'summary.json') },
    { status: 200, body: fixture('commandcode-api', 'credits.json') },
    { status: 200, body: fixture('commandcode-api', 'subscription.json') },
  ])
  const ocServer = await spawnServer([{ status: 200, body: fixture('opencode-go', 'usage.json') }])
  const dbPath = fixtureDb()
  setFixtureEnv({ ccBase: ccServer.base, ocBase: ocServer.base, dbPath })
  forgetCcLimits()
  forgetOcGoLimits()
  const nowMs = new Date(2026, 8, 17, 15, 0, 0).getTime()

  try {
    const snapshot = await buildSnapshot({ nowMs })

    assert.equal(snapshot.generatedAtMs, nowMs)
    assert.deepEqual(
      snapshot.providers.map((provider) => provider.provider),
      ['commandCode', 'grok', 'openCode', 'codex'],
    )

    const byProvider = Object.fromEntries(
      snapshot.providers.map((usage) => [usage.provider, usage]),
    )

    const cc = byProvider.commandCode
    assert.deepEqual(cc.status, { state: 'ok' })
    assert.equal(cc.account, 'puppe-fixture')
    assert.ok(Math.abs(cc.today.costUsd - 0.3) < 1e-9)
    assert.equal(cc.today.records, 2)
    assert.equal(cc.commandCode.plan, 'GOAT')
    assert.ok(Math.abs(cc.commandCode.usagePercent - 44.9347644314) < 1e-6)
    assert.ok(Math.abs(cc.commandCode.creditsRemaining - 38.5456648998) < 1e-9)
    assert.equal(cc.commandCode.requestsThisPeriod, 7776)
    assert.ok(cc.commandCode.fiveHour)
    assert.ok(cc.commandCode.weekly)

    const grok = byProvider.grok
    assert.deepEqual(grok.status, { state: 'ok' })
    assert.equal(grok.account, 'new-fixture@example.com')
    assert.equal(grok.grok.creditUsagePercent, 46)
    assert.equal(grok.grok.tier, 'SuperGrok Plus')

    const openCode = byProvider.openCode
    assert.deepEqual(openCode.status, { state: 'ok' })
    assert.equal(openCode.account, 'OpenCode Go')
    assert.ok(Math.abs(openCode.today.costUsd - 0.12) < 1e-9)
    assert.equal(openCode.openCodeGo.weekly.percent, 21)

    const codex = byProvider.codex
    assert.deepEqual(codex.status, { state: 'ok' })
    assert.equal(codex.account, 'puppeicaropuppe@gmail.com')
    assert.equal(codex.codex.plan, 'plus')
    assert.equal(codex.codex.primary.percentUsed, 18)
    assert.equal(codex.last30d.records, 3)

    process.env.CODE_USAGE_CC_ROOT = path.join(FIXTURES, 'commandcode', 'missing')
    const degraded = await buildSnapshot({ nowMs })
    const degradedCc = degraded.providers.find((usage) => usage.provider === 'commandCode')
    assert.equal(degradedCc.status.state, 'notFound')
    assert.ok(degradedCc.status.path.endsWith('missing'))
    const degradedCodex = degraded.providers.find((usage) => usage.provider === 'codex')
    assert.deepEqual(degradedCodex.status, { state: 'ok' })
  } finally {
    forgetCcLimits()
    forgetOcGoLimits()
    clearEnv()
    await ccServer.close()
    await ocServer.close()
  }
})
