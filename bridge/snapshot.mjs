import * as commandcode from './commandcode.mjs'
import * as commandcodeApi from './commandcode_api.mjs'
import * as codex from './codex.mjs'
import * as grok from './grok.mjs'
import * as opencode from './opencode.mjs'
import * as opencodeGo from './opencode_go.mjs'
import {
  ccAuthPath,
  ccRoot,
  codexAuthPath,
  codexHome,
  grokAuthPath,
  grokLogPath,
  opencodeDbPath,
} from './paths.mjs'
import { NotFoundError } from './errors.mjs'
import { DAY_MS, emptyWindow, startOfDay, summarize } from './window.mjs'

function errorStatus(error) {
  if (error instanceof NotFoundError) return { state: 'notFound', path: error.path }
  return { state: 'error', message: error instanceof Error ? error.message : String(error) }
}

function fromRecords(provider, account, records, nowMs, limits) {
  const windows = summarize(records, nowMs)
  let lastRecordAtMs
  for (const record of records) {
    if (lastRecordAtMs === undefined || record.timestampMs > lastRecordAtMs) {
      lastRecordAtMs = record.timestampMs
    }
  }
  const usage = {
    provider,
    status: { state: 'ok' },
    today: windows.today,
    last7d: windows.last7d,
    last30d: windows.last30d,
  }
  if (account !== undefined) usage.account = account
  if (lastRecordAtMs !== undefined) usage.lastRecordAtMs = lastRecordAtMs
  Object.assign(usage, limits)
  return usage
}

function unavailable(provider, error, account) {
  const usage = {
    provider,
    status: errorStatus(error),
    today: emptyWindow(),
    last7d: emptyWindow(),
    last30d: emptyWindow(),
  }
  if (account !== undefined) usage.account = account
  return usage
}

function commandCodeUsage(nowMs) {
  const account = commandcodeApi.readAccount(ccAuthPath())
  try {
    const records = commandcode.collect(ccRoot())
    const limits = commandcodeApi.cachedLimits()
    return fromRecords(
      'commandCode',
      account,
      records,
      nowMs,
      limits ? { commandCode: limits } : {},
    )
  } catch (error) {
    return unavailable('commandCode', error, account)
  }
}

function grokUsage(nowMs) {
  const sinceMs = startOfDay(nowMs) - 31 * DAY_MS
  const auth = grokAuthPath()
  const account = grok.readAccount(auth)
  const userId = grok.liveUserId(auth)
  try {
    const data = grok.collect(grokLogPath(), sinceMs, userId)
    return fromRecords(
      'grok',
      account,
      data.records,
      nowMs,
      data.limits ? { grok: data.limits } : {},
    )
  } catch (error) {
    return unavailable('grok', error, account)
  }
}

function openCodeUsage(nowMs) {
  const sinceMs = startOfDay(nowMs) - 31 * DAY_MS
  const account = opencodeGo.readAccount()
  try {
    const records = opencode.collect(opencodeDbPath(), sinceMs)
    const limits = opencodeGo.cachedLimits()
    return fromRecords('openCode', account, records, nowMs, limits ? { openCodeGo: limits } : {})
  } catch (error) {
    return unavailable('openCode', error, account)
  }
}

function codexUsage(nowMs) {
  const sinceMs = startOfDay(nowMs) - 31 * DAY_MS
  const account = codex.readAccount(codexAuthPath())
  try {
    const data = codex.collect(codexHome(), sinceMs)
    return fromRecords(
      'codex',
      account,
      data.records,
      nowMs,
      data.limits ? { codex: data.limits } : {},
    )
  } catch (error) {
    return unavailable('codex', error, account)
  }
}

export async function buildSnapshot({ nowMs = Date.now(), fetchImpl = globalThis.fetch } = {}) {
  await Promise.all([
    commandcodeApi.refreshCache({ nowMs, fetchImpl }),
    opencodeGo.refreshCache({ nowMs, fetchImpl }),
  ])
  return {
    generatedAtMs: nowMs,
    providers: [commandCodeUsage(nowMs), grokUsage(nowMs), openCodeUsage(nowMs), codexUsage(nowMs)],
  }
}
