import assert from 'node:assert/strict'
import fs from 'node:fs'
import http from 'node:http'
import os from 'node:os'
import path from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import {
  fetchLimits,
  forgetLimits,
  parseUsage,
  readAccount,
  readApiKey,
  refreshCache,
} from '../opencode_go.mjs'
import { FailedError, NotFoundError } from '../errors.mjs'

const FIXTURES = path.join(path.dirname(fileURLToPath(import.meta.url)), 'fixtures', 'opencode-go')

function fixture(name) {
  return fs.readFileSync(path.join(FIXTURES, name), 'utf8')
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

test('parses the three usage windows', () => {
  const limits = parseUsage(fixture('usage.json'), Date.now())

  assert.equal(limits.rolling.percent, 11)
  assert.equal(limits.rolling.status, 'ok')
  assert.equal(limits.rolling.resetsAtMs, Date.parse('2026-09-18T02:40:19.375Z'))
  assert.equal(limits.weekly.percent, 21)
  assert.equal(limits.weekly.resetsAtMs, Date.parse('2026-09-21T00:00:00.000Z'))
  assert.equal(limits.monthly.percent, 10)
  assert.equal(limits.monthly.resetsAtMs, Date.parse('2026-10-16T12:54:30.000Z'))
})

test('drops windows missing percent or reset', () => {
  const limits = parseUsage(
    '{"usage":{"rolling":{"percent":5},"weekly":{"resetsAt":"2026-09-21T00:00:00Z"}}}',
    Date.now(),
  )

  assert.equal(limits.rolling, undefined)
  assert.equal(limits.weekly, undefined)
  assert.equal(limits.monthly, undefined)
})

test('clamps percent to the zero to hundred range', () => {
  const limits = parseUsage(
    '{"usage":{"rolling":{"percent":140,"resetsAt":"2026-09-21T00:00:00Z"}}}',
    Date.now(),
  )

  assert.equal(limits.rolling.percent, 100)
})

test('rejects payloads without usage', () => {
  assert.throws(() => parseUsage('{"usage":null}', Date.now()), FailedError)
})

test('reads the opencode-go key from auth json', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-ocgo-'))
  const auth = path.join(dir, 'auth.json')
  fs.writeFileSync(auth, fixture('auth.json'))

  assert.equal(readApiKey(auth), 'go-fixture-key')
  assert.throws(() => readApiKey(path.join(dir, 'missing.json')), NotFoundError)
})

test('reads the account label from the auth file', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-ocgo-acc-'))
  const auth = path.join(dir, 'auth.json')
  fs.writeFileSync(auth, fixture('auth.json'))

  assert.equal(readAccount(auth), 'OpenCode Go')

  fs.writeFileSync(auth, '{"opencode":{"type":"api","key":"zen-fixture-key"}}')
  assert.equal(readAccount(auth), 'OpenCode Zen')
  assert.equal(readAccount(path.join(dir, 'missing.json')), undefined)
})

test('fetches and parses the usage endpoint', async () => {
  const server = await spawnServer([{ status: 200, body: fixture('usage.json') }])
  try {
    const limits = await fetchLimits({
      url: server.base,
      apiKey: 'go-key',
      nowMs: Date.now(),
    })

    assert.equal(limits.rolling.percent, 11)
  } finally {
    await server.close()
  }
})

test('reports an endpoint failure with its status', async () => {
  const server = await spawnServer([{ status: 401, body: '{}' }])
  try {
    await assert.rejects(
      () => fetchLimits({ url: server.base, apiKey: 'go-key', nowMs: Date.now() }),
      (error) => error instanceof FailedError && error.message.includes('HTTP 401'),
    )
  } finally {
    await server.close()
  }
})

test('refresh cache keeps the last known limits on failure', async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-ocgo-cache-'))
  const auth = path.join(dir, 'auth.json')
  fs.writeFileSync(auth, fixture('auth.json'))
  const server = await spawnServer([{ status: 200, body: fixture('usage.json') }])
  let calls = 0
  const fetchImpl = (...args) => {
    calls += 1
    return fetch(...args)
  }
  try {
    forgetLimits()
    const now = Date.now()
    const first = await refreshCache({ authPath: auth, url: server.base, fetchImpl, nowMs: now })
    assert.equal(first.weekly.percent, 21)
    assert.equal(calls, 1)

    const afterFailure = await refreshCache({
      authPath: auth,
      url: server.base,
      fetchImpl,
      nowMs: now + 600_000,
    })
    assert.equal(afterFailure.weekly.percent, 21)
    assert.equal(calls, 2)
  } finally {
    forgetLimits()
    await server.close()
  }
})
