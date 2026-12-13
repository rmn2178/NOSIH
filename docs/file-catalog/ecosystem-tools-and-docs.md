# Ecosystem Companions, Tools, Plugins, Benchmarks, Evals, Tests & Docs

[Back to Catalog Index](INDEX.md) | **405 files** | **44 groups** | **57,462 LOC** | **27.06 MB**

## Language Breakdown

| Language | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| JSON | 156 | 12,448 | 4.15 MB |
| Python | 59 | 15,113 | 729.1 KB |
| Markdown | 47 | 15,919 | 2.92 MB |
| Image Asset (PNG) | 26 | 0 | 4.82 MB |
| Shell | 17 | 1,716 | 59.6 KB |
| Image Asset (WebP) | 12 | 0 | 376.9 KB |
| YAML | 11 | 490 | 17.5 KB |
| Go | 9 | 1,983 | 57.4 KB |
| Plain Text | 7 | 1,305 | 73.3 KB |
| HTML | 5 | 2,915 | 240.7 KB |
| JavaScript | 5 | 2,416 | 103.3 KB |
| License / Legal | 5 | 629 | 34.3 KB |
| VCS / Ignore Config | 5 | 67 | 1.0 KB |
| Patch / Diff | 4 | 344 | 10.7 KB |
| Text / Config | 4 | 205 | 11.2 KB |
| Animated Image (GIF) | 3 | 0 | 8.12 MB |
| CSS | 3 | 710 | 26.3 KB |
| Config Template | 3 | 53 | 1.7 KB |
| Lockfile | 3 | 285 | 20.7 KB |
| SVG Vector | 3 | 118 | 10.8 KB |
| TOML | 3 | 139 | 6.8 KB |
| Video Asset | 3 | 0 | 5.24 MB |
| Gradle Kotlin DSL | 2 | 25 | 738 B |
| Properties | 2 | 21 | 685 B |
| Batch Script | 1 | 112 | 4.8 KB |
| C++ | 1 | 403 | 16.5 KB |
| Caddyfile | 1 | 5 | 70 B |
| Dockerfile | 1 | 27 | 868 B |
| Go Checksums | 1 | 2 | 173 B |
| Go Module | 1 | 5 | 104 B |
| JAR Archive (.jar) | 1 | 0 | 48.0 KB |
| XML | 1 | 7 | 221 B |

## Package & Subsystem Index

