# AGENTS

Native Kotlin Android port of code-usage (AI quota panel). Pure Kotlin `core/` (TDD with JUnit 4 + kotlin-faker) + Canvas-drawn `app/` UI (panel, home-screen AppWidget and floating overlay widget). No Gradle, AndroidX, Compose, or WebView. The app reads a JSON snapshot from the local Termux bridge in `bridge/` (`http://127.0.0.1:18771`, `GET /snapshot`) and starts it through Termux `RUN_COMMAND`.

## Commands

- `npm test` / `./scripts/test.sh` — compile core, run all JUnit tests, then `node --test bridge/test/*.test.mjs` (single headless command).
- `npm run lint` — ktlint 1.5 (2 spaces, 120 cols via `.editorconfig`).
- `npm run format` / `npm run format:check` — Prettier for Markdown, JSON, YAML and `.mjs`.
- `npm run ci` — format:check + lint + tests; run before commit (hook + GitHub Actions mirror this gate).
- `./scripts/build-apk.sh` — kotlinc + aapt2/javac (`R` class) + d8 + apksigner → `build/code-usage.apk`.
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
- Rendering/layout changes: `npm test && ./scripts/build-apk.sh`, then install on device and check portrait (scroll, taps on bar/★/refresh/floating toggle, the floating pill over another app, and the 4×1 home-screen widget in the launcher picker).
- Keep `scripts/test.sh` as the one-command test entry point and update README test counts when adding tests (currently 59 JUnit + 54 Node bridge tests).

## Structure

- `core/src/main/kotlin/com/gestaobem/codeusage/`: `Models.kt`, `SnapshotJson.kt`, `Format.kt`, `BarTitle.kt`, `PanelModel.kt`, `BridgeClient.kt`, `HttpBridgeTransport.kt`, `BridgeLaunch.kt`, `QuotaState.kt`.
- `core/src/test/kotlin/com/gestaobem/codeusage/`: 7 JUnit test classes + `TestFaker.kt` + `TestFixtures.kt`.
- `bridge/`: `start.mjs`, `server.mjs`, `snapshot.mjs`, `window.mjs`, `paths.mjs`, `json.mjs`, `errors.mjs`, `limits_http.mjs`, provider modules (`commandcode.mjs`, `commandcode_api.mjs`, `grok.mjs`, `opencode.mjs`, `opencode_go.mjs`, `codex.mjs`), and `test/*.test.mjs` with `test/fixtures/` copied from code-usage.
- `app/src/main/kotlin/com/gestaobem/codeusage/kotlin/`:
  - `MainActivity.kt` — lifecycle, 60 s refresh loop, 5 s error retry, harness/floating preference sync, bridge permission/start, overlay permission flow, foreground-service launch.
  - `BridgeLauncher.kt` — Termux `RUN_COMMAND` intent (`com.termux.app.RunCommandService`, background) and `com.termux.permission.RUN_COMMAND` (Context-based, shared by activity and service).
  - `QuotaView.kt` — state, scroll, touch regions (refresh, floating toggle, bar, card selects active harness, star toggles favorite).
  - `QuotaPalette.kt`, `QuotaPainting.kt`, `QuotaChromePainting.kt`, `QuotaCardsPainting.kt` — Canvas renderers; `QuotaPainting` helpers extend the `QuotaPaints` interface shared by `QuotaView`, `FloatingQuotaView` and `WidgetIcons`.
  - `ProviderIcons.kt` — `QuotaPaints` member that draws the real harness logo bitmaps (`ic_provider_*.png`) into any Canvas rect; `drawProviderIcon` delegates to it (used by app bar, cards, floating pill and widget).
  - `FloatingQuotaService.kt` — foreground overlay service (`TYPE_APPLICATION_OVERLAY` on O+, `TYPE_PHONE` below), notification channel/action, 60 s refresh loop, 5 s retry, shared prefs listener and drag position.
  - `FloatingQuotaView.kt` — draggable pill (icon + harness + bar value + ×; tap cycles, long-press opens the app, × closes).
  - `QuotaWidgetProvider.kt` — home-screen AppWidget (Brave-style 4×1 bar): `onUpdate` renders from cache, `onReceive` handles `WIDGET_CYCLE` / `WIDGET_REFRESH` / `APPWIDGET_UPDATE` (background thread + `goAsync`, 2 s bridge-start retry), `publishSnapshot` caches the bridge JSON in prefs and updates every widget.
  - `WidgetIcons.kt` — `QuotaPaints` implementation that rasterizes cycle/refresh/open action icons (and the provider mark via `ProviderIcons`) into bitmaps for `RemoteViews`.
