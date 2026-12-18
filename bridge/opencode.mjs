import { existsSync } from 'node:fs'
import path from 'node:path'
import { DatabaseSync } from 'node:sqlite'
import { FailedError, NotFoundError } from './errors.mjs'
import { asNumber, asUint, isRecord } from './json.mjs'

export function parseMessageData(timeCreatedMs, data) {
  let value
  try {
    value = JSON.parse(data)
  } catch {
    return null
  }
  if (!isRecord(value) || value.role !== 'assistant') return null
  const tokens = value.tokens
  if (!isRecord(tokens)) return null
  const cache = isRecord(tokens.cache) ? tokens.cache : undefined

  return {
    timestampMs: timeCreatedMs,
    tokens: {
      input: asUint(tokens.input),
      output: asUint(tokens.output),
      reasoning: asUint(tokens.reasoning),
      cacheRead: asUint(cache?.read),
      cacheWrite: asUint(cache?.write),
    },
    costUsd: asNumber(value.cost) ?? 0,
  }
}

export function collect(dbPath, sinceMs) {
  if (!existsSync(dbPath)) throw new NotFoundError(dbPath)

  let db
  try {
    db = new DatabaseSync(dbPath, { readOnly: true })
    const rows = db
      .prepare('SELECT `time_created`, `data` FROM `message` WHERE `time_created` >= ?')
      .all(Math.trunc(sinceMs))
    const records = []
    for (const row of rows) {
      const record = parseMessageData(Number(row.time_created), String(row.data))
      if (record !== null) records.push(record)
    }
    return records
  } catch (error) {
    const detail = error instanceof Error ? error.message : String(error)
    throw new FailedError(`${path.basename(dbPath)}: ${detail}`)
  } finally {
    try {
      db?.close()
    } catch {
      // ignore close errors
    }
  }
}