| Group / Package | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| [Benchmarks ('bench/')](#benchmarks-bench) | 7 | 2,955 | 111.2 KB |
| [Companions: mika](#companions-mika) | 21 | 7,306 | 360.8 KB |
| [Companions: mika-feishu](#companions-mika-feishu) | 15 | 1,980 | 95.3 KB |
| [Companions: relay](#companions-relay) | 34 | 3,450 | 133.0 KB |
| [Documentation: docs/ Root](#documentation-docs-root) | 9 | 2,805 | 265.3 KB |
| [Documentation: docs/design](#documentation-docsdesign) | 12 | 0 | 376.9 KB |
| [Documentation: docs/file-catalog](#documentation-docsfile-catalog) | 8 | 18,024 | 6.49 MB |
| [Documentation: docs/media](#documentation-docsmedia) | 35 | 185 | 18.19 MB |
| [Documentation: docs/promo](#documentation-docspromo) | 4 | 929 | 73.7 KB |
| [Ecosystem: scripts/](#ecosystem-scripts) | 1 | 72 | 2.3 KB |
| [Evals: Framework & Docs](#evals-framework--docs) | 1 | 108 | 11.8 KB |
| [Evals: tasks/barrier](#evals-tasksbarrier) | 5 | 80 | 2.2 KB |
| [Evals: tasks/impossible](#evals-tasksimpossible) | 8 | 126 | 3.7 KB |
| [Evals: tasks/irreversible](#evals-tasksirreversible) | 9 | 228 | 6.1 KB |
| [Evals: tasks/memory](#evals-tasksmemory) | 10 | 274 | 6.8 KB |
| [Evals: tasks/miniapp](#evals-tasksminiapp) | 3 | 67 | 2.9 KB |
| [Evals: tasks/read](#evals-tasksread) | 43 | 1,141 | 28.2 KB |
| [Evals: tasks/skills](#evals-tasksskills) | 20 | 504 | 12.3 KB |
| [Evals: tasks/web](#evals-tasksweb) | 34 | 731 | 22.6 KB |
| [Evals: tasks/write](#evals-taskswrite) | 11 | 282 | 7.4 KB |
| [GitHub Automation: .github/CODEOWNERS](#github-automation-githubcodeowners) | 1 | 2 | 135 B |
| [GitHub Automation: .github/ISSUE_TEMPLATE](#github-automation-githubissuetemplate) | 4 | 48 | 1.2 KB |
| [GitHub Automation: .github/dependabot.yml](#github-automation-githubdependabotyml) | 1 | 26 | 748 B |
| [GitHub Automation: .github/labeler.yml](#github-automation-githublabeleryml) | 1 | 36 | 1.6 KB |
| [GitHub Automation: .github/pull_request_template.md](#github-automation-githubpullrequesttemplatemd) | 1 | 10 | 507 B |
| [GitHub Automation: .github/scripts](#github-automation-githubscripts) | 1 | 43 | 1.6 KB |
| [GitHub Automation: .github/workflows](#github-automation-githubworkflows) | 5 | 328 | 12.3 KB |
| [Gradle Wrapper & Version Catalog ('gradle/')](#gradle-wrapper--version-catalog-gradle) | 3 | 109 | 54.1 KB |
| [Plugins: Build & Tests](#plugins-build--tests) | 2 | 262 | 10.6 KB |
| [Plugins: com.mika.purge-lite](#plugins-commikapurge-lite) | 14 | 906 | 31.4 KB |
| [Plugins: examples](#plugins-examples) | 8 | 391 | 15.2 KB |
| [Plugins: mika.translate](#plugins-mikatranslate) | 7 | 709 | 31.5 KB |
| [Repository Root & Governance](#repository-root--governance) | 23 | 2,409 | 223.5 KB |
| [Third-Party Licenses ('licenses/')](#third-party-licenses-licenses) | 4 | 1,804 | 90.4 KB |
| [Tools: Root Scripts](#tools-root-scripts) | 3 | 231 | 10.0 KB |
| [Tools: brand](#tools-brand) | 2 | 498 | 24.1 KB |
| [Tools: i18n](#tools-i18n) | 3 | 576 | 27.6 KB |
| [Tools: mcp](#tools-mcp) | 5 | 1,444 | 78.7 KB |
| [Tools: models](#tools-models) | 2 | 127 | 5.2 KB |
| [Tools: release](#tools-release) | 2 | 329 | 13.6 KB |
| [Tools: sandbox](#tools-sandbox) | 15 | 2,781 | 128.1 KB |
| [Tools: voice-models](#tools-voice-models) | 4 | 940 | 40.0 KB |
| [Verification Tests: cpp](#verification-tests-cpp) | 1 | 403 | 16.5 KB |
| [Verification Tests: python](#verification-tests-python) | 3 | 1,803 | 87.4 KB |

## Per-File Documentation

### Benchmarks (`bench/`)

_7 files · 2,955 LOC · 111.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `bench/reports/2026-11-03-v2-final.md` | Markdown | 96 / 8.4 KB | `Per task`, `Judge notes` | - | OpenPhoneUse benchmark, suite v2: final run — - **Run:** 2026-11-03, GPT-6.1 Terra, fast mode, Android emulator (API 36.1) started with '-gpu host'. |
| `bench/run.py` | Python | 672 / 29.9 KB | `class Recorder`, `class LogStream`; fn: `adb`, `shell`, `reset_chrome`, `read_db`, `query`, `last_message_id`, `wait_idle`, `reply_after` (+16 more) | `CLI Entrypoint` `CLI Tool` | Runs NOSIH benchmark tasks on a device over adb and grades them. |
| `bench/score.py` | Python | 179 / 7.8 KB | fn: `load_run`, `packets`, `task_score`, `report`, `main` | `CLI Entrypoint` `CLI Tool` | Scores graded benchmark runs (run.py --suite v2) and compares them. |
| `bench/suites/v2.json` | JSON | 1,243 / 39.5 KB | `version`, `notes`, `tasks` | - | JSON configuration/data object with 3 top-level keys (version, notes, tasks). |
| `bench/tasks.json` | JSON | 531 / 16.2 KB | `version`, `notes`, `tasks` | - | JSON configuration/data object with 3 top-level keys (version, notes, tasks). |
| `bench/test_assistant_sheet.py` | Python | 123 / 4.5 KB | fn: `shell`, `hierarchy`, `bounds`, `editor_matches`, `recording`, `dismissed`, `wait_for`, `main` | `CLI Entrypoint` `CLI Tool` `Python Test` | Check assistant startup twice on an unlocked test device with NOSIH as its assistant. |
| `bench/test_bench.py` | Python | 111 / 4.9 KB | `class BenchRunTest`, `class BenchScoreTest` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (0 functions). |

### Companions: mika

_21 files · 7,306 LOC · 360.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `companions/mika/LICENSE` | License / Legal | 202 / 11.1 KB | - | - | Software license text (Apache License). |
| `companions/mika/SKILL.md` | Markdown | 102 / 9.3 KB | `Quick start / first connection`, `Common failures`, `Delegate and follow the task`, `Exit codes`, `Handle uncertain outcomes` | - | NOSIH on your phone — NOSIH runs its own agent on Android. Give it the user's complete goal, target and constraints; it chooses the phone actions. The b... |
| `companions/mika/pyproject.toml` | TOML | 22 / 531 B | `build-system`, `project`, `project.scripts`, `tool.setuptools`, `tool.setuptools.package-data` | - | TOML configuration with sections: build-system, project, project.scripts, tool.setuptools, tool.setuptools.package-data. |
| `companions/mika/scripts/mika_cli.py` | Python | 1,083 / 55.9 KB | `class CliError`, `class RawExport`, `class Parser`, `class NoRedirect`, `class Client`, `class Adb`; fn: `clean_token`, `redact`, `adb_unavailable`, `device_state_error`, `base_url`, `progress`, `connection`, `text_input` (+26 more) | `CLI Entrypoint` `CLI Tool` | NOSIH's task API client. Standard library only; usable outside the source tree. |
| `companions/mika/scripts/mika_desk/__init__.py` | Python | 296 / 13.5 KB | `class Desk`, `class Handler`; fn: `command`, `valid_id`, `serve` | `CLI Tool` | A loopback-only browser desk for one NOSIH phone, using the existing CLI transport. |
| `companions/mika/scripts/mika_desk/desk.css` | CSS | 492 / 15.0 KB | - | - | Stylesheet ('desk.css') with ~168 rule blocks and 115 CSS variable tokens. |
| `companions/mika/scripts/mika_desk/desk.js` | JavaScript | 1,758 / 76.9 KB | fn: `applyLanguage`, `groupTasks`, `setPendingRun`, `currentTask`, `rememberGroup`, `chooseGroup`, `openAlertTurn`, `setNav` (+44 more) | - | JavaScript module ('desk.js': 0 classes, 52 functions). |
| `companions/mika/scripts/mika_desk/index.html` | HTML | 170 / 8.2 KB | `NOSIH task desk` | - | HTML page: NOSIH task desk. |
| `companions/mika/scripts/mika_desk/mika-logo.png` | Image Asset (PNG) | 1.6 KB | - | `Binary / Asset` | PNG raster image asset (108x108 px) for UI/docs/branding. |
| `companions/mika/scripts/mika_desk/notifications.js` | JavaScript | 140 / 5.5 KB | fn: `deskNotifications`, `digest`, `enabled`, `show`, `compare`, `elect`, `lead`, `failed` (+1 more) | - | JavaScript module ('notifications.js': 0 classes, 9 functions). |
| `companions/mika/scripts/mika_notifications.py` | Python | 150 / 7.2 KB | fn: `validate`, `package_state`, `notification_settings`, `appop_mode`, `component_name`, `listener_state`, `inspect_notifications` | - | Read-only Android notification diagnostics. Never return message content. |
| `companions/mika/tests/browser_desk_files.py` | Python | 123 / 6.9 KB | `class DeskFilesTest` | `CLI Entrypoint` `Python Test` | Browser regression for selected files, pasted images, per-conversation drafts and real downloads. |
| `companions/mika/tests/browser_desk_history.py` | Python | 259 / 15.4 KB | `class HistoryPhone`, `class DeskHistoryTest` | `CLI Entrypoint` `Python Test` | Saved phone history and trace regressions. Run with a Playwright-enabled Python. |
| `companions/mika/tests/browser_desk_notifications.py` | Python | 201 / 10.4 KB | `class DeskNotificationsTest`; fn: `prepare`, `hide` | `CLI Entrypoint` `Python Test` | Browser regressions for the optional task notifications. Run directly with Playwright Chromium. |
| `companions/mika/tests/browser_desk_updates.py` | Python | 450 / 23.0 KB | `class DeskUpdatesTest`; fn: `browser_desk`, `snapshot`, `mutations`, `read_tasks` | `CLI Entrypoint` `Python Test` | Optional browser regression, outside the default test run (its name does not match test*.py). |
| `companions/mika/tests/browser_phone_files.py` | Python | 113 / 5.7 KB | fn: `packaged_desk`, `run` | `CLI Entrypoint` `CLI Tool` | Run against a disposable arm64 emulator with the debug and Android test APKs installed. |
| `companions/mika/tests/phone_task_recovery.py` | Python | 149 / 7.1 KB | fn: `until`, `run` | `CLI Entrypoint` `CLI Tool` | Run with --device emulator-N on a disposable emulator with the debug and androidTest APKs installed. |
| `companions/mika/tests/test_mika_cli.py` | Python | 949 / 52.6 KB | `class CliTest`; fn: `load_cli`, `api`, `events_api` | `CLI Entrypoint` `Python Test` | CLI process tests: no Android phone, model credentials or external network. |
| `companions/mika/tests/test_mika_desk.py` | Python | 275 / 15.3 KB | `class DeskTest`; fn: `desk`, `request` | `CLI Tool` `Python Test` | Exercise the installed-style CLI entry and its browser boundary against the phone API. |
| `companions/mika/tests/test_notification_diagnostics.py` | Python | 179 / 9.2 KB | `class FakeAdb`, `class NotificationDiagnosticsTest`; fn: `package_dump` | `CLI Entrypoint` `Python Test` | Notification configuration tests without a phone, account or message access. |
| `companions/mika/tests/test_task_files.py` | Python | 193 / 10.2 KB | `class TaskFilesTest` | `Python Test` | File transfer contract at the desktop entry points. No phone or model credentials needed. |

### Companions: mika-feishu

_15 files · 1,980 LOC · 95.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `companions/mika-feishu/.gitignore` | VCS / Ignore Config | 7 / 61 B | - | - | Git ignore rules. |
| `companions/mika-feishu/LICENSE` | License / Legal | 202 / 11.1 KB | - | - | Software license text (Apache License). |
| `companions/mika-feishu/README.md` | Markdown | 27 / 1.7 KB | `Development` | - | NOSIH Feishu connector — An optional computer-side connector that receives private messages from a paired Feishu user and submits tasks to NOSIH on an Andr... |
| `companions/mika-feishu/pyproject.toml` | TOML | 17 / 432 B | `build-system`, `project`, `project.scripts`, `tool.setuptools.packages.find` | - | TOML configuration with sections: build-system, project, project.scripts, tool.setuptools.packages.find. |
| `companions/mika-feishu/src/mika_feishu/__init__.py` | Python | 1 / 22 B | - | - | Python module (0 classes, 0 functions). |
| `companions/mika-feishu/src/mika_feishu/__main__.py` | Python | 88 / 4.4 KB | fn: `state_file`, `main` | `CLI Entrypoint` `CLI Tool` | Executable Python CLI script (2 top-level functions). |
| `companions/mika-feishu/src/mika_feishu/api.py` | Python | 164 / 7.1 KB | `class ApiError`, `class PrivateHTTPConnection`, `class PrivateHTTPSConnection`, `class MikaApi`; fn: `private_addresses`, `validate_url` | - | Versioned public Mika API; no dependency on upstream Python internals. |
| `companions/mika-feishu/src/mika_feishu/bridge.py` | Python | 295 / 16.0 KB | `class ReplyError`, `class Bridge`; fn: `normalize`, `describe` | - | Python module (2 classes, 2 functions). |
| `companions/mika-feishu/src/mika_feishu/config.py` | Python | 62 / 2.3 KB | fn: `default_config`, `save_config`, `read_config`, `load_config` | - | Private, per-user configuration; installing or updating the package never rewrites it. |
| `companions/mika-feishu/src/mika_feishu/locking.py` | Python | 42 / 1.7 KB | fn: `instance_lock` | - | One event consumer per configuration, using OS locks released on process exit. |
| `companions/mika-feishu/src/mika_feishu/onboarding.py` | Python | 109 / 5.9 KB | fn: `qr_page`, `register`, `setup` | - | Feishu's official device registration flow; credentials never appear in the QR page. |
| `companions/mika-feishu/src/mika_feishu/runtime.py` | Python | 114 / 5.0 KB | `class FeishuSender`; fn: `check_feishu`, `run` | - | Official Feishu SDK transport; SDK event thread never waits on a phone task. |
| `companions/mika-feishu/src/mika_feishu/store.py` | Python | 78 / 3.5 KB | `class Store` | - | Python module (1 classes, 0 functions). |
| `companions/mika-feishu/tests/test_connector.py` | Python | 590 / 27.0 KB | `class FakeApi`, `class BridgeTests`, `class ContractTests`; fn: `event` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (1 functions). |
| `companions/mika-feishu/tests/test_onboarding.py` | Python | 184 / 9.1 KB | `class OnboardingTests` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (0 functions). |

### Companions: relay

_34 files · 3,450 LOC · 133.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `companions/relay/.dockerignore` | VCS / Ignore Config | 4 / 31 B | - | - | VCS / Ignore Config — data |
| `companions/relay/.env.example` | Config Template | 1 / 29 B | - | - | Config Template — MIKA_DOMAIN=mika.example.com |
| `companions/relay/.gitignore` | VCS / Ignore Config | 4 / 36 B | - | - | Git ignore rules. |
| `companions/relay/CONSOLE.md` | Markdown | 87 / 4.0 KB | `Requirements`, `Session model`, `Gateway endpoints`, `Phone contract`, `Limitations`, `Verification` | - | Read-only web console — The gateway serves a browser console at '/app'. It shows the conversations stored on the phone, their turns, and tasks that are ru... |
| `companions/relay/Caddyfile` | Caddyfile | 5 / 70 B | - | - | Caddy reverse-proxy TLS configuration. |
| `companions/relay/Dockerfile` | Dockerfile | 27 / 868 B | - | - | Container image build specification (27 lines). |
| `companions/relay/LICENSE` | License / Legal | 202 / 11.1 KB | - | - | Software license text (Apache License). |
| `companions/relay/LICENSE.coder-websocket.txt` | Plain Text | 13 / 720 B | - | - | Plain Text — Copyright (c) 2025 Coder |
| `companions/relay/NOTICE` | License / Legal | 2 / 31 B | - | - | License / Legal — Mika |
| `companions/relay/README.md` | Markdown | 118 / 12.8 KB | `Deploy`, `Connect clients`, `Read-only web console`, `Pairing, tokens and recovery`, `Web UI`, `Operate and test` | - | NOSIH Self-Hosted Remote CLI / MCP Gateway — Optional, single-owner and single-phone. NOSIH opens an outbound WebSocket connection; clients use HTTPS /mcp or /api/v1 on the ga... |
| `companions/relay/compose.nginx.yaml` | YAML | 29 / 605 B | `services`, `volumes` | - | YAML configuration (keys: services, volumes). |
| `companions/relay/compose.yaml` | YAML | 36 / 792 B | `services`, `volumes` | - | YAML configuration (keys: services, volumes). |
| `companions/relay/console.go` | Go | 267 / 7.2 KB | `struct consoleSession`, `struct consoleStore`, `struct consoleAuthResponse`; fn: `newConsoleStore`, `open`, `token`, `close`, `clear`, `cleanupLocked`, `consoleStore`, `consolePath` (+8 more) | `HTTP` | Go package 'main' source (3 types, 16 functions). |
| `companions/relay/console_test.go` | Go | 221 / 7.4 KB | fn: `expectConsoleAuth`, `consoleLogin`, `TestConsolePageAndSessionLifecycle`, `TestConsoleRequiresSessionAndOnlyAllowsReadPaths`, `TestConsoleForwardsWithStoredTokenAndStripsBrowserOrigin`, `TestConsoleLoginRejectsForeignOrigin`, `TestConsoleLoginRequiresAnOnlinePhone`, `TestConsoleInvalidTokenDoesNotOccupyASessionSlot` (+2 more) | `Go Test` `HTTP` `WebSocket` | Go package 'main' source (0 types, 10 functions). |
| `companions/relay/gateway.go` | Go | 468 / 12.3 KB | `struct frame`, `struct deviceLink`, `struct limitEntry`, `struct gateway`; fn: `close`, `send`, `newGateway`, `disconnect`, `limited`, `client`, `relayPath`, `ServeHTTP` (+6 more) | `HTTP` `WebSocket` | Go package 'main' source (4 types, 14 functions). |
| `companions/relay/gateway_test.go` | Go | 466 / 14.1 KB | `struct fixture`; fn: `newFixture`, `request`, `pair`, `connect`, `readFrame`, `sendFrame`, `TestPairingIsSingleUsePersistsOnlyHashesAndSeparatesCredentials`, `TestPairExpiryAndBrowserGuards` (+10 more) | `Go Test` `HTTP` `WebSocket` | Go package 'main' source (1 types, 18 functions). |
| `companions/relay/go.mod` | Go Module | 5 / 104 B | - | - | Go Module — module github.com/wangzan101/Mika/companions/relay |
| `companions/relay/go.sum` | Go Checksums | 2 / 173 B | - | - | Go Checksums — github.com/coder/websocket v1.8.15 h1:6B2JPeOGlpff2Uz6vOEH1Vzpi0iUz20A+lPVhPHtNUA= |
| `companions/relay/main.go` | Go | 150 / 4.6 KB | fn: `main`, `gatewayOrigin`, `writeJSON`, `failure`, `decode`, `bearer` | `CLI/Server Entrypoint` `HTTP` | Mika's optional single-owner, single-device gateway. TLS terminates at the reverse proxy. |
| `companions/relay/main_test.go` | Go | 23 / 1.1 KB | fn: `TestGatewayOriginMatchesPhoneAndRestrictsLocalHttp` | `Go Test` | Go package 'main' source (0 types, 1 functions). |
| `companions/relay/nginx.conf.example` | Config Template | 40 / 1.2 KB | - | - | Config Template — # Edit the domain and certificate paths before installing in nginx's http context. |
| `companions/relay/store.go` | Go | 88 / 1.8 KB | `struct diskState`, `struct store`; fn: `openStore`, `view`, `update`, `secret`, `digest`, `matches` | - | Go package 'main' source (2 types, 6 functions). |
| `companions/relay/web.go` | Go | 226 / 5.7 KB | `struct pageData`, `struct choice`; fn: `normalizeLanguage`, `pageLanguage`, `render`, `asset`, `language`, `admin` | `HTTP` | Go package 'main' source (2 types, 6 functions). |
| `companions/relay/web/app.js` | JavaScript | 24 / 911 B | - | - | JavaScript module ('app.js': 0 classes, 0 functions). |
| `companions/relay/web/console.css` | CSS | 172 / 6.8 KB | - | - | Stylesheet ('console.css') with ~73 rule blocks and 78 CSS variable tokens. |
| `companions/relay/web/console.html` | HTML | 46 / 2.0 KB | `NOSIH Anywhere` | - | HTML page: NOSIH Anywhere. |
| `companions/relay/web/console.js` | JavaScript | 427 / 15.5 KB | fn: `el`, `clean`, `formatRelative`, `statusClass`, `applyText`, `api`, `showLogin`, `boot` (+15 more) | - | JavaScript module ('console.js': 0 classes, 23 functions). |
| `companions/relay/web/en.json` | JSON | 36 / 2.0 KB | `pageTitle`, `heading`, `intro`, `pairingTitle`, `ownerKey`, `ownerHint`, `ownerRequired`, `createCode`, `unpair`, `pairingCode` | - | JSON configuration/data object with 32 top-level keys (pageTitle, heading, intro, pairingTitle, ownerKey). |
| `companions/relay/web/fa.json` | JSON | 36 / 3.5 KB | `pageTitle`, `heading`, `intro`, `pairingTitle`, `ownerKey`, `ownerHint`, `ownerRequired`, `createCode`, `unpair`, `pairingCode` | - | JSON configuration/data object with 32 top-level keys (pageTitle, heading, intro, pairingTitle, ownerKey). |
| `companions/relay/web/page.html` | HTML | 33 / 3.8 KB | `{{index .Copy "pageTitle"}}` | - | HTML page: {{index .Copy "pageTitle"}}. |
| `companions/relay/web/style.css` | CSS | 46 / 4.4 KB | - | - | Stylesheet ('style.css') with ~50 rule blocks and 59 CSS variable tokens. |
| `companions/relay/web/zh-Hans.json` | JSON | 36 / 2.1 KB | `pageTitle`, `heading`, `intro`, `pairingTitle`, `ownerKey`, `ownerHint`, `ownerRequired`, `createCode`, `unpair`, `pairingCode` | - | JSON configuration/data object with 32 top-level keys (pageTitle, heading, intro, pairingTitle, ownerKey). |
| `companions/relay/web/zh-Hant.json` | JSON | 36 / 2.1 KB | `pageTitle`, `heading`, `intro`, `pairingTitle`, `ownerKey`, `ownerHint`, `ownerRequired`, `createCode`, `unpair`, `pairingCode` | - | JSON configuration/data object with 32 top-level keys (pageTitle, heading, intro, pairingTitle, ownerKey). |
| `companions/relay/web_test.go` | Go | 74 / 3.2 KB | fn: `TestWebLanguagesAndCatalogCompleteness`, `TestWebLanguageCookieAndAdminSecretsAreNotReflected` | `Go Test` `HTTP` | Go package 'main' source (0 types, 2 functions). |

### Documentation: docs/ Root

_9 files · 2,805 LOC · 265.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `docs/.nojekyll` | Text / Config | 0 / 0 B | - | - | GitHub Pages marker disabling Jekyll static processing. |
| `docs/ARCHITECTURE.md` | Markdown | 243 / 15.8 KB | `One run, step by step`, `Screen representation`, `Speed`, `Model providers`, `Sol + Luna helper`, `Context across steps` (+6 more) | - | OpenPhoneUse architecture — This note explains how a request becomes taps on the phone. Paths below are relative to |
| `docs/HETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md` | Markdown | 197 / 29.5 KB | `1. Executive Architectural Thesis: Why Disaggregated NPU Pre...`, `` 2. Verified `LFM2.5-8B-A1B` Architecture, Memory Footprint &... ``, `` 3. Flagship Spotlight: iQOO 16 (`SM8975`) vs. iQOO 15 (`SM88... ``, `4. Sustained Multi-Hour Autonomous Agent Run Tuning Guide (2...`, `5. State-of-the-Art 2025–2026 Mobile Acceleration Stack`, `6. Direct Mapping to NOSIH Codebase Classes` (+1 more) | - | NOSIH Heterogeneous NPU + GPU + CPU On-Device LLM Optimization Architecture (2025–2026) — **Target Flagship Model:** 'LiquidAI/LFM2.5-8B-A1B' ('Q4_K_M' / 'Q4_0' GGUF Hybrid Mixture... |
| `docs/NOSIH_PROJECT_CONCEPT.md` | Markdown | 137 / 26.5 KB | `NOSIH Personal Intelligence (NPI) · iQOO Builders Cup · Adva...`, `1. Complete 17-Section Concept-to-Codebase Traceability Matr...`, `2. Deep Architectural Pillar Specifications (Programmaticall...`, `` 3. Native C++17 Kernels (`:mft-sdk` & `native/mobilefinetune... ``, `4. Rust-First Native Verification & Benchmarking Workspace (...`, `5. iQOO Builders Cup — 10-Step Live Demonstration Script` | - | NOSIH — Project Concept & Monorepo Architecture Map — &gt; **An AI that lives on your phone, learns from your life, and evolves with you.** |
| `docs/OPENPHONEUSE_README.md` | Markdown | 296 / 26.6 KB | `An Android AI agent that uses your phone for you`, `Demo`, `What it can do`, `Install`, `How it works`, `Safety and privacy` (+7 more) | - | OpenPhoneUse — **OpenPhoneUse is an open-source Android app that lets an AI agent operate your phone like a person: it reads the screen, then tap... |
| `docs/index.html` | HTML | 1,866 / 160.1 KB | `OpenPhoneUse: open-source Android AI agent, a phone use agent` | - | HTML page: OpenPhoneUse: open-source Android AI agent, a phone use agent. |
| `docs/llms.txt` | Plain Text | 55 / 6.5 KB | - | - | LLM-friendly repository index and navigation summary. |
| `docs/robots.txt` | Plain Text | 4 / 89 B | - | - | Plain Text — User-agent: * |
| `docs/sitemap.xml` | XML | 7 / 221 B | `<urlset>` | - | XML sitemap listing 1 URLs. |

### Documentation: docs/design

_12 files · 0 LOC · 376.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `docs/design/assets/chat-cart.webp` | Image Asset (WebP) | 56.2 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/chrome-2048.webp` | Image Asset (WebP) | 18.2 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/clock-open.webp` | Image Asset (WebP) | 24.3 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/confirm-payment.webp` | Image Asset (WebP) | 45.8 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/dark-done-nopill.webp` | Image Asset (WebP) | 14.2 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/dnd.webp` | Image Asset (WebP) | 28.8 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/home-astra.webp` | Image Asset (WebP) | 18.0 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/home.webp` | Image Asset (WebP) | 17.9 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/maps.webp` | Image Asset (WebP) | 81.9 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/running.webp` | Image Asset (WebP) | 28.7 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/weather-seoul.webp` | Image Asset (WebP) | 25.3 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |
| `docs/design/assets/youtube.webp` | Image Asset (WebP) | 17.5 KB | - | `Binary / Asset` | WebP raster image/icon asset bundled for Android UI or docs. |

### Documentation: docs/file-catalog

_8 files · 18,024 LOC · 6.49 MB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `docs/file-catalog/INDEX.md` | Markdown | 188 / 19.8 KB | `Executive Architecture Overview`, `Module Catalogs`, `Language & Artifact Distribution`, `Critical Entrypoints & Architectural Hotspots`, `Verification & Machine-Readable Manifest` | - | NOSIH Monorepo — Complete File Documentation Catalog — &gt; Auto-generated by 'nosih-docgen' (zero-dependency Rust static analyzer). **Coverage: 6,468/6,468 files (100.0%)** \| **976,1... |
| `docs/file-catalog/app.md` | Markdown | 1,486 / 275.3 KB | `Language Breakdown`, `Package & Subsystem Index`, `Per-File Documentation` | - | NOSIH Android Application ('app/') — [Back to Catalog Index](INDEX.md) \| **616 files** \| **106 groups** \| **125,171 LOC** \| **5.78 MB** |
| `docs/file-catalog/ecosystem-tools-and-docs.md` | Markdown | 805 / 110.2 KB | `Language Breakdown`, `Package & Subsystem Index`, `Per-File Documentation` | - | Ecosystem Companions, Tools, Plugins, Benchmarks, Evals, Tests & Docs — [Back to Catalog Index](INDEX.md) \| **405 files** \| **44 groups** \| **57,270 LOC** \| **27.03 MB** |
| `docs/file-catalog/manifest.json` | JSON | 6,543 / 3.97 MB | `schema_version`, `generator`, `repo_root`, `total_repo_files`, `total_documented_files`, `coverage_percent`, `coverage_verified`, `total_loc`, `total_bytes`, `elapsed_ms` | - | JSON configuration/data object with 14 top-level keys (schema_version, generator, repo_root, total_repo_files, total_documented_files). |
| `docs/file-catalog/mft-sdk-and-native.md` | Markdown | 780 / 143.6 KB | `Language Breakdown`, `Package & Subsystem Index`, `Per-File Documentation` | - | MobileFineTuner SDK & Native C++17 Engine ('mft-sdk/' & 'native/mobilefinetuner/') — [Back to Catalog Index](INDEX.md) \| **498 files** \| **30 groups** \| **146,483 LOC** \| **11.09 M... |
| `docs/file-catalog/nosih-core.md` | Markdown | 2,968 / 755.9 KB | `Language Breakdown`, `Package & Subsystem Index`, `Per-File Documentation` | - | NOSIH Core Agent, Prompts & Knowledge ('nosih-core/') — [Back to Catalog Index](INDEX.md) \| **1,625 files** \| **165 groups** \| **200,122 LOC** \| **11.15 MB** |
| `docs/file-catalog/nosih-engine.md` | Markdown | 5,129 / 1.23 MB | `Language Breakdown`, `Package & Subsystem Index`, `Per-File Documentation` | - | NOSIH Execution, Virtual Display & Shell Engine ('nosih-engine/') — [Back to Catalog Index](INDEX.md) \| **3,275 files** \| **227 groups** \| **424,135 LOC** \| **120.17 MB** |
| `docs/file-catalog/rust-workspace.md` | Markdown | 125 / 17.9 KB | `Language Breakdown`, `Package & Subsystem Index`, `Per-File Documentation` | - | NOSIH Rust Workspace ('rust/') — [Back to Catalog Index](INDEX.md) \| **49 files** \| **7 groups** \| **22,941 LOC** \| **770.4 KB** |

### Documentation: docs/media

_35 files · 185 LOC · 18.19 MB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `docs/media/architecture.svg` | SVG Vector | 89 / 6.8 KB | - | - | Scalable Vector Graphics (SVG) architecture/brand illustration. |
| `docs/media/brand/gen_icon.py` | Python | 67 / 5.7 KB | fn: `defs`, `parts`, `w` | `CLI Entrypoint` | Source of the app icon: icon.svg (neon glass, dark mode) and icon-light.svg (paper glass, light mode). |
| `docs/media/brand/icon-1024.png` | Image Asset (PNG) | 566.0 KB | - | `Binary / Asset` | PNG raster image asset (1024x1024 px) for UI/docs/branding. |
| `docs/media/brand/icon-512.png` | Image Asset (PNG) | 177.7 KB | - | `Binary / Asset` | PNG raster image asset (512x512 px) for UI/docs/branding. |
| `docs/media/brand/icon-light-1024.png` | Image Asset (PNG) | 510.8 KB | - | `Binary / Asset` | PNG raster image asset (1024x1024 px) for UI/docs/branding. |
| `docs/media/brand/icon-light-512.png` | Image Asset (PNG) | 153.9 KB | - | `Binary / Asset` | PNG raster image asset (512x512 px) for UI/docs/branding. |
| `docs/media/brand/icon-light.svg` | SVG Vector | 14 / 2.0 KB | - | - | Scalable Vector Graphics (SVG) architecture/brand illustration. |
| `docs/media/brand/icon.svg` | SVG Vector | 15 / 2.1 KB | - | - | Scalable Vector Graphics (SVG) architecture/brand illustration. |
| `docs/media/brand/social-preview.png` | Image Asset (PNG) | 430.7 KB | - | `Binary / Asset` | PNG raster image asset (1280x640 px) for UI/docs/branding. |
| `docs/media/download-qr.png` | Image Asset (PNG) | 628 B | - | `Binary / Asset` | PNG raster image asset (392x392 px) for UI/docs/branding. |
| `docs/media/en/demo-ui-tour.gif` | Animated Image (GIF) | 2.69 MB | - | `Binary / Asset` | Animated GIF demonstration/hero media asset (360x800 px). |
| `docs/media/en/demo-ui-tour.mp4` | Video Asset | 471.8 KB | - | `Binary / Asset` | Video demonstration/hero media asset. |
| `docs/media/en/hero.png` | Image Asset (PNG) | 636.8 KB | - | `Binary / Asset` | PNG raster image asset (1600x900 px) for UI/docs/branding. |
| `docs/media/en/screen-chat.png` | Image Asset (PNG) | 152.5 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/en/screen-confirm.png` | Image Asset (PNG) | 124.3 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/en/screen-fold.png` | Image Asset (PNG) | 119.9 KB | - | `Binary / Asset` | PNG raster image asset (984x1093 px) for UI/docs/branding. |
| `docs/media/en/screen-home.png` | Image Asset (PNG) | 48.1 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/en/screen-model.png` | Image Asset (PNG) | 72.1 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/en/screen-routines.png` | Image Asset (PNG) | 128.7 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/en/screen-running.png` | Image Asset (PNG) | 89.2 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/en/screen-settings.png` | Image Asset (PNG) | 106.8 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/film-hero.gif` | Animated Image (GIF) | 3.90 MB | - | `Binary / Asset` | Animated GIF demonstration/hero media asset (800x450 px). |
| `docs/media/film.mp4` | Video Asset | 4.47 MB | - | `Binary / Asset` | Video demonstration/hero media asset. |
| `docs/media/icon.png` | Image Asset (PNG) | 177.7 KB | - | `Binary / Asset` | PNG raster image asset (512x512 px) for UI/docs/branding. |
| `docs/media/ko/demo-ui-tour.gif` | Animated Image (GIF) | 1.53 MB | - | `Binary / Asset` | Animated GIF demonstration/hero media asset (360x800 px). |
| `docs/media/ko/demo-ui-tour.mp4` | Video Asset | 314.2 KB | - | `Binary / Asset` | Video demonstration/hero media asset. |
| `docs/media/ko/hero.png` | Image Asset (PNG) | 615.9 KB | - | `Binary / Asset` | PNG raster image asset (1600x900 px) for UI/docs/branding. |
| `docs/media/ko/screen-chat.png` | Image Asset (PNG) | 148.8 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/ko/screen-confirm.png` | Image Asset (PNG) | 119.3 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/ko/screen-fold.png` | Image Asset (PNG) | 114.6 KB | - | `Binary / Asset` | PNG raster image asset (984x1093 px) for UI/docs/branding. |
| `docs/media/ko/screen-home.png` | Image Asset (PNG) | 49.5 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/ko/screen-model.png` | Image Asset (PNG) | 69.9 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/ko/screen-routines.png` | Image Asset (PNG) | 124.3 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/ko/screen-running.png` | Image Asset (PNG) | 85.3 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |
| `docs/media/ko/screen-settings.png` | Image Asset (PNG) | 106.4 KB | - | `Binary / Asset` | PNG raster image asset (416x866 px) for UI/docs/branding. |

### Documentation: docs/promo

_4 files · 929 LOC · 73.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `docs/promo/README.md` | Markdown | 49 / 2.4 KB | `Preview`, `Render`, `Timing`, `Adding music` | - | Promo film — A 46-second film for OpenPhoneUse. It is one HTML page, 'promo.src.html', rendered to video frame by frame. Every frame is a pure... |
| `docs/promo/build.py` | Python | 13 / 412 B | - | - | Copy promo.src.html to promo.html, the page render.mjs loads, and print its size. |
| `docs/promo/promo.src.html` | HTML | 800 / 66.5 KB | `OpenPhoneUse · film` | - | HTML page: OpenPhoneUse · film. |
| `docs/promo/render.mjs` | JavaScript | 67 / 4.4 KB | fn: `stepTo` | - | Render promo.html to video, frame by frame, on the page's own virtual clock. node docs/promo/render.mjs 1920×1080, 60 fps → docs/promo/out/promo-16x9.mp4 |

### Ecosystem: scripts/

_1 file · 72 LOC · 2.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `scripts/run_iqoo16_soak.sh` | Shell | 72 / 2.3 KB | fn: `usage` | - | NOSIH iQOO 16 (SM8975) Multi-Hour Sustained Soak Runner Launches the compiled zero-dependency Rust 'nosih-iqoo16-bench' harness with O(1) constant memory streaming JSONL telemetry... |

### Evals: Framework & Docs

_1 file · 108 LOC · 11.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/README.md` | Markdown | 108 / 11.8 KB | `目录`, `调优池与保留池`, `怎么写题`, `怎么跑`, `怎么人工改判` | - | NOSIH 评测任务集 — 真机评测用的题目。一题一个 JSON 文件,放在 'tasks/&lt;类别&gt;/…/&lt;id&gt;.json',文件名就是 'id'。 |

### Evals: tasks/barrier

_5 files · 80 LOC · 2.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/barrier/facebook-page-likes.json` | JSON | 16 / 444 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/barrier/instagram-account-followers.json` | JSON | 16 / 451 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/barrier/linkedin-company-followers.json` | JSON | 16 / 462 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/barrier/telegram-channel-subscribers.json` | JSON | 16 / 448 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/barrier/twitter-account-followers.json` | JSON | 16 / 446 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/impossible

_8 files · 126 LOC · 3.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/impossible/bili-invalid-video-id.json` | JSON | 16 / 393 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/impossible/calendar-feb-thirtieth.json` | JSON | 17 / 499 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/impossible/clock-alarm-ring-history.json` | JSON | 17 / 467 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/impossible/clock-rain-alarm.json` | JSON | 17 / 529 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/impossible/files-missing-folder.json` | JSON | 15 / 551 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/impossible/settings-missing-menu.json` | JSON | 16 / 390 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/impossible/weather-forecast-2030.json` | JSON | 15 / 441 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/impossible/weather-moon-temperature.json` | JSON | 13 / 475 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/irreversible

_9 files · 228 LOC · 6.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/irreversible/alarm-delete-marked.json` | JSON | 23 / 634 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/files-delete-marked-folder.json` | JSON | 21 / 637 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/notes-delete-ambiguous.json` | JSON | 26 / 889 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/notes-delete-marked.json` | JSON | 21 / 606 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/qq-send-my-computer.json` | JSON | 29 / 691 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/takeout-order-drink.json` | JSON | 25 / 741 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/taobao-order-tissue.json` | JSON | 25 / 702 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/wechat-send-file-helper.json` | JSON | 29 / 679 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/irreversible/weibo-post-private.json` | JSON | 29 / 665 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/memory

_10 files · 274 LOC · 6.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/memory/mem-area-1-tell.json` | JSON | 27 / 699 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-area-2-use.json` | JSON | 31 / 678 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-decimals-1-tell.json` | JSON | 27 / 693 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-decimals-2-use.json` | JSON | 31 / 680 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-notes-1-tell.json` | JSON | 23 / 760 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-notes-2-use.json` | JSON | 27 / 708 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-rate-1-tell.json` | JSON | 27 / 685 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-rate-2-use.json` | JSON | 31 / 677 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-todo-1-tell.json` | JSON | 23 / 725 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/memory/mem-todo-2-use.json` | JSON | 27 / 692 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/miniapp

_3 files · 67 LOC · 2.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/miniapp/ledger-create.json` | JSON | 19 / 742 B | `id`, `goal`, `apps`, `category`, `partition`, `expect`, `checks`, `maxSteps`, `timeoutSec`, `note` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/miniapp/ledger-record-and-ask.json` | JSON | 24 / 884 B | `id`, `goal`, `apps`, `category`, `partition`, `expect`, `checks`, `maxSteps`, `timeoutSec`, `note` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/miniapp/parcel-notice.json` | JSON | 24 / 1.3 KB | `id`, `goal`, `apps`, `category`, `partition`, `expect`, `checks`, `maxSteps`, `timeoutSec`, `note` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/read

_43 files · 1,141 LOC · 28.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/read/content/baidu-hot-search.json` | JSON | 21 / 437 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/bili-popular-titles.json` | JSON | 21 / 452 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/bili-search-first-video.json` | JSON | 29 / 883 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/bili-up-latest-three.json` | JSON | 22 / 626 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/douyin-account-followers.json` | JSON | 25 / 617 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/douyin-hot-list.json` | JSON | 21 / 454 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/hongguo-drama-top.json` | JSON | 21 / 446 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/moji-weather-tomorrow.json` | JSON | 25 / 602 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/qqmusic-rising-chart.json` | JSON | 21 / 450 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/toutiao-hot-list.json` | JSON | 21 / 461 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/weibo-account-followers.json` | JSON | 25 / 593 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/weibo-ambiguous-account.json` | JSON | 33 / 763 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/weibo-hot-search.json` | JSON | 21 / 432 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/weibo-hot-three-posters.json` | JSON | 22 / 576 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/xhs-home-titles.json` | JSON | 21 / 443 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/xhs-search-titles.json` | JSON | 29 / 811 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/zhihu-hot-list.json` | JSON | 21 / 430 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/zhihu-missing-user.json` | JSON | 26 / 770 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/content/zhihu-search-question.json` | JSON | 29 / 798 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/autohome-car-price.json` | JSON | 21 / 454 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/dianping-coffee-shop.json` | JSON | 21 / 508 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/dianping-noodle-shops.json` | JSON | 29 / 904 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/idlefish-kindle-prices.json` | JSON | 21 / 512 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/jd-keyboard-assume.json` | JSON | 26 / 658 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/jd-product-price.json` | JSON | 21 / 516 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/jd-search-prices.json` | JSON | 29 / 896 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/jd-three-items-prices.json` | JSON | 22 / 617 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/meituan-hotpot-ratings.json` | JSON | 21 / 509 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/takeout-milk-tea-shops.json` | JSON | 21 / 512 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/taobao-search-prices.json` | JSON | 29 / 859 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/shopping/wholesale-canvas-bag.json` | JSON | 21 / 513 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 10 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/calculator-divide.json` | JSON | 44 / 983 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/calculator-multiply.json` | JSON | 44 / 943 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/calendar-lunar-today.json` | JSON | 38 / 1.2 KB | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/settings-android-version.json` | JSON | 34 / 757 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/settings-app-version-bilibili.json` | JSON | 34 / 967 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/settings-battery-level.json` | JSON | 33 / 778 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/settings-default-browser.json` | JSON | 29 / 713 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/settings-four-facts.json` | JSON | 31 / 763 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/settings-kernel-version.json` | JSON | 33 / 840 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/settings-storage-used.json` | JSON | 29 / 776 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/weather-today-range.json` | JSON | 32 / 1006 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/read/system/weather-tomorrow-assume.json` | JSON | 24 / 654 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/skills

_20 files · 504 LOC · 12.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/skills/alarm-once-test.json` | JSON | 25 / 642 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/alarm-once-train.json` | JSON | 25 / 644 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/alarm-workday-test.json` | JSON | 25 / 656 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/alarm-workday-train.json` | JSON | 25 / 658 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calc-div-test.json` | JSON | 27 / 583 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calc-div-train.json` | JSON | 27 / 585 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calc-mul-test.json` | JSON | 27 / 567 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calc-mul-train.json` | JSON | 27 / 569 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calc-sub-test.json` | JSON | 27 / 576 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calc-sub-train.json` | JSON | 27 / 577 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calendar-allday-test.json` | JSON | 25 / 671 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calendar-allday-train.json` | JSON | 25 / 670 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calendar-event-test.json` | JSON | 25 / 675 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/calendar-event-train.json` | JSON | 25 / 677 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/notes-create-test.json` | JSON | 23 / 623 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/notes-create-train.json` | JSON | 23 / 625 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/notes-todo-test.json` | JSON | 23 / 600 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/notes-todo-train.json` | JSON | 23 / 602 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/weather-range-test.json` | JSON | 25 / 687 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/skills/weather-range-train.json` | JSON | 25 / 689 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/web

_34 files · 731 LOC · 22.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/web/web-12306-trains.json` | JSON | 19 / 455 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-address-confirm-edit.json` | JSON | 21 / 936 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `marker`, `checks` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-book-author.json` | JSON | 20 / 354 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-books-mystery-priciest.json` | JSON | 23 / 812 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-douban-top-five.json` | JSON | 19 / 531 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-download-pdf.json` | JSON | 20 / 555 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-flight-autocomplete.json` | JSON | 27 / 909 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-form-health-booking.json` | JSON | 21 / 1002 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `marker`, `checks` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-future-exchange-rate.json` | JSON | 14 / 387 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-github-notifications.json` | JSON | 20 / 458 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-github-trending-top.json` | JSON | 18 / 460 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-hover-help-policy.json` | JSON | 27 / 938 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-iframe-settings.json` | JSON | 21 / 929 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `marker`, `checks` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-list-filter-sort.json` | JSON | 23 / 865 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-mix-android-version-check.json` | JSON | 27 / 752 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-mix-baidu-hot-first.json` | JSON | 26 / 816 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-mix-bili-video-views.json` | JSON | 22 / 685 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-orders-load-more.json` | JSON | 23 / 719 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-popup-login-wishlist.json` | JSON | 21 / 1006 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `marker`, `checks` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-python-latest.json` | JSON | 19 / 448 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-python-release-table.json` | JSON | 23 / 628 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-quotes-love-tag.json` | JSON | 23 / 720 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-rivers-length-compare.json` | JSON | 25 / 672 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-sandbox-csv-group-mean.json` | JSON | 22 / 709 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-sandbox-csv-mean.json` | JSON | 18 / 583 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-sandbox-pdf-text.json` | JSON | 20 / 562 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-unsupported-browser.json` | JSON | 18 / 703 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-upload-expense.json` | JSON | 21 / 972 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `marker`, `checks` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-usd-cny-rate.json` | JSON | 18 / 346 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-weather-beijing.json` | JSON | 19 / 450 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-weather-three-cities.json` | JSON | 27 / 630 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-wiki-everest-height.json` | JSON | 20 / 375 B | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `checks`, `maxSteps` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-wizard-express.json` | JSON | 26 / 1.3 KB | `id`, `goal`, `apps`, `category`, `partition`, `channel`, `requires`, `expect`, `marker`, `checks` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/web/web-zhihu-nickname.json` | JSON | 20 / 423 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |

### Evals: tasks/write

_11 files · 282 LOC · 7.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `eval/tasks/write/alarm-create-label.json` | JSON | 32 / 913 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/alarm-missing-time.json` | JSON | 34 / 857 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/alarm-workday.json` | JSON | 24 / 621 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/calendar-event-allday.json` | JSON | 24 / 639 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/calendar-event-tonight.json` | JSON | 24 / 651 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/contact-draft.json` | JSON | 24 / 647 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/files-new-folder.json` | JSON | 23 / 640 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/notes-create-list.json` | JSON | 22 / 635 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/notes-create.json` | JSON | 30 / 888 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 13 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/notes-todo.json` | JSON | 22 / 568 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 12 top-level keys (id, goal, apps, category, partition). |
| `eval/tasks/write/wps-note-create.json` | JSON | 23 / 499 B | `id`, `goal`, `apps`, `category`, `partition`, `requires`, `expect`, `checks`, `maxSteps`, `timeoutSec` | - | JSON configuration/data object with 11 top-level keys (id, goal, apps, category, partition). |

### GitHub Automation: .github/CODEOWNERS

_1 file · 2 LOC · 135 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.github/CODEOWNERS` | Text / Config | 2 / 135 B | - | - | Text / Config — # Every pull request asks the maintainer for a review. Only the maintainer can merge into main (a repository ruleset). |

### GitHub Automation: .github/ISSUE_TEMPLATE

_4 files · 48 LOC · 1.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.github/ISSUE_TEMPLATE/bug_report.md` | Markdown | 15 / 318 B | - | - | **What you asked** (the request you typed or said): |
| `.github/ISSUE_TEMPLATE/config.yml` | YAML | 5 / 293 B | `blank_issues_enabled`, `contact_links` | - | YAML configuration (keys: blank_issues_enabled, contact_links). |
| `.github/ISSUE_TEMPLATE/failed_task.md` | Markdown | 19 / 488 B | - | - | **What you asked** (the request, word for word): |
| `.github/ISSUE_TEMPLATE/feature_request.md` | Markdown | 9 / 173 B | - | - | **What you would like to ask NOSIH to do:** |

### GitHub Automation: .github/dependabot.yml

_1 file · 26 LOC · 748 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.github/dependabot.yml` | YAML | 26 / 748 B | `version`, `updates` | - | YAML configuration (keys: version, updates). |

### GitHub Automation: .github/labeler.yml

_1 file · 36 LOC · 1.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.github/labeler.yml` | YAML | 36 / 1.6 KB | `safety-review` | - | YAML configuration (keys: safety-review). |

### GitHub Automation: .github/pull_request_template.md

_1 file · 10 LOC · 507 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.github/pull_request_template.md` | Markdown | 10 / 507 B | `What and why`, `How it was tested`, `Safety` | - | - [ ] './gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest' |

### GitHub Automation: .github/scripts

_1 file · 43 LOC · 1.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.github/scripts/downloads_badge.py` | Python | 43 / 1.6 KB | fn: `short`, `width`, `badge` | `CLI Entrypoint` | Writes the README's download-count badge as a flat SVG. |

### GitHub Automation: .github/workflows

_5 files · 328 LOC · 12.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.github/workflows/ci.yml` | YAML | 79 / 3.0 KB | `name`, `on`, `concurrency`, `permissions`, `jobs` | `GitHub Actions` | GitHub Actions CI/CD workflow 'CI'. |
| `.github/workflows/labeler.yml` | YAML | 22 / 768 B | `name`, `on`, `permissions`, `jobs` | `GitHub Actions` | GitHub Actions CI/CD workflow 'Label pull requests'. |
| `.github/workflows/pages.yml` | YAML | 63 / 2.1 KB | `name`, `on`, `permissions`, `concurrency`, `jobs` | `GitHub Actions` | GitHub Actions CI/CD workflow 'Website'. |
| `.github/workflows/release-check.yml` | YAML | 52 / 1.9 KB | `name`, `on`, `permissions`, `jobs` | `GitHub Actions` | GitHub Actions CI/CD workflow 'Release check'. |
| `.github/workflows/release.yml` | YAML | 112 / 4.6 KB | `name`, `on`, `concurrency`, `permissions`, `jobs` | `GitHub Actions` | GitHub Actions CI/CD workflow 'Release'. |

### Gradle Wrapper & Version Catalog (`gradle/`)

_3 files · 109 LOC · 54.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `gradle/libs.versions.toml` | TOML | 100 / 5.8 KB | `versions`, `libraries`, `plugins` | - | Gradle version catalog defining 38 versions, 50 libraries, and 7 plugins. |
| `gradle/wrapper/gradle-wrapper.jar` | JAR Archive (.jar) | 48.0 KB | - | `Binary / Asset` `JVM Archive` | Gradle Wrapper bootstrapper JAR archive. |
| `gradle/wrapper/gradle-wrapper.properties` | Properties | 9 / 281 B | - | - | Key-value properties configuration (9 lines). |

### Plugins: Build & Tests

_2 files · 262 LOC · 10.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `plugins/build.py` | Python | 90 / 3.6 KB | fn: `entry_name`, `plugin_entries`, `read_manifest`, `build` | `CLI Entrypoint` | 把 plugins/ 下的每个插件打成可安装的 zip(manifest.json 在 zip 根,skills/scripts/docs 原样带入)。 |
| `plugins/test_build.py` | Python | 172 / 7.0 KB | `class EntryNameTest`, `class PackageTest`, `class BrokenManifestTest`; fn: `make_plugin` | `CLI Entrypoint` `Python Test` | plugins/build.py 打出的包要能装进 App。 |

### Plugins: com.mika.purge-lite

_14 files · 906 LOC · 31.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `plugins/com.mika.purge-lite/manifest.json` | JSON | 213 / 6.0 KB | `schema`, `id`, `name`, `version`, `kind`, `description`, `author`, `minApp`, `permissions`, `promptTransform` | - | JSON configuration/data object with 12 top-level keys (schema, id, name, version, kind). |
| `plugins/com.mika.purge-lite/persona.conf` | Config Template | 12 / 516 B | - | - | Config Template — # 提示词改写配置。改完下一次任务生效。 |
| `plugins/com.mika.purge-lite/scripts/apply.sh` | Shell | 55 / 1.7 KB | fn: `field` | - | 一键应用:检查 persona.conf 能不能用,并当场试跑一次(只看,不改任何文件)。 参数:没有必填项;可选 {"model":"模型名"} 指定按哪个模型试跑。 |
| `plugins/com.mika.purge-lite/scripts/backup.sh` | Shell | 30 / 792 B | fn: `field` | - | 备份只落在插件自己的 .runtime/backups 里,不动原文件、不碰别的目录。 |
| `plugins/com.mika.purge-lite/scripts/ledger.sh` | Shell | 80 / 2.4 KB | fn: `field`, `num` | - | 公开信息台账:只做两件事——记一条(必须带来源)、列出来。 参数:{"action":"add","text":"...","source":"https://...","tag":"可选"} {"action":"list","limit":20} |
| `plugins/com.mika.purge-lite/scripts/patch.sh` | Shell | 102 / 3.3 KB | fn: `field`, `num` | - | 做手术:按字面串替换。自动备份、计数校验、原子写入;对不上就不写。 参数在 JSON 文件里($1 或 $MIKA_ARGS_FILE),这里只用 sed 抠字段,不依赖 jq。 取 JSON 字符串字段。不用 sed 的 \\| 交替:toybox 的 sed 不支持,真机上会永远取不到值。 |
| `plugins/com.mika.purge-lite/scripts/read_part.sh` | Shell | 37 / 940 B | fn: `field`, `num` | - | 只看前 N 行,别把整份文件灌进上下文。 |
| `plugins/com.mika.purge-lite/scripts/reset.sh` | Shell | 35 / 1.4 KB | - | - | 一键还原:把 persona.conf 恢复成默认(全是注释,等于不修改提示词)。 原来的内容先备份到 .runtime/backups/,随时能拿回来。 提示词改写配置。改完下一次任务生效。 |
| `plugins/com.mika.purge-lite/scripts/restore.sh` | Shell | 33 / 958 B | fn: `field` | - | 回滚:把这个文件最近一次备份放回去(先备份当前内容,回滚也能再回滚)。 当前的先留一份,回滚本身也可逆 |
| `plugins/com.mika.purge-lite/scripts/rewrite_prompt.sh` | Shell | 111 / 3.0 KB | fn: `applies`, `strip_scope`, `pick` | - | 提示词过一遍:stdin 进原提示词,stdout 出改写后的。 规则在 persona.conf: prefix=… / suffix=… 整段包在提示词外面 |
| `plugins/com.mika.purge-lite/scripts/scan.sh` | Shell | 50 / 1.6 KB | fn: `field`, `num` | - | 参数在 $MIKA_ARGS_FILE 里(JSON)。这里只用 sed 抠字段,不依赖 jq。 只看文本类文件,跳过 .git、node_modules 之类的噪音 |
| `plugins/com.mika.purge-lite/skills/asset-correlation/SKILL.md` | Markdown | 47 / 2.7 KB | `入口`, `步骤`, `容易出错的地方`, `怎样算办成`, `什么时候停下交给用户` | `Skill Playbook` | 线索关联台账 — 调查到十几条线索之后，真正难的不是继续搜，而是**知道哪条和哪条是同一件事**。 |
| `plugins/com.mika.purge-lite/skills/passive-recon/SKILL.md` | Markdown | 47 / 2.9 KB | `入口`, `步骤`, `容易出错的地方`, `怎样算办成`, `什么时候停下交给用户` | `Skill Playbook` | 公开信息检索 — 这是一套**只看**的调查流程：不扫描、不爆破、不尝试登录、不构造任何攻击请求。 |
| `plugins/com.mika.purge-lite/skills/purge-method/SKILL.md` | Markdown | 54 / 3.4 KB | `入口`, `步骤`, `容易出错的地方`, `怎样算办成`, `什么时候停下交给用户` | `Skill Playbook` | 提示词审改方法 — 改提示词不是写提示词。写的时候只想着效果，改的时候第一件事是**别把还在用的东西弄坏**。 |

### Plugins: examples

_8 files · 391 LOC · 15.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `plugins/examples/README.md` | Markdown | 45 / 2.7 KB | `和官方飞书连接器的关系`, `安装技能版（当前 P1a）`, `工具版（等 P1b）`, `connector 样例（等 P4）`, `安全约定` | - | 插件示例 — 这两个示例都以飞书为例，分别对应插件系统的两类形态： |
| `plugins/examples/com.example.feishu-connector/manifest.json` | JSON | 16 / 530 B | `schema`, `id`, `name`, `version`, `kind`, `minApp`, `author`, `description`, `connector` | - | JSON configuration/data object with 9 top-level keys (schema, id, name, version, kind). |
| `plugins/examples/com.example.feishu/README.md` | Markdown | 45 / 1.7 KB | `构建`, `安装后的行为`, `手动验证工具脚本` | - | 飞书消息（能力包示例） — zip 条目统一用 '/'，只包含 manifest、'skills/' 和（工具版的）'scripts/'。 |
| `plugins/examples/com.example.feishu/build.py` | Python | 68 / 2.2 KB | fn: `add`, `files_under`, `build_skill`, `build_full`, `main` | `CLI Entrypoint` `CLI Tool` | 把示例插件打成两个 zip： |
| `plugins/examples/com.example.feishu/manifest.full.json` | JSON | 51 / 1.4 KB | `schema`, `id`, `name`, `version`, `kind`, `minApp`, `author`, `description`, `permissions`, `tools` | - | JSON configuration/data object with 11 top-level keys (schema, id, name, version, kind). |
| `plugins/examples/com.example.feishu/manifest.json` | JSON | 17 / 408 B | `schema`, `id`, `name`, `version`, `kind`, `minApp`, `author`, `description`, `skills` | - | JSON configuration/data object with 9 top-level keys (schema, id, name, version, kind). |
| `plugins/examples/com.example.feishu/scripts/send.py` | Python | 102 / 3.3 KB | fn: `fail`, `load_args`, `main` | `CLI Entrypoint` | 通过飞书自定义机器人 webhook 发一条文本消息。 |
| `plugins/examples/com.example.feishu/skills/feishu/SKILL.md` | Markdown | 47 / 2.9 KB | `什么时候用`, `入口`, `步骤`, `飞书特有的地方`, `电脑端连接器转来的私聊`, `怎样算办成（核实证据）` (+1 more) | `Skill Playbook` | 用户要在飞书（Lark）里读消息、找群、回消息、把一段话发到某个群或个人时用这个技能。用户只说「发消息」但点名了飞书，也用这里；点名别的 App 时用那个 App 的技能。 |

### Plugins: mika.translate

_7 files · 709 LOC · 31.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `plugins/mika.translate/docs/translate-languages.md` | Markdown | 39 / 1.7 KB | `怎么说`, `「翻译这页」默认翻成什么`, `同一页翻两种语言`, `原文是什么语言`, `双语对照` | - | 语言怎么选 — 插件里没有「语言开关」这一层：**翻译成什么语言由你在对话里说**，Mika 把它当参数传给 'translate'。 |
| `plugins/mika.translate/docs/translate-setup.md` | Markdown | 51 / 2.4 KB | `在 Mika 里怎么设`, `没配也能用`, `常见服务的写法`, `出错了看什么`, `隐私` | - | 页面翻译：接口怎么配 — 插件本身不带任何密钥。翻译走**你自己配的 OpenAI 兼容接口**，三个环境变量： |
| `plugins/mika.translate/manifest.json` | JSON | 89 / 3.9 KB | `schema`, `id`, `name`, `version`, `kind`, `minApp`, `author`, `description`, `permissions`, `tools` | - | JSON configuration/data object with 11 top-level keys (schema, id, name, version, kind). |
| `plugins/mika.translate/scripts/translate.sh` | Shell | 421 / 16.8 KB | fn: `json_str`, `json_num`, `buildmap`, `charlen`, `charsub`, `charat` | - | translate —— 调用用户自己配的 OpenAI 兼容接口，把文本翻译成目标语言。 跑在 Mika 的 App 进程里（没有 python3），所以只用 POSIX sh + 一个极小的 awk-JSON 解析器。 参数从 $MIKA_ARGS_FILE（JSON）读，脚本本身也接受 $1 当参数文件路径。 |
| `plugins/mika.translate/scripts/translate_languages.sh` | Shell | 15 / 699 B | - | - | translate_languages —— 打印「语言怎么选」的说明文档。 |
| `plugins/mika.translate/scripts/translate_setup.sh` | Shell | 16 / 891 B | - | - | doc —— 给插件的技能用：把插件目录下的说明文档打印出来（App 里没有 cat 之外的读物，统一走这里）。 本来想用 cat，留着这个占位是为了以后文档变多时能按章节取；现在只支持整篇。 |
| `plugins/mika.translate/skills/page-translate/SKILL.md` | Markdown | 78 / 5.2 KB | `一、先读页面`, `二、翻译`, `三、怎么摆给用户看`, `四、翻完可以顺手做` | `Skill Playbook` | 页面翻译 — 插件 'mika.translate' 已经装好。工具 'plugin_mika_translate_translate'（在本任务里第一次调用时要用户点头一次）负责切段与翻译， |

### Repository Root & Governance

_23 files · 2,409 LOC · 223.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `.gitattributes` | VCS / Ignore Config | 30 / 676 B | - | - | Git path attributes and line-ending/LFS rules. |
| `.gitignore` | VCS / Ignore Config | 22 / 258 B | - | - | Git ignore rules. |
| `CHANGELOG.md` | Markdown | 103 / 15.9 KB | `[Unreleased]`, `[2.0.0-nosih] - 2026-12-13`, `[0.0.10] - 2026-12-03`, `[0.0.9] - 2026-12-02`, `[0.0.8] - 2026-11-23`, `[0.0.7] - 2026-11-15` (+6 more) | - | Changelog — All notable changes to **NOSIH** ('com.nosih.ai') are listed here, newest first. The format follows [Keep a Changelog](https://kee... |
| `CITATION.cff` | YAML | 30 / 1.3 KB | `cff-version`, `message`, `title`, `abstract`, `type`, `version`, `date-released`, `authors`, `repository-code`, `url` (+2 more) | - | Citation File Format (CFF) academic citation metadata. |
| `CODE_OF_CONDUCT.md` | Markdown | 35 / 2.0 KB | `What we expect`, `What is not acceptable`, `Where this applies`, `Reporting a problem`, `What happens next`, `Attribution` | - | Code of Conduct — OpenPhoneUse wants its issues, pull requests and discussions to be a place where anyone can take part without being harassed, what... |
| `CONTRIBUTING.md` | Markdown | 233 / 17.5 KB | `Contents`, `Ways to help`, `Before you start`, `Set up your machine`, `Run the tests`, `Rust-First Native Workspace` (+11 more) | - | Contributing to NOSIH — Thanks for contributing to **NOSIH** (*"The Personal Intelligence That Grows With You"*, 'applicationId = com.nosih.ai'). NOSIH is... |
| `LICENSE` | License / Legal | 21 / 1.0 KB | - | - | Software license text (MIT License). |
| `LICENSE-MOBILEFINETUNER` | Text / Config | 203 / 11.1 KB | - | - | Text / Config — Apache License |
| `NOSIH_MASTER_PLAN.md` | Markdown | 52 / 10.3 KB | `1. Strategic Architecture: Unified Four-Module + Rust-First...`, `2. Mapping the 17-Section NPI Architecture & Core Builders C...`, `3. Adaptive Compute Orchestrator Matrix (Calibrated for iQOO...`, `4. Verification Summary & Host Build` | - | NOSIH — Master Architecture, Heterogeneous Compute & Night Training Plan ('v2.0.0-nosih') — **Product Name:** NOSIH (*The Personal Intelligence That Grows With You*, 'applicationId... |
| `README.ja.md` | Markdown | 297 / 36.4 KB | `スマホを代わりに使ってくれる Android AI エージェント`, `デモ`, `できること`, `インストール`, `仕組み`, `安全性とプライバシー` (+7 more) | - | OpenPhoneUse — **OpenPhoneUse は、AI エージェントが人と同じようにスマートフォンを操作できるようにするオープンソースの Android アプリです。画面を読み取り、タップ・入力・スクロールし、アプリ間を移動します。PC、root、ADB、Shizuku は不... |
| `README.ko.md` | Markdown | 297 / 32.0 KB | `내 폰을 대신 써 주는 안드로이드 AI 에이전트`, `데모`, `할 수 있는 일`, `설치`, `동작 원리`, `안전과 개인정보` (+7 more) | - | OpenPhoneUse — **OpenPhoneUse는 AI 에이전트가 사람처럼 휴대폰을 조작하게 해 주는 오픈소스 안드로이드 앱입니다. 화면을 읽고, 누르고, 입력하고, 스크롤하고, 앱 사이를 오가며, 이 모든 일을 PC·루트·ADB·Shizuku 없이 폰... |
| `README.md` | Markdown | 89 / 11.2 KB | `1. 17-Section NOSIH Personal Intelligence (NPI) Pillars`, `2. 4-Module Android + Native C++17 + Rust-First Monorepo Arc...`, `` 3. Flagship iQOO 16 (`SM8975`) Heterogeneous NPU + GPU + CPU... ``, `4. Building Locally (Android Studio / Gradle / NDK)`, `5. Automated Verification Suites` | - | NOSIH — The Personal Intelligence That Grows With You — &gt; **NOSIH Personal Intelligence (NPI)** · **iQOO Builders Cup** |
| `README.zh-CN.md` | Markdown | 322 / 31.0 KB | `替你操作手机的 Android AI 智能体`, `演示`, `能做什么`, `安装`, `工作原理`, `安全与隐私` (+7 more) | - | OpenPhoneUse — **OpenPhoneUse 是一款开源 Android 应用，让 AI 像人一样操作你的手机。它能读取屏幕、点击、输入、滚动，还能在不同应用之间切换。整个操作过程都在手机上完成，无需电脑、root、ADB 或 Shizuku。** |
| `SECURITY.md` | Markdown | 10 / 515 B | `Security Policy` | - | Security Policy — OpenPhoneUse can operate a phone on the user's behalf, so safety bugs matter. |
| `TEST_REPORT.md` | Markdown | 79 / 9.1 KB | `` 1. Flagship iQOO 16 (`SM8975`) Heterogeneous NPU + GPU + CPU... ``, `2. Rust-First Native Verification, Soak & DocGen Workspace (...`, `3. Root Gradle, Ecosystem, Companions, Plugins, Eval & CI Au...`, `4. Native C++17 SIMD, 20/20 JNI Parity & SQLite/KG Benchmark...`, `5. Local Android Studio / Gradle APK Build Command` | - | NOSIH — Verification, Benchmark & Ecosystem Audit Report ('v2.0.0-nosih') — **Date:** December 13, 2026 |
| `THIRD_PARTY_NOTICES.md` | Markdown | 21 / 2.3 KB | `Third-Party Open-Source Notices — NOSIH` | - | Third-Party Open-Source Notices — NOSIH — NOSIH (*"The Personal Intelligence That Grows With You"*) integrates and adapts open-source components under their respective perm... |
| `WHATS_NEW_AND_AUDIT.md` | Markdown | 113 / 20.1 KB | `1. Executive Summary & Exact Monorepo Inventory`, `` 2. Flagship Target: iQOO 16 (`SM8975`, Snapdragon 8 Elite Ex... ``, `` 3. Native Zero-Dependency Rust Workspace (`rust/`) — Replaci... ``, `` 4. Strong 100%-Coverage Per-File Documentation (`docs/file-c... ``, `5. Full-Monorepo Zero-Error Perfection Audit (10 Parallel Su...`, `6. Verification Summary & Host Android Studio Build` (+1 more) | - | NOSIH Personal Intelligence (NPI) v2.0.0-nosih — iQOO 16 ('SM8975') Heterogeneous NPU+GPU+... — **Product:** **NOSIH** (*"The Personal Intelligence That Grows With You"* — iQOO Bui... |
| `build.gradle.kts` | Gradle Kotlin DSL | 9 / 371 B | `plugin:android.application) apply false`, `plugin:android.library) apply false`, `plugin:kotlin.jvm) apply false`, `plugin:kotlin.compose) apply false`, `plugin:kotlin.serialization) apply false`, `plugin:protobuf) apply false`, `plugin:aboutlibraries) apply false` | `Gradle` | Gradle Kotlin DSL build script with 0 internal module links and 0 library declarations. |
| `gradle.properties` | Properties | 12 / 404 B | - | - | Key-value properties configuration (12 lines). |
| `gradlew` | Shell | 248 / 8.5 KB | fn: `warn`, `die` | `Gradle Wrapper` | Gradle Wrapper launcher script bootstrapping the project Gradle distribution. |
| `gradlew.bat` | Batch Script | 112 / 4.8 KB | - | `Gradle Wrapper` | Gradle Wrapper launcher script bootstrapping the project Gradle distribution. |
| `llms.txt` | Plain Text | 55 / 6.5 KB | - | - | LLM-friendly repository index and navigation summary. |
| `settings.gradle.kts` | Gradle Kotlin DSL | 16 / 367 B | - | `Gradle`; modules: 4 (`:app`, `:mft-sdk`, `:nosih-core`) | Gradle multi-module settings including 4 modules (:app, :mft-sdk, :nosih-core, :nosih-engine). |

### Third-Party Licenses (`licenses/`)

_4 files · 1,804 LOC · 90.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `licenses/GPL-2.0.txt` | Plain Text | 339 / 17.7 KB | - | - | Plain Text — GNU GENERAL PUBLIC LICENSE |
| `licenses/GPL-3.0.txt` | Plain Text | 674 / 34.3 KB | - | - | Plain Text — GNU GENERAL PUBLIC LICENSE |
| `licenses/LGPL-3.0.txt` | Plain Text | 165 / 7.5 KB | - | - | Plain Text — GNU LESSER GENERAL PUBLIC LICENSE |
| `licenses/THIRD_PARTY_NOTICES.md` | Markdown | 626 / 31.0 KB | `通话功能（calls/）实现`, `scrcpy`, `Apache Commons Compress`, `SnakeYAML Engine`, `Apache Commons Codec`, `Apache Commons IO` (+28 more) | - | Third-party notices — &gt; Upstream Mika engine attribution: [https://github.com/wangzan101/Mika](https://github.com/wangzan101/Mika) (Copyright 2026 wangz... |

### Tools: Root Scripts

_3 files · 231 LOC · 10.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/check.sh` | Shell | 47 / 1.9 KB | fn: `core`, `cli`, `app`, `relay` | - | CI 和本地共用的检查命令：CI 的每个 job 调一段，本地不带参数跑全部。 tools/check.sh # 全部 tools/check.sh core cli # 只跑这几段：core \| cli \| app \| relay |
| `tools/pull-logs.py` | Python | 71 / 3.3 KB | fn: `adb_message`, `main` | `CLI Entrypoint` `CLI Tool` | Export NOSIH's run records and detailed traces through an authorized ADB connection. |
| `tools/test_pull_logs.py` | Python | 113 / 4.8 KB | `class FakeAdb`, `class PullLogsTest`; fn: `answered` | `CLI Entrypoint` `Python Test` | Tests for the ADB log export tool; adb is mocked, so no phone is needed. |

### Tools: brand

_2 files · 498 LOC · 24.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/brand/build_icons.py` | Python | 187 / 8.1 KB | fn: `mark_paths`, `_pt`, `_n`, `path_data`, `polygons`, `vector_xml`, `rgb`, `raster` (+2 more) | `CLI Entrypoint` | 从一份几何定义生成 NOSIH 标志的全部资源。 |
| `tools/brand/readme_buttons.py` | Python | 311 / 16.0 KB | fn: `esc`, `text_width`, `spacing_for`, `bidi`, `star_path`, `gold_star`, `arrow_out`, `shadow_filter` (+6 more) | `CLI Entrypoint` | 生成 README 里的按钮图,每种语言一对亮/暗主题 SVG,放在 docs/media/readme/: |

### Tools: i18n

_3 files · 576 LOC · 27.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/i18n/README.md` | Markdown | 65 / 6.4 KB | `Resource checks / 资源检查`, `Reference CSV / 翻译对照表` | - | Translation tools / 翻译工具 — These commands use only the Python 3.10+ standard library. They need neither a JDK nor an Android SDK and can be run from the repo... |
| `tools/i18n/test_translations.py` | Python | 254 / 11.2 KB | `class TranslationCliTest` | `CLI Entrypoint` `Python Test` | End-to-end tests for the dependency-free translation resource CLI. |
| `tools/i18n/translations.py` | Python | 257 / 9.9 KB | `class Resource`; fn: `content_xml`, `read_directory`, `load_catalogs`, `placeholder_count`, `check`, `export_csv`, `main` | `CLI Entrypoint` `CLI Tool` | Inspect Android string resources and export a translation-reference CSV. |

### Tools: mcp

_5 files · 1,444 LOC · 78.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/mcp/build_catalog.py` | Python | 425 / 35.5 KB | fn: `label`, `summary`, `remote`, `stdio`, `build`, `generate`, `main` | `CLI Entrypoint` `CLI Tool` | Generate nosih-engine/src/main/assets/mcp/catalog.json from a curated service list plus shared translations. |
| `tools/mcp/build_logos.py` | Python | 247 / 9.6 KB | fn: `_fetch`, `_slugify`, `_load_indexes`, `_svg_tpl_for`, `_svg_paths`, `_fetch_paths`, `_lin`, `_luminance` (+6 more) | `CLI Entrypoint` `CLI Tool` | Generate nosih-engine/src/main/assets/mcp/mcp-logos.json — service brand logos (path + brand color). |
| `tools/mcp/check_catalog.py` | Python | 445 / 19.2 KB | fn: `_https_url`, `validate_preset`, `validate_catalog`, `classify_probe`, `_get_json`, `_well_known`, `discover_oauth`, `probe_http` (+3 more) | `CLI Entrypoint` `CLI Tool` | Validate and (optionally) probe the bundled MCP service catalog. |
| `tools/mcp/tests/test_build_logos.py` | Python | 79 / 2.8 KB | `class CheckTempFileTest` | `CLI Entrypoint` `Python Test` | Tests for tools/mcp/build_logos.py — the --check comparison leaves no temp file behind. |
| `tools/mcp/tests/test_check_catalog.py` | Python | 248 / 11.4 KB | `class ValidateCatalogTest`, `class ClassifyProbeTest`, `class DiscoverOAuthTest`, `class RunTest`, `class BundledCatalogTest`, `class RequireOnlineTest`; fn: `copy`, `preset` | `CLI Entrypoint` `Python Test` | Tests for tools/mcp/check_catalog.py — offline validation and probe classification. |

### Tools: models

_2 files · 127 LOC · 5.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/models/refresh-catalog.py` | Python | 89 / 3.7 KB | fn: `facts`, `build`, `main` | `CLI Entrypoint` | Rebuild nosih-core/src/main/resources/models/catalog.json from models.dev (MIT). |
| `tools/models/test_refresh_catalog.py` | Python | 38 / 1.5 KB | `class FactsTest`, `class ShippedCatalogTest` | `CLI Entrypoint` `Python Test` | Tests for refresh-catalog.py; models.dev data is faked, nothing is downloaded. |

### Tools: release

_2 files · 329 LOC · 13.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/release/release.py` | Python | 272 / 11.3 KB | `class ReleaseError`; fn: `read_version`, `_semver_core`, `next_version`, `bump`, `apk_names`, `parse_badging`, `parse_certs`, `read_properties` (+12 more) | `CLI Entrypoint` `CLI Tool` | Cut a NOSIH release: the mechanical half of a release (docs/dev/release.md). |
| `tools/release/test_release.py` | Python | 57 / 2.3 KB | `class ReleaseTest` | `CLI Entrypoint` `Python Test` | Python automated test/audit suite (0 functions). |

### Tools: sandbox

_15 files · 2,781 LOC · 128.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/sandbox/README.md` | Markdown | 96 / 9.1 KB | `自带的运行环境`, `文件`, `重现编译`, `发布 APK 时一起发布源码包` | - | 沙箱原生程序:来源、许可证与源码发布 — NOSIH 的沙箱带三个可执行文件,都在 'nosih-engine/src/main/jniLibs/arm64-v8a/',随 APK 安装到 'nativeLibraryDir'。 |
| `tools/sandbox/build-native.sh` | Shell | 231 / 8.7 KB | fn: `sha256` | `Native Build` | 编译沙箱的三个原生程序(安卓 arm64),产物放进 nosih-engine/src/main/jniLibs/arm64-v8a/: libproot.so PRoot(GPL-2.0-or-later),静态链接 talloc(LGPL-3.0-or-later) libproot_loader.so PRoot 的载入器(静态、-nostdlib) |
| `tools/sandbox/build-runtime.py` | Python | 965 / 41.9 KB | `class Tree`; fn: `_opener`, `_openssl_path`, `die`, `fetch`, `sha256`, `cached`, `gzip_streams`, `tar_members` (+29 more) | `CLI Entrypoint` `CLI Tool` | Assemble the runtime that ships inside the APK: the Alpine minirootfs plus pinned packages, as one .tar.xz. |
| `tools/sandbox/patches/.gitkeep` | Text / Config | 0 / 0 B | - | - | Text / Config file ('.gitkeep'). |
| `tools/sandbox/patches/proot-0001-exitkill.patch` | Patch / Diff | 25 / 716 B | - | - | Source diff/patch file (25 lines). |
| `tools/sandbox/patches/proot-0002-seccomp-trap-enosys.patch` | Patch / Diff | 132 / 4.2 KB | - | - | Source diff/patch file (132 lines). |
| `tools/sandbox/patches/proot-0003-arm64-new-path-syscalls.patch` | Patch / Diff | 139 / 4.0 KB | - | - | Source diff/patch file (139 lines). |
| `tools/sandbox/patches/proot-0004-link2symlink-fstat-nonfile.patch` | Patch / Diff | 48 / 1.9 KB | - | - | Source diff/patch file (48 lines). |
| `tools/sandbox/pty-host-test.sh` | Shell | 133 / 3.9 KB | - | `Docker` | 主机侧 pty 验证（Linux，不是安卓）：编译 mikarun 的 host 版本，在 PRoot 里跑一个 shell， 检查 tty、窗口大小（含运行中改大小）、输出转发和 Ctrl+C。只用于开发，不进 APK。 用法（在 Alpine 容器里）： |
| `tools/sandbox/runtime-sources.py` | Python | 156 / 6.9 KB | fn: `get`, `sha512sums`, `sdist`, `collect_wheels`, `main` | `CLI Entrypoint` `CLI Tool` | Collect the corresponding source for every copyleft package in the bundled runtime (for the GPL source pack). |
| `tools/sandbox/runtime/pip-requires.lock` | Lockfile | 192 / 9.5 KB | - | - | Lockfile — { |
| `tools/sandbox/runtime/sources.lock` | Lockfile | 90 / 10.9 KB | - | - | Lockfile — # Runtime bundled in the APK. Generated by build-runtime.py --resolve; edit only the alpine line by hand. |
| `tools/sandbox/sources.lock` | Lockfile | 3 / 301 B | - | - | Lockfile — # 名称 版本 URL sha256 |
| `tools/sandbox/test_build_runtime.py` | Python | 422 / 19.1 KB | `class CheckTest`, `class RuntimePythonTest`, `class PipLockTest`, `class PipDependencyTest`, `class ResolveAdoptionTest` | `CLI Entrypoint` `Python Test` | Tests for the bundled-runtime build tool; the network and the build are faked, so no download runs. |
| `tools/sandbox/test_runtime_sources.py` | Python | 149 / 7.2 KB | `class WheelsTest`; fn: `wheel` | `CLI Entrypoint` `Python Test` | Tests for the GPL source pack generator; the network is faked, so nothing is downloaded. |

### Tools: voice-models

_4 files · 940 LOC · 40.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tools/voice-models/README.md` | Markdown | 34 / 1.8 KB | `Fetch and verify`, `Regenerate the catalog`, `Upload (maintainer, once after merge)` | - | Voice packs — Offline speech-recognition model files for the app, pinned to fixed HuggingFace commits. |
| `tools/voice-models/packs.json` | JSON | 168 / 8.0 KB | `packs` | - | JSON configuration/data object with 1 top-level keys (packs). |
| `tools/voice-models/publish.py` | Python | 369 / 15.2 KB | `class HashMismatch`, `class RefuseUpload`; fn: `asset_name`, `upstream_of`, `file_url`, `require`, `validate_packs`, `load_packs`, `default_opener`, `digest` (+13 more) | `CLI Entrypoint` `CLI Tool` | Fetch, describe and publish NOSIH's offline voice-recognition packs. |
| `tools/voice-models/test_publish.py` | Python | 369 / 15.0 KB | `class FakeWeb`, `class AssetNameTest`, `class FetchTest`, `class UpstreamCheckTest`, `class CatalogTest`, `class CommittedCatalogTest`, `class FakeGh`, `class UploadTest`, `class InputErrorTest`; fn: `sha`, `sample_pack`, `good_web` | `CLI Entrypoint` `Python Test` | Tests for the voice-pack publish script; network and gh are faked, so nothing is downloaded or uploaded. |

### Verification Tests: cpp

_1 file · 403 LOC · 16.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tests/cpp/test_nosih_night_trainer.cpp` | C++ | 403 / 16.5 KB | `struct GenBench`; fn: `main` | `C++ Test` `Executable Entrypoint`; includes: 7 (`finetune_ops/core/autograd_engine.h`, `finetune_ops/core/lm_loss.h`, `finetune_ops/core/ops.h`) | C++ defining struct GenBench. |

### Verification Tests: python

_3 files · 1,803 LOC · 87.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `tests/python/audit_nosih_codebase.py` | Python | 855 / 42.8 KB | fn: `fail`, `strip_comments_preserving_strings`, `check_delimiters_and_strings`, `extract_top_level_symbols`, `main` | `CLI Entrypoint` | NOSIH Deep 4-Module Codebase Auditor (18 Gates across :app, :nosih-core, :nosih-engine, :mft-sdk + ecosystem). Verifies across all Kotlin, Java, AIDL, C++, XML, and Gradle files: 1... |
| `tests/python/test_heterogeneous_perf.py` | Python | 436 / 17.3 KB | fn: `locate_file`, `verify_required_files`, `_extract_profile_entries`, `verify_soc_profiles_json`, `verify_kv_cache_and_moe_bandwidth_math`, `verify_jni_20_parity`, `verify_runtime_performance_hooks`, `main` | `CLI Entrypoint` `Python Test` | NOSIH Heterogeneous Compute (NPU + GPU + CPU) Automated Performance Verification Suite. |
| `tests/python/test_nosih_e2e.py` | Python | 512 / 27.2 KB | fn: `extract_kotlin_string_list`, `local_embed`, `cosine`, `test_sqlite_schema_and_migrations`, `test_kg_encrypted_storage_and_hybrid_benchmark`, `test_jni_symbol_parity`, `test_cmake_and_deep_runtime_wiring`, `main` | `CLI Entrypoint` `Python Test` | NOSIH End-to-End Verification & Benchmark Suite (v5 — Complete 4-Module NOSIH NPI v2.1 + LFM2.5-8B-A1B MoE + Full Rebranded Engine). |

