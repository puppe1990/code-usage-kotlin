export function isRecord(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

export function asUint(value) {
  return typeof value === 'number' && Number.isInteger(value) && value >= 0 ? value : 0
}

export function asNumber(value) {
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined
}

export function asInt(value) {
  return typeof value === 'number' && Number.isInteger(value) ? value : undefined
}

export function parseIsoMs(value) {
  if (typeof value !== 'string') return undefined
  const ms = Date.parse(value)
  return Number.isNaN(ms) ? undefined : ms
}

export function clamp(value, min, max) {
  return Math.max(min, Math.min(max, value))
}
