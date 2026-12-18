import assert from 'node:assert/strict'
import fs from 'node:fs'
import http from 'node:http'
import os from 'node:os'
import path from 'node:path'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import { faker } from '@faker-js/faker'
import {
  fetchLimits,
  forgetLimits,
  planMonthlyCredits,
  planName,
  parseLimits,
  readAccount,
  readToken,
  refreshCache,
} from '../commandcode_api.mjs'
import { FailedError, NotFoundError } from '../errors.mjs'

const FIXTURES = path.join(
  path.dirname(fileURLToPath(import.meta.url)),
  'fixtures',
  'commandcode-api',
)

function fixture(name) {
  return fs.readFileSync(path.join(FIXTURES, name), 'utf8')
}

function fixedNowMs() {
  return Date.UTC(2026, 8, 17, 18, 0, 0)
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

test('maps plan limits and renewal from api payloads', () => {
  const limits = parseLimits(
    fixture('summary.json'),
    fixture('credits.json'),
    fixture('subscription.json'),
    fixedNowMs(),
  )

  assert.equal(limits.plan, 'GOAT')
  assert.equal(limits.planId, 'individual-goat')
  assert.equal(limits.status, 'active')
  assert.ok(Math.abs(limits.usagePercent - 44.9347644314) < 1e-6)
  assert.ok(Math.abs(limits.creditsTotal - 70) < 1e-9)
  assert.ok(Math.abs(limits.creditsRemaining - 38.5456648998) < 1e-9)
  assert.equal(limits.requestsThisPeriod, 7776)
  assert.equal(limits.periodBasis, 'billing-period')
  assert.equal(limits.daysToRenew, 23)
  assert.equal(limits.renewsAtMs, Date.UTC(2026, 9, 10, 15, 54, 42))
  assert.ok(Math.abs(limits.fiveHour.percentUsed - (0.433224008 / 14) * 100) < 1e-9)
  assert.equal(limits.fiveHour.resetAtMs, 1789701545210)
  assert.ok(Math.abs(limits.weekly.percentUsed - (0.6025898049 / 35) * 100) < 1e-9)
  assert.equal(limits.weekly.resetAtMs, 1790266576342)
})

test('falls back to the spent pool when the plan is inactive', () => {
  const subscription = fixture('subscription.json').replace('"active"', '"canceled"')

  const limits = parseLimits(
    fixture('summary.json'),
    fixture('credits.json'),
    subscription,
    fixedNowMs(),
  )

  assert.equal(limits.status, 'canceled')
  const pool = 34.1027526312 + 38.5456648998
  assert.ok(Math.abs(limits.creditsTotal - pool) < 1e-9)
  assert.ok(Math.abs(limits.usagePercent - (34.1027526312 / pool) * 100) < 1e-9)
})

test('rejects payloads without credits', () => {
  assert.throws(
    () =>
      parseLimits(
        fixture('summary.json'),
        '{"credits":null}',
        fixture('subscription.json'),
        fixedNowMs(),
      ),
    FailedError,
  )
})

test('maps plan ids to names and credits', () => {
  assert.equal(planName('individual-goat'), 'GOAT')
  assert.equal(planMonthlyCredits('individual-goat'), 70)
  assert.equal(planName('individual-max'), 'Max')
  assert.equal(planMonthlyCredits('teams-pro'), 40)
  assert.equal(planName('individual-unknown'), undefined)
})

test('reads the token and account from the auth file', () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-cc-'))
  const auth = path.join(dir, 'auth.json')
  fs.writeFileSync(auth, fixture('auth.json'))

  assert.equal(readToken(auth), 'fixture-token')
  assert.equal(readAccount(auth), 'puppe-fixture')
  assert.throws(() => readToken(path.join(dir, 'missing.json')), NotFoundError)
  assert.equal(readAccount(path.join(dir, 'missing.json')), undefined)
})

test('fetches and parses the three endpoints', async () => {
  const server = await spawnServer([
    { status: 200, body: fixture('summary.json') },
    { status: 200, body: fixture('credits.json') },
    { status: 200, body: fixture('subscription.json') },
  ])
  try {
    const limits = await fetchLimits({
      baseUrl: server.base,
      token: 'token',
      nowMs: fixedNowMs(),
    })

    assert.equal(limits.plan, 'GOAT')
  } finally {
    await server.close()
  }
})

test('reports an endpoint failure with its url', async () => {
  const server = await spawnServer([{ status: 500, body: '{}' }])
  try {
    await assert.rejects(
      () =>
        fetchLimits({
          baseUrl: server.base,
          token: 'token',
          nowMs: fixedNowMs(),
        }),
      (error) => error instanceof FailedError && error.message.includes('/alpha/usage/summary'),
    )
  } finally {
    await server.close()
  }
})

test('refresh cache fetches once within the ttl and keeps last on failure', async () => {
  faker.seed(2026)
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'code-usage-cc-cache-'))
  const auth = path.join(dir, 'auth.json')
  fs.writeFileSync(auth, fixture('auth.json'))
  const server = await spawnServer([
    { status: 200, body: fixture('summary.json') },
    { status: 200, body: fixture('credits.json') },
    { status: 200, body: fixture('subscription.json') },
  ])
  let calls = 0
  const fetchImpl = (...args) => {
    calls += 1
    return fetch(...args)
  }
  try {
    forgetLimits()
    const now = fixedNowMs()
    const first = await refreshCache({
      authPath: auth,
      baseUrl: server.base,
      fetchImpl,
      nowMs: now,
    })
    assert.equal(first.plan, 'GOAT')
    assert.equal(calls, 3)

    const cached = await refreshCache({
      authPath: auth,
      baseUrl: server.base,
      fetchImpl,
      nowMs: now + 60_000,
    })
    assert.equal(cached.plan, 'GOAT')
    assert.equal(calls, 3)

    const afterFailure = await refreshCache({
      authPath: auth,
      baseUrl: server.base,
      fetchImpl,
      nowMs: now + 600_000,
    })
    assert.equal(afterFailure.plan, 'GOAT')
    assert.equal(calls, 4)
  } finally {
    forgetLimits()
    await server.close()
  }
})
