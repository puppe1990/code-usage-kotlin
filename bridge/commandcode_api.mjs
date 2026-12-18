import { existsSync, readFileSync } from 'node:fs'
import { ccApiBase, ccAuthPath } from './paths.mjs'
import { FailedError, NotFoundError } from './errors.mjs'
import { asNumber, asUint, clamp, isRecord, parseIsoMs } from './json.mjs'
import { getBearerJson } from './limits_http.mjs'

export const DEFAULT_BASE_URL = 'https://api.commandcode.ai'
export const CACHE_TTL_MS = 300_000

const DAY_MS = 86_400_000

const PLAN_TABLE = [
  ['individual-ultra', 'Ultra', 300],
  ['individual-max', 'Max', 150],
  ['individual-pro-v1', 'Pro', 80],
  ['individual-goat', 'GOAT', 70],
  ['teams-pro', 'Teams Pro', 40],
  ['individual-pro', 'Pro', 30],
  ['individual-provider', 'Provider', 15],
  ['individual-go', 'Go', 10],
]

let cache = null
let cacheFetchedAtMs = 0

export function planName(planId) {
  return PLAN_TABLE.find(([id]) => id === planId)?.[1]
}

export function planMonthlyCredits(planId) {
  return PLAN_TABLE.find(([id]) => id === planId)?.[2]
}

export function readToken(authPath = ccAuthPath()) {
  if (!existsSync(authPath)) throw new NotFoundError(authPath)
  let value
  try {
    value = JSON.parse(readFileSync(authPath, 'utf8'))
  } catch (error) {
    throw new FailedError(`${authPath}: ${error instanceof Error ? error.message : String(error)}`)
  }
  const token = isRecord(value) ? value.apiKey : undefined
  if (typeof token !== 'string' || token.length === 0) {
    throw new FailedError(`${authPath}: sem apiKey`)
  }
  return token
}

export function readAccount(authPath = ccAuthPath()) {
  let value
  try {
    value = JSON.parse(readFileSync(authPath, 'utf8'))
  } catch {
    return undefined
  }
  const name = isRecord(value) ? value.userName : undefined
  return typeof name === 'string' && name.length > 0 ? name : undefined
}

function parsePayload(label, body) {
  try {
    return JSON.parse(body)
  } catch (error) {
    throw new FailedError(
      `${label} inválido: ${error instanceof Error ? error.message : String(error)}`,
    )
  }
}

function windowLimit(value) {
  if (!isRecord(value)) return undefined
  const used = asNumber(value.used)
  const resetAtMs =
    typeof value.resetAt === 'number' && Number.isInteger(value.resetAt) ? value.resetAt : undefined
  if (used === undefined || resetAtMs === undefined) return undefined
  const cap = asNumber(value.cap) ?? 0
  return {
    percentUsed: cap > 0 ? clamp((used / cap) * 100, 0, 100) : 0,
    used,
    cap,
    resetAtMs,
  }
}

function creditTotals(credits) {
  const info = isRecord(credits) ? credits.credits : undefined
  if (!isRecord(info)) throw new FailedError('resposta de credits sem saldo')
  const number = (key) => asNumber(info[key]) ?? 0
  return {
    monthlyRemaining: number('monthlyCredits'),
    purchased: number('purchasedCredits'),
    free: number('freeCredits'),
  }
}

function positive(totals) {
  return {
    monthlyRemaining: Math.max(0, totals.monthlyRemaining),
    purchased: Math.max(0, totals.purchased),
    free: Math.max(0, totals.free),
  }
}

function remaining(totals) {
  return totals.monthlyRemaining + totals.purchased + totals.free
}

function totalPool(totals, status, planCredits, totalSpent) {
  if (status === 'active' && planCredits !== undefined) {
    return Math.max(planCredits, totals.monthlyRemaining) + totals.purchased + totals.free
  }
  return Math.max(totalSpent, 0) + remaining(totals)
}

function usagePercent(totals, status, planCredits, totalSpent) {
  const pool = totalPool(totals, status, planCredits, totalSpent)
  if (pool <= 0) return 0
  return clamp(((pool - remaining(totals)) / pool) * 100, 0, 100)
}

