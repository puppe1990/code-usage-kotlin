import { FailedError } from './errors.mjs'

export const REQUEST_TIMEOUT_MS = 15_000

export async function getBearerJson(
  url,
  token,
  fetchImpl = globalThis.fetch,
  timeoutMs = REQUEST_TIMEOUT_MS,
) {
  let response
  try {
    response = await fetchImpl(url, {
      method: 'GET',
      headers: { Authorization: `Bearer ${token}`, Accept: 'application/json' },
      signal: AbortSignal.timeout(timeoutMs),
    })
  } catch (error) {
    throw new FailedError(`${url}: ${error instanceof Error ? error.message : String(error)}`)
  }

  let body
  try {
    body = await response.text()
  } catch (error) {
    throw new FailedError(`${url}: ${error instanceof Error ? error.message : String(error)}`)
  }

  if (!response.ok) {
    throw new FailedError(`${url}: HTTP ${response.status}`)
  }
  return body
}
