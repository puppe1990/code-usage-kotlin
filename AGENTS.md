# AGENTS

Native Kotlin Android port of code-usage (AI quota panel). Pure Kotlin `core/` (TDD with JUnit 4 + kotlin-faker) + Canvas-drawn `app/` UI. No Gradle, AndroidX, Compose, or WebView. The app reads a JSON snapshot from the local Termux bridge in `bridge/` (`http://127.0.0.1:18771`, `GET /snapshot`) and starts it through Termux `RUN_COMMAND`.

## Commands

- `npm test` / `./scripts/test.sh` — compile core, run all JUnit tests, then `node --test bridge/test/*.test.mjs` (single headless command).
- `npm run lint` — ktlint 1.5 (2 spaces, 120 cols via `.editorconfig`).
- `npm run format` / `npm run format:check` — Prettier for Markdown, JSON, YAML and `.mjs`.
- `npm run ci` — format:check + lint + tests; run before commit (hook + GitHub Actions mirror this gate).
- `./scripts/build-apk.sh` — kotlinc + aapt2 + d8 + apksigner → `build/code-usage.apk`.
- `adb -s <serial> install -r build/code-usage.apk && adb -s <serial> shell am start -n com.gestaobem.codeusage.kotlin/.MainActivity`

## Code rules

- Functions 4–20 lines; files under 500 lines (target 200–300). Split by responsibility, not by layer alone.
- One responsibility per module; names specific and greppable (avoid `Manager`, `Handler`, `util`).
- Explicit types on public boundaries. Sealed classes/data classes for status and state.
- Early returns over nested blocks; max ~2 control-flow indentation levels.
- Do not duplicate drawing/parsing logic; share helpers (`QuotaPainting.kt`, `json.mjs`).
- Comments only WHY/provenance. Never add obvious restating comments.
- Error messages include offending value/context. Parse failures throw at the boundary and are wrapped as `BridgeError`/`SnapshotParseError`.
- Use `2` space indent; never hand-format — run `npm run lint` and `npm run format`.

## TDD and tests

- Logic belongs in `core/` and the bridge, test-driven: write/adjust JUnit/node:test first, then implementation.
- External I/O is injected: `BridgeTransport` (tests use a fake) and the bridge parsers take paths/now/fetch as arguments or env overrides (`CODE_USAGE_*`). Tests must be fast, deterministic, offline.
- Faker: `kotlin-faker` (`io.github.serpro69:kotlin-faker:1.16.2`) via `seededFaker()` in `TestFaker.kt`; bridge tests use `@faker-js/faker` with `faker.seed(...)`.
- Port goldens from `ia/code-usage` (`src-tauri/src/usage/*.rs` + fixtures) — keep parsers and limits math equal when editing either side.
- Tests never touch the real CLIs, the bridge or live APIs: bridge module tests use fixtures and local `http.createServer` stubs; SQLite tests build a temp DB.
- Rendering/layout changes: `npm test && ./scripts/build-apk.sh`, then install on device and check portrait (scroll, taps on bar/★/refresh).
- Keep `scripts/test.sh` as the one-command test entry point and update README test counts when adding tests.

## Structure

- `core/src/main/kotlin/com/gestaobem/codeusage/`: `Models.kt`, `SnapshotJson.kt`, `Format.kt`, `BarTitle.kt`, `PanelModel.kt`, `BridgeClient.kt`, `HttpBridgeTransport.kt`, `BridgeLaunch.kt`, `QuotaState.kt`.
- `core/src/test/kotlin/com/gestaobem/codeusage/`: 7 JUnit test classes + `TestFaker.kt` + `TestFixtures.kt`.
- `bridge/`: `start.mjs`, `server.mjs`, `snapshot.mjs`, `window.mjs`, `paths.mjs`, `json.mjs`, `errors.mjs`, `limits_http.mjs`, provider modules (`commandcode.mjs`, `commandcode_api.mjs`, `grok.mjs`, `opencode.mjs`, `opencode_go.mjs`, `codex.mjs`), and `test/*.test.mjs` with `test/fixtures/` copied from code-usage.
- `app/src/main/kotlin/com/gestaobem/codeusage/kotlin/`:
  - `MainActivity.kt` — lifecycle, 60 s refresh loop, 5 s error retry, harness preference, bridge permission/start.
  - `BridgeLauncher.kt` — Termux `RUN_COMMAND` intent (`com.termux.app.RunCommandService`, background) and `com.termux.permission.RUN_COMMAND`.
  - `QuotaView.kt` — state, scroll, touch regions (refresh, bar, card/star).
  - `QuotaPalette.kt`, `QuotaPainting.kt`, `QuotaChromePainting.kt`, `QuotaCardsPainting.kt` — Canvas renderers.
- Centralize colors in `QuotaPalette.kt`; bridge URL/port and workdir in core `BridgeLaunch.kt`.

## Bridge / app caveats

- Snapshot contract: code-usage camelCase JSON with epoch-ms timestamps (`*Ms`). The Kotlin `SnapshotJson` requires `generatedAtMs`, `providers` and the numeric limit fields; unknown providers are skipped for forward compatibility.
- The bridge caches Command Code and OpenCode Go limits for 5 minutes in memory and keeps the last value on failure; `forgetLimits()` is exported for tests. API requests use Node's global `fetch` with a 15 s timeout.
- `opencode.mjs` uses `node:sqlite` (Node 22.13+); the phone's OpenCode DB currently has no `message` table, so the card shows `erro: opencode.db: no such table: message` while the other cards stay green.
- Grok billing lines are attributed to the live account through `pid` → `user_id`; logs with no `user_id` keep the newest line. The live account comes from the newest `create_time` credential in `~/.grok/auth.json`.
- Codex keeps the newest usable `rate_limits` snapshot even when the newest session started before the window; `last_token_usage` is counted (never `total_token_usage`).
- Loopback HTTP uses `Proxy.NO_PROXY`; the manifest sets `usesCleartextTraffic="true"`. The bridge binds `127.0.0.1` only and never sends credentials to the app.
- Bridge auto-start: the app sends `bash -c` with an idempotent `curl` health check and `setsid node <workdir>/bridge/start.mjs --bind 127.0.0.1 --port 18771` in `BRIDGE_WORKDIR`; retry gate is 5 s. Termux needs `allow-external-apps = true` and the app needs the granted `RUN_COMMAND` permission.
- Package `com.gestaobem.codeusage.kotlin` (core package `com.gestaobem.codeusage`, same split as `hy300-remoto-kotlin`).
