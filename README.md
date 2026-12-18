# Code Usage — Kotlin Android

![Code Usage](docs/screenshot.png)

Native Kotlin Android port of [code-usage](../../ia/code-usage): a panel with the AI plan quotas of **Command Code**, **Grok**, **OpenCode** and **Codex** in one place. There is no WebView and no Gradle/AndroidX/Compose: the dark panel is drawn directly on `View`/`Canvas` and reads a JSON snapshot from the local Termux bridge at `127.0.0.1:18771`, started by the app itself through Termux `RUN_COMMAND` (the same pattern as `hy300-remoto-kotlin`).

## Features

- **Bar strip** mirrors the menu-bar title of code-usage for the selected harness (`5h 2% · W 63% · M 31%`, `W 46%`, or `–` when a harness has no window data); tap the strip to cycle the active harness through your favorites (or all four when none is starred). Tap a card's ★ to **favorite/unfavorite any number of harnesses** (the active card gets an accent border); tap the card to make it the active harness. Both the active harness and the favorites are persisted in `SharedPreferences`.
- **Cards per harness** with the same limits as code-usage: plan badge and account chip, updated label, primary progress bar (weekly, or monthly fallback), secondary `5h` / `mensal` rows with reset countdowns, credits and monthly requests (Command Code), and the `hoje` / `7 dias` / `30 dias` rows — cost + tokens for Command Code and OpenCode, tokens + turnos for Grok and Codex.
- **Real harness marks** from code-usage's SVG logos (Command Code, Grok, OpenCode inverted for the dark theme, Codex) are used in the bar strip, cards, floating pill and home-screen widget via `ProviderIcons`.
- **Codex** windows are labelled by their own length (`5h` / `W` / `M`, so the free plan shows a single monthly window); **Grok** accounts that omit the weekly percentage show "Uso semanal não informado pela conta".
- **Status isolation:** a provider that is not found or errors shows its notice inside its own card; a bridge failure keeps the last snapshot and shows an amber notice, retrying every 5 s while the app is visible.
- **Refresh** every 60 s, on resume and on the ↻ button. The bridge caches the Command Code / OpenCode Go API limits for 5 minutes and keeps the last known values on failure.
- **Home-screen widget** (like Brave's search bar): a 4×1 rounded bar with the harness icon, name, `5h · W · M` values and three actions — ⇄ cycles the favorites (or all four when none is starred), ↻ refreshes (starting the bridge if needed), ↗ opens the app. Add it from the launcher: long-press home → Widgets → Code Usage.
- **Floating widget:** the header toggle (left of ↻) puts the selected harness' bar over other apps as a draggable pill — tap cycles the favorites, long-press opens the app, × closes; foreground service with a low-priority notification.
- **Bridge auto-start:** requests `com.termux.permission.RUN_COMMAND` on first launch and, whenever the snapshot request fails, sends `com.termux.RUN_COMMAND` to `RunCommandService` (background, idempotent health check, `setsid node bridge/start.mjs --bind 127.0.0.1 --port 18771`) with a 5 s retry gate. No boot hook, cron or runit service.
- UI copy in Portuguese; identifiers and repo artifacts in English.

## Home-screen widget

![Code Usage home-screen widget](docs/widget.png)

The 4×1 home-screen widget (same bar format Brave uses for its search widget) shows the selected harness' quota bar directly on the launcher: provider icon, harness name and the `5h · W · M` value, plus three actions on the right:

- **⇄** (or tapping the bar body) cycles the harness through the favorites (same `harness`/`favorites` preferences as the app and the floating widget, or all four when none is starred);
- **↻** fetches a fresh snapshot from the bridge; on failure it starts the Termux bridge and retries after 2 s, showing `–` only when there is no cached snapshot yet;
- **↗** opens the app.

Add it via the launcher's widget picker (long-press the home screen → Widgets → Code Usage, 4 × 1). The widget uses `RemoteViews` with `QuotaWidgetProvider`: it refreshes when the app or floating widget publishes a snapshot, when the widget is added/updated by the launcher (30-minute `updatePeriodMillis`) and when ↻ is tapped. The last snapshot JSON is cached in `SharedPreferences` (`snapshot_json` / `snapshot_error`) so the widget redraws immediately. It needs no overlay permission.

## Floating widget

![Floating quota widget](docs/floating.png)

Tapping the header's floating-window button (left of ↻) shows the selected harness' bar on top of other apps as a draggable pill (`Command Code 5h 4% · W 64% · M 32%`). It runs as a foreground service overlay (`SYSTEM_ALERT_WINDOW`; `TYPE_APPLICATION_OVERLAY` on Android 8+, `TYPE_PHONE` on 7) with a low-priority notification:

- **tap** cycles the favorites (same `SharedPreferences` keys as the app, both stay in sync);
- **long-press** opens the app;
- **drag** moves the pill (position saved in prefs);
- **×** (or the notification's "Fechar" action) stops the service and clears the preference;
- the pill refreshes every 60 s with a 5 s retry, keeps the last snapshot on failure and starts the Termux bridge on demand, even with the app in the background.

The first toggle without permission opens the system "Display over other apps" screen; returning with the permission granted starts the widget automatically.

## Data sources

| Provider                   | Source                                                                                                     | What the bridge reads                                                                                                        |
| -------------------------- | ---------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- |
| Command Code               | `~/.commandcode/projects/<slug>/<session>.jsonl`                                                           | assistant message lines with `usage.costUsd` and tokens                                                                      |
| Command Code (plan limits) | `api.commandcode.ai` — `/alpha/usage/summary`, `/alpha/billing/credits`, `/alpha/billing/subscriptions`    | plan, usage %, credits, requests, 5h/weekly windows and renewal; authenticated with `apiKey` from `~/.commandcode/auth.json` |
| Grok                       | `~/.grok/logs/unified.jsonl` + `~/.grok/auth.json`                                                         | billing events (weekly %), `shell.turn.inference_done` tokens and the live account `user_id`                                 |
| OpenCode                   | `~/.local/share/opencode/opencode.db` (SQLite, read-only) + `auth.json`                                    | `message` rows with `cost` and `tokens`; `opencode-go` key for the Go usage window                                           |
| OpenCode Go (plan limits)  | `opencode.ai/zen/go/v1/usage`                                                                              | rolling / weekly / monthly windows                                                                                           |
| Codex                      | `~/.codex/sessions/<yyyy>/<mm>/<dd>/rollout-*.jsonl` + `auth.json`                                         | `token_count` turn deltas plus the last `rate_limits` windows (`primary` / `secondary` / `individual_limit`) and plan        |
| Account badge              | `~/.commandcode/auth.json`, `~/.grok/auth.json`, `~/.local/share/opencode/auth.json`, `~/.codex/auth.json` | `userName`, newest credential `email`, OpenCode credential label and the `email` claim of the Codex `id_token`               |

Paths can be overridden in the bridge with `CODE_USAGE_CC_ROOT`, `CODE_USAGE_CC_AUTH`, `CODE_USAGE_CC_API_BASE`, `CODE_USAGE_GROK_LOG`, `CODE_USAGE_GROK_AUTH`, `CODE_USAGE_OPENCODE_DB`, `CODE_USAGE_OPENCODE_AUTH`, `CODE_USAGE_OPENCODE_GO_URL` and `CODE_USAGE_CODEX_HOME`.

## Limitations (by design of each CLI)

- **Command Code (plan limits)** uses the CLI's internal `alpha` API — it has no public contract and can change. Limits are fetched at most every 5 minutes; when a request fails the bridge keeps the last known value and the app shows the previous snapshot with a notice.
- **OpenCode Go** reads the undocumented usage endpoint with the `opencode-go` key; without that key the limits block is simply omitted.
- **OpenCode** reads the `message` table used by the current code-usage parser; another schema shows as `erro: opencode.db: no such table: message` in that card without affecting the other providers.
- **Grok** only refreshes the weekly percentage when the CLI writes a billing event; logs without a `user_id` keep the newest line as before.
- **Codex** records no price — its rows show tokens and turn counts instead of cost, and the percentages come from the rollout files.

## TDD / Tests

`core/` is pure Kotlin/JVM tested with JUnit 4 and [kotlin-faker](https://github.com/serpro69/kotlin-faker) (fixed seeds): snapshot JSON parsing, formatting, the menu-bar values (`BarTitle`), the card display model, bridge client/launch/gate, HTTP transport against a local `ServerSocket`, and state transitions. `bridge/` is Node (ESM, no runtime dependencies) tested with `node:test` + `@faker-js/faker`, porting the code-usage fixtures and behavior (transcript/log/rollout parsers, plan-limit payloads, 5-minute caches, SQLite reader, HTTP server). Tests are deterministic and offline — nothing talks to the real bridge or live CLIs.

```bash
npm test                 # compiles core + runs 59 JUnit tests, then 54 bridge tests
./scripts/build-apk.sh   # kotlinc + aapt2/javac (R class) + d8 + apksigner → build/code-usage.apk
npm run ci               # format:check + ktlint + tests (hook + GitHub Actions mirror this)
```

## Build and install

```bash
./scripts/build-apk.sh
adb -s <serial> install -r build/code-usage.apk
adb -s <serial> shell pm grant com.gestaobem.codeusage.kotlin com.termux.permission.RUN_COMMAND
adb -s <serial> shell appops set com.gestaobem.codeusage.kotlin SYSTEM_ALERT_WINDOW allow   # optional: pre-grant the overlay
adb -s <serial> shell am start -n com.gestaobem.codeusage.kotlin/.MainActivity
```

Android Studio/Gradle are not required: `scripts/ensure-tools.sh` downloads `android-34.jar`, JUnit 4, org.json, kotlin-faker (plus icu4j/generex/automaton) and ktlint into `.tools/`, and the build uses `kotlinc`, `aapt2` + `javac` (generates the `R` class for `ic_notification`), `d8` and `apksigner` (Termux packages `openjdk-17`, `kotlin`, `aapt2`, `d8`, `apksigner`). The package targets API 29 / minSdk 24, has no AndroidX dependencies and enables cleartext only for the loopback HTTP bridge. It declares `SYSTEM_ALERT_WINDOW` (floating widget) and `FOREGROUND_SERVICE` (widget notification). The Termux side needs Node 22.13+ for `node:sqlite`.

## Bridge prerequisite

The app is the Android client. Its bridge lives in `bridge/` in this repo and runs on the same phone (Termux):

```bash
node bridge/start.mjs --bind 127.0.0.1 --port 18771
curl -s http://127.0.0.1:18771/           # {"ok":true,"app":"code-usage-bridge"}
curl -s http://127.0.0.1:18771/snapshot   # the JSON snapshot the app renders
```

Termux must allow external intents (`allow-external-apps = true` in `~/.termux/termux.properties`) and the app must hold `com.termux.permission.RUN_COMMAND`; once granted, the app starts/checks the bridge itself on demand. The bridge binds to loopback only, and API credentials stay in Termux's private files — they are never sent to the app.

## Quality, CI and pre-commit

- `npm run format:check` — Prettier for Markdown, JSON, YAML and `.mjs` (Kotlin/XML/shell are excluded in `.prettierignore`).
- `npm run lint` — ktlint 1.5 (`ktlint-cli-1.5.0-all.jar` in `.tools/`, 2-space rules from `.editorconfig`).
- `npm test` — compiles the core, runs the JUnit suite (59 tests) and the Node bridge tests (54 tests).
- Pre-commit (Husky): `.husky/pre-commit` runs lint, format:check and tests; `npm install` installs the hook.
- GitHub Actions (`.github/workflows/ci.yml`): Node 22 + Java 17 + Kotlin 2.5.0, `npm ci` and the same gate on pushes/PRs to `main`.

## Structure

```
core/src/main/kotlin/com/gestaobem/codeusage/
  Models.kt              # snapshot, provider usage, limits and status models
  SnapshotJson.kt        # bridge JSON → models (org.json), strict on limit fields
  Format.kt              # cost, tokens, percent, thousands, relative time, reset countdown
  BarTitle.kt            # menu-bar values per harness (5h/W/M, Codex length labels, fallbacks)
  PanelModel.kt          # UI-ready card/bar model (headline, window rows, stats, selected/favorite flags, notices)
  BridgeClient.kt        # SnapshotClient (GET /snapshot) + BridgeError
  HttpBridgeTransport.kt # HttpURLConnection with Proxy.NO_PROXY
  BridgeLaunch.kt        # Termux RUN_COMMAND script + 5 s start gate
  QuotaState.kt          # immutable state transitions, harness selection and favorites
core/src/test/kotlin/com/gestaobem/codeusage/   # 7 JUnit test classes + faker fixtures
bridge/
  start.mjs, server.mjs, snapshot.mjs, window.mjs, paths.mjs, json.mjs, errors.mjs
  commandcode.mjs, commandcode_api.mjs, limits_http.mjs
  grok.mjs, opencode.mjs, opencode_go.mjs, codex.mjs
  test/*.test.mjs + test/fixtures/ (ported from code-usage)
app/src/main/kotlin/com/gestaobem/codeusage/kotlin/
  MainActivity.kt        # lifecycle, 60 s refresh loop, 5 s retry, harness prefs, bridge permission, floating toggle/permission
  BridgeLauncher.kt      # Termux RUN_COMMAND intent (background service, Context-based)
  QuotaView.kt           # state, scroll, touch regions (refresh, floating toggle, bar, card/star)
  QuotaPalette.kt, QuotaPainting.kt, QuotaChromePainting.kt, QuotaCardsPainting.kt
  FloatingQuotaService.kt # foreground overlay service, 60 s refresh loop, notification, drag position prefs
  FloatingQuotaView.kt   # draggable pill (provider icon + harness + bar value + ×)
  QuotaWidgetProvider.kt # home-screen AppWidget (RemoteViews, cycle/refresh/open, snapshot cache + bridge retry)
  WidgetIcons.kt         # renders action icons to bitmaps for RemoteViews; provider marks come from ProviderIcons
  ProviderIcons.kt       # loads the real harness logo bitmaps (drawable-nodpi/ic_provider_*.png) for Canvas + RemoteViews
app/src/main/res/layout/quota_widget.xml        # 4×1 bar layout (icon, title/value column, 3 actions)
app/src/main/res/xml/quota_widget_info.xml      # AppWidgetProviderInfo (304×46dp, horizontal resize, 30 min)
app/src/main/res/drawable/widget_bg.xml         # rounded dark bar background
app/src/main/res/drawable/widget_preview.png    # widget picker preview (rendered from scripts/widget-preview.svg)
app/src/main/res/drawable-nodpi/ic_provider_*.png # real harness logos, 144×144 (rendered from scripts/provider-icons/)
app/src/main/res/drawable/ic_notification.xml   # notification small icon
app/src/main/res/mipmap-xxxhdpi/ic_launcher.png # launcher icon (rendered from scripts/icon.svg)
scripts/icon.svg, scripts/widget-preview.svg    # brand asset sources (quota gauge ring + asterisk; widget bar)
scripts/provider-icons/*.svg                    # real code-usage harness SVGs (OpenCode inverted; Grok/Codex #E8ECF3)
scripts/generate-assets.sh                      # rsvg-convert → ic_launcher.png, widget_preview.png, ic_provider_*.png
```

## Data contract (bridge → app)

The bridge returns `{ "generatedAtMs": <ms>, "providers": [...] }` in the same camelCase shape as code-usage serialization, except every timestamp is an epoch-millisecond number (`resetAtMs`, `resetsAtMs`, `renewsAtMs`, `fetchedAtMs`, `periodStartMs`, `periodEndMs`, `lastRecordAtMs`). Each provider is `commandCode`, `grok`, `openCode` or `codex` with `status: { "state": "ok" | "notFound" | "error", ... }`, the `today` / `last7d` / `last30d` windows, optional `account` and `lastRecordAtMs`, and its limits object (`commandCode`, `grok`, `openCodeGo`, `codex`).
