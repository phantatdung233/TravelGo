# TravelGo

Single-module Android app (Kotlin + Jetpack Compose Material 3 + Dynamic Color, `minSdk = 31`, namespace `com.example.travelgo`).

## Build & verification

- Full check (unit/UI tests + lint + purity & anti-slop guards): `./gradlew check`
- Build debug APK: `./gradlew :app:assembleDebug`
- Unit & host Compose UI tests: `./gradlew :app:testDebugUnitTest`
- Instrumented tests (emulator/device): `./gradlew :app:connectedDebugAndroidTest`

## Two-phase execution workflow (mandatory for every ticket)

Read the ticket's guide in `docs/tasks/TASK-01.md` … `TASK-13B.md` before starting. Edit `docs/tasks/TASK-*.md` and sync via `node .github/scripts/sync-issues.js` instead of editing GitHub Issue bodies directly. Do not read raw UI designs from Figma MCP or use a `design-brief` branch.

Run every ticket in two phases, in order:

1. **Phase 1: Logic & state first.** Build and test the `domain/` models and algorithms, `data/` repositories and adapters, and screen `UiState` / `ViewModel`. Leave Compose UI untouched in Phase 1.
   - *Completion criterion*: `./gradlew :app:testDebugUnitTest :app:verifyDomainPurity` passes for all Phase 1 unit tests.
2. **Phase 2: UI assembly & verification.** Read `DESIGN.md` (plus any reference screenshot attached in chat) and build the Compose UI from `androidx.compose.material3` primitives, `MaterialTheme.colorScheme` dynamic roles, `MaterialTheme.typography`, `Shapes`, and `Spacing` tokens. Cover all four states: `Loading`, `Empty`, `Error`, and `Success`.
   - *Completion criterion*: `./gradlew check :app:assembleDebug` passes (`:app:verifyUiAntiSlop`, Android Lint, and host Compose UI tests at `1.0` and `1.3` font scales), along with an emulator screenshot check whenever a device is connected.

## Design system

`DESIGN.md` at the repo root (Google `DESIGN.md` dual-layer spec) defines all Material 3 primitives, semantic tokens, UI states, and anti-slop rules.

## Agent skills

### Issue tracker

Issues live in GitHub Issues on `phantatdung233/TravelGo`, driven via the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

`triage` uses the five default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
