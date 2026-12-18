import { existsSync, readFileSync } from 'node:fs'
import { FailedError, NotFoundError } from './errors.mjs'
import { asNumber, asUint, isRecord, parseIsoMs } from './json.mjs'

function newestCredential(authPath) {
  let value
  try {
    value = JSON.parse(readFileSync(authPath, 'utf8'))
  } catch {
    return undefined
  }
  if (!isRecord(value)) return undefined

  let best
  let bestCreatedMs = -Infinity
  for (const credential of Object.values(value)) {
    if (!isRecord(credential)) continue
    const email = credential.email
    if (typeof email !== 'string' || email.length === 0) continue
    const createdMs = parseIsoMs(credential.create_time) ?? -Infinity
    if (best === undefined || createdMs >= bestCreatedMs) {
      best = credential
      bestCreatedMs = createdMs
    }
  }
  return best
}

export function readAccount(authPath) {
  const credential = newestCredential(authPath)
  return typeof credential?.email === 'string' && credential.email.length > 0
    ? credential.email
    : undefined
}

export function liveUserId(authPath) {
  const credential = newestCredential(authPath)
  return typeof credential?.user_id === 'string' && credential.user_id.length > 0
    ? credential.user_id
    : undefined
}

function billingEvent(context, timestampMs) {
  const config = context.config
  if (!isRecord(config)) return null
  const period = config.currentPeriod
  if (!isRecord(period)) return null
  const periodStartMs = parseIsoMs(period.start)
  const periodEndMs = parseIsoMs(period.end)
  if (periodStartMs === undefined || periodEndMs === undefined) return null

  return {
    type: 'billing',
    limits: {
      creditUsagePercent: asNumber(config.creditUsagePercent) ?? null,
      periodStartMs,
      periodEndMs,
      tier: typeof context.subscriptionTier === 'string' ? context.subscriptionTier : undefined,
      fetchedAtMs: timestampMs,
    },
  }
}

function inferenceEvent(context, timestampMs) {
  const prompt = asUint(context.prompt_tokens)
  const cached = asUint(context.cached_prompt_tokens)
  const completion = asUint(context.completion_tokens)
  if (prompt === 0 && completion === 0) return null

  return {
    type: 'inference',
    record: {
      timestampMs,
      tokens: {
        input: Math.max(0, prompt - cached),
        output: completion,
        cacheRead: cached,
        cacheWrite: 0,
        reasoning: 0,
      },
      costUsd: 0,
    },
  }
}

function sessionEvent(context) {
  const userId = context.user_id
  if (typeof userId !== 'string' || userId.length === 0) return null
  return { type: 'session', userId }
}

export function parseLine(line) {
  let value
  try {
    value = JSON.parse(line)
  } catch {
    return null
  }
  if (!isRecord(value)) return null
  const message = value.msg
  if (typeof message !== 'string') return null
  const timestampMs = parseIsoMs(value.ts)
  if (timestampMs === undefined) return null
  const pid = asUint(value.pid) || undefined
  const context = value.ctx
  if (!isRecord(context)) return null

  let event
  if (message === 'billing: fetched credits config') {
    event = billingEvent(context, timestampMs)
  } else if (message === 'shell.turn.inference_done') {
    event = inferenceEvent(context, timestampMs)
  } else {
    event = sessionEvent(context)
  }
  if (event === null) return null
  return { pid, event }
}

function newest(limitsList) {
  let best = null
  for (const limits of limitsList) {
    if (best === null || limits.fetchedAtMs >= best.fetchedAtMs) best = limits
  }
  return best
}

function pickLimits(billings, sessions, account) {
  if (!account || sessions.size === 0) {
    return newest(billings.map((billing) => billing.limits))
  }

  const mine = billings
    .filter((billing) => billing.pid !== undefined && sessions.get(billing.pid) === account)
    .map((billing) => billing.limits)
  if (mine.length === 0) return null

  const withPercent = mine.filter(
    (limits) => limits.creditUsagePercent !== null && limits.creditUsagePercent !== undefined,
  )
  return newest(withPercent) ?? newest(mine)
}

export function collect(logPath, sinceMs, account) {
  if (!existsSync(logPath)) throw new NotFoundError(logPath)
  let content
  try {
    content = readFileSync(logPath, 'utf8')
  } catch (error) {
    throw new FailedError(`${logPath}: ${error instanceof Error ? error.message : String(error)}`)
  }

  const records = []
  const billings = []
  const sessions = new Map()

  for (const line of content.split('\n')) {
    const entry = parseLine(line)
    if (entry === null) continue
    const { pid, event } = entry
    if (event.type === 'billing') {
      billings.push({ pid, limits: event.limits })
    } else if (event.type === 'inference') {
      if (event.record.timestampMs >= sinceMs) records.push(event.record)
    } else if (event.type === 'session' && pid !== undefined) {
      sessions.set(pid, event.userId)
    }
  }

  return { records, limits: pickLimits(billings, sessions, account) }
}
