import { existsSync, readFileSync } from 'node:fs'
import { opencodeAuthPath, opencodeGoUrl } from './paths.mjs'
import { FailedError, NotFoundError } from './errors.mjs'
import { asNumber, clamp, isRecord, parseIsoMs } from './json.mjs'
import { getBearerJson } from './limits_http.mjs'

export const DEFAULT_USAGE_URL = 'https://opencode.ai/zen/go/v1/usage'
export const CACHE_TTL_MS = 300_000

let cache = null
let cacheFetchedAtMs = 0

export function readApiKey(authPath = opencodeAuthPath()) {
  if (!existsSync(authPath)) throw new NotFoundError(authPath)
  let value
  try {
    value = JSON.parse(readFileSync(authPath, 'utf8'))
  } catch (error) {
    throw new FailedError(`${authPath}: ${error instanceof Error ? error.message : String(error)}`)
  }
  const account = isRecord(value) ? value['opencode-go'] : undefined
  if (!isRecord(account)) throw new FailedError(`${authPath}: sem conta opencode-go`)
  const key = account.key ?? account.token
  if (typeof key !== 'string' || key.length === 0) {
    throw new FailedError(`${authPath}: sem api key`)
  }
  return key
}

export function readAccount(authPath = opencodeAuthPath()) {
  let value
  try {
    value = JSON.parse(readFileSync(authPath, 'utf8'))
  } catch {
    return undefined
  }
  if (!isRecord(value)) return undefined
  if (Object.hasOwn(value, 'opencode-go')) return 'OpenCode Go'
  if (Object.hasOwn(value, 'opencode')) return 'OpenCode Zen'
  return undefined
}

function parseWindow(value) {
  if (!isRecord(value)) return undefined
  const percent = asNumber(value.percent)
  const resetsAtMs = parseIsoMs(value.resetsAt)
  if (percent === undefined || resetsAtMs === undefined) return undefined
  const status = typeof value.status === 'string' ? value.status : undefined
  return {
    percent: clamp(percent, 0, 100),
    status,
    resetsAtMs,
  }
}

export function parseUsage(body, nowMs) {
  let payload
  try {
    payload = JSON.parse(body)
  } catch (error) {
    throw new FailedError(
      `zen/go/usage inválido: ${error instanceof Error ? error.message : String(error)}`,
    )
  }
  const usage = isRecord(payload) ? payload.usage : undefined
  if (!isRecord(usage)) {
    const keys = isRecord(payload) ? Object.keys(payload) : []
    throw new FailedError(`zen/go/usage sem "usage" (chaves: ${JSON.stringify(keys)})`)
  }

  return {
    rolling: parseWindow(usage.rolling),
    weekly: parseWindow(usage.weekly),
    monthly: parseWindow(usage.monthly),
    fetchedAtMs: nowMs,
  }
}

export async function fetchLimits({ url, apiKey, fetchImpl = globalThis.fetch, nowMs }) {
  const body = await getBearerJson(url, apiKey, fetchImpl)
  return parseUsage(body, nowMs)
}

export function cachedLimits() {
  return cache
}

export function forgetLimits() {
  cache = null
  cacheFetchedAtMs = 0
}

export async function refreshCache({
  authPath = opencodeAuthPath(),
  url = opencodeGoUrl(),
  fetchImpl = globalThis.fetch,
  nowMs = Date.now(),
  ttlMs = CACHE_TTL_MS,
} = {}) {
  if (cache && nowMs - cacheFetchedAtMs < ttlMs) return cache
  try {
    const apiKey = readApiKey(authPath)
    const limits = await fetchLimits({ url, apiKey, fetchImpl, nowMs })
    cache = limits
    cacheFetchedAtMs = nowMs
    return limits
  } catch {
    return cache
  }
}
