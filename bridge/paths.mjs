import os from 'node:os'
import path from 'node:path'

export function homeDir() {
  return process.env.CODE_USAGE_HOME || os.homedir()
}

function envPath(name, fallback) {
  const value = process.env[name]
  return value ? value : fallback
}

export function ccRoot() {
  return envPath('CODE_USAGE_CC_ROOT', path.join(homeDir(), '.commandcode', 'projects'))
}

export function ccAuthPath() {
  return envPath('CODE_USAGE_CC_AUTH', path.join(homeDir(), '.commandcode', 'auth.json'))
}

export function ccApiBase() {
  return envPath('CODE_USAGE_CC_API_BASE', 'https://api.commandcode.ai')
}

export function grokLogPath() {
  return envPath('CODE_USAGE_GROK_LOG', path.join(homeDir(), '.grok', 'logs', 'unified.jsonl'))
}

export function grokAuthPath() {
  return envPath('CODE_USAGE_GROK_AUTH', path.join(homeDir(), '.grok', 'auth.json'))
}

export function opencodeDbPath() {
  return envPath(
    'CODE_USAGE_OPENCODE_DB',
    path.join(homeDir(), '.local', 'share', 'opencode', 'opencode.db'),
  )
}

export function opencodeAuthPath() {
  return envPath('CODE_USAGE_OPENCODE_AUTH', path.join(path.dirname(opencodeDbPath()), 'auth.json'))
}

export function opencodeGoUrl() {
  return envPath('CODE_USAGE_OPENCODE_GO_URL', 'https://opencode.ai/zen/go/v1/usage')
}

export function codexHome() {
  return envPath('CODE_USAGE_CODEX_HOME', path.join(homeDir(), '.codex'))
}

export function codexAuthPath() {
  return path.join(codexHome(), 'auth.json')
}
