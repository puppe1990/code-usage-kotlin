import http from 'node:http'
import { buildSnapshot } from './snapshot.mjs'

export const DEFAULT_PORT = 18771
export const DEFAULT_BIND = '127.0.0.1'

function sendJson(res, status, payload) {
  const body = JSON.stringify(payload)
  res.writeHead(status, {
    'content-type': 'application/json; charset=utf-8',
    'cache-control': 'no-store',
    'content-length': Buffer.byteLength(body),
  })
  res.end(body)
}

export function createRequestHandler({ snapshotFn = buildSnapshot } = {}) {
  async function route(req, res) {
    const method = req.method ?? 'GET'
    const path = (req.url ?? '/').split('?')[0]
    if (method !== 'GET') {
      sendJson(res, 405, { error: `método ${method} não suportado` })
      return
    }
    if (path === '/') {
      sendJson(res, 200, { ok: true, app: 'code-usage-bridge' })
      return
    }
    if (path === '/snapshot') {
      try {
        const snapshot = await snapshotFn()
        sendJson(res, 200, snapshot)
      } catch (error) {
        sendJson(res, 500, { error: error instanceof Error ? error.message : String(error) })
      }
      return
    }
    sendJson(res, 404, { error: `rota ${path} não encontrada` })
  }

  return function handle(req, res) {
    route(req, res).catch((error) => {
      try {
        sendJson(res, 500, { error: error instanceof Error ? error.message : String(error) })
      } catch {
        // response already sent
      }
    })
  }
}

export function startSnapshotServer({
  port = DEFAULT_PORT,
  bind = DEFAULT_BIND,
  snapshotFn = buildSnapshot,
} = {}) {
  const server = http.createServer(createRequestHandler({ snapshotFn }))
  return new Promise((resolve, reject) => {
    server.once('error', reject)
    server.listen(port, bind, () => {
      const address = server.address()
      resolve({
        port: address.port,
        server,
        close: () => new Promise((done) => server.close(() => done())),
      })
    })
  })
}
