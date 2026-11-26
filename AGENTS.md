# TravelGo

Single-module Android app (Kotlin + Jetpack Compose Material 3 + Dynamic Color, `minSdk = 31`, namespace `com.example.travelgo`).

## Build & verification

- Full check (unit/UI tests + lint + purity & anti-slop guards): `./gradlew check`
- Build debug APK: `./gradlew :app:assembleDebug`
- Unit & host Compose UI tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests (emulator/device): `./gradlew :app:connectedDebugAndroidTest`

## Two-phase execution workflow (mandatory for every ticket)

Read the ticket's guide in `docs/tasks/TASK-01.md` … `TASK-13B.md` in full before starting. Never edit GitHub Issue bodies directly; edit `docs/tasks/TASK-*.md` and sync via `node .github/scripts/sync-issues.js`. Do **not** read raw UI designs from Figma MCP and do **not** use any `design-brief` branch.

Every ticket must execute strictly in two sequential phases:

1. **Phase 1 — Logic & State First**: Build and verify the `domain/` models/algorithms, `data/` repositories/adapters, and screen `UiState` / `ViewModel` first. Do not build or style Compose UI in Phase 1.
   - *Completion criterion*: `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity` passes against all Phase 1 unit tests.
2. **Phase 2 — UI Assembly & Verification**: Read `DESIGN.md` (and any reference screenshot the user attaches in chat) and assemble the Compose UI using strictly `androidx.compose.material3` primitives, `MaterialTheme.colorScheme` dynamic roles, `MaterialTheme.typography`, `Shapes`, and `Spacing` tokens, covering all 4 mandatory states (`Loading`, `Empty`, `Error`, `Success`).
   - *Completion criterion*: `./gradlew check :app:assembleDebug` (including `:app:verifyUiAntiSlop`, Android Lint, and host Compose UI layout/state tests at `1.0` and `1.3` font scales — plus an emulator screenshot check whenever a device is connected) passes with zero layout or anti-slop violations.

## Design system

`DESIGN.md` at the repo root (Google `DESIGN.md` dual-layer spec) is the single source of truth for Material 3 primitives, semantic tokens, mandatory UI states, and anti-slop guardrails.

## Agent skills

### Issue tracker

Issues live in GitHub Issues on `phantatdung233/TravelGo`, driven via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

`triage` uses the five default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