- `app/src/main/res/layout/quota_widget.xml` — 4×1 widget layout (`widget_root/icon/text/title/value/cycle/refresh/open`).
- `app/src/main/res/xml/quota_widget_info.xml` — `AppWidgetProviderInfo` (304×46 dp, horizontal resize, 30 min updatePeriodMillis, home_screen).
- `app/src/main/res/drawable/widget_bg.xml` — rounded dark bar background; `app/src/main/res/drawable/ic_notification.xml` — notification small icon; `app/src/main/res/drawable/widget_preview.png` — widget picker preview (`previewImage` in `quota_widget_info.xml`).
- Brand assets are generated: edit `scripts/icon.svg` (quota gauge ring green→yellow→red + asterisk), `scripts/widget-preview.svg`, or `scripts/provider-icons/*.svg` (real code-usage harness logos: Command Code as-is, OpenCode fills inverted for dark theme `#303132`/`#DEDEE1`, Grok/Codex `currentColor`→`#E8ECF3`), then run `./scripts/generate-assets.sh` (`rsvg-convert` → `mipmap-xxxhdpi/ic_launcher.png` 192×192, `drawable/widget_preview.png` 912×138 and `drawable-nodpi/ic_provider_*.png` 144×144). Never hand-edit the PNGs; the launcher icon is the gauge mark, not Aura's planet, and provider marks are the real SVGs from `ia/code-usage/src-tauri/icons/` (not hand-drawn Canvas glyphs).
- The build compiles the generated `R` class (`aapt2 --java` + `javac` → `build/r.jar`) because the app references `R.layout.quota_widget`, `R.id.widget_*` and `R.drawable.ic_notification`.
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
- Floating widget: overlay requires `SYSTEM_ALERT_WINDOW` (adb: `appops set com.gestaobem.codeusage.kotlin SYSTEM_ALERT_WINDOW allow`) and runs as a foreground service with a `floating_quota` notification channel (`FOREGROUND_SERVICE` permission). Shared prefs keys: `harness`, `favorites`, `floating`, `float_x`, `float_y` (px). `FloatingQuotaService.isRunning` is read by the activity; `onResume` re-reads `harness`/`favorites` and auto-starts the widget when `floating` is wanted and `Settings.canDrawOverlays` is true. Tapping × or the notification action clears `floating` and stops the service; the activity's header toggle is left of ↻. The pill's tap cycles with `nextHarness(harness, parseFavorites(prefs["favorites"]))`.
- Build script order matters: aapt2 compiles/link resources and generates `R.java` (`--java build/r-java`), `javac` builds `build/r.jar` for `R.drawable.ic_notification`, then `kotlinc` compiles core+app with `build/r.jar` on the classpath. Never reference `R` without that step.
- `floatingValue(snapshot, harness, error)` in core decides the pill/widget text (`BarTitle`, `…` while loading, `–` offline); the service and widget keep the last snapshot on failure.
- Home-screen widget: the receiver is exported with `APPWIDGET_UPDATE` + `android.appwidget.provider` meta-data and needs no overlay permission. Prefs cache keys: `snapshot_json`, `snapshot_error` (plus `harness`/`favorites`). `MainActivity.refresh` and `FloatingQuotaService.refresh` call `fetchSnapshotBody()` and `QuotaWidgetProvider.publishSnapshot(...)` after every successful fetch so the widget stays current whenever the app or floating pill is used. Widget clicks are explicit broadcasts (`WIDGET_CYCLE`/`WIDGET_REFRESH`) so the body/⇄ cycle the harness through favorites and ↻ refreshes + starts the bridge if needed; ↗ opens `MainActivity`. On Android 10 the launcher binds the 4×1 widget (`dumpsys appwidget` shows `QuotaWidgetProvider`); test `am broadcast -n com.gestaobem.codeusage.kotlin/.QuotaWidgetProvider -a com.gestaobem.codeusage.kotlin.action.WIDGET_CYCLE` works from adb shell too. `updatePeriodMillis` is 30 minutes; the widget is added via long-press home → Widgets → Code Usage.
- Favorites: the ★ on each card toggles membership in the `favorites` pref (comma-separated `Provider.key`s in `Provider.values()` order via `parseFavorites`/`formatFavorites`); any number allowed. The active harness (`harness` pref, accent card border) is separate; tapping a card selects it. `nextHarness(current, favorites)` cycles only the favorites (falling back to all four when the set is empty, and to the first favorite when the active harness is not starred) — used by the bar tap, widget ⇄/body and floating pill tap. `PanelCard.selected` = active, `PanelCard.favorite` = starred.
