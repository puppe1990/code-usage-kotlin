import { existsSync, readdirSync, readFileSync } from 'node:fs'
import path from 'node:path'
import { NotFoundError } from './errors.mjs'
import { asNumber, asUint, isRecord, parseIsoMs } from './json.mjs'
import { emptyTokens } from './window.mjs'

const MAX_DEPTH = 3

export function parseLine(line) {
  let value
  try {
    value = JSON.parse(line)
  } catch {
    return null
  }
  if (!isRecord(value) || value.type !== 'message') return null
  if (!isRecord(value.message) || value.message.role !== 'assistant') return null
  if (!isRecord(value.usage)) return null

  const timestampMs = parseIsoMs(value.timestamp)
  if (timestampMs === undefined) return null

  const usage = value.usage
  return {
    timestampMs,
    tokens: {
      input: asUint(usage.inputTokens),
      output: asUint(usage.outputTokens),
      cacheRead: asUint(usage.cacheReadTokens),
      cacheWrite: asUint(usage.cacheWriteTokens),
      reasoning: 0,
    },
    costUsd: asNumber(usage.costUsd) ?? 0,
  }
}

export function isTranscript(filePath) {
  const name = path.basename(filePath)
  return name.endsWith('.jsonl') && !name.includes('.checkpoints.')
}

export function collect(root) {
  if (!existsSync(root)) throw new NotFoundError(root)

  const records = []
  visit(root, 0, records)
  return records
}

function visit(dir, depth, records) {
  if (depth > MAX_DEPTH) return
  let entries
  try {
    entries = readdirSync(dir, { withFileTypes: true })
  } catch {
    return
  }
  for (const entry of entries) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) {
      visit(full, depth + 1, records)
    } else if (entry.isFile() && isTranscript(full)) {
      readTranscript(full, records)
    }
  }
}

function readTranscript(filePath, records) {
  let content
  try {
    content = readFileSync(filePath, 'utf8')
  } catch {
    return
  }
  for (const line of content.split('\n')) {
    const record = parseLine(line)
    if (record !== null) records.push(record)
  }
}

export { emptyTokens }