function creditWindows(creditsJson) {
  const limits =
    isRecord(creditsJson) && isRecord(creditsJson.windowLimits)
      ? creditsJson.windowLimits
      : undefined
  return {
    fiveHour: windowLimit(limits?.fiveHour),
    weekly: windowLimit(limits?.weekly),
  }
}

function subscriptionInfo(subscriptionJson) {
  const data =
    isRecord(subscriptionJson) && isRecord(subscriptionJson.data)
      ? subscriptionJson.data
      : undefined
  const text = (key) => {
    const value = data?.[key]
    return typeof value === 'string' ? value : undefined
  }
  const planId = text('planId')
  const status = text('status')
  const renewsAtMs = parseIsoMs(text('currentPeriodEnd'))
  return { planId, status, renewsAtMs }
}

function summaryInfo(summaryJson) {
  const source = isRecord(summaryJson) ? summaryJson : {}
  return {
    totalSpent: asNumber(source.totalCost) ?? 0,
    requestsThisPeriod: asUint(source.totalCount),
    periodBasis: typeof source.periodBasis === 'string' ? source.periodBasis : undefined,
  }
}

function daysUntil(renewsAtMs, nowMs) {
  return Math.max(0, Math.ceil((renewsAtMs - nowMs) / DAY_MS))
}

export function parseLimits(summaryText, creditsText, subscriptionText, nowMs) {
  const summaryJson = parsePayload('usage/summary', summaryText)
  const creditsJson = parsePayload('billing/credits', creditsText)
  const subscriptionJson = parsePayload('billing/subscriptions', subscriptionText)

  const totals = positive(creditTotals(creditsJson))
  const subscription = subscriptionInfo(subscriptionJson)
  const summary = summaryInfo(summaryJson)
  const planCredits = subscription.planId ? planMonthlyCredits(subscription.planId) : undefined
  const windows = creditWindows(creditsJson)

  return {
    plan: subscription.planId ? planName(subscription.planId) : undefined,
    planId: subscription.planId,
    status: subscription.status,
    usagePercent: usagePercent(totals, subscription.status, planCredits, summary.totalSpent),
    creditsTotal: totalPool(totals, subscription.status, planCredits, summary.totalSpent),
    creditsRemaining: remaining(totals),
    requestsThisPeriod: summary.requestsThisPeriod,
    periodBasis: summary.periodBasis,
    renewsAtMs: subscription.renewsAtMs,
    daysToRenew:
      subscription.renewsAtMs !== undefined ? daysUntil(subscription.renewsAtMs, nowMs) : undefined,
    fiveHour: windows.fiveHour,
    weekly: windows.weekly,
    fetchedAtMs: nowMs,
  }
}

export async function fetchLimits({ baseUrl, token, fetchImpl = globalThis.fetch, nowMs }) {
  const base = baseUrl.replace(/\/+$/, '')
  const summary = await getBearerJson(`${base}/alpha/usage/summary`, token, fetchImpl)
  const credits = await getBearerJson(`${base}/alpha/billing/credits`, token, fetchImpl)
  const subscription = await getBearerJson(`${base}/alpha/billing/subscriptions`, token, fetchImpl)
  return parseLimits(summary, credits, subscription, nowMs)
}

export function cachedLimits() {
  return cache
}

export function forgetLimits() {
  cache = null
  cacheFetchedAtMs = 0
}

export async function refreshCache({
  authPath = ccAuthPath(),
  baseUrl = ccApiBase(),
  fetchImpl = globalThis.fetch,
  nowMs = Date.now(),
  ttlMs = CACHE_TTL_MS,
} = {}) {
  if (cache && nowMs - cacheFetchedAtMs < ttlMs) return cache
  try {
    const token = readToken(authPath)
    const limits = await fetchLimits({ baseUrl, token, fetchImpl, nowMs })
    cache = limits
    cacheFetchedAtMs = nowMs
    return limits
  } catch {
    return cache
  }
}

export { DEFAULT_BASE_URL as defaultApiBase }
