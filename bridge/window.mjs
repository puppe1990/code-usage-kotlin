export const DAY_MS = 86_400_000

const TOKEN_KEYS = ['input', 'output', 'cacheRead', 'cacheWrite', 'reasoning']

export function emptyTokens() {
  return { input: 0, output: 0, cacheRead: 0, cacheWrite: 0, reasoning: 0 }
}

export function emptyWindow() {
  return { costUsd: 0, tokens: emptyTokens(), records: 0 }
}

export function startOfDay(nowMs) {
  const date = new Date(nowMs)
  date.setHours(0, 0, 0, 0)
  return date.getTime()
}

function addRecord(window, record) {
  window.costUsd += record.costUsd
  window.records += 1
  for (const key of TOKEN_KEYS) {
    window.tokens[key] += record.tokens[key]
  }
}

export function summarize(records, nowMs) {
  const todayStart = startOfDay(nowMs)
  const weekStart = todayStart - 6 * DAY_MS
  const monthStart = todayStart - 29 * DAY_MS
  const windows = { today: emptyWindow(), last7d: emptyWindow(), last30d: emptyWindow() }

  for (const record of records) {
    if (record.timestampMs >= monthStart) addRecord(windows.last30d, record)
    if (record.timestampMs >= weekStart) addRecord(windows.last7d, record)
    if (record.timestampMs >= todayStart) addRecord(windows.today, record)
  }
  return windows
}
