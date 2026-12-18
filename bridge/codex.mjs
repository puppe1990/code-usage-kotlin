import { existsSync, readdirSync, readFileSync } from 'node:fs'
import path from 'node:path'
import { codexAuthPath, codexHome } from './paths.mjs'
import { NotFoundError } from './errors.mjs'
import { asUint, clamp, isRecord, parseIsoMs } from './json.mjs'
import { emptyTokens } from './window.mjs'

const MAX_DEPTH = 4

function totalTokens(tokens) {
  return tokens.input + tokens.output + tokens.cacheRead + tokens.cacheWrite + tokens.reasoning
}

function turnTokens(info) {
  const usage =
    isRecord(info) && isRecord(info.last_token_usage) ? info.last_token_usage : undefined
  if (usage === undefined) return emptyTokens()

  const count = (key) => asUint(usage[key])
  const cached = count('cached_input_tokens')
  const written = count('cache_write_input_tokens')
  const reasoning = count('reasoning_output_tokens')
  return {
    input: Math.max(0, Math.max(0, count('input_tokens') - cached) - written),
    output: Math.max(0, count('output_tokens') - reasoning),
    cacheRead: cached,
    cacheWrite: written,
    reasoning,
  }
}

function windowValue(value) {
  if (!isRecord(value)) return undefined
  const percentUsed =
    typeof value.used_percent === 'number' && Number.isFinite(value.used_percent)
      ? value.used_percent
      : undefined
  if (percentUsed === undefined) return undefined
  const windowMinutes = Number.isInteger(value.window_minutes) ? value.window_minutes : undefined
  const resetsAtMs = Number.isInteger(value.resets_at) ? value.resets_at * 1000 : undefined
  return { percentUsed, windowMinutes, resetsAtMs }
}

function monthlyWindow(value) {
  const direct = windowValue(value.monthly)
  if (direct !== undefined) return direct

  const limit = value.individual_limit
  if (limit === null || limit === undefined || !isRecord(limit)) return undefined
  const remainingPercent =
    typeof limit.remaining_percent === 'number' && Number.isFinite(limit.remaining_percent)
      ? limit.remaining_percent
      : undefined
  if (remainingPercent === undefined) return undefined
  const resetsAtMs = Number.isInteger(limit.resets_at) ? limit.resets_at * 1000 : undefined
  return {
    percentUsed: clamp(100 - remainingPercent, 0, 100),
    windowMinutes: 30 * 24 * 60,
    resetsAtMs,
  }
}

function limitsSnapshot(value, fetchedAtMs) {
  const primary = windowValue(value.primary)
  const secondary = windowValue(value.secondary)
  const monthly = monthlyWindow(value)
  const plan = typeof value.plan_type === 'string' ? value.plan_type : undefined
  if (primary === undefined && secondary === undefined && monthly === undefined) return null
  return { primary, secondary, monthly, plan, fetchedAtMs }
}

export function parseLine(line) {
  let value
  try {
    value = JSON.parse(line)
  } catch {
    return null
  }
  if (!isRecord(value) || value.type !== 'event_msg') return null
  const payload = value.payload
  if (!isRecord(payload) || payload.type !== 'token_count') return null
  const timestampMs = parseIsoMs(value.timestamp)
  if (timestampMs === undefined) return null

  const tokens =
    payload.info !== undefined && payload.info !== null ? turnTokens(payload.info) : emptyTokens()
  const limits = isRecord(payload.rate_limits)
    ? limitsSnapshot(payload.rate_limits, timestampMs)
    : null
  return { timestampMs, tokens, limits }
}

function rolloutDate(filePath) {
  const name = path.basename(filePath)
  if (!name.startsWith('rollout-')) return undefined
  const stamp = name.slice('rollout-'.length)
  if (stamp.length < 19) return undefined
  const text = `${stamp.slice(0, 10)}T${stamp.slice(11, 19).replace(/-/g, ':')}Z`
  return parseIsoMs(text)
}

function isRollout(filePath) {
  const name = path.basename(filePath)
  return name.startsWith('rollout-') && name.endsWith('.jsonl')
}

function visit(dir, depth, files) {
  if (depth > MAX_DEPTH) return
  let entries
  try {
    entries = readdirSync(dir, { withFileTypes: true })
  } catch {
    return
  }
  for (const entry of entries) {
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) visit(full, depth + 1, files)
    else if (entry.isFile() && isRollout(full)) files.push(full)
  }
}

function readRollout(filePath) {
  let content
  try {
    content = readFileSync(filePath, 'utf8')
  } catch {
    return []
  }
  const events = []
  for (const line of content.split('\n')) {
    const event = parseLine(line)
    if (event !== null) events.push(event)
  }
  return events
}

export function collect(home, sinceMs) {
  const sessions = path.join(home, 'sessions')
  if (!existsSync(sessions)) throw new NotFoundError(sessions)

  const files = []
  visit(sessions, 0, files)
  files.sort((left, right) => (rolloutDate(right) ?? 0) - (rolloutDate(left) ?? 0))

  const records = []
  let limits = null
  for (const [index, filePath] of files.entries()) {
    if (index > 0) {
      const date = rolloutDate(filePath)
      if (date !== undefined && date < sinceMs) continue
    }
    for (const event of readRollout(filePath)) {
      if (event.timestampMs >= sinceMs && totalTokens(event.tokens) > 0) {
        records.push({ timestampMs: event.timestampMs, tokens: event.tokens, costUsd: 0 })
      }
      if (
        event.limits !== null &&
        (limits === null || limits.fetchedAtMs <= event.limits.fetchedAtMs)
      ) {
        limits = event.limits
      }
    }
  }
  return { records, limits }
}

export function readAccount(authPath = codexAuthPath()) {
  try {
    const value = JSON.parse(readFileSync(authPath, 'utf8'))
    const token = isRecord(value) && isRecord(value.tokens) ? value.tokens.id_token : undefined
    if (typeof token !== 'string') return undefined
    const payload = token.split('.')[1]
    if (!payload) return undefined
    const claims = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'))
    if (!isRecord(claims)) return undefined
    const email = claims.email
    if (typeof email !== 'string') return undefined
    const trimmed = email.trim()
    return trimmed.length > 0 ? trimmed : undefined
  } catch {
    return undefined
  }
}

export function sessionsPathForTests(home = codexHome()) {
  return path.join(home, 'sessions')
}
