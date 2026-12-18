#!/usr/bin/env node
/** Entrypoint: `node scripts/bridge/start.mjs [--port N] [--bind HOST]`. */
import { DEFAULT_BIND, DEFAULT_PORT, startSnapshotServer } from './server.mjs'

const argv = process.argv.slice(2)

function option(name, fallback) {
  const at = argv.indexOf(name)
  return at >= 0 && argv[at + 1] ? argv[at + 1] : fallback
}

function parsePort(raw) {
  const port = Number(raw)
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error(`porta ${JSON.stringify(raw)} não é inteira 1–65535`)
  }
  return port
}

const port = parsePort(option('--port', process.env.CODE_USAGE_BRIDGE_PORT ?? String(DEFAULT_PORT)))
const bind = option('--bind', process.env.CODE_USAGE_BRIDGE_BIND ?? DEFAULT_BIND)
const instance = await startSnapshotServer({ port, bind })
console.log(`Code Usage bridge em http://${bind}:${instance.port}/`)

function stop() {
  instance
    .close()
    .catch(() => {})
    .finally(() => process.exit(0))
}

process.on('SIGINT', stop)
process.on('SIGTERM', stop)
