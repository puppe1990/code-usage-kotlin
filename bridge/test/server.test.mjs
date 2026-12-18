import assert from 'node:assert/strict'
import test from 'node:test'
import { faker } from '@faker-js/faker'
import { startSnapshotServer } from '../server.mjs'

function request(base, urlPath, method = 'GET') {
  return fetch(`${base}${urlPath}`, { method })
}

test('serves health, snapshot and errors', async () => {
  faker.seed(2026)
  const generatedAtMs = faker.date.soon({ days: 1 }).getTime()
  const snapshotFn = async () => ({ generatedAtMs, providers: [] })
  const instance = await startSnapshotServer({ port: 0, bind: '127.0.0.1', snapshotFn })
  const base = `http://127.0.0.1:${instance.port}`

  try {
    const health = await request(base, '/')
    assert.equal(health.status, 200)
    assert.deepEqual(await health.json(), { ok: true, app: 'code-usage-bridge' })

    const snapshot = await request(base, '/snapshot')
    assert.equal(snapshot.status, 200)
    assert.deepEqual(await snapshot.json(), { generatedAtMs, providers: [] })
    assert.equal(snapshot.headers.get('cache-control'), 'no-store')

    assert.equal((await request(base, '/snapshot', 'POST')).status, 405)
    assert.equal((await request(base, '/nope')).status, 404)
  } finally {
    await instance.close()
  }
})

test('reports snapshot failures as json 500', async () => {
  const instance = await startSnapshotServer({
    port: 0,
    bind: '127.0.0.1',
    snapshotFn: async () => {
      throw new Error('boom')
    },
  })
  try {
    const reply = await request(`http://127.0.0.1:${instance.port}`, '/snapshot')
    assert.equal(reply.status, 500)
    assert.deepEqual(await reply.json(), { error: 'boom' })
  } finally {
    await instance.close()
  }
})
